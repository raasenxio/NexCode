package com.nexcode.ide.core.model

/**
 * Represents the active local workspace / project summary shown across the IDE shell.
 */
data class IdeProjectSummary(
    val name: String = "No Project Open",
    val rootUri: String? = null,
    val isOpen: Boolean = false,
)

/**
 * Represents the lightweight summary of the active document in the IDE shell.
 */
data class ActiveDocumentSummary(
    val fileName: String? = null,
    val language: SupportedLanguage = SupportedLanguage.PLAIN_TEXT,
    val isModified: Boolean = false,
    val isRecovered: Boolean = false,
    val line: Int = 1,
    val column: Int = 1,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
)
