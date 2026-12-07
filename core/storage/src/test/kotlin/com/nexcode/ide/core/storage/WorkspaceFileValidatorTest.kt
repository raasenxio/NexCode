package com.nexcode.ide.core.storage

import com.nexcode.ide.core.model.WorkspaceFileType
import com.nexcode.ide.core.model.WorkspaceNode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkspaceFileValidatorTest {

    @Test
    fun `validateEntryName rejects invalid names and accepts valid names`() {
        assertNotNull(WorkspaceFileValidator.validateEntryName(""))
        assertNotNull(WorkspaceFileValidator.validateEntryName("   "))
        assertNotNull(WorkspaceFileValidator.validateEntryName("."))
        assertNotNull(WorkspaceFileValidator.validateEntryName(".."))
        assertNotNull(WorkspaceFileValidator.validateEntryName("foo/bar"))
        assertNotNull(WorkspaceFileValidator.validateEntryName("foo\\bar"))
        assertNotNull(WorkspaceFileValidator.validateEntryName("bad:name"))

        assertNull(WorkspaceFileValidator.validateEntryName("Main.kt"))
        assertNull(WorkspaceFileValidator.validateEntryName("my-folder"))
        assertNull(WorkspaceFileValidator.validateEntryName(".gitignore"))
    }

    @Test
    fun `sortNodes places directories first and sorts alphabetically`() {
        val nodes = listOf(
            WorkspaceNode(uri = "1", parentUri = "root", name = "zebra.kt", isDirectory = false),
            WorkspaceNode(uri = "2", parentUri = "root", name = "src", isDirectory = true),
            WorkspaceNode(uri = "3", parentUri = "root", name = "app.kt", isDirectory = false),
            WorkspaceNode(uri = "4", parentUri = "root", name = "Assets", isDirectory = true),
        )

        val sorted = WorkspaceFileValidator.sortNodes(nodes)
        assertEquals(listOf("Assets", "src", "app.kt", "zebra.kt"), sorted.map { it.name })
    }

    @Test
    fun `buildVisibleTree expands only expanded directories recursively`() {
        val root = WorkspaceNode(uri = "root", parentUri = null, name = "Demo", isDirectory = true, depth = 0)
        val srcDir = WorkspaceNode(uri = "root/src", parentUri = "root", name = "src", isDirectory = true, depth = 0)
        val readme = WorkspaceNode(uri = "root/README.md", parentUri = "root", name = "README.md", isDirectory = false, depth = 0)
        val mainKt = WorkspaceNode(uri = "root/src/Main.kt", parentUri = "root/src", name = "Main.kt", isDirectory = false, depth = 1)

        val childrenMap = mapOf(
            "root" to listOf(srcDir, readme),
            "root/src" to listOf(mainKt),
        )

        val collapsed = WorkspaceFileValidator.buildVisibleTree(
            rootNode = root,
            childrenByFolderUri = childrenMap,
            expandedFolderUris = emptySet(),
            loadingFolderUris = emptySet(),
        )
        assertEquals(listOf("src", "README.md"), collapsed.map { it.node.name })
        assertFalse(collapsed.first().isExpanded)

        val expanded = WorkspaceFileValidator.buildVisibleTree(
            rootNode = root,
            childrenByFolderUri = childrenMap,
            expandedFolderUris = setOf("root/src"),
            loadingFolderUris = emptySet(),
        )
        assertEquals(listOf("src", "Main.kt", "README.md"), expanded.map { it.node.name })
        assertTrue(expanded.first().isExpanded)
    }

    @Test
    fun `buildCopyName avoids collisions cleanly`() {
        val existing = setOf("Main.kt", "Main_copy.kt")
        assertEquals("Main_copy2.kt", WorkspaceFileValidator.buildCopyName("Main.kt", existing))
        assertEquals("New.kt", WorkspaceFileValidator.buildCopyName("New.kt", existing))
    }

    @Test
    fun `file type classification covers all required extensions`() {
        assertEquals(WorkspaceFileType.HTML, WorkspaceFileType.fromFileName("index.html", false))
        assertEquals(WorkspaceFileType.CSS, WorkspaceFileType.fromFileName("styles.css", false))
        assertEquals(WorkspaceFileType.JAVASCRIPT, WorkspaceFileType.fromFileName("app.js", false))
        assertEquals(WorkspaceFileType.PYTHON, WorkspaceFileType.fromFileName("main.py", false))
        assertEquals(WorkspaceFileType.JAVA, WorkspaceFileType.fromFileName("App.java", false))
        assertEquals(WorkspaceFileType.KOTLIN, WorkspaceFileType.fromFileName("Main.kt", false))
        assertEquals(WorkspaceFileType.C, WorkspaceFileType.fromFileName("kernel.c", false))
        assertEquals(WorkspaceFileType.CPP, WorkspaceFileType.fromFileName("engine.cpp", false))
        assertEquals(WorkspaceFileType.JSON, WorkspaceFileType.fromFileName("package.json", false))
        assertEquals(WorkspaceFileType.XML, WorkspaceFileType.fromFileName("AndroidManifest.xml", false))
        assertEquals(WorkspaceFileType.MARKDOWN, WorkspaceFileType.fromFileName("README.md", false))
        assertEquals(WorkspaceFileType.IMAGE, WorkspaceFileType.fromFileName("logo.png", false))
        assertEquals(WorkspaceFileType.CONFIG, WorkspaceFileType.fromFileName(".gitignore", false))
        assertEquals(WorkspaceFileType.CONFIG, WorkspaceFileType.fromFileName("gradle.properties", false))
    }
}
