package com.nexcode.ide.ui.startup

import android.content.Context
import android.content.SharedPreferences
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.nexcode.ide.core.storage.StoragePermissionHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal data class WelcomeUiState(
    val ready: Boolean = false,
    val completed: Boolean = false,
    val requestingAccess: Boolean = false,
    val error: String? = null,
)

internal class WelcomeViewModel(
    private val preferences: SharedPreferences,
    private val hasFileAccess: () -> Boolean,
) : ViewModel() {
    private val mutex = Mutex()
    private val _uiState = MutableStateFlow(WelcomeUiState())
    val uiState = _uiState.asStateFlow()

    init {
        refreshAccess()
    }

    fun refreshAccess() {
        viewModelScope.launch {
            mutex.withLock {
                val progress = withContext(Dispatchers.IO) {
                    preferences.getInt(WELCOME_PROGRESS, NOT_STARTED)
                }
                when {
                    progress == COMPLETED -> _uiState.value = WelcomeUiState(ready = true, completed = true)
                    progress == REQUESTED && hasFileAccess() -> completeWelcome()
                    else -> _uiState.update { it.copy(ready = true, requestingAccess = false) }
                }
            }
        }
    }

    suspend fun beginAuthorization(): Boolean = mutex.withLock {
        val state = _uiState.value
        if (!state.ready || state.completed || state.requestingAccess) return@withLock false

        _uiState.update { it.copy(requestingAccess = true, error = null) }
        if (hasFileAccess()) {
            completeWelcome()
            return@withLock false
        }

        if (persistProgress(REQUESTED)) {
            true
        } else {
            showProgressError()
            false
        }
    }

    fun settingsUnavailable() {
        _uiState.update {
            it.copy(requestingAccess = false, error = "Unable to open Android Settings. Try again.")
        }
    }

    private suspend fun completeWelcome() {
        if (persistProgress(COMPLETED)) {
            _uiState.value = WelcomeUiState(ready = true, completed = true)
        } else {
            showProgressError()
        }
    }

    private suspend fun persistProgress(progress: Int): Boolean = withContext(Dispatchers.IO) {
        preferences.edit().putInt(WELCOME_PROGRESS, progress).commit()
    }

    private fun showProgressError() {
        _uiState.value = WelcomeUiState(ready = true, error = "Unable to save your setup. Try again.")
    }

    companion object {
        private const val WELCOME_PROGRESS = "welcome_progress"
        private const val NOT_STARTED = 0
        private const val REQUESTED = 1
        private const val COMPLETED = 2

        fun factory(context: Context): ViewModelProvider.Factory {
            val appContext = context.applicationContext
            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return WelcomeViewModel(
                        preferences = appContext.getSharedPreferences("nexcode_welcome", Context.MODE_PRIVATE),
                        hasFileAccess = { StoragePermissionHelper.hasAllFilesAccess(appContext) },
                    ) as T
                }
            }
        }
    }
}
