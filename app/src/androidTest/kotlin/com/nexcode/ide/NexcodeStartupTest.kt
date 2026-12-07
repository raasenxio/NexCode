package com.nexcode.ide

import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nexcode.ide.core.storage.LocalFileWorkspaceStorageRepository
import com.nexcode.ide.core.ui.theme.NexcodeTheme
import com.nexcode.ide.feature.workspace.WorkspaceViewModel
import com.nexcode.ide.ui.shell.IdeShellViewModel
import com.nexcode.ide.ui.startup.NexcodeEntry
import com.nexcode.ide.ui.startup.WelcomeViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

@RunWith(AndroidJUnit4::class)
class NexcodeStartupTest {
    private val targetContext = InstrumentationRegistry.getInstrumentation().targetContext
    private val preferencesName = "nexcode_startup_test_" + UUID.randomUUID()
    private val preferences = targetContext.getSharedPreferences(preferencesName, Context.MODE_PRIVATE)

    @After
    fun removeTestPreferences() {
        targetContext.deleteSharedPreferences(preferencesName)
    }

    @get:Rule
    val compose = createComposeRule()

    @get:Rule
    val files = TemporaryFolder(targetContext.cacheDir)

    @Test
    fun freshStartupShowsOnlyWelcomeUntilGrantIsPersisted() {
        val granted = AtomicBoolean(false)
        val context = isolatedContext()
        val welcome = WelcomeViewModel(preferences, granted::get)
        val workspace = WorkspaceViewModel(repository(context, granted))
        showEntry(context, workspace, welcome)

        compose.waitUntil(5_000) { welcome.uiState.value.ready }
        assertWelcomeOnly()

        assertTrue(runBlocking { welcome.beginAuthorization() })
        welcome.refreshAccess()
        compose.waitUntil(5_000) { !welcome.uiState.value.requestingAccess }
        assertWelcomeOnly()

        granted.set(true)
        welcome.refreshAccess()
        compose.waitUntil(5_000) { welcome.uiState.value.completed }
        assertWorkspaceOnly()
    }

    @Test
    fun legacyCompletedSetupStillShowsTheSeparateWelcomeOnce() {
        val granted = AtomicBoolean(true)
        val context = isolatedContext()
        runBlocking { repository(context, granted).markOnboardingCompleted() }
        granted.set(false)
        val workspace = WorkspaceViewModel(repository(context, granted))
        val welcome = WelcomeViewModel(preferences, granted::get)
        showEntry(context, workspace, welcome)

        compose.waitUntil(5_000) { welcome.uiState.value.ready && workspace.uiState.value.startupChecked }
        assertFalse(workspace.uiState.value.requiresInitialSetup)
        assertWelcomeOnly()
    }

    @Test
    fun completedWelcomeOpensWorkspaceWithRevocationProtection() {
        val granted = AtomicBoolean(true)
        val context = isolatedContext()
        runBlocking { repository(context, granted).markOnboardingCompleted() }
        val firstWelcome = WelcomeViewModel(preferences, granted::get)
        runBlocking {
            withTimeout(5_000) { firstWelcome.uiState.first { it.ready } }
            assertFalse(firstWelcome.uiState.value.completed)
            assertFalse(firstWelcome.beginAuthorization())
            assertTrue(firstWelcome.uiState.value.completed)
        }
        granted.set(false)

        val workspace = WorkspaceViewModel(repository(context, granted))
        val welcome = WelcomeViewModel(preferences, granted::get)
        showEntry(context, workspace, welcome)

        compose.waitUntil(5_000) { welcome.uiState.value.ready && workspace.uiState.value.startupChecked }
        assertWorkspaceOnly()
        compose.onNodeWithText("All Files Access Revoked").assertExists()
        compose.onNodeWithText("SANDBOX").assertExists()
    }

    private fun assertWelcomeOnly() {
        compose.onNodeWithText("Welcome to NEXCODE").assertExists()
        compose.onNodeWithText("Allow All Files Access").assertExists()
        compose.onAllNodes(hasClickAction()).assertCountEquals(1)
        compose.onNodeWithContentDescription("IDE Menu").assertDoesNotExist()
        compose.onNodeWithText("WORKSPACE").assertDoesNotExist()
        compose.onNodeWithText("Continue without folder").assertDoesNotExist()
        compose.onNodeWithText("Choose Workspace Folder").assertDoesNotExist()
    }

    private fun assertWorkspaceOnly() {
        compose.onAllNodesWithText("WORKSPACE")[0].assertExists()
        compose.onNodeWithContentDescription("IDE Menu").assertExists()
        compose.onNodeWithText("Welcome to NEXCODE").assertDoesNotExist()
    }

    private fun showEntry(context: Context, workspace: WorkspaceViewModel, welcome: WelcomeViewModel) {
        val shell = IdeShellViewModel()
        compose.setContent {
            val registryOwner = checkNotNull(LocalActivityResultRegistryOwner.current)
            CompositionLocalProvider(
                LocalContext provides context,
                LocalActivityResultRegistryOwner provides registryOwner,
            ) {
                NexcodeTheme {
                    NexcodeEntry(shellViewModel = shell, workspaceViewModel = workspace, welcomeViewModel = welcome)
                }
            }
        }
    }

    private fun isolatedContext(): Context {
        val appFiles = files.newFolder()
        return object : ContextWrapper(targetContext) {
            override fun getFilesDir(): File = appFiles

            override fun getApplicationContext(): Context = this
        }
    }

    private fun repository(context: Context, granted: AtomicBoolean) = LocalFileWorkspaceStorageRepository(
        context = context,
        externalRootOverride = context.filesDir,
        allFilesAccessCheckOverride = granted::get,
    )
}
