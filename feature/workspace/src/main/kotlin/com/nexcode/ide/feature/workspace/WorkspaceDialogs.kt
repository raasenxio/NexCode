package com.nexcode.ide.feature.workspace

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nexcode.ide.core.model.ProjectTemplate
import com.nexcode.ide.core.model.WorkspaceNode
import com.nexcode.ide.core.storage.WorkspaceFileValidator
import com.nexcode.ide.core.ui.theme.NexcodeTheme

@Composable
internal fun WorkspaceDialogHost(
    dialog: WorkspaceDialog,
    onDismiss: () -> Unit,
    onCreateFile: (WorkspaceNode, String) -> Unit,
    onCreateFolder: (WorkspaceNode, String) -> Unit,
    onCreateProject: (String, String, ProjectTemplate) -> Unit,
    onRename: (WorkspaceNode, String) -> Unit,
    onDelete: (WorkspaceNode) -> Unit,
    onTransferTo: (WorkspaceNode, WorkspaceNode, TransferMode) -> Unit,
) {
    when (dialog) {
        is WorkspaceDialog.CreateFile -> NameInputDialog(
            title = "New File",
            subtitle = "Inside '${dialog.parentDir.name}'",
            placeholder = "e.g. Main.kt or index.html",
            initialValue = "",
            confirmLabel = "Create",
            onDismiss = onDismiss,
            onConfirm = { name -> onCreateFile(dialog.parentDir, name) },
        )

        is WorkspaceDialog.CreateFolder -> NameInputDialog(
            title = "New Folder",
            subtitle = "Inside '${dialog.parentDir.name}'",
            placeholder = "e.g. components",
            initialValue = "",
            confirmLabel = "Create",
            onDismiss = onDismiss,
            onConfirm = { name -> onCreateFolder(dialog.parentDir, name) },
        )

        is WorkspaceDialog.Rename -> NameInputDialog(
            title = "Rename ${if (dialog.node.isDirectory) "Folder" else "File"}",
            subtitle = "Current name: ${dialog.node.name}",
            placeholder = "New name",
            initialValue = dialog.node.name,
            confirmLabel = "Rename",
            onDismiss = onDismiss,
            onConfirm = { newName -> onRename(dialog.node, newName) },
        )

        is WorkspaceDialog.CreateProject -> CreateProjectDialog(
            onDismiss = onDismiss,
            onConfirm = { name, template -> onCreateProject(dialog.parentDirUri, name, template) },
        )

        is WorkspaceDialog.ConfirmDelete -> DeleteConfirmDialog(
            node = dialog.node,
            onDismiss = onDismiss,
            onConfirm = { onDelete(dialog.node) },
        )

        is WorkspaceDialog.DestinationPicker -> DestinationPickerDialog(
            source = dialog.source,
            mode = dialog.mode,
            folders = dialog.candidateFolders,
            onDismiss = onDismiss,
            onSelectFolder = { target -> onTransferTo(dialog.source, target, dialog.mode) },
        )
    }
}

@Composable
private fun NameInputDialog(
    title: String,
    subtitle: String,
    placeholder: String,
    initialValue: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    val colors = NexcodeTheme.colors
    var text by remember(initialValue) { mutableStateOf(initialValue) }
    val validationError = WorkspaceFileValidator.validateEntryName(text)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.panel,
        titleContentColor = colors.textPrimary,
        textContentColor = colors.textSecondary,
        shape = RoundedCornerShape(10.dp),
        title = {
            Column {
                Text(title, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    placeholder = { Text(placeholder, color = colors.muted) },
                    isError = text.isNotEmpty() && validationError != null,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.bluePrimary,
                        unfocusedBorderColor = colors.border,
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary,
                        cursorColor = colors.blueLuminous,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (text.isNotEmpty() && validationError != null) {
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
                onClick = { onConfirm(text.trim()) },
                enabled = validationError == null,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.bluePrimary,
                    contentColor = colors.textPrimary,
                ),
                shape = RoundedCornerShape(6.dp),
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = colors.textSecondary)
            }
        },
    )
}

