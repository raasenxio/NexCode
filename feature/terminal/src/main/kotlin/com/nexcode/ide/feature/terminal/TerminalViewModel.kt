package com.nexcode.ide.feature.terminal

import android.app.Application
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class TerminalEnvironmentInfo(
    val workingDirectory: String,
    val androidVersion: String,
    val apiLevel: Int,
    val primaryAbi: String,
    val sessionActive: Boolean = false,
)

class TerminalViewModel(application: Application) : AndroidViewModel(application) {
    private val _uiState = MutableStateFlow(
        TerminalEnvironmentInfo(
            workingDirectory = application.filesDir.absolutePath,
            androidVersion = Build.VERSION.RELEASE ?: "Unknown",
            apiLevel = Build.VERSION.SDK_INT,
            primaryAbi = Build.SUPPORTED_ABIS.firstOrNull() ?: "Unknown",
            sessionActive = false,
        ),
    )
    val uiState: StateFlow<TerminalEnvironmentInfo> = _uiState.asStateFlow()
}
