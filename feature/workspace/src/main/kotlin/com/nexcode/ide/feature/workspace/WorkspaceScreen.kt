package com.nexcode.ide.feature.workspace

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.NoteAdd
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.UnfoldLess
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nexcode.ide.core.model.RecentProject
import com.nexcode.ide.core.model.WorkspaceNode
import com.nexcode.ide.core.model.WorkspaceTreeItem
import com.nexcode.ide.core.storage.StoragePermissionHelper
import com.nexcode.ide.core.ui.components.FileTypeBadge
import com.nexcode.ide.core.ui.components.FileTypeIcon
import com.nexcode.ide.core.ui.components.NexcodeHorizontalDivider
import com.nexcode.ide.core.ui.components.NexcodePanelCard
import com.nexcode.ide.core.ui.components.NexcodeSectionHeader
import com.nexcode.ide.core.ui.components.NexcodeTag
import com.nexcode.ide.core.ui.theme.NexcodeTheme

@Composable
fun WorkspaceScreen(
    viewModel: WorkspaceViewModel,
    modifier: Modifier = Modifier,
    onRequestOpenFolder: (() -> Unit)? = null,
    onRequestNewProject: (() -> Unit)? = null,
    onRequestCloseFolder: (() -> Unit)? = null,
    onRequestAllowFileAccess: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = NexcodeTheme.colors

    var internalPickerMode by remember { mutableStateOf<PathPickerMode?>(null) }

    val triggerAllowFileAccess: () -> Unit = onRequestAllowFileAccess ?: {
        viewModel.markAwaitingSettingsReturn()
        StoragePermissionHelper.launchAllFilesAccessSettings(context)
    }
    val launchOpenFolder = onRequestOpenFolder ?: { internalPickerMode = PathPickerMode.OPEN_FOLDER }
    val launchNewProject = onRequestNewProject ?: { internalPickerMode = PathPickerMode.PICK_PROJECT_PARENT }

    internalPickerMode?.let { mode ->
        NexcodePathPickerDialog(
            mode = mode,
            hasAllFilesAccess = state.hasAllFilesAccess,
            storageRoots = state.storageRoots,
            sandboxPath = state.sandboxPath,
            onLoadChildren = { path -> viewModel.listDirectoryForPicker(path) },
            onCreateDirectory = { parent, name -> viewModel.createDirectoryForPicker(parent, name) },
            onAllowFileAccess = {
                internalPickerMode = null
                triggerAllowFileAccess()
            },
            onFolderSelected = { selectedPath ->
                internalPickerMode = null
                when (mode) {
                    PathPickerMode.OPEN_FOLDER -> viewModel.openFolderUri(selectedPath)
                    PathPickerMode.PICK_PROJECT_PARENT -> viewModel.beginCreateProjectInParent(selectedPath)
                    PathPickerMode.OPEN_FILE,
                    PathPickerMode.SAVE_AS,
                    -> Unit
                }
            },
            onFileSelected = { _ -> internalPickerMode = null },
            onDismiss = { internalPickerMode = null },
        )
    }

    state.activeDialog?.let { dialog ->
        WorkspaceDialogHost(
            dialog = dialog,
            onDismiss = viewModel::dismissDialog,
            onCreateFile = viewModel::confirmCreateFile,
            onCreateFolder = viewModel::confirmCreateFolder,
            onCreateProject = viewModel::confirmCreateProject,
            onRename = viewModel::confirmRename,
            onDelete = viewModel::confirmDelete,
            onTransferTo = viewModel::confirmTransferTo,
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.backgroundPrimary),
    ) {
        NexcodeSectionHeader(
            title = "WORKSPACE",
            subtitle = if (state.activeProject.isOpen) state.activeProject.name else "No folder opened",
            icon = Icons.Outlined.FolderOpen,
            trailing = {
                if (state.activeProject.isOpen) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CompactActionIcon(
                            icon = Icons.AutoMirrored.Outlined.NoteAdd,
                            contentDescription = "New File",
                            onClick = { viewModel.requestNewFile() },
                        )
                        CompactActionIcon(
                            icon = Icons.Outlined.CreateNewFolder,
                            contentDescription = "New Folder",
                            onClick = { viewModel.requestNewFolder() },
                        )
                        CompactActionIcon(
                            icon = Icons.Outlined.Refresh,
                            contentDescription = "Refresh Workspace",
                            onClick = viewModel::refreshProject,
                        )
                        CompactActionIcon(
                            icon = Icons.Outlined.UnfoldLess,
                            contentDescription = "Collapse Folders",
                            onClick = viewModel::collapseAllFolders,
                        )
                    }
                } else {
                    NexcodeTag(
                        label = if (state.hasAllFilesAccess) "ALL FILES" else "SANDBOX",
                        accentColor = if (state.hasAllFilesAccess) colors.blueSoft else colors.warning,
                    )
                }
            },
        )
        NexcodeHorizontalDivider()

        if (state.isBusy) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp),
                color = colors.blueLuminous,
                trackColor = colors.backgroundSecondary,
            )
        }

        if (state.permissionRevokedBanner && !state.hasAllFilesAccess) {
            PermissionActionBanner(
                title = "All Files Access Revoked",
                message = "Shared storage access was turned off in System Settings. Allow file access again or continue using NEXCODE Sandbox.",
                actionLabel = "Allow File Access",
                onAction = triggerAllowFileAccess,
                onDismiss = viewModel::dismissPermissionRevokedBanner,
            )
        }

        if (state.errorMessage != null) {
            WorkspaceBanner(
                message = state.errorMessage.orEmpty(),
                isError = true,
                onDismiss = viewModel::dismissError,
            )
        } else if (state.statusNotice != null) {
            WorkspaceBanner(
                message = state.statusNotice.orEmpty(),
                isError = false,
                onDismiss = viewModel::dismissNotice,
            )
        }

        state.clipboard?.let { clip ->
            ClipboardBar(
                clipboard = clip,
                rootNode = state.rootNode,
                onPasteToRoot = { state.rootNode?.let(viewModel::pasteClipboardInto) },
                onClear = viewModel::clearClipboard,
            )
        }

        if (!state.activeProject.isOpen || state.rootNode == null) {
            WorkspaceEmptyHome(
                hasAllFilesAccess = state.hasAllFilesAccess,
                recentProjects = state.recentProjects,
                onAllowFileAccess = triggerAllowFileAccess,
                onOpenFolder = launchOpenFolder,
                onNewProject = launchNewProject,
                onOpenRecent = viewModel::openRecentProject,
                onRemoveRecent = viewModel::removeRecentProject,
            )
        } else {
            val root = state.rootNode!!
            ProjectActionStrip(
                rootName = root.name,
                onOpenAnotherFolder = launchOpenFolder,
                onNewProject = launchNewProject,
                onCloseProject = onRequestCloseFolder ?: viewModel::closeProject,
            )

            if (state.recentFiles.isNotEmpty()) {
                RecentFilesStrip(
                    recentFiles = state.recentFiles,
                    selectedUri = state.selectedNodeUri,
                    onSelectFile = viewModel::selectAndOpenNode,
                )
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(vertical = 4.dp),
            ) {
                if (state.visibleItems.isEmpty() && !state.isBusy) {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "This folder is empty",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textSecondary,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { viewModel.requestNewFile(root) },
                                    border = BorderStroke(1.dp, colors.border),
                                    shape = RoundedCornerShape(6.dp),
                                ) {
                                    Text("New File", color = colors.textPrimary)
                                }
                                OutlinedButton(
                                    onClick = { viewModel.requestNewFolder(root) },
                                    border = BorderStroke(1.dp, colors.border),
                                    shape = RoundedCornerShape(6.dp),
                                ) {
                                    Text("New Folder", color = colors.textPrimary)
                                }
                            }
                        }
                    }
                }

                items(
                    items = state.visibleItems,
                    key = { it.node.uri },
                ) { item ->
                    WorkspaceTreeRow(
                        item = item,
                        isSelected = item.node.uri == state.selectedNodeUri,
                        hasClipboard = state.clipboard != null,
                        onClick = { viewModel.selectAndOpenNode(item.node) },
                        onNewFileInside = { viewModel.requestNewFile(item.node) },
                        onNewFolderInside = { viewModel.requestNewFolder(item.node) },
                        onRefreshFolder = { viewModel.refreshFolder(item.node) },
                        onPasteInside = { viewModel.pasteClipboardInto(item.node) },
                        onCopyToClipboard = { viewModel.setClipboard(item.node, TransferMode.COPY) },
                        onMoveClipboard = { viewModel.setClipboard(item.node, TransferMode.MOVE) },
                        onCopyToPicker = { viewModel.requestDestinationPicker(item.node, TransferMode.COPY) },
                        onMoveToPicker = { viewModel.requestDestinationPicker(item.node, TransferMode.MOVE) },
                        onRename = { viewModel.requestRename(item.node) },
                        onDelete = { viewModel.requestDelete(item.node) },
                    )
                }
            }
        }
    }
}

