package com.nexcode.ide.ui.shell

import androidx.lifecycle.ViewModel
import com.nexcode.ide.core.model.ActiveDocumentSummary
import com.nexcode.ide.core.model.IdeProjectSummary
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

    fun updateProjectSummary(summary: IdeProjectSummary) {
        _uiState.update { it.copy(projectSummary = summary) }
    }

    fun updateActiveDocument(summary: ActiveDocumentSummary) {
        _uiState.update { it.copy(activeDocument = summary) }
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
                isBottomPanelMaximized = shouldOpen && state.isBottomPanelMaximized,
                activeBottomPanelTab = tab,
            )
        }
    }

    fun setBottomPanelMaximized(maximized: Boolean) {
        _uiState.update { state ->
            state.copy(isBottomPanelMaximized = state.isBottomPanelOpen && maximized)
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
                activeSection = if (it.activeSection == IdeSection.TERMINAL) IdeSection.EDITOR else it.activeSection,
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

    fun showStatusMessage(message: String) {
        _uiState.update { it.copy(statusMessage = message) }
    }

    fun onFileCommand(commandLabel: String) {
        _uiState.update {
            it.copy(
                statusMessage = "$commandLabel will be expanded in Phase 4 (Document Manager).",
            )
        }
    }

    fun onEditCommand(commandLabel: String) {
        _uiState.update {
            it.copy(
                statusMessage = "$commandLabel will connect to the Phase 3 Code Editor engine.",
            )
        }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }
}
