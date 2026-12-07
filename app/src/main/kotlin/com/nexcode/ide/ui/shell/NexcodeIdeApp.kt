package com.nexcode.ide.ui.shell

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloseFullscreen
import androidx.compose.material.icons.outlined.OpenInFull
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nexcode.ide.core.model.IdeSection
import com.nexcode.ide.core.model.OpenDocument
import com.nexcode.ide.core.model.WorkspaceNode
import com.nexcode.ide.core.storage.StoragePermissionHelper
import com.nexcode.ide.core.ui.components.NexcodeHorizontalDivider
import com.nexcode.ide.core.ui.components.NexcodeVerticalDivider
import com.nexcode.ide.core.ui.theme.NexcodeTheme
import com.nexcode.ide.feature.editor.DocumentRecoveryDialog
import com.nexcode.ide.feature.editor.DocumentValidation
import com.nexcode.ide.feature.editor.EditorCloseDialogs
import com.nexcode.ide.feature.editor.EditorScreen
import com.nexcode.ide.feature.editor.EditorViewModel
import com.nexcode.ide.feature.editor.execution.ExecutionResult
import com.nexcode.ide.feature.editor.search.WorkspaceSearchDialog
import com.nexcode.ide.feature.extensions.ExtensionsScreen
import com.nexcode.ide.feature.extensions.ExtensionsViewModel
import com.nexcode.ide.feature.settings.SettingsScreen
import com.nexcode.ide.feature.settings.SettingsViewModel
import com.nexcode.ide.feature.terminal.TerminalScreen
import com.nexcode.ide.feature.terminal.TerminalStatusText
import com.nexcode.ide.feature.terminal.TerminalViewModel
import com.nexcode.ide.feature.workspace.NexcodePathPickerDialog
import com.nexcode.ide.feature.workspace.PathPickerMode
import com.nexcode.ide.feature.workspace.WorkspaceScreen
import com.nexcode.ide.feature.workspace.WorkspaceSideEffect
import com.nexcode.ide.feature.workspace.WorkspaceViewModel
import java.io.File

