package com.nexcode.ide.feature.workspace

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.nexcode.ide.core.model.IdeProjectSummary
import com.nexcode.ide.core.model.ProjectTemplate
import com.nexcode.ide.core.model.RecentProject
import com.nexcode.ide.core.model.StorageRootLocation
import com.nexcode.ide.core.model.WorkspaceNode
import com.nexcode.ide.core.model.WorkspaceTreeItem
import com.nexcode.ide.core.storage.LocalFileWorkspaceStorageRepository
import com.nexcode.ide.core.storage.StorageOperationResult
import com.nexcode.ide.core.storage.WorkspaceFileValidator
import com.nexcode.ide.core.storage.WorkspaceStorageRepository
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

enum class TransferMode {
    COPY,
    MOVE,
}

data class WorkspaceClipboard(
    val node: WorkspaceNode,
    val mode: TransferMode,
)

sealed interface WorkspaceDialog {
    data class CreateFile(val parentDir: WorkspaceNode) : WorkspaceDialog
    data class CreateFolder(val parentDir: WorkspaceNode) : WorkspaceDialog
    data class CreateProject(val parentDirUri: String) : WorkspaceDialog
    data class Rename(val node: WorkspaceNode) : WorkspaceDialog
    data class ConfirmDelete(val node: WorkspaceNode) : WorkspaceDialog
    data class DestinationPicker(
        val source: WorkspaceNode,
        val mode: TransferMode,
        val candidateFolders: List<WorkspaceNode>,
    ) : WorkspaceDialog
}

sealed interface WorkspaceSideEffect {
    data class OpenFileInEditor(
        val node: WorkspaceNode,
        val workspaceRootUri: String? = null,
    ) : WorkspaceSideEffect

    data class FileRenamed(val oldUri: String, val updatedNode: WorkspaceNode) : WorkspaceSideEffect
    data class NodeDeleted(val deletedUri: String, val isDirectory: Boolean) : WorkspaceSideEffect
}

data class WorkspaceUiState(
    val startupChecked: Boolean = false,
    val requiresInitialSetup: Boolean = false,
    val hasAllFilesAccess: Boolean = false,
    val permissionRevokedBanner: Boolean = false,
    val awaitingSettingsReturn: Boolean = false,
    val storageRoots: List<StorageRootLocation> = emptyList(),
    val sandboxPath: String = "",
    val activeProject: IdeProjectSummary = IdeProjectSummary(),
    val rootNode: WorkspaceNode? = null,
    val childrenByFolderUri: Map<String, List<WorkspaceNode>> = emptyMap(),
    val expandedFolderUris: Set<String> = emptySet(),
    val loadingFolderUris: Set<String> = emptySet(),
    val visibleItems: List<WorkspaceTreeItem> = emptyList(),
    val selectedNodeUri: String? = null,
    val recentProjects: List<RecentProject> = emptyList(),
    val recentFiles: List<WorkspaceNode> = emptyList(),
    val clipboard: WorkspaceClipboard? = null,
    val activeDialog: WorkspaceDialog? = null,
    val isBusy: Boolean = false,
    val errorMessage: String? = null,
    val statusNotice: String? = null,
)

