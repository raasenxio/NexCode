package com.nexcode.ide.ui.shell

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Redo
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nexcode.ide.core.common.AppMetadata
import com.nexcode.ide.core.model.IdeSection
import com.nexcode.ide.core.ui.components.NexcodeHorizontalDivider
import com.nexcode.ide.core.ui.components.NexcodeLogo
import com.nexcode.ide.core.ui.theme.NexcodeTheme

@Composable
fun IdeTopBar(
    state: IdeShellState,
    onSave: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onSearch: () -> Unit,
    onFileCommand: (String) -> Unit,
    onEditCommand: (String) -> Unit,
    onViewExplorer: () -> Unit,
    onViewSearch: () -> Unit,
    onViewTerminal: () -> Unit,
    onViewProblems: () -> Unit,
    onViewSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NexcodeTheme.colors
    var menuExpanded by remember { mutableStateOf(false) }
    var selectedCategory by remember { mutableStateOf(MenuCategory.FILE) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.backgroundSecondary),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NexcodeLogo(size = 24.dp)
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = AppMetadata.APP_NAME,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = colors.blueLuminous,
                    maxLines = 1,
                )
                Text(
                    text = state.projectSummary.name,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            ToolbarActionIcon(
                icon = Icons.Outlined.Save,
                contentDescription = "Save",
                enabled = state.activeDocument.isModified,
                onClick = onSave,
            )
            ToolbarActionIcon(
                icon = Icons.AutoMirrored.Outlined.Undo,
                contentDescription = "Undo",
                enabled = state.activeDocument.canUndo,
                onClick = onUndo,
            )
            ToolbarActionIcon(
                icon = Icons.AutoMirrored.Outlined.Redo,
                contentDescription = "Redo",
                enabled = state.activeDocument.canRedo,
                onClick = onRedo,
            )
            if (state.activeSection != IdeSection.EDITOR) {
                ToolbarActionIcon(
                    icon = Icons.Outlined.Search,
                    contentDescription = "Search",
                    enabled = true,
                    onClick = onSearch,
                )
            }

            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.MoreVert,
                        contentDescription = "IDE Menu",
                        tint = colors.textPrimary,
                        modifier = Modifier.size(20.dp),
                    )
                }

                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                    containerColor = colors.panel,
                    border = BorderStroke(1.dp, colors.border),
                ) {
                    Row(
                        modifier = Modifier
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        MenuCategory.entries.forEach { category ->
                            val isSelected = category == selectedCategory
                            Surface(
                                color = if (isSelected) colors.bluePrimary else colors.surfaceElevated,
                                shape = RoundedCornerShape(4.dp),
                                modifier = Modifier.clickable { selectedCategory = category },
                            ) {
                                Text(
                                    text = category.title,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.textPrimary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                )
                            }
                        }
                    }

                    NexcodeHorizontalDivider()

                    when (selectedCategory) {
                        MenuCategory.FILE -> {
                            val fileItems = listOf(
                                "New File",
                                "Open File",
                                "Open Folder",
                                "Save",
                                "Save As",
                                "Save All",
                                "Close File",
                                "Close Folder",
                            )
                            fileItems.forEach { label ->
                                val enabled = when (label) {
                                    "Close Folder" -> state.projectSummary.isOpen
                                    else -> true
                                }
                                DropdownMenuItem(
                                    enabled = enabled,
                                    text = {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = if (enabled) colors.textPrimary else colors.muted.copy(alpha = 0.5f),
                                        )
                                    },
                                    onClick = {
                                        menuExpanded = false
                                        onFileCommand(label)
                                    },
                                )
                            }
                        }

                        MenuCategory.EDIT -> {
                            val editItems = listOf(
                                "Undo",
                                "Redo",
                                "Cut",
                                "Copy",
                                "Paste",
                                "Find",
                                "Replace",
                                "Select All",
                            )
                            editItems.forEach { label ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = colors.textPrimary,
                                        )
                                    },
                                    onClick = {
                                        menuExpanded = false
                                        onEditCommand(label)
                                    },
                                )
                            }
                        }

                        MenuCategory.VIEW -> {
                            val viewItems = listOf(
                                "Explorer" to onViewExplorer,
                                "Search in Workspace" to onViewSearch,
                                "Terminal" to onViewTerminal,
                                "Problems" to onViewProblems,
                                "Settings" to onViewSettings,
                            )
                            viewItems.forEach { (label, action) ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = colors.textPrimary,
                                        )
                                    },
                                    onClick = {
                                        menuExpanded = false
                                        action()
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
        NexcodeHorizontalDivider()
    }
}

@Composable
private fun ToolbarActionIcon(
    icon: ImageVector,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val colors = NexcodeTheme.colors
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.size(34.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (enabled) colors.textPrimary else colors.muted.copy(alpha = 0.45f),
            modifier = Modifier.size(18.dp),
        )
    }
}
