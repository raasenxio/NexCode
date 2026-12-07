package com.nexcode.ide.feature.workspace

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nexcode.ide.core.model.StorageRootLocation
import com.nexcode.ide.core.model.WorkspaceNode
import com.nexcode.ide.core.storage.StorageOperationResult
import com.nexcode.ide.core.storage.WorkspaceFileValidator
import com.nexcode.ide.core.ui.components.FileTypeIcon
import com.nexcode.ide.core.ui.components.NexcodeHorizontalDivider
import com.nexcode.ide.core.ui.theme.NexcodeTheme
import kotlinx.coroutines.launch
import java.io.File

enum class PathPickerMode {
    OPEN_FOLDER,
    PICK_PROJECT_PARENT,
    OPEN_FILE,
    SAVE_AS,
}

@Composable
fun NexcodePathPickerDialog(
    mode: PathPickerMode,
    hasAllFilesAccess: Boolean,
    storageRoots: List<StorageRootLocation>,
    sandboxPath: String,
    onLoadChildren: suspend (String) -> StorageOperationResult<List<WorkspaceNode>>,
    onCreateDirectory: suspend (String, String) -> StorageOperationResult<WorkspaceNode>,
    onAllowFileAccess: () -> Unit,
    onFolderSelected: (String) -> Unit,
    onFileSelected: (WorkspaceNode) -> Unit,
    onDismiss: () -> Unit,
    initialPathOverride: String? = null,
    initialFileName: String = "",
    onSaveAsConfirmed: (String, String) -> Unit = { _, _ -> },
) {
    val colors = NexcodeTheme.colors
    val scope = rememberCoroutineScope()
    val fallbackPath = remember(storageRoots, sandboxPath) {
        storageRoots.firstOrNull()?.path ?: sandboxPath
    }
    val initialPath = remember(initialPathOverride, fallbackPath) {
        initialPathOverride?.takeIf { it.isNotBlank() } ?: fallbackPath
    }

    var currentPath by remember(initialPath) { mutableStateOf(initialPath) }
    var entries by remember { mutableStateOf<List<WorkspaceNode>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var showNewFolderPrompt by remember { mutableStateOf(false) }
    var saveFileName by remember(mode, initialFileName) { mutableStateOf(initialFileName) }

    fun loadDirectory(path: String, fallbackOnFailure: String? = null) {
        scope.launch {
            isLoading = true
            errorText = null
            when (val res = onLoadChildren(path)) {
                is StorageOperationResult.Success -> {
                    currentPath = path
                    entries = if (mode == PathPickerMode.OPEN_FILE || mode == PathPickerMode.SAVE_AS) {
                        res.data
                    } else {
                        res.data.filter { it.isDirectory }
                    }
                    isLoading = false
                }

                is StorageOperationResult.Failure -> {
                    if (fallbackOnFailure != null && fallbackOnFailure != path) {
                        loadDirectory(fallbackOnFailure, fallbackOnFailure = null)
                    } else {
                        isLoading = false
                        errorText = res.message
                    }
                }
            }
        }
    }

    LaunchedEffect(initialPath, fallbackPath) {
        if (initialPath.isNotBlank()) {
            loadDirectory(initialPath, fallbackOnFailure = fallbackPath)
        }
    }

    if (showNewFolderPrompt) {
        var folderName by remember { mutableStateOf("") }
        val validationError = WorkspaceFileValidator.validateEntryName(folderName)
        AlertDialog(
            onDismissRequest = { showNewFolderPrompt = false },
            containerColor = colors.panel,
            shape = RoundedCornerShape(10.dp),
            title = {
                Text("New Folder", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = folderName,
                        onValueChange = { folderName = it },
                        singleLine = true,
                        placeholder = { Text("Folder name", color = colors.muted) },
                        isError = folderName.isNotEmpty() && validationError != null,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.bluePrimary,
                            unfocusedBorderColor = colors.border,
                            focusedTextColor = colors.textPrimary,
                            unfocusedTextColor = colors.textPrimary,
                            cursorColor = colors.blueLuminous,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (folderName.isNotEmpty() && validationError != null) {
                        Text(
                            text = validationError,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.error,
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val clean = folderName.trim()
                        showNewFolderPrompt = false
                        scope.launch {
                            when (val created = onCreateDirectory(currentPath, clean)) {
                                is StorageOperationResult.Success -> loadDirectory(created.data.uri)
                                is StorageOperationResult.Failure -> errorText = created.message
                            }
                        }
                    },
                    enabled = validationError == null,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.bluePrimary,
                        contentColor = colors.textPrimary,
                    ),
                    shape = RoundedCornerShape(6.dp),
                ) {
                    Text("Create")
                }
            },
            dismissButton = {
                TextButton(onClick = { showNewFolderPrompt = false }) {
                    Text("Cancel", color = colors.textSecondary)
                }
            },
        )
    }

    val titleText = when (mode) {
        PathPickerMode.OPEN_FOLDER -> "Open Workspace Folder"
        PathPickerMode.PICK_PROJECT_PARENT -> "Select Project Location"
        PathPickerMode.OPEN_FILE -> "Open File"
        PathPickerMode.SAVE_AS -> "Save File As"
    }

    val confirmButtonLabel = when (mode) {
        PathPickerMode.OPEN_FOLDER -> "Open This Folder"
        PathPickerMode.PICK_PROJECT_PARENT -> "Select This Folder"
        PathPickerMode.OPEN_FILE -> null
        PathPickerMode.SAVE_AS -> "Save"
    }

    val trimmedSaveName = saveFileName.trim()
    val saveNameError = if (mode == PathPickerMode.SAVE_AS) {
        WorkspaceFileValidator.validateEntryName(saveFileName)
    } else {
        null
    }
    val hasFolderCollision = mode == PathPickerMode.SAVE_AS &&
        saveNameError == null &&
        entries.any { it.isDirectory && it.name.equals(trimmedSaveName, ignoreCase = true) }
    val hasExistingFileCollision = mode == PathPickerMode.SAVE_AS &&
        saveNameError == null &&
        entries.any { !it.isDirectory && it.name.equals(trimmedSaveName, ignoreCase = true) }

    val rootPaths = remember(storageRoots, sandboxPath) {
        (storageRoots.map { it.path } + sandboxPath).toSet()
    }
    val parentPath = remember(currentPath, rootPaths) {
        if (currentPath in rootPaths) {
            null
        } else {
            File(currentPath).parentFile?.absolutePath
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.panel,
        shape = RoundedCornerShape(10.dp),
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = titleText,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.textPrimary,
                )
                Text(
                    text = currentPath,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.blueSoft,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (!hasAllFilesAccess) {
                    Surface(
                        color = colors.backgroundSecondary,
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Lock,
                                contentDescription = null,
                                tint = colors.warning,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = "Shared storage is locked. Showing NEXCODE Sandbox.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = "Allow",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.blueLuminous,
                                modifier = Modifier.clickable { onAllowFileAccess() },
                            )
                        }
                    }
                }

                if (storageRoots.isNotEmpty()) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        contentPadding = PaddingValues(vertical = 2.dp),
                    ) {
                        items(storageRoots, key = { it.path }) { root ->
                            val selected = currentPath == root.path
                            Surface(
                                color = if (selected) colors.bluePrimary else colors.backgroundSecondary,
                                shape = RoundedCornerShape(6.dp),
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) colors.blueLuminous else colors.border,
                                ),
                                modifier = Modifier.clickable { loadDirectory(root.path) },
                            ) {
                                Text(
                                    text = root.name,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textPrimary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { parentPath?.let(::loadDirectory) },
                            enabled = parentPath != null,
                            modifier = Modifier.size(30.dp),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                contentDescription = "Parent Folder",
                                tint = if (parentPath != null) colors.textPrimary else colors.muted,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (parentPath != null) "Up one level" else "Storage Root",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                        )
                    }

                    if (mode != PathPickerMode.OPEN_FILE) {
                        OutlinedButton(
                            onClick = { showNewFolderPrompt = true },
                            border = BorderStroke(1.dp, colors.border),
                            shape = RoundedCornerShape(6.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.height(30.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CreateNewFolder,
                                contentDescription = null,
                                tint = colors.blueLuminous,
                                modifier = Modifier.size(15.dp),
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = "New Folder",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textPrimary,
                            )
                        }
                    }
                }

                NexcodeHorizontalDivider()

                if (errorText != null) {
                    Text(
                        text = errorText.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.error,
                    )
                }

                if (isLoading) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            strokeWidth = 2.dp,
                            color = colors.blueLuminous,
                        )
                    }
                } else if (entries.isEmpty()) {
                    Text(
                        text = if (mode == PathPickerMode.OPEN_FILE || mode == PathPickerMode.SAVE_AS) {
                            "No files or folders in this directory."
                        } else {
                            "No subfolders here."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                        modifier = Modifier.padding(vertical = 18.dp),
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = if (mode == PathPickerMode.SAVE_AS) 210.dp else 260.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        items(entries, key = { it.uri }) { entry ->
                            Surface(
                                color = colors.backgroundSecondary,
                                shape = RoundedCornerShape(6.dp),
                                border = BorderStroke(1.dp, colors.border),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (entry.isDirectory) {
                                            loadDirectory(entry.uri)
                                        } else if (mode == PathPickerMode.OPEN_FILE) {
                                            onFileSelected(entry)
                                        } else if (mode == PathPickerMode.SAVE_AS) {
                                            saveFileName = entry.name
                                        }
                                    },
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    if (entry.isDirectory) {
                                        Icon(
                                            imageVector = Icons.Outlined.Folder,
                                            contentDescription = null,
                                            tint = colors.blueLuminous,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    } else {
                                        FileTypeIcon(fileType = entry.fileType, size = 18.dp)
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = entry.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                    }
                }

                if (mode == PathPickerMode.SAVE_AS) {
                    NexcodeHorizontalDivider()
                    OutlinedTextField(
                        value = saveFileName,
                        onValueChange = { saveFileName = it },
                        singleLine = true,
                        label = { Text("File Name") },
                        placeholder = { Text("e.g. main.kt", color = colors.muted) },
                        isError = (saveFileName.isNotEmpty() && saveNameError != null) || hasFolderCollision,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.bluePrimary,
                            unfocusedBorderColor = colors.border,
                            focusedTextColor = colors.textPrimary,
                            unfocusedTextColor = colors.textPrimary,
                            focusedLabelColor = colors.blueLuminous,
                            unfocusedLabelColor = colors.textSecondary,
                            cursorColor = colors.blueLuminous,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (saveFileName.isNotEmpty() && saveNameError != null) {
                        Text(
                            text = saveNameError,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.error,
                        )
                    } else if (hasFolderCollision) {
                        Text(
                            text = "A folder named '$trimmedSaveName' already exists here.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.error,
                        )
                    } else if (hasExistingFileCollision) {
                        Text(
                            text = "'$trimmedSaveName' already exists. You will be asked to confirm overwriting.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.warning,
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (confirmButtonLabel != null) {
                val isSaveAsValid = mode != PathPickerMode.SAVE_AS || (saveNameError == null && !hasFolderCollision)
                Button(
                    onClick = {
                        if (mode == PathPickerMode.SAVE_AS) {
                            onSaveAsConfirmed(currentPath, trimmedSaveName)
                        } else {
                            onFolderSelected(currentPath)
                        }
                    },
                    enabled = !isLoading && errorText == null && isSaveAsValid,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.bluePrimary,
                        contentColor = colors.textPrimary,
                    ),
                    shape = RoundedCornerShape(6.dp),
                ) {
                    Text(confirmButtonLabel)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = colors.textSecondary)
            }
        },
    )
}
