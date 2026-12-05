package com.nexcode.ide.feature.editor

import androidx.lifecycle.ViewModel
import com.nexcode.ide.core.model.ActiveDocumentSummary
import com.nexcode.ide.core.model.SupportedLanguage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class EditorUiState(
    val openTabCount: Int = 0,
    val activeDocument: ActiveDocumentSummary = ActiveDocumentSummary(),
    val supportedLanguages: List<SupportedLanguage> = SupportedLanguage.entries,
)

class EditorViewModel : ViewModel() {
    private val _uiState = MutableStateFlow(EditorUiState())
    val uiState: StateFlow<EditorUiState> = _uiState.asStateFlow()
}
