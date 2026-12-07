package com.nexcode.ide.feature.editor.editing

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.nexcode.ide.core.model.SupportedLanguage

/**
 * Pure Kotlin helpers for auto-indentation, tab management, and mobile quick-symbol insertion.
 */
object EditorIndentHelper {

    const val DEFAULT_INDENT = "    "

    /**
     * Handles smart editing when the user types a single newline ('\n').
     * Preserves the current line's indentation and adds extra indent after block openers.
     */
    fun processEdit(
        previousText: String,
        previousSelection: TextRange,
        updated: TextFieldValue,
        language: SupportedLanguage,
    ): TextFieldValue {
        if (!previousSelection.collapsed || !updated.selection.collapsed) return updated
        if (updated.text.length != previousText.length + 1) return updated

        val insertPos = updated.selection.start - 1
        if (insertPos < 0 || insertPos >= updated.text.length) return updated
        if (updated.text[insertPos] != '\n') return updated

        // Confirm it was a single-character '\n' insertion at previousSelection.start
        if (insertPos != previousSelection.start) return updated

        val lineStart = previousText.lastIndexOf('\n', startIndex = (insertPos - 1).coerceAtLeast(0))
            .let { if (it < 0) 0 else it + 1 }
        val currentLineBeforeCursor = previousText.substring(lineStart, insertPos)
        val baseIndent = currentLineBeforeCursor.takeWhile { it == ' ' || it == '\t' }
        val trimmedLine = currentLineBeforeCursor.trimEnd()

        val shouldIncreaseIndent = when (language) {
            SupportedLanguage.PYTHON, SupportedLanguage.YAML -> trimmedLine.endsWith(":")
            SupportedLanguage.HTML, SupportedLanguage.XML ->
                trimmedLine.endsWith("{") ||
                    (trimmedLine.endsWith(">") && !trimmedLine.endsWith("/>") && !trimmedLine.startsWith("</"))
            else -> trimmedLine.endsWith("{") || trimmedLine.endsWith("(") || trimmedLine.endsWith("[")
        }

        val nextIndent = if (shouldIncreaseIndent) baseIndent + DEFAULT_INDENT else baseIndent
        if (nextIndent.isEmpty()) return updated

        val charAfterCursor = updated.text.getOrNull(insertPos + 1)
        val closingBraceSplit = trimmedLine.endsWith("{") && charAfterCursor == '}'
        val insertedSuffix = if (closingBraceSplit) {
            "$nextIndent\n$baseIndent"
        } else {
            nextIndent
        }

        val newText = buildString {
            append(updated.text, 0, insertPos + 1)
            append(insertedSuffix)
            append(updated.text, insertPos + 1, updated.text.length)
        }
        val newCursor = insertPos + 1 + nextIndent.length
        return TextFieldValue(
            text = newText,
            selection = TextRange(newCursor),
        )
    }

    /**
     * Inserts spaces at a collapsed cursor or indents every selected line.
     */
    fun insertTab(
        text: String,
        selStart: Int,
        selEnd: Int,
        indentUnit: String = DEFAULT_INDENT,
    ): TextFieldValue {
        val start = minOf(selStart, selEnd).coerceIn(0, text.length)
        val end = maxOf(selStart, selEnd).coerceIn(0, text.length)

        if (start == end) {
            val newText = text.substring(0, start) + indentUnit + text.substring(end)
            return TextFieldValue(
                text = newText,
                selection = TextRange(start + indentUnit.length),
            )
        }

        val lineStart = text.lastIndexOf('\n', startIndex = (start - 1).coerceAtLeast(0))
            .let { if (it < 0) 0 else it + 1 }
        val selectedBlock = text.substring(lineStart, end)
        val lines = selectedBlock.split('\n')
        val indentedBlock = lines.joinToString("\n") { indentUnit + it }
        val newText = text.substring(0, lineStart) + indentedBlock + text.substring(end)
        val addedTotal = lines.size * indentUnit.length
        return TextFieldValue(
            text = newText,
            selection = TextRange(start + indentUnit.length, end + addedTotal),
        )
    }

    /**
     * Inserts a quick symbol or auto-paired delimiters around the cursor/selection.
     */
    fun insertQuickSymbol(
        text: String,
        selStart: Int,
        selEnd: Int,
        symbol: String,
    ): TextFieldValue {
        val start = minOf(selStart, selEnd).coerceIn(0, text.length)
        val end = maxOf(selStart, selEnd).coerceIn(0, text.length)
        val pair = when (symbol) {
            "{}" -> "{" to "}"
            "()" -> "(" to ")"
            "[]" -> "[" to "]"
            "<>" -> "<" to ">"
            "\"\"" -> "\"" to "\""
            "''" -> "'" to "'"
            else -> null
        }

        return if (pair != null) {
            val inner = text.substring(start, end)
            val inserted = "${pair.first}$inner${pair.second}"
            val newText = text.substring(0, start) + inserted + text.substring(end)
            val newPos = if (start == end) {
                start + pair.first.length
            } else {
                start + pair.first.length + inner.length + pair.second.length
            }
            TextFieldValue(text = newText, selection = TextRange(newPos))
        } else {
            val newText = text.substring(0, start) + symbol + text.substring(end)
            TextFieldValue(text = newText, selection = TextRange(start + symbol.length))
        }
    }
}
