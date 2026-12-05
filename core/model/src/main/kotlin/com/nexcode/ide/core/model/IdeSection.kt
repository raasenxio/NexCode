package com.nexcode.ide.core.model

/**
 * Primary top-level sections of NEXCODE IDE.
 */
enum class IdeSection(
    val title: String,
    val shortTitle: String,
) {
    WORKSPACE(title = "Workspace", shortTitle = "Files"),
    EDITOR(title = "Code Editor", shortTitle = "Editor"),
    TERMINAL(title = "Terminal", shortTitle = "Terminal"),
    EXTENSIONS(title = "Extensions", shortTitle = "Extensions"),
    SETTINGS(title = "Settings", shortTitle = "Settings"),
}
