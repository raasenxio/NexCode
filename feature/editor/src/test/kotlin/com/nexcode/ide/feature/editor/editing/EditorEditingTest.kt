package com.nexcode.ide.feature.editor.editing

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.nexcode.ide.core.model.SupportedLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EditorEditingTest {

    private val darkScheme = SyntaxColorScheme.forTheme(
        isDark = true,
        primaryText = Color.White,
        bluePrimary = Color(0xFF1689E8),
    )

    @Test
    fun `NexcodeSyntaxHighlighter applies distinct styles for Kotlin, JSON, HTML, and search matches`() {
        val ktSource = "fun main() {\n    // comment\n    val msg = \"hello\"\n}"
        val ktAnnotated = NexcodeSyntaxHighlighter.highlight(
            source = ktSource,
            language = SupportedLanguage.KOTLIN,
            scheme = darkScheme,
        )
        assertEquals(ktSource, ktAnnotated.text)
        assertTrue(ktAnnotated.spanStyles.any { it.item.color == darkScheme.keyword })
        assertTrue(ktAnnotated.spanStyles.any { it.item.color == darkScheme.comment })
        assertTrue(ktAnnotated.spanStyles.any { it.item.color == darkScheme.string })

        val jsonSource = "{\"key\": 123, \"flag\": true}"
        val jsonAnnotated = NexcodeSyntaxHighlighter.highlight(
            source = jsonSource,
            language = SupportedLanguage.JSON,
            scheme = darkScheme,
        )
        assertTrue(jsonAnnotated.spanStyles.any { it.item.color == darkScheme.jsonKey })
        assertTrue(jsonAnnotated.spanStyles.any { it.item.color == darkScheme.number })

        val htmlSource = "<div class=\"card\">Hello</div>"
        val htmlAnnotated = NexcodeSyntaxHighlighter.highlight(
            source = htmlSource,
            language = SupportedLanguage.HTML,
            scheme = darkScheme,
        )
        assertTrue(htmlAnnotated.spanStyles.any { it.item.color == darkScheme.tag })
        assertTrue(htmlAnnotated.spanStyles.any { it.item.color == darkScheme.attribute })
        assertTrue(htmlAnnotated.spanStyles.any { it.item.color == darkScheme.string })

        val matches = NexcodeSyntaxHighlighter.findSearchMatches(
            text = "alpha Alpha ALPHA",
            query = "alpha",
            matchCase = false,
        )
        assertEquals(3, matches.size)
        val caseMatches = NexcodeSyntaxHighlighter.findSearchMatches(
            text = "alpha Alpha ALPHA",
            query = "Alpha",
            matchCase = true,
        )
        assertEquals(listOf(6..10), caseMatches)
    }

    @Test
    fun `EditorIndentHelper handles smart newline indent, brace split, tab indent, and auto-pairs`() {
        // Newline after '{'
        val prevText = "fun test() {"
        val afterNewline = TextFieldValue(text = "fun test() {\n", selection = TextRange(13))
        val indented = EditorIndentHelper.processEdit(
            previousText = prevText,
            previousSelection = TextRange(12),
            updated = afterNewline,
            language = SupportedLanguage.KOTLIN,
        )
        assertEquals("fun test() {\n    ", indented.text)
        assertEquals(17, indented.selection.start)

        // Newline between '{' and '}'
        val bracePrev = "fun test() {}"
        val braceAfter = TextFieldValue(text = "fun test() {\n}", selection = TextRange(13))
        val braceSplit = EditorIndentHelper.processEdit(
            previousText = bracePrev,
            previousSelection = TextRange(12),
            updated = braceAfter,
            language = SupportedLanguage.KOTLIN,
        )
        assertEquals("fun test() {\n    \n}", braceSplit.text)
        assertEquals(17, braceSplit.selection.start)

        // Python ':' auto-indent
        val pyPrev = "def greet():"
        val pyAfter = TextFieldValue(text = "def greet():\n", selection = TextRange(13))
        val pyIndented = EditorIndentHelper.processEdit(
            previousText = pyPrev,
            previousSelection = TextRange(12),
            updated = pyAfter,
            language = SupportedLanguage.PYTHON,
        )
        assertEquals("def greet():\n    ", pyIndented.text)

        // Multi-line tab indent
        val multi = EditorIndentHelper.insertTab(
            text = "line1\nline2",
            selStart = 1,
            selEnd = 9,
        )
        assertEquals("    line1\n    line2", multi.text)

        // Quick symbol pair insertion puts cursor inside pair
        val paired = EditorIndentHelper.insertQuickSymbol(
            text = "print",
            selStart = 5,
            selEnd = 5,
            symbol = "()",
        )
        assertEquals("print()", paired.text)
        assertEquals(6, paired.selection.start)
    }
}
