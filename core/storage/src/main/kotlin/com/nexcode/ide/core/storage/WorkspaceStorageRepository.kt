package com.nexcode.ide.core.storage

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import com.nexcode.ide.core.common.NexcodeDispatchers
import com.nexcode.ide.core.model.ProjectTemplate
import com.nexcode.ide.core.model.RecentProject
import com.nexcode.ide.core.model.StorageAccessDiagnostics
import com.nexcode.ide.core.model.StorageOnboardingConfig
import com.nexcode.ide.core.model.StorageRootLocation
import com.nexcode.ide.core.model.WorkspaceNode
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException

interface WorkspaceStorageRepository {
    suspend fun openProjectTree(treeUriString: String): StorageOperationResult<WorkspaceNode>

    suspend fun createProject(
        parentDirUriString: String,
        projectName: String,
        template: ProjectTemplate,
    ): StorageOperationResult<WorkspaceNode>

    suspend fun listChildren(
        directoryUriString: String,
        depth: Int,
    ): StorageOperationResult<List<WorkspaceNode>>

    suspend fun createFile(
        parentDirUriString: String,
        fileName: String,
        initialContent: String = "",
    ): StorageOperationResult<WorkspaceNode>

    suspend fun createDirectory(
        parentDirUriString: String,
        folderName: String,
    ): StorageOperationResult<WorkspaceNode>

    suspend fun renameNode(
        node: WorkspaceNode,
        newName: String,
    ): StorageOperationResult<WorkspaceNode>

    suspend fun deleteNode(node: WorkspaceNode): StorageOperationResult<Unit>

    suspend fun copyNode(
        source: WorkspaceNode,
        targetDirectory: WorkspaceNode,
    ): StorageOperationResult<WorkspaceNode>

    suspend fun moveNode(
        source: WorkspaceNode,
        targetDirectory: WorkspaceNode,
    ): StorageOperationResult<WorkspaceNode>

    suspend fun resolveSingleDocument(documentUriString: String): StorageOperationResult<WorkspaceNode>

    suspend fun readTextFile(fileUriString: String): StorageOperationResult<String>

    suspend fun writeTextFile(
        fileUriString: String,
        content: String,
    ): StorageOperationResult<Unit>

    suspend fun getRecentProjects(): List<RecentProject>

    suspend fun removeRecentProject(treeUriString: String): List<RecentProject>

    fun hasPersistedPermission(treeUriString: String): Boolean

    fun hasAllFilesAccess(): Boolean

    fun getNexcodeSandboxPath(): String

    fun getDefaultStorageRoots(): List<StorageRootLocation>

    suspend fun getStartupConfig(): StorageOnboardingConfig

    suspend fun markOnboardingCompleted(workspaceUri: String? = null)

    suspend fun saveLastWorkspaceUri(workspaceUri: String?)

    suspend fun markAllFilesPermissionState(granted: Boolean)

    fun evaluateStorageDiagnostics(): StorageAccessDiagnostics
}

