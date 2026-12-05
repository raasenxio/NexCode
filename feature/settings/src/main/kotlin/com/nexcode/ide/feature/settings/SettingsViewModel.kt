package com.nexcode.ide.feature.settings

import androidx.lifecycle.ViewModel
import com.nexcode.ide.core.common.AppMetadata
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class SettingsCategory(
    val title: String,
    val summary: String,
) {
    APPEARANCE("Appearance", "Theme, NEXCODE Blue accent, density, animations"),
    EDITOR("Editor", "Font family, font size, line numbers, word wrap, indentation"),
    FILES("Files", "Recent files, session recovery, close confirmation, auto-save"),
    TERMINAL("Terminal", "Console font, font size, command history, working directory"),
    GENERAL("General", "Application metadata, storage preferences, reset defaults"),
}

data class SettingsUiState(
    val selectedCategory: SettingsCategory = SettingsCategory.APPEARANCE,
    val isDarkTheme: Boolean = true,
    val appName: String = AppMetadata.APP_NAME,
    val packageName: String = AppMetadata.PACKAGE_NAME,
    val versionName: String = AppMetadata.VERSION_NAME,
    val minSdk: Int = AppMetadata.MIN_SDK,
)

class SettingsViewModel : ViewModel() {
    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    fun selectCategory(category: SettingsCategory) {
        _uiState.update { it.copy(selectedCategory = category) }
    }

    fun setDarkTheme(enabled: Boolean) {
        _uiState.update { it.copy(isDarkTheme = enabled) }
    }
}
