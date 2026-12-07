package com.nexcode.ide.ui.startup

import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nexcode.ide.core.storage.StoragePermissionHelper
import com.nexcode.ide.core.ui.theme.NexcodeTheme
import com.nexcode.ide.feature.workspace.WorkspaceOnboardingScreen
import com.nexcode.ide.feature.workspace.WorkspaceViewModel
import com.nexcode.ide.ui.shell.IdeShellViewModel
import com.nexcode.ide.ui.shell.NexcodeIdeApp
import kotlinx.coroutines.launch

@Composable
internal fun NexcodeEntry(
    shellViewModel: IdeShellViewModel,
    workspaceViewModel: WorkspaceViewModel? = null,
    welcomeViewModel: WelcomeViewModel = viewModel(
        factory = WelcomeViewModel.factory(LocalContext.current),
    ),
) {
    val state by welcomeViewModel.uiState.collectAsStateWithLifecycle()
    val workspace = if (state.completed) {
        workspaceViewModel ?: viewModel(factory = WorkspaceViewModel.factory(LocalContext.current))
    } else {
        null
    }
    val workspaceState = workspace?.uiState?.collectAsStateWithLifecycle()?.value
    when {
        state.ready && !state.completed -> NexcodeWelcome(welcomeViewModel, state)

        workspace != null && workspaceState?.startupChecked == true -> NexcodeIdeApp(
            viewModel = shellViewModel,
            workspaceViewModel = workspace,
        )

        else -> Box(
            modifier = Modifier.fillMaxSize().background(NexcodeTheme.colors.backgroundPrimary),
        )
    }
}

@Composable
private fun NexcodeWelcome(viewModel: WelcomeViewModel, state: WelcomeUiState) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    var legacyPermissionDenied by rememberSaveable { mutableStateOf(false) }

    val legacyPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { results ->
        if (results.isNotEmpty()) {
            legacyPermissionDenied = !StoragePermissionHelper.hasAllFilesAccess(context)
        }
        viewModel.refreshAccess()
    }

    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.refreshAccess()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    WorkspaceOnboardingScreen(
        onAllowFileAccess = {
            scope.launch {
                if (!viewModel.beginAuthorization()) return@launch
                if (!StoragePermissionHelper.requiresManageExternalStorageApi()) {
                    val permissions = StoragePermissionHelper.legacyStoragePermissions
                    val canRequestAgain = permissions.any { activity?.shouldShowRequestPermissionRationale(it) == true }
                    if (!legacyPermissionDenied || canRequestAgain) {
                        legacyPermissionLauncher.launch(permissions)
                        return@launch
                    }
                }
                if (!StoragePermissionHelper.launchAllFilesAccessSettings(context)) {
                    viewModel.settingsUnavailable()
                }
            }
        },
        isRequestInProgress = state.requestingAccess,
        authorizationError = state.error,
    )
}