class LocalFileWorkspaceStorageRepository(
    private val context: Context,
    private val dispatchers: NexcodeDispatchers = NexcodeDispatchers(),
    private val sandboxRootOverride: File? = null,
    private val externalRootOverride: File? = null,
    private val allFilesAccessCheckOverride: (() -> Boolean)? = null,
) : WorkspaceStorageRepository {

    private val resolver = context.contentResolver

    private val sandboxWorkspacesDir: File
        get() = (sandboxRootOverride ?: File(context.filesDir, SANDBOX_WORKSPACES_DIR)).apply {
            if (!exists()) mkdirs()
        }

    private val recentProjectsFile: File
        get() = File(context.filesDir, RECENT_PROJECTS_FILE)

    private val storageConfigFile: File
        get() = File(context.filesDir, STORAGE_CONFIG_FILE)

    override suspend fun openProjectTree(treeUriString: String): StorageOperationResult<WorkspaceNode> =
        withContext(dispatchers.io) {
            if (isContentUri(treeUriString)) {
                return@withContext StorageOperationResult.Failure(
                    "This project uses a legacy SAF link. Please open the folder again from device storage.",
                )
            }
            val targetDir = resolveLocalFile(treeUriString)
                ?: return@withContext StorageOperationResult.Failure("Invalid folder path.")

            val normalized = canonicalOrAbsolute(targetDir)
            if (!normalized.exists() || !normalized.isDirectory) {
                return@withContext StorageOperationResult.Failure(
                    "Folder '${normalized.name.ifEmpty { normalized.absolutePath }}' no longer exists.",
                )
            }
            if (!hasAccessForFile(normalized)) {
                return@withContext StorageOperationResult.Failure(
                    "All Files Access permission is required to open '${normalized.name}'.",
                )
            }
            if (!normalized.canRead() || normalized.listFiles() == null) {
                return@withContext StorageOperationResult.Failure(
                    buildUnreadableDirectoryMessage(normalized),
                )
            }

            val rootNode = toWorkspaceNode(normalized, parentUri = null, depth = 0)
            saveRecentProject(rootNode.name, rootNode.uri)
            val currentConfig = readStartupConfigFromDisk()
            writeStartupConfigToDisk(
                currentConfig.copy(
                    hasCompletedSetup = true,
                    lastWorkspaceUri = rootNode.uri,
                    wasAllFilesAccessGranted = currentConfig.wasAllFilesAccessGranted || hasAllFilesAccess(),
                ),
            )
            StorageOperationResult.Success(rootNode)
        }

    override suspend fun createProject(
        parentDirUriString: String,
        projectName: String,
        template: ProjectTemplate,
    ): StorageOperationResult<WorkspaceNode> = withContext(dispatchers.io) {
        val nameError = WorkspaceFileValidator.validateEntryName(projectName)
        if (nameError != null) {
            return@withContext StorageOperationResult.Failure(nameError)
        }
        val cleanName = projectName.trim()

        val parentDir = resolveLocalFile(parentDirUriString)?.let(::canonicalOrAbsolute)
            ?: return@withContext StorageOperationResult.Failure("Invalid parent directory.")

        if (!parentDir.exists() || !parentDir.isDirectory) {
            return@withContext StorageOperationResult.Failure("Selected parent folder does not exist.")
        }
        if (!hasAccessForFile(parentDir)) {
            return@withContext StorageOperationResult.Failure(
                "All Files Access permission is required to create projects in '${parentDir.name}'.",
            )
        }

        val existing = when (val listResult = listChildren(parentDir.absolutePath, depth = 1)) {
            is StorageOperationResult.Success -> listResult.data
            is StorageOperationResult.Failure -> return@withContext listResult
        }
        if (WorkspaceFileValidator.hasNameCollision(existing, cleanName)) {
            return@withContext StorageOperationResult.Failure(
                "A folder or file named '$cleanName' already exists in this directory.",
            )
        }

        val projectDir = File(parentDir, cleanName)
        if (!projectDir.mkdir()) {
            return@withContext StorageOperationResult.Failure(
                "Could not create project folder '$cleanName'. Check storage write permissions.",
            )
        }

        val seedError = seedProjectTemplate(projectDir, cleanName, template)
        if (seedError != null) {
            return@withContext StorageOperationResult.Failure(seedError)
        }

        val normalizedProject = canonicalOrAbsolute(projectDir)
        val rootForSession = toWorkspaceNode(
            file = normalizedProject,
            parentUri = parentDir.absolutePath,
            depth = 0,
        )
        saveRecentProject(rootForSession.name, rootForSession.uri)
        val currentConfig = readStartupConfigFromDisk()
        writeStartupConfigToDisk(
            currentConfig.copy(
                hasCompletedSetup = true,
                lastWorkspaceUri = rootForSession.uri,
                wasAllFilesAccessGranted = currentConfig.wasAllFilesAccessGranted || hasAllFilesAccess(),
            ),
        )
        StorageOperationResult.Success(rootForSession)
    }

    override suspend fun listChildren(
        directoryUriString: String,
        depth: Int,
    ): StorageOperationResult<List<WorkspaceNode>> = withContext(dispatchers.io) {
        val dir = resolveLocalFile(directoryUriString)?.let(::canonicalOrAbsolute)
            ?: return@withContext StorageOperationResult.Failure("Invalid folder path.")

        if (!dir.exists() || !dir.isDirectory) {
            return@withContext StorageOperationResult.Failure("Folder '${dir.name}' does not exist.")
        }
        if (!hasAccessForFile(dir)) {
            return@withContext StorageOperationResult.Failure(
                "All Files Access permission is required to browse '${dir.name}'.",
            )
        }

        val rawChildren = dir.listFiles()
            ?: return@withContext StorageOperationResult.Failure(buildUnreadableDirectoryMessage(dir))

        val nodes = rawChildren.map { child ->
            toWorkspaceNode(
                file = child,
                parentUri = dir.absolutePath,
                depth = depth,
            )
        }
        StorageOperationResult.Success(WorkspaceFileValidator.sortNodes(nodes))
    }

    override suspend fun createFile(
        parentDirUriString: String,
        fileName: String,
        initialContent: String,
    ): StorageOperationResult<WorkspaceNode> = withContext(dispatchers.io) {
        val validationError = WorkspaceFileValidator.validateEntryName(fileName)
        if (validationError != null) {
            return@withContext StorageOperationResult.Failure(validationError)
        }
        val cleanName = fileName.trim()

        val parentDir = resolveLocalFile(parentDirUriString)?.let(::canonicalOrAbsolute)
            ?: return@withContext StorageOperationResult.Failure("Invalid parent folder.")
        if (!parentDir.exists() || !parentDir.isDirectory) {
            return@withContext StorageOperationResult.Failure("Parent folder does not exist.")
        }
        if (!hasAccessForFile(parentDir)) {
            return@withContext StorageOperationResult.Failure(
                "All Files Access permission is required to create files in '${parentDir.name}'.",
            )
        }

        val siblings = when (val res = listChildren(parentDir.absolutePath, depth = 0)) {
            is StorageOperationResult.Success -> res.data
            is StorageOperationResult.Failure -> return@withContext res
        }
        if (WorkspaceFileValidator.hasNameCollision(siblings, cleanName)) {
            return@withContext StorageOperationResult.Failure("'$cleanName' already exists in this folder.")
        }

        createFileInternal(
            parentDir = parentDir,
            fileName = cleanName,
            initialContent = initialContent,
            depth = siblings.firstOrNull()?.depth ?: 0,
        )
    }

    override suspend fun createDirectory(
        parentDirUriString: String,
        folderName: String,
    ): StorageOperationResult<WorkspaceNode> = withContext(dispatchers.io) {
        val validationError = WorkspaceFileValidator.validateEntryName(folderName)
        if (validationError != null) {
            return@withContext StorageOperationResult.Failure(validationError)
        }
        val cleanName = folderName.trim()

        val parentDir = resolveLocalFile(parentDirUriString)?.let(::canonicalOrAbsolute)
            ?: return@withContext StorageOperationResult.Failure("Invalid parent folder.")
        if (!parentDir.exists() || !parentDir.isDirectory) {
            return@withContext StorageOperationResult.Failure("Parent folder does not exist.")
        }
        if (!hasAccessForFile(parentDir)) {
            return@withContext StorageOperationResult.Failure(
                "All Files Access permission is required to create folders in '${parentDir.name}'.",
            )
        }

        val siblings = when (val res = listChildren(parentDir.absolutePath, depth = 0)) {
            is StorageOperationResult.Success -> res.data
            is StorageOperationResult.Failure -> return@withContext res
        }
        if (WorkspaceFileValidator.hasNameCollision(siblings, cleanName)) {
            return@withContext StorageOperationResult.Failure("'$cleanName' already exists in this folder.")
        }

        createDirectoryInternal(
            parentDir = parentDir,
            folderName = cleanName,
            depth = siblings.firstOrNull()?.depth ?: 0,
        )
    }

    override suspend fun renameNode(
        node: WorkspaceNode,
        newName: String,
    ): StorageOperationResult<WorkspaceNode> = withContext(dispatchers.io) {
        val validationError = WorkspaceFileValidator.validateEntryName(newName)
        if (validationError != null) {
            return@withContext StorageOperationResult.Failure(validationError)
        }
        val cleanName = newName.trim()
        if (cleanName == node.name) {
            return@withContext StorageOperationResult.Success(node)
        }

        val sourceFile = resolveLocalFile(node.uri)
            ?: return@withContext StorageOperationResult.Failure("Cannot rename '${node.name}'.")
        val parentDir = sourceFile.parentFile
            ?: return@withContext StorageOperationResult.Failure("Cannot determine parent folder for '${node.name}'.")

        val siblings = when (val res = listChildren(parentDir.absolutePath, depth = node.depth)) {
            is StorageOperationResult.Success -> res.data
            is StorageOperationResult.Failure -> return@withContext res
        }
        if (WorkspaceFileValidator.hasNameCollision(siblings, cleanName, ignoringUri = node.uri)) {
            return@withContext StorageOperationResult.Failure("'$cleanName' already exists in this folder.")
        }

        val destFile = File(parentDir, cleanName)
        runCatching {
            if (!sourceFile.renameTo(destFile)) {
                return@withContext StorageOperationResult.Failure(
                    "Could not rename '${node.name}' to '$cleanName'.",
                )
            }
            StorageOperationResult.Success(
                toWorkspaceNode(
                    file = destFile,
                    parentUri = node.parentUri ?: parentDir.absolutePath,
                    depth = node.depth,
                ),
            )
        }.getOrElse { error ->
            StorageOperationResult.Failure(
                message = error.message ?: "Failed to rename '${node.name}'.",
                cause = error,
            )
        }
    }

    override suspend fun deleteNode(node: WorkspaceNode): StorageOperationResult<Unit> =
        withContext(dispatchers.io) {
            val target = resolveLocalFile(node.uri)?.let(::canonicalOrAbsolute)
                ?: return@withContext StorageOperationResult.Failure("Invalid path for '${node.name}'.")

            if (!target.exists()) {
                return@withContext StorageOperationResult.Success(Unit)
            }
            if (isProtectedRoot(target)) {
                return@withContext StorageOperationResult.Failure(
                    "Cannot delete root storage directory '${target.name}'.",
                )
            }

            runCatching {
                val deleted = target.deleteRecursively()
                if (deleted || !target.exists()) {
                    StorageOperationResult.Success(Unit)
                } else {
                    StorageOperationResult.Failure("Could not delete '${node.name}'.")
                }
            }.getOrElse { error ->
                StorageOperationResult.Failure(
                    message = error.message ?: "Failed to delete '${node.name}'.",
                    cause = error,
                )
            }
        }

    override suspend fun copyNode(
        source: WorkspaceNode,
        targetDirectory: WorkspaceNode,
    ): StorageOperationResult<WorkspaceNode> = withContext(dispatchers.io) {
        if (!targetDirectory.isDirectory) {
            return@withContext StorageOperationResult.Failure("Destination must be a folder.")
        }
        val sourceFile = resolveLocalFile(source.uri)?.let(::canonicalOrAbsolute)
            ?: return@withContext StorageOperationResult.Failure("Invalid source path.")
        val targetDir = resolveLocalFile(targetDirectory.uri)?.let(::canonicalOrAbsolute)
            ?: return@withContext StorageOperationResult.Failure("Invalid destination path.")

        if (!sourceFile.exists()) {
            return@withContext StorageOperationResult.Failure("Source '${source.name}' no longer exists.")
        }
        if (source.isDirectory && isSameOrDescendant(sourceFile, targetDir)) {
            return@withContext StorageOperationResult.Failure(
                "Cannot copy a folder into itself or one of its subfolders.",
            )
        }

        val targetChildren = when (val res = listChildren(targetDir.absolutePath, targetDirectory.depth + 1)) {
            is StorageOperationResult.Success -> res.data
            is StorageOperationResult.Failure -> return@withContext res
        }
        val finalName = WorkspaceFileValidator.buildCopyName(
            originalName = source.name,
            existingNames = targetChildren.map { it.name }.toSet(),
        )

        val destFile = File(targetDir, finalName)
        copyFileOrDirectory(sourceFile, destFile, targetDir.absolutePath, targetDirectory.depth + 1)
    }

    override suspend fun moveNode(
        source: WorkspaceNode,
        targetDirectory: WorkspaceNode,
    ): StorageOperationResult<WorkspaceNode> = withContext(dispatchers.io) {
        if (!targetDirectory.isDirectory) {
            return@withContext StorageOperationResult.Failure("Destination must be a folder.")
        }
        val sourceFile = resolveLocalFile(source.uri)?.let(::canonicalOrAbsolute)
            ?: return@withContext StorageOperationResult.Failure("Invalid source path.")
        val targetDir = resolveLocalFile(targetDirectory.uri)?.let(::canonicalOrAbsolute)
            ?: return@withContext StorageOperationResult.Failure("Invalid destination path.")

        if (sourceFile.parentFile?.let(::canonicalOrAbsolute) == targetDir) {
            return@withContext StorageOperationResult.Success(source)
        }
        if (!sourceFile.exists()) {
            return@withContext StorageOperationResult.Failure("Source '${source.name}' no longer exists.")
        }
        if (source.isDirectory && isSameOrDescendant(sourceFile, targetDir)) {
            return@withContext StorageOperationResult.Failure(
                "Cannot move a folder into itself or one of its subfolders.",
            )
        }

        val targetChildren = when (val res = listChildren(targetDir.absolutePath, targetDirectory.depth + 1)) {
            is StorageOperationResult.Success -> res.data
            is StorageOperationResult.Failure -> return@withContext res
        }
        if (WorkspaceFileValidator.hasNameCollision(targetChildren, source.name)) {
            return@withContext StorageOperationResult.Failure(
                "'${source.name}' already exists in '${targetDirectory.name}'.",
            )
        }

        val destFile = File(targetDir, source.name)
        val fastMoved = runCatching { sourceFile.renameTo(destFile) }.getOrDefault(false)
        if (fastMoved) {
            return@withContext StorageOperationResult.Success(
                toWorkspaceNode(
                    file = destFile,
                    parentUri = targetDir.absolutePath,
                    depth = targetDirectory.depth + 1,
                ),
            )
        }

        val copyResult = copyFileOrDirectory(
            sourceFile = sourceFile,
            destFile = destFile,
            targetParentPath = targetDir.absolutePath,
            targetDepth = targetDirectory.depth + 1,
        )
        when (copyResult) {
            is StorageOperationResult.Failure -> copyResult
            is StorageOperationResult.Success -> {
                if (sourceFile.deleteRecursively() || !sourceFile.exists()) {
                    copyResult
                } else {
                    StorageOperationResult.Failure(
                        "Copied '${source.name}' to '${targetDirectory.name}', but could not remove original.",
                    )
                }
            }
        }
    }

    override suspend fun resolveSingleDocument(
        documentUriString: String,
    ): StorageOperationResult<WorkspaceNode> = withContext(dispatchers.io) {
        if (isContentUri(documentUriString)) {
            return@withContext resolveContentDocument(documentUriString)
        }
        val file = resolveLocalFile(documentUriString)?.let(::canonicalOrAbsolute)
            ?: return@withContext StorageOperationResult.Failure("Invalid file path.")
        if (!file.exists()) {
            return@withContext StorageOperationResult.Failure("File '${file.name}' does not exist.")
        }
        if (!hasAccessForFile(file)) {
            return@withContext StorageOperationResult.Failure(
                "All Files Access permission is required to open '${file.name}'.",
            )
        }
        StorageOperationResult.Success(
            toWorkspaceNode(
                file = file,
                parentUri = file.parentFile?.absolutePath,
                depth = 0,
            ),
        )
    }

    override suspend fun readTextFile(fileUriString: String): StorageOperationResult<String> =
        withContext(dispatchers.io) {
            if (isContentUri(fileUriString)) {
                return@withContext readContentTextFile(fileUriString)
            }
            val file = resolveLocalFile(fileUriString)
                ?: return@withContext StorageOperationResult.Failure("Invalid file path.")

            if (!file.exists() || !file.isFile) {
                return@withContext StorageOperationResult.Failure("File '${file.name}' was not found.")
            }
            if (!hasAccessForFile(file)) {
                return@withContext StorageOperationResult.Failure(
                    "All Files Access permission is required to read '${file.name}'.",
                )
            }
            if (!file.canRead()) {
                return@withContext StorageOperationResult.Failure("Permission denied reading '${file.name}'.")
            }
            if (file.length() > MAX_EDITABLE_BYTES) {
                return@withContext StorageOperationResult.Failure(
                    "File exceeds safe in-memory editing limit (${MAX_EDITABLE_BYTES / (1024 * 1024)} MB).",
                )
            }

            runCatching {
                val bytes = file.readBytes()
                if (looksLikeBinary(bytes)) {
                    return@withContext StorageOperationResult.Failure(
                        "Binary file cannot be edited as plain source text.",
                    )
                }
                StorageOperationResult.Success(bytes.toString(Charsets.UTF_8))
            }.getOrElse { error ->
                StorageOperationResult.Failure(
                    message = error.message ?: "Failed to read '${file.name}'.",
                    cause = error,
                )
            }
        }

    override suspend fun writeTextFile(
        fileUriString: String,
        content: String,
    ): StorageOperationResult<Unit> = withContext(dispatchers.io) {
        if (isContentUri(fileUriString)) {
            return@withContext writeContentTextFile(fileUriString, content)
        }
        val file = resolveLocalFile(fileUriString)
            ?: return@withContext StorageOperationResult.Failure("Invalid file path.")

        if (!hasAccessForFile(file)) {
            return@withContext StorageOperationResult.Failure(
                "All Files Access permission is required to save '${file.name}'.",
            )
        }

        runCatching {
            file.parentFile?.let { parent ->
                if (!parent.exists()) parent.mkdirs()
            }
            FileOutputStream(file, false).use { output ->
                output.write(content.toByteArray(Charsets.UTF_8))
                output.flush()
            }
            StorageOperationResult.Success(Unit)
        }.getOrElse { error ->
            StorageOperationResult.Failure(
                message = error.message ?: "Failed to save '${file.name}'.",
                cause = error,
            )
        }
    }

    override suspend fun getRecentProjects(): List<RecentProject> = withContext(dispatchers.io) {
        readRecentProjectsFromDisk()
            .map { it.copy(hasPersistedPermission = hasPersistedPermission(it.treeUri)) }
            .sortedByDescending { it.lastOpenedEpochMs }
    }

    override suspend fun removeRecentProject(treeUriString: String): List<RecentProject> =
        withContext(dispatchers.io) {
            val updated = readRecentProjectsFromDisk().filterNot { it.treeUri == treeUriString }
            writeRecentProjectsToDisk(updated)
            updated.map { it.copy(hasPersistedPermission = hasPersistedPermission(it.treeUri)) }
        }

    override fun hasPersistedPermission(treeUriString: String): Boolean {
        if (isContentUri(treeUriString)) return false
        val dir = resolveLocalFile(treeUriString) ?: return false
        return dir.exists() && dir.isDirectory && hasAccessForFile(dir) && dir.canRead()
    }

    override fun hasAllFilesAccess(): Boolean {
        return allFilesAccessCheckOverride?.invoke() ?: StoragePermissionHelper.hasAllFilesAccess(context)
    }

    override fun getNexcodeSandboxPath(): String {
        return canonicalOrAbsolute(sandboxWorkspacesDir).absolutePath
    }

    override fun getDefaultStorageRoots(): List<StorageRootLocation> {
        val roots = mutableListOf<StorageRootLocation>()
        val granted = hasAllFilesAccess()
        val externalRoot = externalRootOverride ?: runCatching {
            @Suppress("DEPRECATION")
            Environment.getExternalStorageDirectory()
        }.getOrNull()

        if (granted && externalRoot != null && externalRoot.exists()) {
            val canonicalExternal = canonicalOrAbsolute(externalRoot)
            roots += StorageRootLocation(
                name = "Internal Shared Storage",
                path = canonicalExternal.absolutePath,
                description = canonicalExternal.absolutePath,
                requiresAllFilesAccess = true,
            )
            listOf(
                "Documents" to "Documents folder",
                "Download" to "Downloads folder",
                "Projects" to "Projects folder",
            ).forEach { (dirName, desc) ->
                val sub = File(canonicalExternal, dirName)
                if (sub.exists() && sub.isDirectory) {
                    roots += StorageRootLocation(
                        name = dirName,
                        path = sub.absolutePath,
                        description = desc,
                        requiresAllFilesAccess = true,
                    )
                }
            }
        }

        val sandbox = canonicalOrAbsolute(sandboxWorkspacesDir)
        roots += StorageRootLocation(
            name = "NEXCODE Sandbox",
            path = sandbox.absolutePath,
            description = "App-private workspaces (no extra permission needed)",
            requiresAllFilesAccess = false,
        )
        return roots
    }

    override suspend fun getStartupConfig(): StorageOnboardingConfig = withContext(dispatchers.io) {
        readStartupConfigFromDisk()
    }

    override suspend fun markOnboardingCompleted(workspaceUri: String?) {
        withContext(dispatchers.io) {
            val current = readStartupConfigFromDisk()
            writeStartupConfigToDisk(
                current.copy(
                    hasCompletedSetup = true,
                    lastWorkspaceUri = workspaceUri ?: current.lastWorkspaceUri,
                    wasAllFilesAccessGranted = current.wasAllFilesAccessGranted || hasAllFilesAccess(),
                ),
            )
        }
    }

    override suspend fun saveLastWorkspaceUri(workspaceUri: String?) {
        withContext(dispatchers.io) {
            val current = readStartupConfigFromDisk()
            writeStartupConfigToDisk(
                current.copy(
                    hasCompletedSetup = true,
                    lastWorkspaceUri = workspaceUri,
                ),
            )
        }
    }

    override suspend fun markAllFilesPermissionState(granted: Boolean) {
        withContext(dispatchers.io) {
            val current = readStartupConfigFromDisk()
            if (granted && !current.wasAllFilesAccessGranted) {
                writeStartupConfigToDisk(current.copy(wasAllFilesAccessGranted = true))
            }
        }
    }

    override fun evaluateStorageDiagnostics(): StorageAccessDiagnostics {
        val supportsManageApi = StoragePermissionHelper.requiresManageExternalStorageApi()
        val declaredPermissions = runCatching {
            @Suppress("DEPRECATION")
            val pkgInfo = context.packageManager.getPackageInfo(
                context.packageName,
                PackageManager.GET_PERMISSIONS,
            )
            pkgInfo.requestedPermissions?.toSet().orEmpty()
        }.getOrDefault(emptySet())

        val isDeclared = if (supportsManageApi) {
            Manifest.permission.MANAGE_EXTERNAL_STORAGE in declaredPermissions
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE in declaredPermissions
        }
        val isAllGranted = hasAllFilesAccess()
        val isManageGranted = if (supportsManageApi) isAllGranted else false

        return StorageAccessDiagnostics(
            sdkInt = Build.VERSION.SDK_INT,
            safSupported = false,
            persistedTreeCount = readRecentProjectsFromDisk().count { hasPersistedPermission(it.treeUri) },
            supportsManageExternalStorageApi = supportsManageApi,
            isManageExternalStorageDeclared = isDeclared,
            isManageExternalStorageGranted = isManageGranted,
            isAllFilesAccessGranted = isAllGranted,
            activeStorageMode = when {
                isAllGranted && supportsManageApi -> "All Files Access (MANAGE_EXTERNAL_STORAGE)"
                isAllGranted -> "External Storage Access (Legacy API ${Build.VERSION.SDK_INT})"
                else -> "App Sandbox Only (Limited)"
            },
        )
    }

    private fun createFileInternal(
        parentDir: File,
        fileName: String,
        initialContent: String,
        depth: Int,
    ): StorageOperationResult<WorkspaceNode> {
        return runCatching {
            val target = File(parentDir, fileName)
            if (!target.createNewFile()) {
                return StorageOperationResult.Failure("Failed to create file '$fileName'.")
            }
            if (initialContent.isNotEmpty()) {
                FileOutputStream(target, false).use { output ->
                    output.write(initialContent.toByteArray(Charsets.UTF_8))
                    output.flush()
                }
            }
            StorageOperationResult.Success(
                toWorkspaceNode(
                    file = target,
                    parentUri = parentDir.absolutePath,
                    depth = depth,
                ),
            )
        }.getOrElse { error ->
            StorageOperationResult.Failure(
                message = error.message ?: "Failed to create file '$fileName'.",
                cause = error,
            )
        }
    }

    private fun createDirectoryInternal(
        parentDir: File,
        folderName: String,
        depth: Int,
    ): StorageOperationResult<WorkspaceNode> {
        return runCatching {
            val target = File(parentDir, folderName)
            if (!target.mkdir()) {
                return StorageOperationResult.Failure("Failed to create folder '$folderName'.")
            }
            StorageOperationResult.Success(
                toWorkspaceNode(
                    file = target,
                    parentUri = parentDir.absolutePath,
                    depth = depth,
                ),
            )
        }.getOrElse { error ->
            StorageOperationResult.Failure(
                message = error.message ?: "Failed to create folder '$folderName'.",
                cause = error,
            )
        }
    }

    private fun copyFileOrDirectory(
        sourceFile: File,
        destFile: File,
        targetParentPath: String,
        targetDepth: Int,
    ): StorageOperationResult<WorkspaceNode> {
        return runCatching {
            if (sourceFile.isFile) {
                FileInputStream(sourceFile).use { input ->
                    FileOutputStream(destFile, false).use { output ->
                        input.copyTo(output)
                        output.flush()
                    }
                }
            } else {
                if (!destFile.exists() && !destFile.mkdirs()) {
                    return StorageOperationResult.Failure("Could not create folder '${destFile.name}'.")
                }
                val children = sourceFile.listFiles()
                    ?: return StorageOperationResult.Failure("Could not read contents of '${sourceFile.name}'.")
                for (child in children) {
                    val childDest = File(destFile, child.name)
                    val childRes = copyFileOrDirectory(
                        sourceFile = child,
                        destFile = childDest,
                        targetParentPath = destFile.absolutePath,
                        targetDepth = targetDepth + 1,
                    )
                    if (childRes is StorageOperationResult.Failure) return childRes
                }
            }

            StorageOperationResult.Success(
                toWorkspaceNode(
                    file = destFile,
                    parentUri = targetParentPath,
                    depth = targetDepth,
                ),
            )
        }.getOrElse { error ->
            StorageOperationResult.Failure(
                message = error.message ?: "Failed to copy '${sourceFile.name}'.",
                cause = error,
            )
        }
    }

    private fun seedProjectTemplate(
        projectDir: File,
        projectName: String,
        template: ProjectTemplate,
    ): String? {
        val readmeContent = "# $projectName\n\nCreated with NEXCODE IDE.\n"
        val readmeRes = createFileInternal(projectDir, "README.md", readmeContent, depth = 1)
        if (readmeRes is StorageOperationResult.Failure) return readmeRes.message

        when (template) {
            ProjectTemplate.EMPTY -> Unit
            ProjectTemplate.WEB -> {
                val html = """
                    <!DOCTYPE html>
                    <html lang="en">
                    <head>
                        <meta charset="UTF-8" />
                        <meta name="viewport" content="width=device-width, initial-scale=1.0" />
                        <title>$projectName</title>
                        <link rel="stylesheet" href="styles.css" />
                    </head>
                    <body>
                        <main class="container">
                            <h1>$projectName</h1>
                            <p>Built locally with NEXCODE.</p>
                        </main>
                        <script src="app.js"></script>
                    </body>
                    </html>
                """.trimIndent()
                val css = """
                    body {
                        margin: 0;
                        font-family: system-ui, sans-serif;
                        background: #101318;
                        color: #E6EDF5;
                    }
                    .container {
                        max-width: 720px;
                        margin: 48px auto;
                        padding: 24px;
                    }
                """.trimIndent()
                val js = "console.log('$projectName initialized in NEXCODE');\n"

                listOf(
                    "index.html" to html,
                    "styles.css" to css,
                    "app.js" to js,
                ).forEach { (name, body) ->
                    val res = createFileInternal(projectDir, name, body, depth = 1)
                    if (res is StorageOperationResult.Failure) return res.message
                }
            }

            ProjectTemplate.KOTLIN -> {
                val srcDir = when (val dir = createDirectoryInternal(projectDir, "src", depth = 1)) {
                    is StorageOperationResult.Success -> File(dir.data.uri)
                    is StorageOperationResult.Failure -> return dir.message
                }
                val mainKt = """
                    fun main() {
                        println("Hello from $projectName!")
                    }
                """.trimIndent() + "\n"
                val res = createFileInternal(srcDir, "Main.kt", mainKt, depth = 2)
                if (res is StorageOperationResult.Failure) return res.message
            }

            ProjectTemplate.PYTHON -> {
                val mainPy = """
                    def main() -> None:
                        print("Hello from $projectName!")


                    if __name__ == "__main__":
                        main()
                """.trimIndent() + "\n"
                val pyRes = createFileInternal(projectDir, "main.py", mainPy, depth = 1)
                if (pyRes is StorageOperationResult.Failure) return pyRes.message
                val reqRes = createFileInternal(projectDir, "requirements.txt", "", depth = 1)
                if (reqRes is StorageOperationResult.Failure) return reqRes.message
            }
        }
        return null
    }

    private fun toWorkspaceNode(
        file: File,
        parentUri: String?,
        depth: Int,
    ): WorkspaceNode {
        val isDir = file.isDirectory
        return WorkspaceNode(
            uri = file.absolutePath,
            parentUri = parentUri,
            name = file.name.ifEmpty { file.absolutePath },
            isDirectory = isDir,
            sizeBytes = if (isDir) 0L else file.length(),
            lastModified = file.lastModified(),
            mimeType = if (isDir) null else resolveMimeType(file.name),
            depth = depth,
        )
    }

    private fun resolveMimeType(fileName: String): String? {
        val ext = fileName.substringAfterLast('.', missingDelimiterValue = "").lowercase()
        if (ext.isEmpty()) return null
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
    }

    private fun resolveLocalFile(pathOrUri: String): File? {
        val trimmed = pathOrUri.trim()
        if (trimmed.isEmpty() || isContentUri(trimmed)) return null
        return if (trimmed.startsWith("file://")) {
            Uri.parse(trimmed).path?.let(::File)
        } else {
            File(trimmed)
        }
    }

    private fun canonicalOrAbsolute(file: File): File {
        return runCatching { file.canonicalFile }.getOrElse { file.absoluteFile }
    }

    private fun isContentUri(value: String): Boolean {
        return value.startsWith("content://", ignoreCase = true)
    }

    private fun hasAccessForFile(file: File): Boolean {
        if (isInsideAppSandbox(file)) return true
        return hasAllFilesAccess()
    }

    private fun isInsideAppSandbox(file: File): Boolean {
        val targetPath = canonicalOrAbsolute(file).absolutePath
        val allowedRoots = buildList {
            add(canonicalOrAbsolute(sandboxWorkspacesDir).absolutePath)
            add(canonicalOrAbsolute(context.filesDir).absolutePath)
            context.getExternalFilesDir(null)?.let { add(canonicalOrAbsolute(it).absolutePath) }
        }
        return allowedRoots.any { root ->
            targetPath == root || targetPath.startsWith("$root${File.separator}")
        }
    }

    private fun isProtectedRoot(file: File): Boolean {
        val targetPath = canonicalOrAbsolute(file).absolutePath
        val sandboxPath = canonicalOrAbsolute(sandboxWorkspacesDir).absolutePath
        if (targetPath == sandboxPath) return true
        val externalPath = externalRootOverride?.let { canonicalOrAbsolute(it).absolutePath }
            ?: runCatching {
                @Suppress("DEPRECATION")
                Environment.getExternalStorageDirectory()?.let { canonicalOrAbsolute(it).absolutePath }
            }.getOrNull()
        return externalPath != null && targetPath == externalPath
    }

    private fun isSameOrDescendant(sourceDir: File, targetDir: File): Boolean {
        val sourcePath = canonicalOrAbsolute(sourceDir).absolutePath
        val targetPath = canonicalOrAbsolute(targetDir).absolutePath
        return targetPath == sourcePath || targetPath.startsWith("$sourcePath${File.separator}")
    }

    private fun buildUnreadableDirectoryMessage(dir: File): String {
        val normalized = dir.absolutePath.replace('\\', '/')
        val isAndroidProtected = normalized.contains("/Android/data", ignoreCase = true) ||
            normalized.contains("/Android/obb", ignoreCase = true)
        return when {
            !hasAccessForFile(dir) ->
                "All Files Access permission is required to read '${dir.name}'."
            isAndroidProtected ->
                "Android restricts access to other apps' private folders inside Android/data and Android/obb."
            else ->
                "Unable to read folder '${dir.name}'. Check storage permissions."
        }
    }

    private fun resolveContentDocument(documentUriString: String): StorageOperationResult<WorkspaceNode> {
        return runCatching {
            val uri = Uri.parse(documentUriString)
            var displayName = uri.lastPathSegment?.substringAfterLast('/') ?: "document.txt"
            var sizeBytes = 0L
            resolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) displayName = cursor.getString(nameIdx) ?: displayName
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) sizeBytes = cursor.getLong(sizeIdx)
                }
            }
            StorageOperationResult.Success(
                WorkspaceNode(
                    uri = documentUriString,
                    parentUri = null,
                    name = displayName,
                    isDirectory = false,
                    sizeBytes = sizeBytes,
                    lastModified = System.currentTimeMillis(),
                    mimeType = resolver.getType(uri),
                    depth = 0,
                ),
            )
        }.getOrElse { error ->
            StorageOperationResult.Failure(
                message = error.message ?: "Failed to inspect document.",
                cause = error,
            )
        }
    }

    private fun readContentTextFile(fileUriString: String): StorageOperationResult<String> {
        return runCatching {
            val uri = Uri.parse(fileUriString)
            val bytes = resolver.openInputStream(uri)?.use { stream ->
                val buffer = stream.readBytes()
                if (buffer.size > MAX_EDITABLE_BYTES) {
                    return StorageOperationResult.Failure(
                        "File exceeds safe in-memory editing limit (${MAX_EDITABLE_BYTES / (1024 * 1024)} MB).",
                    )
                }
                buffer
            } ?: return StorageOperationResult.Failure("Could not open file stream for reading.")

            if (looksLikeBinary(bytes)) {
                return StorageOperationResult.Failure("Binary file cannot be edited as plain source text.")
            }
            StorageOperationResult.Success(bytes.toString(Charsets.UTF_8))
        }.getOrElse { error ->
            StorageOperationResult.Failure(
                message = error.message ?: "Failed to read file.",
                cause = error,
            )
        }
    }

    private fun writeContentTextFile(
        fileUriString: String,
        content: String,
    ): StorageOperationResult<Unit> {
        return runCatching {
            val uri = Uri.parse(fileUriString)
            val stream = runCatching { resolver.openOutputStream(uri, "wt") }.getOrNull()
                ?: resolver.openOutputStream(uri, "w")
                ?: throw IOException("ContentResolver returned null OutputStream for $fileUriString")
            stream.use { output ->
                output.write(content.toByteArray(Charsets.UTF_8))
                output.flush()
            }
            StorageOperationResult.Success(Unit)
        }.getOrElse { error ->
            StorageOperationResult.Failure(
                message = error.message ?: "Failed to save file.",
                cause = error,
            )
        }
    }

    private fun looksLikeBinary(bytes: ByteArray): Boolean {
        val sampleSize = minOf(bytes.size, 4096)
        for (i in 0 until sampleSize) {
            if (bytes[i] == 0.toByte()) return true
        }
        return false
    }

    private fun saveRecentProject(name: String, pathString: String) {
        val existing = readRecentProjectsFromDisk().filterNot { it.treeUri == pathString }
        val updated = listOf(
            RecentProject(
                name = name,
                treeUri = pathString,
                lastOpenedEpochMs = System.currentTimeMillis(),
                hasPersistedPermission = true,
            ),
        ) + existing
        writeRecentProjectsToDisk(updated.take(MAX_RECENT_PROJECTS))
    }

    private fun readRecentProjectsFromDisk(): List<RecentProject> {
        val file = recentProjectsFile
        if (!file.exists()) return emptyList()
        return runCatching {
            val array = JSONArray(file.readText(Charsets.UTF_8))
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    add(
                        RecentProject(
                            name = obj.optString("name", "Workspace"),
                            treeUri = obj.getString("treeUri"),
                            lastOpenedEpochMs = obj.optLong("lastOpenedEpochMs", 0L),
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun writeRecentProjectsToDisk(items: List<RecentProject>) {
        runCatching {
            val array = JSONArray()
            items.forEach { item ->
                array.put(
                    JSONObject().apply {
                        put("name", item.name)
                        put("treeUri", item.treeUri)
                        put("lastOpenedEpochMs", item.lastOpenedEpochMs)
                    },
                )
            }
            recentProjectsFile.writeText(array.toString(), Charsets.UTF_8)
        }
    }

    private fun readStartupConfigFromDisk(): StorageOnboardingConfig {
        val file = storageConfigFile
        if (!file.exists()) return StorageOnboardingConfig()
        return runCatching {
            val obj = JSONObject(file.readText(Charsets.UTF_8))
            StorageOnboardingConfig(
                hasCompletedSetup = obj.optBoolean("hasCompletedSetup", false),
                lastWorkspaceUri = obj.optString("lastWorkspaceUri", "").takeIf { it.isNotBlank() },
                wasAllFilesAccessGranted = obj.optBoolean("wasAllFilesAccessGranted", false),
            )
        }.getOrDefault(StorageOnboardingConfig())
    }

    private fun writeStartupConfigToDisk(config: StorageOnboardingConfig) {
        runCatching {
            val obj = JSONObject().apply {
                put("hasCompletedSetup", config.hasCompletedSetup)
                put("lastWorkspaceUri", config.lastWorkspaceUri.orEmpty())
                put("wasAllFilesAccessGranted", config.wasAllFilesAccessGranted)
            }
            storageConfigFile.writeText(obj.toString(), Charsets.UTF_8)
        }
    }

    companion object {
        private const val SANDBOX_WORKSPACES_DIR = "workspaces"
        private const val RECENT_PROJECTS_FILE = "nexcode_recent_projects.json"
        private const val STORAGE_CONFIG_FILE = "nexcode_storage_config.json"
        private const val MAX_RECENT_PROJECTS = 12
        private const val MAX_EDITABLE_BYTES = 4 * 1024 * 1024
    }
}
