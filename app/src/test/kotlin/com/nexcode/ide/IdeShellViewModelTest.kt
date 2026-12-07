package com.nexcode.ide

import com.nexcode.ide.core.model.IdeSection
import com.nexcode.ide.core.model.SupportedLanguage
import com.nexcode.ide.ui.shell.BottomPanelTab
import com.nexcode.ide.ui.shell.IdeShellViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IdeShellViewModelTest {

    @Test
    fun `initial state opens Workspace with dark NEXCODE Blue theme`() {
        val vm = IdeShellViewModel()
        val state = vm.uiState.value
        assertEquals(IdeSection.WORKSPACE, state.activeSection)
        assertTrue(state.isDarkTheme)
        assertFalse(state.isBottomPanelOpen)
    }

    @Test
    fun `view navigation switches sections and toggles bottom panel`() {
        val vm = IdeShellViewModel()

        vm.selectSection(IdeSection.EDITOR)
        vm.onViewExplorer()
        assertEquals(IdeSection.WORKSPACE, vm.uiState.value.activeSection)

        vm.onViewProblems()
        assertTrue(vm.uiState.value.isBottomPanelOpen)
        assertEquals(BottomPanelTab.PROBLEMS, vm.uiState.value.activeBottomPanelTab)

        vm.onViewSettings()
        assertEquals(IdeSection.SETTINGS, vm.uiState.value.activeSection)
    }

    @Test
    fun `supported language resolves extensions accurately`() {
        assertEquals(SupportedLanguage.KOTLIN, SupportedLanguage.fromExtension("kt"))
        assertEquals(SupportedLanguage.TYPESCRIPT, SupportedLanguage.fromExtension(".tsx"))
        assertEquals(SupportedLanguage.PLAIN_TEXT, SupportedLanguage.fromExtension("unknown"))
    }
}
