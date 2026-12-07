package com.nexcode.ide.feature.settings

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.nexcode.ide.core.common.AppMetadata
import com.nexcode.ide.core.model.StorageAccessDiagnostics
import com.nexcode.ide.core.storage.LocalFileWorkspaceStorageRepository
import com.nexcode.ide.core.storage.WorkspaceStorageRepository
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
    GENERAL("General", "Application metadata, storage permissions, reset defaults"),
}

data class SettingsUiState(
    val selectedCategory: SettingsCategory = SettingsCategory.APPEARANCE,
    val isDarkTheme: Boolean = true,
    val appName: String = AppMetadata.APP_NAME,
    val packageName: String = AppMetadata.PACKAGE_NAME,
    val versionName: String = AppMetadata.VERSION_NAME,
    val minSdk: Int = AppMetadata.MIN_SDK,
    val storageDiagnostics: StorageAccessDiagnostics? = null,
)

class SettingsViewModel(
    private val storageRepository: WorkspaceStorageRepository? = null,
) : ViewModel() {
    private val _uiState = MutableStateFlow(
        SettingsUiState(
            storageDiagnostics = storageRepository?.evaluateStorageDiagnostics(),
        ),
    )
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    fun selectCategory(category: SettingsCategory) {
        _uiState.update {
            it.copy(
                selectedCategory = category,
                storageDiagnostics = storageRepository?.evaluateStorageDiagnostics() ?: it.storageDiagnostics,
            )
        }
    }

    fun setDarkTheme(enabled: Boolean) {
        _uiState.update { it.copy(isDarkTheme = enabled) }
    }

    fun refreshStorageDiagnostics() {
        val updated = storageRepository?.evaluateStorageDiagnostics() ?: return
        _uiState.update { it.copy(storageDiagnostics = updated) }
    }

    companion object {
        fun factory(context: Context): ViewModelProvider.Factory {
            val appContext = context.applicationContext
            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return SettingsViewModel(
                        storageRepository = LocalFileWorkspaceStorageRepository(appContext),
                    ) as T
                }
            }
        }
    }
}
