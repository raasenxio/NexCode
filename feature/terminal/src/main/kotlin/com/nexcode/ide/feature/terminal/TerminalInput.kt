package com.nexcode.ide.feature.terminal

import android.view.KeyEvent

internal const val MAX_PASTE_CHARS = 4_000

internal fun safePaste(text: String): String =
    text.replace("\r\n", "\n").replace('\r', '\n')
        .filter { it == '\t' || (it >= ' ' && it !in '\u007f'..'\u009f') || it == '\n' }
        .replace('\n', ' ')
        .take(MAX_PASTE_CHARS)

internal fun controlCodePoint(codePoint: Int): Int = when (codePoint) {
    in 'a'.code..'z'.code -> codePoint - 'a'.code + 1
    in '@'.code..'_'.code -> codePoint - '@'.code
    ' '.code -> 0
    '?'.code -> 127
    else -> codePoint
}

internal data class TerminalKey(val label: String, val code: Int)

internal val navigationKeys = listOf(
    TerminalKey("ESC", KeyEvent.KEYCODE_ESCAPE),
    TerminalKey("TAB", KeyEvent.KEYCODE_TAB),
    TerminalKey("↑", KeyEvent.KEYCODE_DPAD_UP),
    TerminalKey("↓", KeyEvent.KEYCODE_DPAD_DOWN),
    TerminalKey("←", KeyEvent.KEYCODE_DPAD_LEFT),
    TerminalKey("→", KeyEvent.KEYCODE_DPAD_RIGHT),
    TerminalKey("HOME", KeyEvent.KEYCODE_MOVE_HOME),
    TerminalKey("END", KeyEvent.KEYCODE_MOVE_END),
)
internal val symbolKeys = "|/\\~-_$&><*'\"`!;=%:?".toList()
