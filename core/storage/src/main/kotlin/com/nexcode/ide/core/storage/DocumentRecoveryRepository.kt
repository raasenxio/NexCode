package com.nexcode.ide.core.storage

import android.content.Context
import com.nexcode.ide.core.common.NexcodeDispatchers
import com.nexcode.ide.core.model.SupportedLanguage
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import java.security.MessageDigest
import java.util.Properties

data class DocumentSnapshot(
    val documentId: String,
    val uri: String,
    val fileName: String,
    val language: SupportedLanguage,
    val content: String,
    val savedContent: String,
    val workspaceRootUri: String? = null,
    val cursorOffset: Int = 0,
    val selectionEnd: Int = 0,
    val updatedAtEpochMs: Long = System.currentTimeMillis(),
)

interface DocumentRecoveryStore {
    suspend fun saveSnapshot(snapshot: DocumentSnapshot)

    suspend fun removeSnapshot(documentId: String)

    suspend fun loadAllSnapshots(): List<DocumentSnapshot>

    suspend fun clearAllSnapshots()
}

object NoOpDocumentRecoveryStore : DocumentRecoveryStore {
    override suspend fun saveSnapshot(snapshot: DocumentSnapshot) = Unit

    override suspend fun removeSnapshot(documentId: String) = Unit

    override suspend fun loadAllSnapshots(): List<DocumentSnapshot> = emptyList()

    override suspend fun clearAllSnapshots() = Unit
}

/**
 * Persists temporary recovery snapshots of modified documents inside NEXCODE's private app storage.
 * Never modifies or overwrites the user's original workspace files.
 */