@Composable
fun NexcodeIdeApp(
    viewModel: IdeShellViewModel,
    workspaceViewModel: WorkspaceViewModel,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val shellState by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = NexcodeTheme.colors

    val editorViewModel: EditorViewModel = viewModel(
        factory = EditorViewModel.factory(context),
    )
    val terminalViewModel: TerminalViewModel = viewModel()
    val extensionsViewModel: ExtensionsViewModel = viewModel()
    val settingsViewModel: SettingsViewModel = viewModel(
        factory = SettingsViewModel.factory(context),
    )

    val workspaceState by workspaceViewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(workspaceState.rootNode?.uri, workspaceState.sandboxPath) {
        terminalViewModel.updateWorkspace(workspaceState.rootNode?.uri, workspaceState.sandboxPath)
    }
    val showBottomPanel = shellState.isBottomPanelOpen && shellState.activeSection != IdeSection.TERMINAL
    val panelMaximized = shellState.isBottomPanelMaximized && shellState.activeSection == IdeSection.EDITOR
    val editorState by editorViewModel.uiState.collectAsStateWithLifecycle()
    var pendingDiagnostic by remember { mutableStateOf<DocumentValidation?>(null) }

    LaunchedEffect(pendingDiagnostic, editorState.activeDocument, editorState.errorMessage) {
        val target = pendingDiagnostic ?: return@LaunchedEffect
        val active = editorState.activeDocument
        if (active?.uri == target.document.uri) {
            val error = target.result as ExecutionResult.ValidationError
            val line = error.line
            if (active.content == target.document.content && line != null) {
                editorViewModel.jumpToLineAndColumn(line, error.column ?: 1)
            }
            pendingDiagnostic = null
        } else if (editorState.errorMessage != null) {
            pendingDiagnostic = null
        }
    }

    fun openDiagnostic(diagnostic: DocumentValidation) {
        val source = diagnostic.document
        viewModel.selectSection(IdeSection.EDITOR)
        viewModel.setBottomPanelMaximized(false)
        pendingDiagnostic = diagnostic
        val open = editorState.openDocuments.firstOrNull { it.uri == source.uri }
        if (open != null) {
            editorViewModel.selectTab(open.id)
        } else {
            editorViewModel.openDocument(
                WorkspaceNode(source.uri, null, source.fileName, isDirectory = false),
                source.workspaceRootUri,
            )
        }
    }
    var pendingCloseFolderDirtyDocs by remember { mutableStateOf<List<OpenDocument>?>(null) }
    var activePathPickerMode by remember { mutableStateOf<PathPickerMode?>(null) }
    var showRecoveryDialog by rememberSaveable { mutableStateOf(true) }
    var searchWorkspaceRoot by remember { mutableStateOf<String?>(null) }

    val legacyStoragePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        if (StoragePermissionHelper.hasAllFilesAccess(context)) {
            workspaceViewModel.refreshStoragePermissionState()
            settingsViewModel.refreshStorageDiagnostics()
        } else {
            workspaceViewModel.markAwaitingSettingsReturn()
            val openedSettings = StoragePermissionHelper.launchAllFilesAccessSettings(context)
            if (!openedSettings) {
                viewModel.showStatusMessage("Storage permission was denied. You can continue using NEXCODE Sandbox.")
            }
        }
    }

    fun requestAllowFileAccess() {
        if (StoragePermissionHelper.requiresManageExternalStorageApi()) {
            workspaceViewModel.markAwaitingSettingsReturn()
            val launched = StoragePermissionHelper.launchAllFilesAccessSettings(context)
            if (!launched) {
                viewModel.showStatusMessage("Unable to open System Settings for All Files Access.")
            }
        } else {
            legacyStoragePermissionLauncher.launch(StoragePermissionHelper.legacyStoragePermissions)
        }
    }

    DisposableEffect(lifecycleOwner, editorViewModel) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    workspaceViewModel.refreshStoragePermissionState()
                    settingsViewModel.refreshStorageDiagnostics()
                }

                Lifecycle.Event.ON_PAUSE,
                Lifecycle.Event.ON_STOP,
                -> editorViewModel.flushRecoverySnapshots()

                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(workspaceState.activeProject, workspaceState.hasAllFilesAccess) {
        viewModel.updateProjectSummary(workspaceState.activeProject)
        settingsViewModel.refreshStorageDiagnostics()
    }

    LaunchedEffect(editorState.activeDocumentSummary) {
        viewModel.updateActiveDocument(editorState.activeDocumentSummary)
    }

    LaunchedEffect(editorState.errorMessage) {
        val err = editorState.errorMessage
        if (err != null && shellState.activeSection != IdeSection.EDITOR) {
            viewModel.showStatusMessage(err)
        }
    }

    LaunchedEffect(workspaceViewModel) {
        workspaceViewModel.effects.collect { effect ->
            when (effect) {
                is WorkspaceSideEffect.OpenFileInEditor -> {
                    editorViewModel.openDocument(effect.node, effect.workspaceRootUri)
                    viewModel.selectSection(IdeSection.EDITOR)
                }

                is WorkspaceSideEffect.FileRenamed -> {
                    editorViewModel.onWorkspaceFileRenamed(effect.oldUri, effect.updatedNode)
                }

                is WorkspaceSideEffect.NodeDeleted -> {
                    if (!effect.isDirectory) {
                        editorViewModel.onWorkspaceNodeDeleted(effect.deletedUri)
                    }
                }
            }
        }
    }

    fun finalizeCloseFolder(saveModifiedFirst: Boolean) {
        val rootUri = workspaceState.rootNode?.uri
        if (rootUri == null) {
            pendingCloseFolderDirtyDocs = null
            workspaceViewModel.closeProject()
            viewModel.selectSection(IdeSection.WORKSPACE)
            return
        }
        editorViewModel.closeDocumentsForWorkspace(
            workspaceRootUri = rootUri,
            saveModifiedFirst = saveModifiedFirst,
        ) { completed ->
            pendingCloseFolderDirtyDocs = null
            if (completed) {
                workspaceViewModel.closeProject()
                viewModel.selectSection(IdeSection.WORKSPACE)
                viewModel.showStatusMessage("Closed workspace folder.")
            }
        }
    }

    fun requestCloseFolder() {
        val rootUri = workspaceState.rootNode?.uri ?: return
        val dirtyDocs = editorViewModel.getModifiedDocumentsForWorkspace(rootUri)
        if (dirtyDocs.isEmpty()) {
            finalizeCloseFolder(saveModifiedFirst = false)
        } else {
            pendingCloseFolderDirtyDocs = dirtyDocs
        }
    }

    activePathPickerMode?.let { mode ->
        val activeDocForSaveAs = editorState.activeDocument
        val saveAsInitialDir = remember(mode, activeDocForSaveAs?.uri, workspaceState.rootNode?.uri, workspaceState.hasAllFilesAccess, workspaceState.sandboxPath) {
            if (mode != PathPickerMode.SAVE_AS) {
                null
            } else {
                val docUri = activeDocForSaveAs?.uri.orEmpty()
                val parentDir = if (docUri.isNotBlank() && !docUri.startsWith("content://", ignoreCase = true)) {
                    val localFile = if (docUri.startsWith("file://", ignoreCase = true)) {
                        runCatching { File(java.net.URI(docUri)) }
                            .getOrElse { File(docUri.removePrefix("file://")) }
                    } else {
                        File(docUri)
                    }
                    localFile.parentFile
                } else {
                    null
                }
                val isParentAccessible = parentDir != null &&
                    parentDir.exists() &&
                    parentDir.isDirectory &&
                    (workspaceState.hasAllFilesAccess ||
                        parentDir.absolutePath.startsWith(workspaceState.sandboxPath))
                if (isParentAccessible) {
                    parentDir.absolutePath
                } else {
                    workspaceState.rootNode?.uri
                }
            }
        }

        NexcodePathPickerDialog(
            mode = mode,
            hasAllFilesAccess = workspaceState.hasAllFilesAccess,
            storageRoots = workspaceState.storageRoots,
            sandboxPath = workspaceState.sandboxPath,
            initialPathOverride = saveAsInitialDir,
            initialFileName = if (mode == PathPickerMode.SAVE_AS) activeDocForSaveAs?.fileName.orEmpty() else "",
            onLoadChildren = { path -> workspaceViewModel.listDirectoryForPicker(path) },
            onCreateDirectory = { parent, name -> workspaceViewModel.createDirectoryForPicker(parent, name) },
            onAllowFileAccess = {
                activePathPickerMode = null
                requestAllowFileAccess()
            },
            onFolderSelected = { selectedPath ->
                activePathPickerMode = null
                when (mode) {
                    PathPickerMode.OPEN_FOLDER -> {
                        workspaceViewModel.openFolderUri(selectedPath)
                        viewModel.selectSection(IdeSection.WORKSPACE)
                        settingsViewModel.refreshStorageDiagnostics()
                    }

                    PathPickerMode.PICK_PROJECT_PARENT -> {
                        workspaceViewModel.beginCreateProjectInParent(selectedPath)
                        viewModel.selectSection(IdeSection.WORKSPACE)
                    }

                    PathPickerMode.OPEN_FILE,
                    PathPickerMode.SAVE_AS,
                    -> Unit
                }
            },
            onFileSelected = { node ->
                activePathPickerMode = null
                editorViewModel.openDocument(node, workspaceRootUri = null)
                viewModel.selectSection(IdeSection.EDITOR)
            },
            onSaveAsConfirmed = { targetDir, fileName ->
                activePathPickerMode = null
                val targetDocId = editorState.activeDocument?.id ?: return@NexcodePathPickerDialog
                editorViewModel.saveDocumentAs(
                    docId = targetDocId,
                    targetDirectoryPath = targetDir,
                    newFileName = fileName,
                    workspaceRootUri = workspaceState.rootNode?.uri,
                    onSaved = { savedPath ->
                        viewModel.selectSection(IdeSection.EDITOR)
                        viewModel.showStatusMessage("Saved as '$fileName'.")
                        val rootUri = workspaceState.rootNode?.uri
                        if (rootUri != null && isPathUnderWorkspaceRoot(savedPath, rootUri)) {
                            workspaceViewModel.refreshProject()
                        }
                    },
                )
            },
            onDismiss = { activePathPickerMode = null },
        )
    }

    editorState.pendingSaveAsOverwrite?.let { pending ->
        SaveAsOverwriteConfirmDialog(
            targetFileName = pending.targetFileName,
            targetDirectoryPath = pending.targetDirectoryPath,
            sourceFileName = pending.sourceFileName,
            onConfirmOverwrite = {
                editorViewModel.confirmSaveAsOverwrite(
                    onSaved = { savedPath ->
                        viewModel.selectSection(IdeSection.EDITOR)
                        viewModel.showStatusMessage("Saved as '${pending.targetFileName}'.")
                        val rootUri = workspaceState.rootNode?.uri
                        if (rootUri != null && isPathUnderWorkspaceRoot(savedPath, rootUri)) {
                            workspaceViewModel.refreshProject()
                        }
                    },
                )
            },
            onCancel = editorViewModel::dismissSaveAsOverwrite,
        )
    }

    EditorCloseDialogs(editorState, editorViewModel)

    pendingCloseFolderDirtyDocs?.let { dirtyDocs ->
        CloseFolderConfirmDialog(
            projectName = workspaceState.activeProject.name,
            isClosing = editorState.isClosingDocuments,
            dirtyDocuments = dirtyDocs,
            onSaveAndClose = { finalizeCloseFolder(saveModifiedFirst = true) },
            onDiscardAndClose = { finalizeCloseFolder(saveModifiedFirst = false) },
            onCancel = { pendingCloseFolderDirtyDocs = null },
        )
    }

    val recoveryCount = editorState.pendingRecoveryDocuments.size
    if (recoveryCount > 0 && showRecoveryDialog && activePathPickerMode == null &&
        editorState.pendingCloseDocument == null && editorState.pendingBatchClose == null &&
        editorState.pendingSaveAsOverwrite == null && pendingCloseFolderDirtyDocs == null
    ) {
        DocumentRecoveryDialog(
            state = editorState,
            viewModel = editorViewModel,
            onRestored = { viewModel.selectSection(IdeSection.EDITOR) },
            onDismiss = { showRecoveryDialog = false },
        )
    }

    fun requestWorkspaceSearch() {
        val root = workspaceState.rootNode
        if (root == null) {
            viewModel.showStatusMessage("Open a folder first to search the workspace.")
        } else {
            searchWorkspaceRoot = root.uri
        }
    }

    LaunchedEffect(workspaceState.rootNode?.uri) {
        if (searchWorkspaceRoot != workspaceState.rootNode?.uri) searchWorkspaceRoot = null
    }

    searchWorkspaceRoot?.takeIf { it == workspaceState.rootNode?.uri }?.let { root ->
        WorkspaceSearchDialog(
            root = root,
            projectName = workspaceState.activeProject.name,
            editor = editorViewModel,
            onOpenEditor = {
                searchWorkspaceRoot = null
                viewModel.selectSection(IdeSection.EDITOR)
            },
            onDismiss = { searchWorkspaceRoot = null },
        )
    }

    val saveableStateHolder = rememberSaveableStateHolder()

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.backgroundPrimary)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
    ) {
        val isLandscapeOrWide = maxWidth >= 600.dp && maxWidth > maxHeight

        Column(modifier = Modifier.fillMaxSize()) {
            IdeTopBar(
                state = shellState,
                onSave = editorViewModel::saveActiveDocument,
                onUndo = editorViewModel::undoActive,
                onRedo = editorViewModel::redoActive,
                onSearch = {
                    if (shellState.activeSection == IdeSection.EDITOR && editorState.activeDocument != null) {
                        editorViewModel.toggleSearch()
                    } else {
                        requestWorkspaceSearch()
                    }
                },
                onFileCommand = { command ->
                    when (command) {
                        "New File" -> {
                            if (workspaceState.activeProject.isOpen) {
                                workspaceViewModel.requestNewFile()
                                if (!isLandscapeOrWide || !shellState.isSideExplorerOpen) {
                                    viewModel.selectSection(IdeSection.WORKSPACE)
                                }
                            } else {
                                viewModel.showStatusMessage("Open a project folder first to create a new file.")
                                viewModel.selectSection(IdeSection.WORKSPACE)
                            }
                        }

                        "Open File" -> activePathPickerMode = PathPickerMode.OPEN_FILE
                        "Open Folder" -> activePathPickerMode = PathPickerMode.OPEN_FOLDER
                        "Save" -> editorViewModel.saveActiveDocument()
                        "Save As" -> {
                            if (editorState.activeDocument != null) {
                                activePathPickerMode = PathPickerMode.SAVE_AS
                            } else {
                                viewModel.showStatusMessage("Open a file in the editor first to Save As.")
                            }
                        }
                        "Save All" -> editorViewModel.saveAllDocuments()
                        "Close File" -> editorViewModel.requestCloseActiveTab()
                        "Close Folder" -> requestCloseFolder()
                        else -> viewModel.onFileCommand(command)
                    }
                },
                onEditCommand = { command ->
                    when (command) {
                        "Undo" -> editorViewModel.undoActive()
                        "Redo" -> editorViewModel.redoActive()
                        "Find", "Replace" -> {
                            if (editorState.activeDocument != null) {
                                viewModel.selectSection(IdeSection.EDITOR)
                                if (command == "Replace") editorViewModel.openReplace() else editorViewModel.openSearch()
                            } else {
                                viewModel.showStatusMessage("Open a file in the editor to search.")
                            }
                        }
                        "Select All" -> {
                            if (editorState.activeDocument != null) {
                                viewModel.selectSection(IdeSection.EDITOR)
                                editorViewModel.selectAllActive()
                            } else {
                                viewModel.showStatusMessage("Open a file in the editor first.")
                            }
                        }
                        else -> viewModel.onEditCommand(command)
                    }
                },
                onViewExplorer = viewModel::onViewExplorer,
                onViewSearch = ::requestWorkspaceSearch,
                onViewTerminal = viewModel::onViewTerminal,
                onViewProblems = viewModel::onViewProblems,
                onViewSettings = viewModel::onViewSettings,
            )

            if (recoveryCount > 0) {
                TextButton(
                    onClick = { showRecoveryDialog = true },
                    modifier = Modifier.fillMaxWidth().background(colors.panel),
                ) {
                    Text("Review unsaved documents ($recoveryCount)", color = colors.blueSoft)
                }
            }

            val sectionContent: @Composable () -> Unit = {
                ActiveSectionHost(
                    activeSection = shellState.activeSection,
                    saveableStateHolder = saveableStateHolder,
                    isDarkTheme = shellState.isDarkTheme,
                    onDarkThemeChanged = viewModel::setDarkTheme,
                    onSelectSection = viewModel::selectSection,
                    onRequestOpenFolder = { activePathPickerMode = PathPickerMode.OPEN_FOLDER },
                    onRequestNewProject = { activePathPickerMode = PathPickerMode.PICK_PROJECT_PARENT },
                    onRequestCloseFolder = ::requestCloseFolder,
                    onRequestAllowFileAccess = ::requestAllowFileAccess,
                    workspaceViewModel = workspaceViewModel,
                    editorViewModel = editorViewModel,
                    terminalViewModel = terminalViewModel,
                    extensionsViewModel = extensionsViewModel,
                    settingsViewModel = settingsViewModel,
                )
            }
            val panelContent: @Composable (Modifier) -> Unit = { panelModifier ->
                CollapsibleBottomPanel(
                    activeTab = shellState.activeBottomPanelTab,
                    onSelectTab = viewModel::selectBottomPanelTab,
                    onClose = { viewModel.toggleBottomPanel(shellState.activeBottomPanelTab) },
                    onToggleMaximize = if (shellState.activeSection == IdeSection.EDITOR) {
                        { viewModel.setBottomPanelMaximized(!panelMaximized) }
                    } else null,
                    isMaximized = panelMaximized,
                    terminalViewModel = terminalViewModel,
                    onOpenFullTerminal = viewModel::onViewTerminal,
                    modifier = panelModifier,
                    problems = { ProblemsPanel(editorState, workspaceState.rootNode?.uri, ::openDiagnostic) },
                )
            }

            if (isLandscapeOrWide) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                ) {
                    IdeActivityRail(
                        activeSection = shellState.activeSection,
                        isSideExplorerOpen = shellState.isSideExplorerOpen,
                        onSelectSection = viewModel::selectSection,
                        onToggleSideExplorer = viewModel::toggleSideExplorer,
                    )

                    AnimatedVisibility(
                        visible = shellState.isSideExplorerOpen && shellState.activeSection != IdeSection.WORKSPACE,
                    ) {
                        Row(modifier = Modifier.fillMaxHeight()) {
                            Box(
                                modifier = Modifier
                                    .width(268.dp)
                                    .fillMaxHeight(),
                            ) {
                                WorkspaceScreen(
                                    viewModel = workspaceViewModel,
                                    onRequestOpenFolder = { activePathPickerMode = PathPickerMode.OPEN_FOLDER },
                                    onRequestNewProject = { activePathPickerMode = PathPickerMode.PICK_PROJECT_PARENT },
                                    onRequestCloseFolder = ::requestCloseFolder,
                                    onRequestAllowFileAccess = ::requestAllowFileAccess,
                                )
                            }
                            NexcodeVerticalDivider()
                        }
                    }

                    SectionWithBottomPanel(
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        showPanel = showBottomPanel,
                        maximized = panelMaximized,
                        section = sectionContent,
                        panel = panelContent,
                    )
                }

                IdeStatusBar(
                    state = shellState,
                    onToggleBottomPanel = { viewModel.toggleBottomPanel() },
                    onDismissStatusMessage = viewModel::clearStatusMessage,
                    terminalStatus = { TerminalStatusText(terminalViewModel) },
                )
            } else {
                SectionWithBottomPanel(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    showPanel = showBottomPanel,
                    maximized = panelMaximized,
                    section = sectionContent,
                    panel = panelContent,
                )

                IdeStatusBar(
                    state = shellState,
                    onToggleBottomPanel = { viewModel.toggleBottomPanel() },
                    onDismissStatusMessage = viewModel::clearStatusMessage,
                    terminalStatus = { TerminalStatusText(terminalViewModel) },
                )

                IdeBottomNavBar(
                    activeSection = shellState.activeSection,
                    onSelectSection = viewModel::selectSection,
                )
            }
        }
    }
}

