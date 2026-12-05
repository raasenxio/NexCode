package com.nexcode.ide.ui.shell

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nexcode.ide.core.model.IdeSection
import com.nexcode.ide.core.ui.components.NexcodeHorizontalDivider
import com.nexcode.ide.core.ui.components.NexcodeVerticalDivider
import com.nexcode.ide.core.ui.theme.NexcodeTheme
import com.nexcode.ide.feature.editor.EditorScreen
import com.nexcode.ide.feature.editor.EditorViewModel
import com.nexcode.ide.feature.extensions.ExtensionsScreen
import com.nexcode.ide.feature.extensions.ExtensionsViewModel
import com.nexcode.ide.feature.settings.SettingsScreen
import com.nexcode.ide.feature.settings.SettingsViewModel
import com.nexcode.ide.feature.terminal.TerminalScreen
import com.nexcode.ide.feature.terminal.TerminalViewModel
import com.nexcode.ide.feature.workspace.WorkspaceScreen
import com.nexcode.ide.feature.workspace.WorkspaceViewModel

@Composable
fun NexcodeIdeApp(
    viewModel: IdeShellViewModel = viewModel(),
) {
    val shellState by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = NexcodeTheme.colors

    // Retained feature ViewModels at the IDE shell scope so switching sections never destroys state.
    val workspaceViewModel: WorkspaceViewModel = viewModel()
    val editorViewModel: EditorViewModel = viewModel()
    val terminalViewModel: TerminalViewModel = viewModel()
    val extensionsViewModel: ExtensionsViewModel = viewModel()
    val settingsViewModel: SettingsViewModel = viewModel()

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
                onSave = { viewModel.onFileCommand("Save") },
                onUndo = { viewModel.onEditCommand("Undo") },
                onRedo = { viewModel.onEditCommand("Redo") },
                onSearch = viewModel::onViewSearch,
                onFileCommand = viewModel::onFileCommand,
                onEditCommand = viewModel::onEditCommand,
                onViewExplorer = viewModel::onViewExplorer,
                onViewSearch = viewModel::onViewSearch,
                onViewTerminal = viewModel::onViewTerminal,
                onViewProblems = viewModel::onViewProblems,
                onViewSettings = viewModel::onViewSettings,
            )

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
                                    .width(260.dp)
                                    .fillMaxHeight(),
                            ) {
                                WorkspaceScreen(
                                    viewModel = workspaceViewModel,
                                    onOpenEditorSection = { viewModel.selectSection(IdeSection.EDITOR) },
                                )
                            }
                            NexcodeVerticalDivider()
                        }
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                        ) {
                            ActiveSectionHost(
                                activeSection = shellState.activeSection,
                                saveableStateHolder = saveableStateHolder,
                                isDarkTheme = shellState.isDarkTheme,
                                onDarkThemeChanged = viewModel::setDarkTheme,
                                onSelectSection = viewModel::selectSection,
                                workspaceViewModel = workspaceViewModel,
                                editorViewModel = editorViewModel,
                                terminalViewModel = terminalViewModel,
                                extensionsViewModel = extensionsViewModel,
                                settingsViewModel = settingsViewModel,
                            )
                        }

                        AnimatedVisibility(visible = shellState.isBottomPanelOpen) {
                            CollapsibleBottomPanel(
                                activeTab = shellState.activeBottomPanelTab,
                                onSelectTab = viewModel::selectBottomPanelTab,
                                onClose = { viewModel.toggleBottomPanel(shellState.activeBottomPanelTab) },
                                terminalViewModel = terminalViewModel,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(170.dp),
                            )
                        }
                    }
                }

                IdeStatusBar(
                    state = shellState,
                    onToggleBottomPanel = { viewModel.toggleBottomPanel() },
                    onDismissStatusMessage = viewModel::clearStatusMessage,
                )
            } else {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    ) {
                        ActiveSectionHost(
                            activeSection = shellState.activeSection,
                            saveableStateHolder = saveableStateHolder,
                            isDarkTheme = shellState.isDarkTheme,
                            onDarkThemeChanged = viewModel::setDarkTheme,
                            onSelectSection = viewModel::selectSection,
                            workspaceViewModel = workspaceViewModel,
                            editorViewModel = editorViewModel,
                            terminalViewModel = terminalViewModel,
                            extensionsViewModel = extensionsViewModel,
                            settingsViewModel = settingsViewModel,
                        )
                    }

                    AnimatedVisibility(visible = shellState.isBottomPanelOpen) {
                        CollapsibleBottomPanel(
                            activeTab = shellState.activeBottomPanelTab,
                            onSelectTab = viewModel::selectBottomPanelTab,
                            onClose = { viewModel.toggleBottomPanel(shellState.activeBottomPanelTab) },
                            terminalViewModel = terminalViewModel,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(190.dp),
                        )
                    }
                }

                IdeStatusBar(
                    state = shellState,
                    onToggleBottomPanel = { viewModel.toggleBottomPanel() },
                    onDismissStatusMessage = viewModel::clearStatusMessage,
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
private fun ActiveSectionHost(
    activeSection: IdeSection,
    saveableStateHolder: androidx.compose.runtime.saveable.SaveableStateHolder,
    isDarkTheme: Boolean,
    onDarkThemeChanged: (Boolean) -> Unit,
    onSelectSection: (IdeSection) -> Unit,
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
                onOpenEditorSection = { onSelectSection(IdeSection.EDITOR) },
            )
            IdeSection.EDITOR -> EditorScreen(
                viewModel = editorViewModel,
                onOpenWorkspace = { onSelectSection(IdeSection.WORKSPACE) },
            )
            IdeSection.TERMINAL -> TerminalScreen(
                viewModel = terminalViewModel,
            )
            IdeSection.EXTENSIONS -> ExtensionsScreen(
                viewModel = extensionsViewModel,
            )
            IdeSection.SETTINGS -> SettingsScreen(
                isDarkTheme = isDarkTheme,
                onDarkThemeChanged = onDarkThemeChanged,
                viewModel = settingsViewModel,
            )
        }
    }
}

@Composable
private fun CollapsibleBottomPanel(
    activeTab: BottomPanelTab,
    onSelectTab: (BottomPanelTab) -> Unit,
    onClose: () -> Unit,
    terminalViewModel: TerminalViewModel,
    modifier: Modifier = Modifier,
) {
    val colors = NexcodeTheme.colors
    Column(
        modifier = modifier.background(colors.backgroundSecondary),
    ) {
        NexcodeHorizontalDivider()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BottomPanelTab.entries.forEach { tab ->
                    val selected = tab == activeTab
                    Text(
                        text = tab.title.uppercase(),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (selected) colors.blueLuminous else colors.textSecondary,
                        modifier = Modifier.clickable { onSelectTab(tab) },
                    )
                }
            }
            IconButton(
                onClick = onClose,
                modifier = Modifier.height(28.dp).width(28.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = "Close Panel",
                    tint = colors.textSecondary,
                )
            }
        }
        NexcodeHorizontalDivider()
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (activeTab) {
                BottomPanelTab.TERMINAL -> TerminalScreen(viewModel = terminalViewModel)
                BottomPanelTab.PROBLEMS -> Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(colors.backgroundPrimary)
                        .padding(14.dp),
                ) {
                    Text(
                        text = "No problems detected in the current workspace.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                    )
                }
            }
        }
    }
}