@Composable
private fun CreateProjectDialog(
    onDismiss: () -> Unit,
    onConfirm: (String, ProjectTemplate) -> Unit,
) {
    val colors = NexcodeTheme.colors
    var name by remember { mutableStateOf("NexcodeApp") }
    var selectedTemplate by remember { mutableStateOf(ProjectTemplate.EMPTY) }
    val validationError = WorkspaceFileValidator.validateEntryName(name)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.panel,
        shape = RoundedCornerShape(10.dp),
        title = {
            Column {
                Text("New Project", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                Text(
                    "Creates a project directory inside the selected folder",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    label = { Text("Project Name") },
                    isError = name.isNotEmpty() && validationError != null,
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
                if (name.isNotEmpty() && validationError != null) {
                    Text(
                        text = validationError,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.error,
                    )
                }

                Text(
                    text = "Starter Template",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.blueSoft,
                )

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    ProjectTemplate.entries.forEach { template ->
                        val isSelected = template == selectedTemplate
                        Surface(
                            color = if (isSelected) colors.surfaceElevated else colors.backgroundSecondary,
                            shape = RoundedCornerShape(6.dp),
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (isSelected) colors.bluePrimary else colors.border,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedTemplate = template },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                RadioButton(
                                    selected = isSelected,
                                    onClick = { selectedTemplate = template },
                                    colors = RadioButtonDefaults.colors(
                                        selectedColor = colors.blueLuminous,
                                        unselectedColor = colors.textSecondary,
                                    ),
                                )
                                Column {
                                    Text(
                                        text = template.title,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                        color = colors.textPrimary,
                                    )
                                    Text(
                                        text = template.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(name.trim(), selectedTemplate) },
                enabled = validationError == null,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.bluePrimary,
                    contentColor = colors.textPrimary,
                ),
                shape = RoundedCornerShape(6.dp),
            ) {
                Text("Create Project")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = colors.textSecondary)
            }
        },
    )
}

@Composable
private fun DeleteConfirmDialog(
    node: WorkspaceNode,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val colors = NexcodeTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.panel,
        shape = RoundedCornerShape(10.dp),
        title = {
            Text(
                text = "Delete ${if (node.isDirectory) "Folder" else "File"}?",
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary,
            )
        },
        text = {
            Text(
                text = if (node.isDirectory) {
                    "This will permanently delete '${node.name}' and all files inside it from device storage."
                } else {
                    "This will permanently delete '${node.name}' from device storage."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary,
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.error,
                    contentColor = colors.textPrimary,
                ),
                shape = RoundedCornerShape(6.dp),
            ) {
                Text("Delete")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = colors.textSecondary)
            }
        },
    )
}

@Composable
private fun DestinationPickerDialog(
    source: WorkspaceNode,
    mode: TransferMode,
    folders: List<WorkspaceNode>,
    onDismiss: () -> Unit,
    onSelectFolder: (WorkspaceNode) -> Unit,
) {
    val colors = NexcodeTheme.colors
    val verb = if (mode == TransferMode.COPY) "Copy" else "Move"

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.panel,
        shape = RoundedCornerShape(10.dp),
        title = {
            Column {
                Text("$verb '${source.name}'", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                Text("Select destination folder", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
            }
        },
        text = {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 280.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                items(folders, key = { it.uri }) { folder ->
                    val isSameParent = source.parentUri == folder.uri && mode == TransferMode.MOVE
                    Surface(
                        color = colors.backgroundSecondary,
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !isSameParent) { onSelectFolder(folder) },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Spacer(modifier = Modifier.width((folder.depth * 10).dp))
                            Icon(
                                imageVector = Icons.Outlined.Folder,
                                contentDescription = null,
                                tint = if (isSameParent) colors.muted else colors.blueLuminous,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = folder.name,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (isSameParent) colors.muted else colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (isSameParent) {
                                Text(
                                    text = "Current",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.muted,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = colors.textSecondary)
            }
        },
    )
}