@Composable
private fun SectionWithBottomPanel(
    modifier: Modifier,
    showPanel: Boolean,
    maximized: Boolean,
    section: @Composable () -> Unit,
    panel: @Composable (Modifier) -> Unit,
) {
    BoxWithConstraints(modifier.clipToBounds()) {
        val panelHeight = when {
            maximized -> maxHeight
            maxHeight < 310.dp -> (maxHeight - 56.dp).coerceIn(0.dp, 196.dp)
            else -> minOf(216.dp, maxHeight * 0.48f)
        }
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxWidth().clipToBounds()) { section() }
            if (showPanel) panel(Modifier.fillMaxWidth().height(panelHeight).clipToBounds())
        }
    }
}

@Composable
private fun ActiveSectionHost(
    activeSection: IdeSection,
    saveableStateHolder: androidx.compose.runtime.saveable.SaveableStateHolder,
    isDarkTheme: Boolean,
    onDarkThemeChanged: (Boolean) -> Unit,
    onSelectSection: (IdeSection) -> Unit,
    onRequestOpenFolder: () -> Unit,
    onRequestNewProject: () -> Unit,
    onRequestCloseFolder: () -> Unit,
    onRequestAllowFileAccess: () -> Unit,
    workspaceViewModel: WorkspaceViewModel,
    editorViewModel: EditorViewModel,
    terminalViewModel: TerminalViewModel,
    extensionsViewModel: ExtensionsViewModel,
    settingsViewModel: SettingsViewModel,
) {
    saveableStateHolder.SaveableStateProvider(key = activeSection) {
        when (activeSection) {
            IdeSection.WORKSPACE -> WorkspaceScreen(
                viewModel = workspaceViewModel,
                onRequestOpenFolder = onRequestOpenFolder,
                onRequestNewProject = onRequestNewProject,
                onRequestCloseFolder = onRequestCloseFolder,
                onRequestAllowFileAccess = onRequestAllowFileAccess,
            )
            IdeSection.EDITOR -> EditorScreen(
                viewModel = editorViewModel,
                onOpenWorkspace = { onSelectSection(IdeSection.WORKSPACE) },
            )
            IdeSection.TERMINAL -> TerminalScreen(
                viewModel = terminalViewModel,
                onReturnToEditor = { onSelectSection(IdeSection.EDITOR) },
            )
            IdeSection.EXTENSIONS -> ExtensionsScreen(
                viewModel = extensionsViewModel,
            )
            IdeSection.SETTINGS -> SettingsScreen(
                isDarkTheme = isDarkTheme,
                onDarkThemeChanged = onDarkThemeChanged,
                onRequestAllowFileAccess = onRequestAllowFileAccess,
                viewModel = settingsViewModel,
            )
        }
    }
}

