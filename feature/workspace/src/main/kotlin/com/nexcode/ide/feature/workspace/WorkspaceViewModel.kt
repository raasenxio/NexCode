package com.nexcode.ide.feature.workspace

import androidx.lifecycle.ViewModel
import com.nexcode.ide.core.model.IdeProjectSummary
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class WorkspaceUiState(
    val activeProject: IdeProjectSummary = IdeProjectSummary(),
    val recentProjectCount: Int = 0,
    val statusNotice: String? = null,
)

class WorkspaceViewModel : ViewModel() {
    private val _uiState = MutableStateFlow(WorkspaceUiState())
    val uiState: StateFlow<WorkspaceUiState> = _uiState.asStateFlow()

    fun notifyStorageReadyForPhase2(actionLabel: String) {
        _uiState.update {
            it.copy(
                statusNotice = "$actionLabel will connect to the Storage Access Framework (SAF) file tree in Phase 2.",
            )
        }
    }

    fun dismissNotice() {
        _uiState.update { it.copy(statusNotice = null) }
    }
}
