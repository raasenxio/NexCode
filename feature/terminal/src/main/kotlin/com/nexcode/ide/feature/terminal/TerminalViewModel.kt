package com.nexcode.ide.feature.terminal

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class SessionEntry(val session: TerminalSession, val name: String)

internal data class TerminalState(
    val sessions: List<SessionEntry> = emptyList(),
    val activeId: Int? = null,
    val opening: Boolean = false,
    val runtimes: List<TerminalRuntime>? = null,
) {
    val active get() = sessions.firstOrNull { it.session.id == activeId }
}

class TerminalViewModel(application: Application) : AndroidViewModel(application) {
    private val _uiState = MutableStateFlow(TerminalState())
    internal val uiState = _uiState.asStateFlow()
    private var nextId = 1
    private var workspaceRoot: String? = null
    private var sandbox = application.filesDir.absolutePath
    private val home = application.filesDir.absolutePath
    private val tmp = application.cacheDir.absolutePath
    private val environment = buildMap {
        listOf("ANDROID_DATA", "ANDROID_ROOT", "ANDROID_RUNTIME_ROOT", "ANDROID_ART_ROOT",
            "ANDROID_I18N_ROOT", "ANDROID_TZDATA_ROOT").forEach { key ->
            System.getenv(key)?.let { put(key, it) }
        }
        put("PATH", TerminalRuntimes.systemPath)
        put("HOME", home)
        put("TMPDIR", tmp)
        put("TERM", "xterm-256color")
        put("COLORTERM", "truecolor")
        put("ENV", "/dev/null")
        put("HISTSIZE", "200")
    }
    private val provider = TerminalProcessProvider { cwd, env, size -> NativePty().open(cwd, env, size) }

    fun updateWorkspace(root: String?, sandboxPath: String) {
        workspaceRoot = root
        sandbox = sandboxPath.ifBlank { home }
    }

    internal fun create() {
        if (_uiState.value.opening || _uiState.value.sessions.size >= MAX_SESSIONS) return
        val root = workspaceRoot
        val privateDirectory = sandbox
        _uiState.update { it.copy(opening = true) }
        viewModelScope.launch {
            val location = withContext(Dispatchers.IO) {
                val fallback = privateDirectory.takeIf { File(it).isDirectory } ?: home
                terminalLocation(root, fallback)
            }
            val id = nextId++
            val session = newSession(id, location)
            _uiState.update {
                it.copy(sessions = it.sessions + SessionEntry(session, "Terminal $id"), activeId = id, opening = false)
            }
        }
    }

    internal fun select(id: Int) {
        _uiState.update { state ->
            if (state.sessions.any { it.session.id == id }) state.copy(activeId = id) else state
        }
    }

    internal fun rename(id: Int, name: String) {
        val label = name.trim().take(40)
        if (label.isEmpty()) return
        _uiState.update { state ->
            state.copy(sessions = state.sessions.map { if (it.session.id == id) it.copy(name = label) else it })
        }
    }

    internal fun close(session: TerminalSession) {
        val id = session.id
        session.close()
        _uiState.update { state ->
            val remaining = state.sessions.filterNot { it.session.id == id }
            state.copy(
                sessions = remaining,
                activeId = if (state.activeId == id) remaining.lastOrNull()?.session?.id else state.activeId,
            )
        }
    }

    internal fun restart(session: TerminalSession) {
        val id = session.id
        val directory = session.status.value.directory
        session.close()
        viewModelScope.launch {
            session.awaitClosed()
            val current = _uiState.value.sessions.firstOrNull { it.session === session } ?: return@launch
            val newLocation = withContext(Dispatchers.IO) { terminalLocation(directory, home) }
            if (_uiState.value.sessions.none { it.session === session }) return@launch
            val replacement = newSession(id, newLocation)
            _uiState.update { state ->
                state.copy(sessions = state.sessions.map {
                    if (it.session === session) it.copy(session = replacement, name = current.name) else it
                })
            }
        }
    }

    internal fun detectRuntimes() {
        _uiState.update { it.copy(runtimes = null) }
        viewModelScope.launch {
            val runtimes = withContext(Dispatchers.IO) { TerminalRuntimes.detect() }
            _uiState.update { it.copy(runtimes = runtimes) }
        }
    }

    private fun newSession(id: Int, location: TerminalLocation) =
        TerminalSession(id, location, viewModelScope, provider, environment)

    internal companion object {
        const val MAX_SESSIONS = 6
    }
}