class WorkspaceViewModel(
    private val repository: WorkspaceStorageRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(WorkspaceUiState())
    val uiState: StateFlow<WorkspaceUiState> = _uiState.asStateFlow()

    private val _effects = MutableSharedFlow<WorkspaceSideEffect>(extraBufferCapacity = 16)
    val effects: SharedFlow<WorkspaceSideEffect> = _effects.asSharedFlow()

    private val permissionRefreshMutex = Mutex()
    private val startupJob = viewModelScope.launch {
        val config = repository.getStartupConfig()
        val allFilesGranted = repository.hasAllFilesAccess()
        if (allFilesGranted) {
            repository.markAllFilesPermissionState(true)
            if (!config.hasCompletedSetup) repository.markOnboardingCompleted()
        }
        val setupComplete = config.hasCompletedSetup || allFilesGranted
        val roots = repository.getDefaultStorageRoots()
        val sandboxPath = repository.getNexcodeSandboxPath()
        val recents = repository.getRecentProjects()
        _uiState.update {
            it.copy(
                startupChecked = true,
                requiresInitialSetup = !setupComplete,
                hasAllFilesAccess = allFilesGranted,
                permissionRevokedBanner = !allFilesGranted && config.wasAllFilesAccessGranted,
                storageRoots = roots,
                sandboxPath = sandboxPath,
                recentProjects = recents,
            )
        }

        val savedUri = config.lastWorkspaceUri
        if (setupComplete && savedUri != null && repository.hasPersistedPermission(savedUri)) {
            openFolderUri(savedUri, showStatusNotice = false)
        }
    }

    fun markAwaitingSettingsReturn() {
        _uiState.update { it.copy(awaitingSettingsReturn = true) }
    }

    fun refreshStoragePermissionState() {
        viewModelScope.launch {
            startupJob.join()
            permissionRefreshMutex.withLock {
                refreshStoragePermissions()
            }
        }
    }

    private suspend fun refreshStoragePermissions() {
        val granted = repository.hasAllFilesAccess()
        val config = repository.getStartupConfig()
        val roots = repository.getDefaultStorageRoots()
        val sandboxPath = repository.getNexcodeSandboxPath()
        val recents = repository.getRecentProjects()
        val current = _uiState.value

        if (granted) {
            repository.markAllFilesPermissionState(true)
            if (current.requiresInitialSetup) repository.markOnboardingCompleted()
            val becameGranted = !current.hasAllFilesAccess
            _uiState.update { state ->
                state.copy(
                    hasAllFilesAccess = true,
                    permissionRevokedBanner = false,
                    awaitingSettingsReturn = false,
                    requiresInitialSetup = false,
                    storageRoots = roots,
                    sandboxPath = sandboxPath,
                    recentProjects = recents,
                    statusNotice = if (becameGranted) "All Files Access granted." else state.statusNotice,
                    errorMessage = if (becameGranted) null else state.errorMessage,
                )
            }

            val savedUri = config.lastWorkspaceUri
            if (becameGranted && _uiState.value.rootNode == null && savedUri != null && repository.hasPersistedPermission(savedUri)) {
                openFolderUri(savedUri, showStatusNotice = false)
            }
        } else {
            val wasGrantedPreviously = current.hasAllFilesAccess || config.wasAllFilesAccessGranted
            val currentRoot = current.rootNode
            val activeRootInaccessible = currentRoot != null && !repository.hasPersistedPermission(currentRoot.uri)

            _uiState.update { state ->
                if (activeRootInaccessible) {
                    state.copy(
                        hasAllFilesAccess = false,
                        permissionRevokedBanner = true,
                        awaitingSettingsReturn = false,
                        storageRoots = roots,
                        sandboxPath = sandboxPath,
                        recentProjects = recents,
                        activeProject = IdeProjectSummary(),
                        rootNode = null,
                        childrenByFolderUri = emptyMap(),
                        expandedFolderUris = emptySet(),
                        loadingFolderUris = emptySet(),
                        visibleItems = emptyList(),
                        selectedNodeUri = null,
                        clipboard = null,
                        errorMessage = "All Files Access was revoked in System Settings. Allow access again to open shared storage folders, or work inside NEXCODE Sandbox.",
                    )
                } else {
                    state.copy(
                        hasAllFilesAccess = false,
                        permissionRevokedBanner = wasGrantedPreviously,
                        awaitingSettingsReturn = false,
                        storageRoots = roots,
                        sandboxPath = sandboxPath,
                        recentProjects = recents,
                    )
                }
            }
        }
    }

    fun dismissPermissionRevokedBanner() {
        _uiState.update { it.copy(permissionRevokedBanner = false) }
    }

    suspend fun listDirectoryForPicker(path: String): StorageOperationResult<List<WorkspaceNode>> {
        return repository.listChildren(path, depth = 0)
    }

    suspend fun createDirectoryForPicker(parentPath: String, folderName: String): StorageOperationResult<WorkspaceNode> {
        return repository.createDirectory(parentPath, folderName)
    }

    fun refreshRecentProjects() {
        viewModelScope.launch {
            val recents = repository.getRecentProjects()
            _uiState.update { it.copy(recentProjects = recents) }
        }
    }

    fun openFolderUri(
        treeUriString: String,
        showStatusNotice: Boolean = true,
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, statusNotice = null) }
            when (val rootRes = repository.openProjectTree(treeUriString)) {
                is StorageOperationResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            errorMessage = rootRes.message,
                        )
                    }
                }

                is StorageOperationResult.Success -> {
                    val root = rootRes.data
                    val childrenRes = repository.listChildren(root.uri, depth = 0)
                    val recents = repository.getRecentProjects()
                    when (childrenRes) {
                        is StorageOperationResult.Failure -> {
                            _uiState.update {
                                it.copy(
                                    isBusy = false,
                                    requiresInitialSetup = false,
                                    startupChecked = true,
                                    activeProject = IdeProjectSummary(
                                        name = root.name,
                                        rootUri = root.uri,
                                        isOpen = true,
                                    ),
                                    rootNode = root,
                                    recentProjects = recents,
                                    errorMessage = childrenRes.message,
                                )
                            }
                        }

                        is StorageOperationResult.Success -> {
                            val childrenMap = mapOf(root.uri to childrenRes.data)
                            val expanded = setOf(root.uri)
                            _uiState.update { state ->
                                state.copy(
                                    isBusy = false,
                                    requiresInitialSetup = false,
                                    startupChecked = true,
                                    activeProject = IdeProjectSummary(
                                        name = root.name,
                                        rootUri = root.uri,
                                        isOpen = true,
                                    ),
                                    rootNode = root,
                                    childrenByFolderUri = childrenMap,
                                    expandedFolderUris = expanded,
                                    loadingFolderUris = emptySet(),
                                    visibleItems = WorkspaceFileValidator.buildVisibleTree(
                                        rootNode = root,
                                        childrenByFolderUri = childrenMap,
                                        expandedFolderUris = expanded,
                                        loadingFolderUris = emptySet(),
                                    ),
                                    selectedNodeUri = root.uri,
                                    recentProjects = recents,
                                    recentFiles = emptyList(),
                                    clipboard = null,
                                    statusNotice = if (showStatusNotice) "Opened workspace '${root.name}'." else null,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    fun openRecentProject(recent: RecentProject) {
        if (!recent.hasPersistedPermission && !repository.hasPersistedPermission(recent.treeUri)) {
            _uiState.update {
                it.copy(
                    errorMessage = if (recent.treeUri.startsWith("content://")) {
                        "This recent entry uses a legacy SAF link. Remove it or re-open the folder using 'Open Folder'."
                    } else {
                        "Access permission for '${recent.name}' is unavailable. Grant All Files Access or check that the folder exists."
                    },
                )
            }
            return
        }
        openFolderUri(recent.treeUri)
    }

    fun removeRecentProject(recent: RecentProject) {
        viewModelScope.launch {
            val updated = repository.removeRecentProject(recent.treeUri)
            _uiState.update { it.copy(recentProjects = updated) }
        }
    }

    fun beginCreateProjectInParent(parentDirUriString: String) {
        _uiState.update {
            it.copy(
                activeDialog = WorkspaceDialog.CreateProject(parentDirUriString),
                errorMessage = null,
            )
        }
    }

    fun confirmCreateProject(
        parentDirUriString: String,
        projectName: String,
        template: ProjectTemplate,
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, activeDialog = null, errorMessage = null) }
            when (val res = repository.createProject(parentDirUriString, projectName, template)) {
                is StorageOperationResult.Failure -> {
                    _uiState.update { it.copy(isBusy = false, errorMessage = res.message) }
                }

                is StorageOperationResult.Success -> {
                    val projectRoot = res.data
                    val childrenRes = repository.listChildren(projectRoot.uri, depth = 0)
                    val recents = repository.getRecentProjects()
                    val children = (childrenRes as? StorageOperationResult.Success)?.data.orEmpty()
                    val childrenMap = mapOf(projectRoot.uri to children)
                    val expanded = setOf(projectRoot.uri)
                    _uiState.update { state ->
                        state.copy(
                            isBusy = false,
                            activeProject = IdeProjectSummary(
                                name = projectRoot.name,
                                rootUri = projectRoot.uri,
                                isOpen = true,
                            ),
                            rootNode = projectRoot,
                            childrenByFolderUri = childrenMap,
                            expandedFolderUris = expanded,
                            loadingFolderUris = emptySet(),
                            visibleItems = WorkspaceFileValidator.buildVisibleTree(
                                rootNode = projectRoot,
                                childrenByFolderUri = childrenMap,
                                expandedFolderUris = expanded,
                                loadingFolderUris = emptySet(),
                            ),
                            selectedNodeUri = projectRoot.uri,
                            recentProjects = recents,
                            recentFiles = emptyList(),
                            clipboard = null,
                            statusNotice = "Created project '${projectRoot.name}'.",
                        )
                    }
                }
            }
        }
    }

    fun closeProject() {
        viewModelScope.launch {
            repository.saveLastWorkspaceUri(null)
        }
        _uiState.update { state ->
            state.copy(
                activeProject = IdeProjectSummary(),
                rootNode = null,
                childrenByFolderUri = emptyMap(),
                expandedFolderUris = emptySet(),
                loadingFolderUris = emptySet(),
                visibleItems = emptyList(),
                selectedNodeUri = null,
                recentFiles = emptyList(),
                clipboard = null,
                activeDialog = null,
                statusNotice = null,
                errorMessage = null,
            )
        }
        refreshRecentProjects()
    }

    fun toggleFolderExpanded(folder: WorkspaceNode) {
        if (!folder.isDirectory) return
        val currentState = _uiState.value
        val isExpanded = folder.uri in currentState.expandedFolderUris

        if (isExpanded) {
            val updatedExpanded = currentState.expandedFolderUris - folder.uri
            _uiState.update { state ->
                state.copy(
                    selectedNodeUri = folder.uri,
                    expandedFolderUris = updatedExpanded,
                    visibleItems = WorkspaceFileValidator.buildVisibleTree(
                        rootNode = state.rootNode,
                        childrenByFolderUri = state.childrenByFolderUri,
                        expandedFolderUris = updatedExpanded,
                        loadingFolderUris = state.loadingFolderUris,
                    ),
                )
            }
            return
        }

        val updatedExpanded = currentState.expandedFolderUris + folder.uri
        val alreadyLoaded = currentState.childrenByFolderUri.containsKey(folder.uri)
        if (alreadyLoaded) {
            _uiState.update { state ->
                state.copy(
                    selectedNodeUri = folder.uri,
                    expandedFolderUris = updatedExpanded,
                    visibleItems = WorkspaceFileValidator.buildVisibleTree(
                        rootNode = state.rootNode,
                        childrenByFolderUri = state.childrenByFolderUri,
                        expandedFolderUris = updatedExpanded,
                        loadingFolderUris = state.loadingFolderUris,
                    ),
                )
            }
            return
        }

        viewModelScope.launch {
            val loading = currentState.loadingFolderUris + folder.uri
            _uiState.update { state ->
                state.copy(
                    selectedNodeUri = folder.uri,
                    expandedFolderUris = updatedExpanded,
                    loadingFolderUris = loading,
                    visibleItems = WorkspaceFileValidator.buildVisibleTree(
                        rootNode = state.rootNode,
                        childrenByFolderUri = state.childrenByFolderUri,
                        expandedFolderUris = updatedExpanded,
                        loadingFolderUris = loading,
                    ),
                )
            }
            loadFolderChildrenInternal(folder.uri, depth = folder.depth + 1)
        }
    }

    fun collapseAllFolders() {
        val rootUri = _uiState.value.rootNode?.uri ?: return
        val expanded = setOf(rootUri)
        _uiState.update { state ->
            state.copy(
                expandedFolderUris = expanded,
                visibleItems = WorkspaceFileValidator.buildVisibleTree(
                    rootNode = state.rootNode,
                    childrenByFolderUri = state.childrenByFolderUri,
                    expandedFolderUris = expanded,
                    loadingFolderUris = state.loadingFolderUris,
                ),
            )
        }
    }

    fun refreshProject() {
        val state = _uiState.value
        val root = state.rootNode ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            val expandedFolders = state.expandedFolderUris.toList()
            val newChildrenMap = state.childrenByFolderUri.toMutableMap()

            val rootChildren = repository.listChildren(root.uri, depth = 0)
            if (rootChildren is StorageOperationResult.Success) {
                newChildrenMap[root.uri] = rootChildren.data
            } else if (rootChildren is StorageOperationResult.Failure) {
                _uiState.update { it.copy(isBusy = false, errorMessage = rootChildren.message) }
                return@launch
            }

            for (folderUri in expandedFolders) {
                if (folderUri == root.uri) continue
                val existingDepth = findNodeDepth(newChildrenMap, folderUri) ?: 0
                val childRes = repository.listChildren(folderUri, depth = existingDepth + 1)
                if (childRes is StorageOperationResult.Success) {
                    newChildrenMap[folderUri] = childRes.data
                }
            }

            _uiState.update { current ->
                current.copy(
                    isBusy = false,
                    childrenByFolderUri = newChildrenMap,
                    visibleItems = WorkspaceFileValidator.buildVisibleTree(
                        rootNode = current.rootNode,
                        childrenByFolderUri = newChildrenMap,
                        expandedFolderUris = current.expandedFolderUris,
                        loadingFolderUris = current.loadingFolderUris,
                    ),
                    statusNotice = "Workspace refreshed.",
                )
            }
        }
    }

    fun refreshFolder(folder: WorkspaceNode) {
        if (!folder.isDirectory) return
        viewModelScope.launch {
            val depth = if (folder.uri == _uiState.value.rootNode?.uri) 0 else folder.depth + 1
            loadFolderChildrenInternal(folder.uri, depth = depth)
        }
    }

    fun selectAndOpenNode(node: WorkspaceNode) {
        if (node.isDirectory) {
            toggleFolderExpanded(node)
        } else {
            val rootUri = _uiState.value.rootNode?.uri
            _uiState.update { state ->
                val updatedRecentFiles = (listOf(node) + state.recentFiles.filterNot { it.uri == node.uri })
                    .take(MAX_RECENT_FILES)
                state.copy(
                    selectedNodeUri = node.uri,
                    recentFiles = updatedRecentFiles,
                )
            }
            _effects.tryEmit(WorkspaceSideEffect.OpenFileInEditor(node, rootUri))
        }
    }

    fun requestNewFile(targetFolder: WorkspaceNode? = null) {
        val parent = resolveTargetDirectory(targetFolder) ?: return
        _uiState.update { it.copy(activeDialog = WorkspaceDialog.CreateFile(parent), errorMessage = null) }
    }

    fun requestNewFolder(targetFolder: WorkspaceNode? = null) {
        val parent = resolveTargetDirectory(targetFolder) ?: return
        _uiState.update { it.copy(activeDialog = WorkspaceDialog.CreateFolder(parent), errorMessage = null) }
    }

    fun requestRename(node: WorkspaceNode) {
        _uiState.update { it.copy(activeDialog = WorkspaceDialog.Rename(node), errorMessage = null) }
    }

    fun requestDelete(node: WorkspaceNode) {
        _uiState.update { it.copy(activeDialog = WorkspaceDialog.ConfirmDelete(node), errorMessage = null) }
    }

    fun setClipboard(node: WorkspaceNode, mode: TransferMode) {
        _uiState.update {
            it.copy(
                clipboard = WorkspaceClipboard(node = node, mode = mode),
                statusNotice = if (mode == TransferMode.COPY) {
                    "Copied '${node.name}' to workspace clipboard."
                } else {
                    "Ready to move '${node.name}'. Choose 'Paste' on a destination folder."
                },
            )
        }
    }

    fun clearClipboard() {
        _uiState.update { it.copy(clipboard = null) }
    }

    fun pasteClipboardInto(targetDir: WorkspaceNode) {
        val clip = _uiState.value.clipboard ?: return
        confirmTransferTo(source = clip.node, targetDirectory = targetDir, mode = clip.mode)
    }

    fun requestDestinationPicker(node: WorkspaceNode, mode: TransferMode) {
        val folders = collectKnownFolders(excludingSubtreeOf = node)
        _uiState.update {
            it.copy(
                activeDialog = WorkspaceDialog.DestinationPicker(
                    source = node,
                    mode = mode,
                    candidateFolders = folders,
                ),
                errorMessage = null,
            )
        }
    }

    fun dismissDialog() {
        _uiState.update { it.copy(activeDialog = null) }
    }

    fun confirmCreateFile(parentDir: WorkspaceNode, fileName: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, activeDialog = null, errorMessage = null) }
            when (val res = repository.createFile(parentDir.uri, fileName)) {
                is StorageOperationResult.Failure -> {
                    _uiState.update { it.copy(isBusy = false, errorMessage = res.message) }
                }

                is StorageOperationResult.Success -> {
                    val created = res.data
                    val rootUri = _uiState.value.rootNode?.uri
                    val targetDepth = if (parentDir.uri == rootUri) 0 else parentDir.depth + 1
                    _uiState.update { state ->
                        state.copy(
                            isBusy = false,
                            expandedFolderUris = state.expandedFolderUris + parentDir.uri,
                            selectedNodeUri = created.uri,
                            statusNotice = "Created '${created.name}'.",
                        )
                    }
                    loadFolderChildrenInternal(parentDir.uri, depth = targetDepth)
                    val normalizedCreated = created.copy(depth = targetDepth)
                    _effects.tryEmit(WorkspaceSideEffect.OpenFileInEditor(normalizedCreated, rootUri))
                }
            }
        }
    }

    fun confirmCreateFolder(parentDir: WorkspaceNode, folderName: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, activeDialog = null, errorMessage = null) }
            when (val res = repository.createDirectory(parentDir.uri, folderName)) {
                is StorageOperationResult.Failure -> {
                    _uiState.update { it.copy(isBusy = false, errorMessage = res.message) }
                }

                is StorageOperationResult.Success -> {
                    val created = res.data
                    val targetDepth = if (parentDir.uri == _uiState.value.rootNode?.uri) 0 else parentDir.depth + 1
                    _uiState.update { state ->
                        state.copy(
                            isBusy = false,
                            expandedFolderUris = state.expandedFolderUris + parentDir.uri,
                            selectedNodeUri = created.uri,
                            statusNotice = "Created folder '${created.name}'.",
                        )
                    }
                    loadFolderChildrenInternal(parentDir.uri, depth = targetDepth)
                }
            }
        }
    }

    fun confirmRename(node: WorkspaceNode, newName: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, activeDialog = null, errorMessage = null) }
            when (val res = repository.renameNode(node, newName)) {
                is StorageOperationResult.Failure -> {
                    _uiState.update { it.copy(isBusy = false, errorMessage = res.message) }
                }

                is StorageOperationResult.Success -> {
                    val updated = res.data
                    val parentUri = node.parentUri
                    _uiState.update { state ->
                        val updatedRecent = state.recentFiles.map {
                            if (it.uri == node.uri) updated else it
                        }
                        val cleanedChildren = if (node.isDirectory) {
                            state.childrenByFolderUri.filterKeys { key ->
                                key != node.uri && !key.startsWith("${node.uri}/") && !key.startsWith("${node.uri}\\")
                            }
                        } else {
                            state.childrenByFolderUri
                        }
                        val cleanedExpanded = if (node.isDirectory) {
                            state.expandedFolderUris.filterNot { uri ->
                                uri == node.uri || uri.startsWith("${node.uri}/") || uri.startsWith("${node.uri}\\")
                            }.toSet()
                        } else {
                            state.expandedFolderUris
                        }
                        state.copy(
                            isBusy = false,
                            childrenByFolderUri = cleanedChildren,
                            expandedFolderUris = cleanedExpanded,
                            selectedNodeUri = updated.uri,
                            recentFiles = updatedRecent,
                            statusNotice = "Renamed '${node.name}' to '${updated.name}'.",
                        )
                    }
                    if (parentUri != null) {
                        loadFolderChildrenInternal(parentUri, depth = node.depth)
                    }
                    if (!updated.isDirectory) {
                        _effects.tryEmit(WorkspaceSideEffect.FileRenamed(node.uri, updated))
                    }
                }
            }
        }
    }

    fun confirmDelete(node: WorkspaceNode) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, activeDialog = null, errorMessage = null) }
            when (val res = repository.deleteNode(node)) {
                is StorageOperationResult.Failure -> {
                    _uiState.update { it.copy(isBusy = false, errorMessage = res.message) }
                }

                is StorageOperationResult.Success -> {
                    val parentUri = node.parentUri
                    _uiState.update { state ->
                        val cleanedChildren = state.childrenByFolderUri.toMutableMap().apply {
                            remove(node.uri)
                        }
                        val cleanedRecent = state.recentFiles.filterNot { it.uri == node.uri }
                        val cleanedClipboard = state.clipboard?.takeUnless { it.node.uri == node.uri }
                        state.copy(
                            isBusy = false,
                            childrenByFolderUri = cleanedChildren,
                            expandedFolderUris = state.expandedFolderUris - node.uri,
                            selectedNodeUri = if (state.selectedNodeUri == node.uri) parentUri else state.selectedNodeUri,
                            recentFiles = cleanedRecent,
                            clipboard = cleanedClipboard,
                            statusNotice = "Deleted '${node.name}'.",
                        )
                    }
                    if (parentUri != null) {
                        loadFolderChildrenInternal(parentUri, depth = node.depth)
                    }
                    _effects.tryEmit(WorkspaceSideEffect.NodeDeleted(node.uri, node.isDirectory))
                }
            }
        }
    }

    fun confirmTransferTo(
        source: WorkspaceNode,
        targetDirectory: WorkspaceNode,
        mode: TransferMode,
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, activeDialog = null, errorMessage = null) }
            val result = when (mode) {
                TransferMode.COPY -> repository.copyNode(source, targetDirectory)
                TransferMode.MOVE -> repository.moveNode(source, targetDirectory)
            }
            when (result) {
                is StorageOperationResult.Failure -> {
                    _uiState.update { it.copy(isBusy = false, errorMessage = result.message) }
                }

                is StorageOperationResult.Success -> {
                    val transferred = result.data
                    val targetDepth = if (targetDirectory.uri == _uiState.value.rootNode?.uri) {
                        0
                    } else {
                        targetDirectory.depth + 1
                    }

                    if (mode == TransferMode.MOVE && source.parentUri != null) {
                        loadFolderChildrenInternal(source.parentUri!!, depth = source.depth)
                        if (!source.isDirectory) {
                            _effects.tryEmit(WorkspaceSideEffect.FileRenamed(source.uri, transferred))
                        }
                    }

                    _uiState.update { state ->
                        state.copy(
                            isBusy = false,
                            expandedFolderUris = state.expandedFolderUris + targetDirectory.uri,
                            selectedNodeUri = transferred.uri,
                            clipboard = if (mode == TransferMode.MOVE) null else state.clipboard,
                            statusNotice = if (mode == TransferMode.COPY) {
                                "Copied '${source.name}' into '${targetDirectory.name}'."
                            } else {
                                "Moved '${source.name}' to '${targetDirectory.name}'."
                            },
                        )
                    }
                    loadFolderChildrenInternal(targetDirectory.uri, depth = targetDepth)
                }
            }
        }
    }

    fun dismissError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun dismissNotice() {
        _uiState.update { it.copy(statusNotice = null) }
    }

    private suspend fun loadFolderChildrenInternal(
        folderUri: String,
        depth: Int,
    ) {
        when (val res = repository.listChildren(folderUri, depth = depth)) {
            is StorageOperationResult.Failure -> {
                _uiState.update { state ->
                    val loading = state.loadingFolderUris - folderUri
                    state.copy(
                        loadingFolderUris = loading,
                        errorMessage = res.message,
                        visibleItems = WorkspaceFileValidator.buildVisibleTree(
                            rootNode = state.rootNode,
                            childrenByFolderUri = state.childrenByFolderUri,
                            expandedFolderUris = state.expandedFolderUris,
                            loadingFolderUris = loading,
                        ),
                    )
                }
            }

            is StorageOperationResult.Success -> {
                _uiState.update { state ->
                    val loading = state.loadingFolderUris - folderUri
                    val updatedMap = state.childrenByFolderUri + (folderUri to res.data)
                    state.copy(
                        loadingFolderUris = loading,
                        childrenByFolderUri = updatedMap,
                        visibleItems = WorkspaceFileValidator.buildVisibleTree(
                            rootNode = state.rootNode,
                            childrenByFolderUri = updatedMap,
                            expandedFolderUris = state.expandedFolderUris,
                            loadingFolderUris = loading,
                        ),
                    )
                }
            }
        }
    }

    private fun resolveTargetDirectory(explicitTarget: WorkspaceNode?): WorkspaceNode? {
        if (explicitTarget != null && explicitTarget.isDirectory) return explicitTarget
        val state = _uiState.value
        val root = state.rootNode ?: return null
        val selectedUri = state.selectedNodeUri ?: return root
        if (selectedUri == root.uri) return root

        val allNodes = state.childrenByFolderUri.values.flatten()
        val selectedNode = allNodes.firstOrNull { it.uri == selectedUri } ?: return root
        if (selectedNode.isDirectory) return selectedNode
        val parentUri = selectedNode.parentUri ?: return root
        return if (parentUri == root.uri) root else allNodes.firstOrNull { it.uri == parentUri } ?: root
    }

    private fun findNodeDepth(
        childrenMap: Map<String, List<WorkspaceNode>>,
        targetUri: String,
    ): Int? {
        return childrenMap.values.flatten().firstOrNull { it.uri == targetUri }?.depth
    }

    private fun collectKnownFolders(excludingSubtreeOf: WorkspaceNode): List<WorkspaceNode> {
        val state = _uiState.value
        val root = state.rootNode ?: return emptyList()
        val folders = mutableListOf(root)

        fun visit(parentUri: String) {
            val children = state.childrenByFolderUri[parentUri].orEmpty()
            for (child in children) {
                if (child.isDirectory) {
                    if (excludingSubtreeOf.isDirectory && child.uri == excludingSubtreeOf.uri) {
                        continue
                    }
                    folders += child
                    visit(child.uri)
                }
            }
        }

        visit(root.uri)
        return folders
    }

    companion object {
        private const val MAX_RECENT_FILES = 8

        fun factory(context: Context): ViewModelProvider.Factory {
            val appContext = context.applicationContext
            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return WorkspaceViewModel(
                        repository = LocalFileWorkspaceStorageRepository(appContext),
                    ) as T
                }
            }
        }
    }
}