@Composable
private fun WorkspaceEmptyHome(
    hasAllFilesAccess: Boolean,
    recentProjects: List<RecentProject>,
    onAllowFileAccess: () -> Unit,
    onOpenFolder: () -> Unit,
    onNewProject: () -> Unit,
    onOpenRecent: (RecentProject) -> Unit,
    onRemoveRecent: (RecentProject) -> Unit,
) {
    val colors = NexcodeTheme.colors
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (!hasAllFilesAccess) {
            item {
                NexcodePanelCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Lock,
                            contentDescription = null,
                            tint = colors.warning,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "Shared Storage Restricted",
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.textPrimary,
                        )
                    }
                    Text(
                        text = "All Files Access is not granted yet. You can still create and edit projects inside NEXCODE Sandbox, or allow file access to browse device storage.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                    )
                    Button(
                        onClick = onAllowFileAccess,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.bluePrimary,
                            contentColor = colors.textPrimary,
                        ),
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Allow File Access", fontWeight = FontWeight.Medium)
                    }
                }
            }
        }

        item {
            NexcodePanelCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Open or Create a Project",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary,
                )
                Text(
                    text = if (hasAllFilesAccess) {
                        "Browse device folders directly and manage your source files with full local workspace access."
                    } else {
                        "Open or create projects inside NEXCODE's private workspace directory."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = onOpenFolder,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.bluePrimary,
                            contentColor = colors.textPrimary,
                        ),
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.FolderOpen,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Open Folder", fontWeight = FontWeight.Medium)
                    }

                    OutlinedButton(
                        onClick = onNewProject,
                        border = BorderStroke(1.dp, colors.border),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.textPrimary),
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CreateNewFolder,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("New Project")
                    }
                }
            }
        }

        if (recentProjects.isNotEmpty()) {
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.History,
                        contentDescription = null,
                        tint = colors.blueSoft,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "RECENT WORKSPACES",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.textSecondary,
                    )
                }
            }

            items(recentProjects, key = { it.treeUri }) { recent ->
                val isLegacySaf = recent.treeUri.startsWith("content://")
                Surface(
                    color = colors.panel,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenRecent(recent) },
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.FolderOpen,
                            contentDescription = null,
                            tint = if (recent.hasPersistedPermission) colors.blueLuminous else colors.muted,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = recent.name,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = when {
                                    recent.hasPersistedPermission -> recent.treeUri
                                    isLegacySaf -> "Legacy SAF link — re-open folder from device storage"
                                    else -> "Permission required or folder unavailable"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (recent.hasPersistedPermission) colors.textSecondary else colors.warning,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(
                            onClick = { onRemoveRecent(recent) },
                            modifier = Modifier.size(28.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "Remove Recent",
                                tint = colors.textSecondary,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionActionBanner(
    title: String,
    message: String,
    actionLabel: String,
    onAction: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = NexcodeTheme.colors
    Surface(
        color = colors.surfaceElevated,
        border = BorderStroke(1.dp, colors.warning),
        shape = RoundedCornerShape(6.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Lock,
                        contentDescription = null,
                        tint = colors.warning,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.textPrimary,
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(22.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Dismiss",
                        tint = colors.textSecondary,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
            Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                TextButton(onClick = onAction) {
                    Text(actionLabel, color = colors.blueLuminous)
                }
            }
        }
    }
}

@Composable
private fun ProjectActionStrip(
    rootName: String,
    onOpenAnotherFolder: () -> Unit,
    onNewProject: () -> Unit,
    onCloseProject: () -> Unit,
) {
    val colors = NexcodeTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.backgroundSecondary)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = rootName.uppercase(),
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = colors.blueSoft,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Switch",
                style = MaterialTheme.typography.labelSmall,
                color = colors.textSecondary,
                modifier = Modifier.clickable { onOpenAnotherFolder() },
            )
            Text(
                text = "New",
                style = MaterialTheme.typography.labelSmall,
                color = colors.textSecondary,
                modifier = Modifier.clickable { onNewProject() },
            )
            Text(
                text = "Close",
                style = MaterialTheme.typography.labelSmall,
                color = colors.textSecondary,
                modifier = Modifier.clickable { onCloseProject() },
            )
        }
    }
    NexcodeHorizontalDivider()
}

