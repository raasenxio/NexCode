package com.nexcode.ide.core.storage

import com.nexcode.ide.core.model.SupportedLanguage
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DocumentRecoveryRepositoryTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun `latest snapshot survives reopen and removing it preserves the original`() = runBlocking {
        val privateDir = temporaryFolder.newFolder("recovery")
        val original = temporaryFolder.newFile("notes.txt").apply { writeText("on disk") }
        val first = DocumentSnapshot(
            documentId = original.absolutePath,
            uri = original.absolutePath,
            fileName = original.name,
            language = SupportedLanguage.fromExtension("txt"),
            content = "first draft",
            savedContent = "on disk",
            workspaceRootUri = original.parent,
        )
        val latest = first.copy(
            content = "última edición\n    segunda línea",
            cursorOffset = 5,
            selectionEnd = 12,
            updatedAtEpochMs = first.updatedAtEpochMs + 1,
        )

        val writer = FileDocumentRecoveryRepository(privateDir)
        writer.saveSnapshot(first)
        writer.saveSnapshot(latest)

        val reopened = FileDocumentRecoveryRepository(privateDir)
        assertEquals(listOf(latest), reopened.loadAllSnapshots())
        assertEquals("on disk", original.readText())

        reopened.removeSnapshot(latest.documentId)
        assertTrue(FileDocumentRecoveryRepository(privateDir).loadAllSnapshots().isEmpty())
        assertEquals("on disk", original.readText())
    }
}
