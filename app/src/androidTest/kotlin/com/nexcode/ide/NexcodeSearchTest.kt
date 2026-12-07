package com.nexcode.ide

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nexcode.ide.core.model.WorkspaceNode
import com.nexcode.ide.core.storage.LocalFileWorkspaceStorageRepository
import com.nexcode.ide.core.ui.theme.NexcodeTheme
import com.nexcode.ide.feature.editor.EditorScreen
import com.nexcode.ide.feature.editor.EditorViewModel
import com.nexcode.ide.feature.editor.search.WorkspaceSearchDialog
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class NexcodeSearchTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @get:Rule
    val compose = createComposeRule()

    @get:Rule
    val files = TemporaryFolder(context.cacheDir)

    @Test
    fun localSearchAndReplaceUseTheEditorBuffer() {
        val root = files.newFolder().canonicalFile
        val file = File(root, "main.kt").apply { writeText("cat cat") }
        val editor = editor(root)
        compose.setContent { NexcodeTheme { EditorScreen(editor) } }
        compose.runOnIdle {
            editor.openDocument(WorkspaceNode(file.path, root.path, file.name, false), root.path)
            editor.openReplace()
        }
        compose.waitUntil(5_000) { editor.uiState.value.activeDocument != null }
        enter("Find in File", "cat")
        compose.waitUntil(5_000) { editor.uiState.value.findState.matches.size == 2 }
        compose.onNodeWithText("1 of 2").assertIsDisplayed()
        enter("Replace with", "dog")
        compose.onNodeWithText("Replace All").performClick()
        compose.waitUntil(5_000) { editor.uiState.value.activeDocument?.content == "dog dog" }
        assertEquals("cat cat", file.readText())
    }

    @Test
    fun workspacePreviewRequiresConfirmationAndStagesClosedFiles() {
        val root = files.newFolder().canonicalFile
        val first = File(root, "one.kt").apply { writeText("cat") }
        val second = File(root, "two.kt").apply { writeText("cat") }
        val editor = editor(root)
        compose.setContent {
            NexcodeTheme {
                WorkspaceSearchDialog(root.path, "Test workspace", editor, onOpenEditor = {}, onDismiss = {})
            }
        }
        enter("Search", "cat")
        compose.onNode(hasText("Search") and hasClickAction() and !hasSetTextAction()).performClick()
        awaitText("2 matches in 2 files")
        compose.onNodeWithText("Show Replace").performClick()
        enter("Replace with", "dog")
        compose.onNodeWithText("Preview Replace").performClick()
        awaitText("Confirm Replace (2)")
        assertEquals(0, editor.uiState.value.openDocuments.size)
        compose.onNodeWithText("Confirm Replace (2)").performClick()
        compose.waitUntil(5_000) { editor.uiState.value.openDocuments.count { it.content == "dog" } == 2 }
        assertEquals(listOf("cat", "cat"), listOf(first.readText(), second.readText()))
    }

    private fun editor(root: File): EditorViewModel {
        lateinit var editor: EditorViewModel
        compose.runOnUiThread {
            editor = EditorViewModel(
                LocalFileWorkspaceStorageRepository(
                    context = context,
                    sandboxRootOverride = root,
                    allFilesAccessCheckOverride = { false },
                ),
            )
        }
        return editor
    }

    private fun enter(label: String, value: String) {
        compose.onNode(hasText(label) and hasSetTextAction()).performTextInput(value)
    }

    private fun awaitText(value: String) {
        compose.waitUntil(5_000) { compose.onAllNodes(hasText(value)).fetchSemanticsNodes().isNotEmpty() }
    }
}
