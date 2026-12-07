package com.nexcode.ide.ui.shell

import com.nexcode.ide.core.model.ActiveDocumentSummary
import com.nexcode.ide.core.model.IdeProjectSummary
import com.nexcode.ide.core.model.IdeSection

enum class BottomPanelTab(val title: String) {
    TERMINAL("Terminal"),
    PROBLEMS("Problems"),
}

enum class MenuCategory(val title: String) {
    FILE("FILE"),
    EDIT("EDIT"),
    VIEW("VIEW"),
}

data class IdeShellState(
    val activeSection: IdeSection = IdeSection.WORKSPACE,
    val isDarkTheme: Boolean = true,
    val isSideExplorerOpen: Boolean = true,
    val isBottomPanelOpen: Boolean = false,
    val activeBottomPanelTab: BottomPanelTab = BottomPanelTab.TERMINAL,
    val projectSummary: IdeProjectSummary = IdeProjectSummary(),
    val activeDocument: ActiveDocumentSummary = ActiveDocumentSummary(),
    val statusMessage: String? = null,
    val isBottomPanelMaximized: Boolean = false,
)
