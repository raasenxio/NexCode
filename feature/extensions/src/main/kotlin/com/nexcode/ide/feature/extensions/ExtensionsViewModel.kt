package com.nexcode.ide.feature.extensions

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ExtensionCapabilityDomain(
    val id: String,
    val title: String,
    val description: String,
)

data class ExtensionsUiState(
    val installedCount: Int = 0,
    val supportedDomains: List<ExtensionCapabilityDomain> = listOf(
        ExtensionCapabilityDomain(
            id = "languages",
            title = "Language Packs & Highlighters",
            description = "Modular grammar definitions and tokenizer extensions.",
        ),
        ExtensionCapabilityDomain(
            id = "formatters",
            title = "Formatters & Linters",
            description = "Language-specific formatting rules and diagnostics.",
        ),
        ExtensionCapabilityDomain(
            id = "templates",
            title = "Project Templates",
            description = "Local scaffolding packs for new workspaces.",
        ),
        ExtensionCapabilityDomain(
            id = "tools",
            title = "Developer Integrations",
            description = "Sandboxed terminal and inspection tools with explicit permission checks.",
        ),
    ),
)

class ExtensionsViewModel : ViewModel() {
    private val _uiState = MutableStateFlow(ExtensionsUiState())
    val uiState: StateFlow<ExtensionsUiState> = _uiState.asStateFlow()
}
