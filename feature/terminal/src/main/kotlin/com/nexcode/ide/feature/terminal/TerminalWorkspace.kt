package com.nexcode.ide.feature.terminal

import java.io.File
import java.net.URI

internal data class TerminalLocation(val directory: String, val notice: String? = null)

internal fun terminalLocation(root: String?, sandbox: String): TerminalLocation {
    if (root.isNullOrBlank()) return TerminalLocation(sandbox)
    val directory = runCatching {
        when {
            root.startsWith('/') -> File(root)
            root.startsWith("file:") -> File(URI(root))
            else -> null
        }
    }.getOrNull()
    return when {
        root.startsWith("content:") -> TerminalLocation(
            sandbox,
            "This workspace uses a document provider. The shell starts in the private sandbox.",
        )
        directory != null && directory.isDirectory && directory.canExecute() ->
            TerminalLocation(directory.absolutePath)
        else -> TerminalLocation(sandbox, "The workspace directory is inaccessible. Using the private sandbox.")
    }
}