@Composable
private fun RecentFilesStrip(
    recentFiles: List<WorkspaceNode>,
    selectedUri: String?,
    onSelectFile: (WorkspaceNode) -> Unit,
) {
    val colors = NexcodeTheme.colors
    Column(modifier = Modifier.fillMaxWidth()) {
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.backgroundPrimary),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items(recentFiles, key = { "recent_${it.uri}" }) { file ->
                val selected = file.uri == selectedUri
                Surface(
                    color = if (selected) colors.surfaceElevated else colors.panel,
                    shape = RoundedCornerShape(4.dp),
                    border = BorderStroke(
                        1.dp,
                        if (selected) colors.bluePrimary else colors.border,
                    ),
                    modifier = Modifier.clickable { onSelectFile(file) },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        FileTypeIcon(fileType = file.fileType, size = 14.dp)
                        Text(
                            text = file.name,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textPrimary,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
        NexcodeHorizontalDivider()
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun WorkspaceTreeRow(
    item: WorkspaceTreeItem,
    isSelected: Boolean,
    hasClipboard: Boolean,
    onClick: () -> Unit,
    onNewFileInside: () -> Unit,
    onNewFolderInside: () -> Unit,
    onRefreshFolder: () -> Unit,
    onPasteInside: () -> Unit,
    onCopyToClipboard: () -> Unit,
    onMoveClipboard: () -> Unit,
    onCopyToPicker: () -> Unit,
    onMoveToPicker: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = NexcodeTheme.colors
    val node = item.node
    var menuExpanded by remember { mutableStateOf(false) }

    val rowBackground = if (isSelected) {
        colors.bluePrimary.copy(alpha = 0.16f)
    } else {
        colors.backgroundPrimary
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(rowBackground)
            .combinedClickable(
                onClick = onClick,
                onLongClick = { menuExpanded = true },
            )
            .padding(
                start = (10 + node.depth * 16).dp,
                end = 4.dp,
                top = 5.dp,
                bottom = 5.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (node.isDirectory) {
            if (item.isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = colors.blueLuminous,
                )
            } else {
                Icon(
                    imageVector = if (item.isExpanded) {
                        Icons.Outlined.ExpandMore
                    } else {
                        Icons.AutoMirrored.Outlined.KeyboardArrowRight
                    },
                    contentDescription = null,
                    tint = colors.textSecondary,
                    modifier = Modifier.size(16.dp),
                )
            }
        } else {
            Spacer(modifier = Modifier.width(16.dp))
        }

        Spacer(modifier = Modifier.width(4.dp))
        FileTypeIcon(
            fileType = node.fileType,
            isExpandedFolder = item.isExpanded,
            size = 18.dp,
        )
        Spacer(modifier = Modifier.width(8.dp))

        Text(
            text = node.name,
            style = MaterialTheme.typography.bodyMedium,
            color = if (isSelected) colors.textPrimary else colors.textPrimary.copy(alpha = 0.92f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )

        if (!node.isDirectory) {
            FileTypeBadge(fileType = node.fileType)
            Spacer(modifier = Modifier.width(4.dp))
        }

        Box {
            IconButton(
                onClick = { menuExpanded = true },
                modifier = Modifier.size(28.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.MoreVert,
                    contentDescription = "Item Options",
                    tint = colors.textSecondary,
                    modifier = Modifier.size(16.dp),
                )
            }

            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
                containerColor = colors.panel,
                border = BorderStroke(1.dp, colors.border),
            ) {
                if (node.isDirectory) {
                    ContextMenuItem("New File Here", Icons.AutoMirrored.Outlined.NoteAdd) {
                        menuExpanded = false
                        onNewFileInside()
                    }
                    ContextMenuItem("New Folder Here", Icons.Outlined.CreateNewFolder) {
                        menuExpanded = false
                        onNewFolderInside()
                    }
                    if (hasClipboard) {
                        ContextMenuItem("Paste Here", Icons.Outlined.ContentPaste) {
                            menuExpanded = false
                            onPasteInside()
                        }
                    }
                    ContextMenuItem("Refresh Folder", Icons.Outlined.Refresh) {
                        menuExpanded = false
                        onRefreshFolder()
                    }
                    NexcodeHorizontalDivider()
                } else {
                    ContextMenuItem("Open in Editor", Icons.Outlined.FolderOpen) {
                        menuExpanded = false
                        onClick()
                    }
                    NexcodeHorizontalDivider()
                }

                ContextMenuItem("Copy to Clipboard", Icons.Outlined.ContentCopy) {
                    menuExpanded = false
                    onCopyToClipboard()
                }
                ContextMenuItem("Cut (Move via Clipboard)", Icons.AutoMirrored.Outlined.DriveFileMove) {
                    menuExpanded = false
                    onMoveClipboard()
                }
                ContextMenuItem("Copy to Folder...", Icons.Outlined.ContentCopy) {
                    menuExpanded = false
                    onCopyToPicker()
                }
                ContextMenuItem("Move to Folder...", Icons.AutoMirrored.Outlined.DriveFileMove) {
                    menuExpanded = false
                    onMoveToPicker()
                }
                NexcodeHorizontalDivider()
                ContextMenuItem("Rename", Icons.Outlined.DriveFileRenameOutline) {
                    menuExpanded = false
                    onRename()
                }
                ContextMenuItem("Delete", Icons.Outlined.DeleteOutline, isDanger = true) {
                    menuExpanded = false
                    onDelete()
                }
            }
        }
    }
}

@Composable
private fun ContextMenuItem(
    label: String,
    icon: ImageVector,
    isDanger: Boolean = false,
    onClick: () -> Unit,
) {
    val colors = NexcodeTheme.colors
    val tint = if (isDanger) colors.error else colors.textPrimary
    DropdownMenuItem(
        text = {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = tint,
            )
        },
        leadingIcon = {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isDanger) colors.error else colors.textSecondary,
                modifier = Modifier.size(16.dp),
            )
        },
        onClick = onClick,
    )
}

@Composable
private fun WorkspaceBanner(
    message: String,
    isError: Boolean,
    onDismiss: () -> Unit,
) {
    val colors = NexcodeTheme.colors
    Surface(
        color = colors.surfaceElevated,
        border = BorderStroke(1.dp, if (isError) colors.error else colors.bluePrimary),
        shape = RoundedCornerShape(6.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (isError) {
                Icon(
                    imageVector = Icons.Outlined.ErrorOutline,
                    contentDescription = null,
                    tint = colors.error,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textPrimary,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onDismiss) {
                Text("OK", color = if (isError) colors.error else colors.blueLuminous)
            }
        }
    }
}

@Composable
private fun ClipboardBar(
    clipboard: WorkspaceClipboard,
    rootNode: WorkspaceNode?,
    onPasteToRoot: () -> Unit,
    onClear: () -> Unit,
) {
    val colors = NexcodeTheme.colors
    val label = if (clipboard.mode == TransferMode.COPY) "COPY" else "MOVE"
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.panel)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NexcodeTag(label = label, accentColor = colors.blueLuminous)
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = clipboard.node.name,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (rootNode != null) {
            Text(
                text = "Paste Root",
                style = MaterialTheme.typography.labelSmall,
                color = colors.blueLuminous,
                modifier = Modifier
                    .clickable { onPasteToRoot() }
                    .padding(horizontal = 6.dp),
            )
        }
        IconButton(
            onClick = onClear,
            modifier = Modifier.size(24.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.Close,
                contentDescription = "Clear Clipboard",
                tint = colors.textSecondary,
                modifier = Modifier.size(14.dp),
            )
        }
    }
    NexcodeHorizontalDivider()
}

@Composable
private fun CompactActionIcon(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
) {
    val colors = NexcodeTheme.colors
    IconButton(
        onClick = onClick,
        modifier = Modifier.size(28.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = colors.textPrimary,
            modifier = Modifier.size(17.dp),
        )
    }
}