@Composable
private fun CloseFolderConfirmDialog(
    projectName: String,
    isClosing: Boolean,
    dirtyDocuments: List<OpenDocument>,
    onSaveAndClose: () -> Unit,
    onDiscardAndClose: () -> Unit,
    onCancel: () -> Unit,
) {
    val colors = NexcodeTheme.colors
    val namesPreview = dirtyDocuments.joinToString(separator = "\n") { "• ${it.fileName}" }

    AlertDialog(
        onDismissRequest = { if (!isClosing) onCancel() },
        containerColor = colors.panel,
        shape = RoundedCornerShape(10.dp),
        title = {
            Text(
                text = "Unsaved Changes in '$projectName'",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = colors.textPrimary,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Closing this folder will close ${dirtyDocuments.size} modified file(s). Save changes before closing?",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                )
                Text(
                    text = namesPreview,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textPrimary,
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onSaveAndClose,
                enabled = !isClosing,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.bluePrimary,
                    contentColor = colors.textPrimary,
                ),
                shape = RoundedCornerShape(6.dp),
            ) {
                Text("Save & Close")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(onClick = onCancel, enabled = !isClosing) {
                    Text("Cancel", color = colors.textSecondary)
                }
                TextButton(onClick = onDiscardAndClose, enabled = !isClosing) {
                    Text("Discard", color = colors.error)
                }
            }
        },
    )
}