class FileDocumentRecoveryRepository(
    private val recoveryDir: File,
    private val dispatchers: NexcodeDispatchers = NexcodeDispatchers(),
) : DocumentRecoveryStore {

    constructor(
        context: Context,
        dispatchers: NexcodeDispatchers = NexcodeDispatchers(),
    ) : this(
        recoveryDir = File(context.filesDir, RECOVERY_DIR_NAME),
        dispatchers = dispatchers,
    )

    private val mutex = Mutex()

    override suspend fun saveSnapshot(snapshot: DocumentSnapshot) {
        withContext(dispatchers.io) {
            mutex.withLock {
                Files.createDirectories(recoveryDir.toPath())
                val targetFile = snapshotFileFor(snapshot.documentId)
                val tempFile = File(recoveryDir, "${targetFile.name}.tmp")

                val props = Properties().apply {
                    setProperty(KEY_DOCUMENT_ID, snapshot.documentId)
                    setProperty(KEY_URI, snapshot.uri)
                    setProperty(KEY_FILE_NAME, snapshot.fileName)
                    setProperty(KEY_LANGUAGE, snapshot.language.name)
                    setProperty(KEY_CONTENT, snapshot.content)
                    setProperty(KEY_SAVED_CONTENT, snapshot.savedContent)
                    setProperty(KEY_WORKSPACE_ROOT_URI, snapshot.workspaceRootUri.orEmpty())
                    setProperty(KEY_CURSOR_OFFSET, snapshot.cursorOffset.toString())
                    setProperty(KEY_SELECTION_END, snapshot.selectionEnd.toString())
                    setProperty(KEY_UPDATED_AT, snapshot.updatedAtEpochMs.toString())
                }

                try {
                    FileOutputStream(tempFile, false).use { output ->
                        val writer = OutputStreamWriter(output, Charsets.UTF_8)
                        props.store(writer, null)
                        writer.flush()
                        output.fd.sync()
                    }
                    Files.move(tempFile.toPath(), targetFile.toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
                } finally {
                    tempFile.delete()
                }
            }
        }
    }

    override suspend fun removeSnapshot(documentId: String) {
        withContext(dispatchers.io) {
            mutex.withLock {
                Files.deleteIfExists(snapshotFileFor(documentId).toPath())
            }
        }
    }

    override suspend fun loadAllSnapshots(): List<DocumentSnapshot> =
        withContext(dispatchers.io) {
            mutex.withLock {
                if (!recoveryDir.exists() || !recoveryDir.isDirectory) {
                    return@withLock emptyList()
                }
                val files = recoveryDir.listFiles { file ->
                    file.isFile && file.name.endsWith(SNAPSHOT_EXTENSION)
                } ?: throw IOException("Could not list recovery snapshots")

                files.mapNotNull { file -> readSnapshotFile(file) }
                    .sortedBy { it.updatedAtEpochMs }
            }
        }

    override suspend fun clearAllSnapshots() {
        withContext(dispatchers.io) {
            mutex.withLock {
                if (!recoveryDir.exists() || !recoveryDir.isDirectory) return@withLock
                recoveryDir.listFiles()?.forEach { file ->
                    if (file.isFile) Files.deleteIfExists(file.toPath())
                }
            }
        }
    }

    private fun readSnapshotFile(file: File): DocumentSnapshot? {
        return runCatching {
            val props = Properties()
            FileInputStream(file).use { input ->
                InputStreamReader(input, Charsets.UTF_8).use { reader ->
                    props.load(reader)
                }
            }
            val id = props.getProperty(KEY_DOCUMENT_ID)?.takeIf { it.isNotBlank() } ?: return null
            val uri = props.getProperty(KEY_URI)?.takeIf { it.isNotBlank() } ?: return null
            val fileName = props.getProperty(KEY_FILE_NAME)?.takeIf { it.isNotBlank() } ?: return null
            val langName = props.getProperty(KEY_LANGUAGE).orEmpty()
            val language = SupportedLanguage.entries.firstOrNull { it.name == langName }
                ?: SupportedLanguage.fromExtension(fileName.substringAfterLast('.', ""))
            val content = props.getProperty(KEY_CONTENT) ?: return null
            val savedContent = props.getProperty(KEY_SAVED_CONTENT) ?: ""
            val workspaceRoot = props.getProperty(KEY_WORKSPACE_ROOT_URI)?.takeIf { it.isNotBlank() }
            val cursor = props.getProperty(KEY_CURSOR_OFFSET)?.toIntOrNull() ?: 0
            val selectionEnd = props.getProperty(KEY_SELECTION_END)?.toIntOrNull() ?: cursor
            val updatedAt = props.getProperty(KEY_UPDATED_AT)?.toLongOrNull() ?: file.lastModified()

            DocumentSnapshot(
                documentId = id,
                uri = uri,
                fileName = fileName,
                language = language,
                content = content,
                savedContent = savedContent,
                workspaceRootUri = workspaceRoot,
                cursorOffset = cursor,
                selectionEnd = selectionEnd,
                updatedAtEpochMs = updatedAt,
            )
        }.getOrNull()
    }

    private fun snapshotFileFor(documentId: String): File {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(documentId.toByteArray(Charsets.UTF_8))
        val hex = digest.joinToString(separator = "") { byte -> "%02x".format(byte) }
        return File(recoveryDir, "$hex$SNAPSHOT_EXTENSION")
    }

    companion object {
        private const val RECOVERY_DIR_NAME = "nexcode_recovery"
        private const val SNAPSHOT_EXTENSION = ".snapshot"

        private const val KEY_DOCUMENT_ID = "documentId"
        private const val KEY_URI = "uri"
        private const val KEY_FILE_NAME = "fileName"
        private const val KEY_LANGUAGE = "language"
        private const val KEY_CONTENT = "content"
        private const val KEY_SAVED_CONTENT = "savedContent"
        private const val KEY_WORKSPACE_ROOT_URI = "workspaceRootUri"
        private const val KEY_CURSOR_OFFSET = "cursorOffset"
        private const val KEY_SELECTION_END = "selectionEnd"
        private const val KEY_UPDATED_AT = "updatedAtEpochMs"
    }
}
