package com.nexcode.ide.ui.shell

import androidx.lifecycle.ViewModel
import com.nexcode.ide.core.model.IdeSection
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class IdeShellViewModel : ViewModel() {
    private val _uiState = MutableStateFlow(IdeShellState())
    val uiState: StateFlow<IdeShellState> = _uiState.asStateFlow()

    fun selectSection(section: IdeSection) {
        _uiState.update {
            it.copy(
                activeSection = section,
                statusMessage = null,
            )
        }
    }

    fun setDarkTheme(enabled: Boolean) {
        _uiState.update { it.copy(isDarkTheme = enabled) }
    }

    fun toggleSideExplorer() {
        _uiState.update { it.copy(isSideExplorerOpen = !it.isSideExplorerOpen) }
    }

    fun toggleBottomPanel(tab: BottomPanelTab = _uiState.value.activeBottomPanelTab) {
        _uiState.update { state ->
            val shouldOpen = if (state.isBottomPanelOpen && state.activeBottomPanelTab == tab) {
                false
            } else {
                true
            }
            state.copy(
                isBottomPanelOpen = shouldOpen,
                activeBottomPanelTab = tab,
            )
        }
    }

    fun selectBottomPanelTab(tab: BottomPanelTab) {
        _uiState.update {
            it.copy(
                isBottomPanelOpen = true,
                activeBottomPanelTab = tab,
            )
        }
    }

    fun onViewExplorer() {
        _uiState.update { state ->
            state.copy(
                activeSection = IdeSection.WORKSPACE,
                isSideExplorerOpen = true,
                statusMessage = null,
            )
        }
    }

    fun onViewSearch() {
        _uiState.update {
            it.copy(
                statusMessage = "Global Search activates in Phase 5 once Workspace files are indexed.",
            )
        }
    }

    fun onViewTerminal() {
        _uiState.update {
            it.copy(
                activeSection = IdeSection.TERMINAL,
                statusMessage = null,
            )
        }
    }

    fun onViewProblems() {
        _uiState.update {
            it.copy(
                isBottomPanelOpen = true,
                activeBottomPanelTab = BottomPanelTab.PROBLEMS,
                statusMessage = null,
            )
        }
    }

    fun onViewSettings() {
        _uiState.update {
            it.copy(
                activeSection = IdeSection.SETTINGS,
                statusMessage = null,
            )
        }
    }

    fun onFileCommand(commandLabel: String) {
        _uiState.update { state ->
            when (commandLabel) {
                "Open Folder", "Open File", "New File" -> state.copy(
                    activeSection = IdeSection.WORKSPACE,
                    statusMessage = "$commandLabel connects to SAF & Document Manager in Phases 2–4.",
                )
                else -> state.copy(
                    statusMessage = "$commandLabel requires an open document (Phases 3–4).",
                )
            }
        }
    }

    fun onEditCommand(commandLabel: String) {
        _uiState.update {
            it.copy(
                statusMessage = "$commandLabel requires an active document in Code Editor (Phase 3).",
            )
        }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }
}
