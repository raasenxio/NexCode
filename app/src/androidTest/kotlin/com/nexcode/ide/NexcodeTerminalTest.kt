package com.nexcode.ide

import android.content.Context
import android.content.ContextWrapper
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nexcode.ide.core.model.IdeSection
import com.nexcode.ide.core.storage.LocalFileWorkspaceStorageRepository
import com.nexcode.ide.core.ui.theme.NexcodeTheme
import com.nexcode.ide.feature.workspace.WorkspaceViewModel
import com.nexcode.ide.ui.shell.BottomPanelTab
import com.nexcode.ide.ui.shell.IdeShellViewModel
import com.nexcode.ide.ui.shell.NexcodeIdeApp
import java.io.File
import java.util.UUID
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NexcodeTerminalTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun editorPanelAndFullTerminalKeepTheSameShellAndProblems() {
        val app = compose.activity.application
        val root = File(app.cacheDir, "terminal-ui-test-" + UUID.randomUUID())
        assertTrue(root.mkdir())
        val isolatedContext = object : ContextWrapper(app) {
            override fun getFilesDir() = root
            override fun getApplicationContext(): Context = this
        }
        val workspace = WorkspaceViewModel(
            LocalFileWorkspaceStorageRepository(
                isolatedContext,
                sandboxRootOverride = root,
                allFilesAccessCheckOverride = { false },
            ),
        )
        val shell = IdeShellViewModel()
        shell.selectSection(IdeSection.EDITOR)
        shell.selectBottomPanelTab(BottomPanelTab.TERMINAL)
        compose.setContent { NexcodeTheme { NexcodeIdeApp(shell, workspace) } }

        compose.onNodeWithText("New Terminal").performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodes(hasText("Terminal 1")).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription("Stop").assertIsNotEnabled()
        command("cat")
        compose.waitUntil(5_000) {
            compose.onAllNodes(hasContentDescription("Stop") and isEnabled()).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription("Stop").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodes(hasContentDescription("Stop") and isEnabled()).fetchSemanticsNodes().isEmpty()
        }
        command("NEXCODE_UI_SHARED=from_editor")
        val normalHeight = viewportHeight()
        compose.onNodeWithContentDescription("Maximize Panel").performClick()
        assertTrue(viewportHeight() > normalHeight)
        compose.onNodeWithContentDescription("Restore Panel").performClick()
        assertTrue(viewportHeight() == normalHeight)
        compose.onNodeWithContentDescription("Open Full Terminal").performClick()
        compose.onNodeWithContentDescription("Back to Editor").assertIsDisplayed()
        compose.onNodeWithText("PANEL: ON").assertDoesNotExist()
        assertTrue(viewportHeight() > normalHeight)
        command("export NEXCODE_UI_SHARED; env | grep '^NEXCODE_UI_SHARED=' && echo ${'$'}{NEXCODE_UI_SHARED}_confirmed")

        var foundSharedOutput = false
        for (attempt in 1..10) {
            compose.onNodeWithContentDescription("Terminal actions").performClick()
            compose.onNodeWithText("Select and Copy Output").performClick()
            foundSharedOutput = compose.onAllNodes(hasText("from_editor_confirmed", substring = true))
                .fetchSemanticsNodes().isNotEmpty()
            compose.onNodeWithText("Done").performClick()
            if (foundSharedOutput) break
        }
        assertTrue("The full terminal should see the variable set in the editor panel", foundSharedOutput)
        compose.onNodeWithContentDescription("Back to Editor").performClick()
        compose.onNodeWithText("PROBLEMS").performClick()
        compose.onNodeWithText("Open a file to view available diagnostics.").assertIsDisplayed()
        compose.onNodeWithText("TERMINAL").performClick()
        compose.onNodeWithContentDescription("Hide Panel").performClick()
        compose.runOnIdle { shell.toggleBottomPanel(BottomPanelTab.TERMINAL) }
        compose.onNodeWithText("Terminal 1").assertIsDisplayed()
        compose.onNodeWithContentDescription("Close Terminal").performClick()
        compose.onNodeWithText("Close").performClick()
        compose.onNodeWithText("New Terminal").assertIsDisplayed()
    }

    @Test
    fun problemsShowsAndNavigatesToRealJsonError() {
        val app = compose.activity.application
        val sandbox = File(LocalFileWorkspaceStorageRepository(app).getNexcodeSandboxPath())
        val project = File(sandbox, "terminal-json-test-" + UUID.randomUUID())
        assertTrue(project.mkdir())
        val preferences = File(app.cacheDir, "terminal-workspace-test-" + UUID.randomUUID())
        assertTrue(preferences.mkdir())
        File(project, "malformed.json").writeText("{\n  \"value\": ]\n}")
        val isolated = object : ContextWrapper(app) {
            override fun getFilesDir() = preferences
            override fun getApplicationContext(): Context = this
        }
        val workspace = WorkspaceViewModel(LocalFileWorkspaceStorageRepository(
            isolated, sandboxRootOverride = project, allFilesAccessCheckOverride = { false },
        ))
        val shell = IdeShellViewModel()
        compose.setContent { NexcodeTheme { NexcodeIdeApp(shell, workspace) } }
        compose.waitUntil(5_000) { workspace.uiState.value.startupChecked }
        compose.runOnIdle { workspace.openFolderUri(project.path) }
        compose.waitUntil(5_000) { workspace.uiState.value.rootNode != null }
        compose.onNodeWithText("malformed.json").performClick()
        compose.waitUntil(5_000) { shell.uiState.value.activeDocument.fileName == "malformed.json" }
        compose.runOnIdle { shell.selectBottomPanelTab(BottomPanelTab.TERMINAL) }
        compose.onNodeWithText("New Terminal").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Terminal 1").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription("Maximize Panel").performClick()
        compose.onNodeWithContentDescription("Restore Panel").performClick()
        compose.onNodeWithText("RUN", ignoreCase = true).assertIsDisplayed().performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("JSON ERROR").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription("Close Output").performClick()
        compose.runOnIdle { shell.selectBottomPanelTab(BottomPanelTab.PROBLEMS) }
        compose.onNodeWithText("1 Error").assertIsDisplayed()
        compose.onNodeWithText("0 Warnings").assertIsDisplayed()
        compose.onNodeWithText("malformed.json · Ln 2", substring = true).performClick()
        compose.waitUntil(5_000) { shell.uiState.value.activeDocument.line == 2 }
        compose.onNodeWithText("TERMINAL").performClick()
        compose.onNodeWithText("Terminal 1").assertIsDisplayed()
    }

    private fun viewportHeight(): Int = compose.runOnIdle {
        checkNotNull(findViewport(compose.activity.window.decorView)).height
    }

    private fun command(command: String) {
        compose.runOnIdle {
            val viewport = checkNotNull(findViewport(compose.activity.window.decorView))
            checkNotNull(viewport.onCreateInputConnection(EditorInfo())).commitText(command, 1)
            viewport.onKeyDown(KeyEvent.KEYCODE_ENTER, KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
        }
    }

    private fun findViewport(view: View): View? {
        if (view.contentDescription == "Terminal input and output") return view
        if (view is ViewGroup) for (index in 0 until view.childCount) {
            val found = findViewport(view.getChildAt(index))
            if (found != null) return found
        }
        return null
    }
}