@Composable
private fun SaveAsOverwriteConfirmDialog(
    targetFileName: String,
    targetDirectoryPath: String,
    sourceFileName: String,
    onConfirmOverwrite: () -> Unit,
    onCancel: () -> Unit,
) {
    val colors = NexcodeTheme.colors
    AlertDialog(
        onDismissRequest = onCancel,
        containerColor = colors.panel,
        shape = RoundedCornerShape(10.dp),
        title = {
            Text(
                text = "Overwrite Existing File?",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = colors.textPrimary,
            )
        },
        text = {
            Text(
                text = "'$targetFileName' already exists in '$targetDirectoryPath'. Replace it with the contents of '$sourceFileName'?",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary,
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirmOverwrite,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.bluePrimary,
                    contentColor = colors.textPrimary,
                ),
                shape = RoundedCornerShape(6.dp),
            ) {
                Text("Overwrite")
            }
        },
        dismissButton = {
            TextButton(onClick = onCancel) {
                Text("Cancel", color = colors.textSecondary)
            }
        },
    )
}

private fun isPathUnderWorkspaceRoot(
    path: String,
    rootUri: String,
): Boolean {
    if (path == rootUri) return true
    val normalizedRoot = rootUri.trimEnd('/', '\\')
    return path.startsWith("$normalizedRoot/") || path.startsWith("$normalizedRoot\\")
}

@Composable
private fun CollapsibleBottomPanel(
    activeTab: BottomPanelTab,
    onSelectTab: (BottomPanelTab) -> Unit,
    onClose: () -> Unit,
    onToggleMaximize: (() -> Unit)?,
    isMaximized: Boolean,
    terminalViewModel: TerminalViewModel,
    onOpenFullTerminal: () -> Unit,
    modifier: Modifier = Modifier,
    problems: @Composable () -> Unit,
) {
    val colors = NexcodeTheme.colors
    Column(
        modifier = modifier.background(colors.backgroundSecondary),
    ) {
        NexcodeHorizontalDivider()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BottomPanelTab.entries.forEach { tab ->
                    val selected = tab == activeTab
                    Text(
                        text = tab.title.uppercase(),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (selected) colors.blueLuminous else colors.textSecondary,
                        modifier = Modifier
                            .clickable { onSelectTab(tab) }
                            .semantics { this.selected = selected }
                            .padding(horizontal = 5.dp, vertical = 12.dp),
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (activeTab == BottomPanelTab.TERMINAL) {
                    IconButton(onClick = onOpenFullTerminal) {
                        Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = "Open Full Terminal",
                            tint = colors.textSecondary)
                    }
                }
                if (onToggleMaximize != null) {
                    IconButton(onClick = onToggleMaximize) {
                        Icon(
                            if (isMaximized) Icons.Outlined.CloseFullscreen else Icons.Outlined.OpenInFull,
                            contentDescription = if (isMaximized) "Restore Panel" else "Maximize Panel",
                            tint = colors.textSecondary,
                        )
                    }
                }
                IconButton(onClick = onClose) {
                    Icon(Icons.Outlined.Close, contentDescription = "Hide Panel", tint = colors.textSecondary)
                }
            }
        }
        NexcodeHorizontalDivider()
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (activeTab) {
                BottomPanelTab.TERMINAL -> TerminalScreen(viewModel = terminalViewModel, compact = true)
                BottomPanelTab.PROBLEMS -> problems()
            }
        }
    }
}
