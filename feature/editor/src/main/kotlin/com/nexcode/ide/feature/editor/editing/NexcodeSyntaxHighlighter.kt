package com.nexcode.ide.feature.editor.editing

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import com.nexcode.ide.core.model.SupportedLanguage

data class SyntaxColorScheme(
    val defaultText: Color,
    val keyword: Color,
    val typeName: Color,
    val string: Color,
    val comment: Color,
    val number: Color,
    val annotation: Color,
    val tag: Color,
    val attribute: Color,
    val jsonKey: Color,
    val searchMatchBackground: Color,
    val activeMatchBackground: Color,
) {
    companion object {
        fun forTheme(isDark: Boolean, primaryText: Color, bluePrimary: Color): SyntaxColorScheme {
            return if (isDark) {
                SyntaxColorScheme(
                    defaultText = primaryText,
                    keyword = Color(0xFF35A9FF),
                    typeName = Color(0xFF79C0FF),
                    string = Color(0xFF8BD49C),
                    comment = Color(0xFF637082),
                    number = Color(0xFFE5C07B),
                    annotation = Color(0xFFC696F2),
                    tag = Color(0xFF56B6C2),
                    attribute = Color(0xFF82AAFF),
                    jsonKey = Color(0xFF82AAFF),
                    searchMatchBackground = bluePrimary.copy(alpha = 0.28f),
                    activeMatchBackground = bluePrimary.copy(alpha = 0.62f),
                )
            } else {
                SyntaxColorScheme(
                    defaultText = primaryText,
                    keyword = Color(0xFF0A66C2),
                    typeName = Color(0xFF0550AE),
                    string = Color(0xFF1A7F37),
                    comment = Color(0xFF6E7781),
                    number = Color(0xFF9A6700),
                    annotation = Color(0xFF8250DF),
                    tag = Color(0xFF0969DA),
                    attribute = Color(0xFF116329),
                    jsonKey = Color(0xFF0550AE),
                    searchMatchBackground = bluePrimary.copy(alpha = 0.20f),
                    activeMatchBackground = bluePrimary.copy(alpha = 0.45f),
                )
            }
        }
    }
}

class NexcodeSyntaxVisualTransformation(
    private val language: SupportedLanguage,
    private val scheme: SyntaxColorScheme,
    private val searchMatches: List<IntRange> = emptyList(),
    private val activeMatchIndex: Int = -1,
) : VisualTransformation {

    override fun filter(text: AnnotatedString): TransformedText {
        val highlighted = NexcodeSyntaxHighlighter.highlight(
            source = text.text,
            language = language,
            scheme = scheme,
            searchMatches = searchMatches,
            activeMatchIndex = activeMatchIndex,
        )
        return TransformedText(highlighted, OffsetMapping.Identity)
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is NexcodeSyntaxVisualTransformation) return false
        return language == other.language &&
            scheme == other.scheme &&
            searchMatches == other.searchMatches &&
            activeMatchIndex == other.activeMatchIndex
    }

    override fun hashCode(): Int {
        var result = language.hashCode()
        result = 31 * result + scheme.hashCode()
        result = 31 * result + searchMatches.hashCode()
        result = 31 * result + activeMatchIndex
        return result
    }
}

object NexcodeSyntaxHighlighter {

    private const val MAX_HIGHLIGHT_CHARS = 120_000

    fun findSearchMatches(
        text: String,
        query: String,
        matchCase: Boolean,
    ): List<IntRange> {
        if (query.isEmpty() || text.isEmpty()) return emptyList()
        val matches = mutableListOf<IntRange>()
        var index = text.indexOf(query, startIndex = 0, ignoreCase = !matchCase)
        while (index >= 0) {
            matches += index until (index + query.length)
            index = text.indexOf(query, startIndex = index + query.length, ignoreCase = !matchCase)
        }
        return matches
    }

    fun highlight(
        source: String,
        language: SupportedLanguage,
        scheme: SyntaxColorScheme,
        searchMatches: List<IntRange> = emptyList(),
        activeMatchIndex: Int = -1,
    ): AnnotatedString {
        return buildAnnotatedString {
            append(source)
            if (source.isEmpty()) return@buildAnnotatedString

            if (source.length <= MAX_HIGHLIGHT_CHARS) {
                when (language) {
                    SupportedLanguage.HTML,
                    SupportedLanguage.XML,
                    -> highlightMarkup(source, scheme)

                    SupportedLanguage.MARKDOWN -> highlightMarkdown(source, scheme)

                    SupportedLanguage.JSON -> highlightJson(source, scheme)

                    SupportedLanguage.CSS -> highlightCss(source, scheme)

                    SupportedLanguage.PLAIN_TEXT -> Unit

                    else -> highlightCodeLanguage(source, language, scheme)
                }
            }

            searchMatches.forEachIndexed { idx, range ->
                if (range.first >= 0 && range.last < source.length) {
                    val bg = if (idx == activeMatchIndex) {
                        scheme.activeMatchBackground
                    } else {
                        scheme.searchMatchBackground
                    }
                    addStyle(
                        style = SpanStyle(background = bg),
                        start = range.first,
                        end = range.last + 1,
                    )
                }
            }
        }
    }

    private fun AnnotatedString.Builder.highlightCodeLanguage(
        text: String,
        language: SupportedLanguage,
        scheme: SyntaxColorScheme,
    ) {
        val keywords = keywordsFor(language)
        val supportsHashComment = language == SupportedLanguage.PYTHON || language == SupportedLanguage.YAML
        val supportsSlashComments = language != SupportedLanguage.PYTHON &&
            language != SupportedLanguage.SQL &&
            language != SupportedLanguage.YAML
        val supportsSqlDashComment = language == SupportedLanguage.SQL
        val supportsPreprocessor = language == SupportedLanguage.C || language == SupportedLanguage.CPP

        val len = text.length
        var i = 0

        while (i < len) {
            val ch = text[i]

            // Line comments
            if (supportsSlashComments && ch == '/' && i + 1 < len && text[i + 1] == '/') {
                val end = findLineEnd(text, i)
                addStyle(SpanStyle(color = scheme.comment, fontStyle = FontStyle.Italic), i, end)
                i = end
                continue
            }
            if (supportsHashComment && ch == '#') {
                val end = findLineEnd(text, i)
                addStyle(SpanStyle(color = scheme.comment, fontStyle = FontStyle.Italic), i, end)
                i = end
                continue
            }
            if (supportsSqlDashComment && ch == '-' && i + 1 < len && text[i + 1] == '-') {
                val end = findLineEnd(text, i)
                addStyle(SpanStyle(color = scheme.comment, fontStyle = FontStyle.Italic), i, end)
                i = end
                continue
            }

            // Block comments /* ... */
            if (supportsSlashComments && ch == '/' && i + 1 < len && text[i + 1] == '*') {
                val closeIdx = text.indexOf("*/", i + 2)
                val end = if (closeIdx >= 0) closeIdx + 2 else len
                addStyle(SpanStyle(color = scheme.comment, fontStyle = FontStyle.Italic), i, end)
                i = end
                continue
            }

            // Preprocessor directive (#include, #define, etc.)
            if (supportsPreprocessor && ch == '#') {
                val end = findLineEnd(text, i)
                addStyle(SpanStyle(color = scheme.annotation), i, end)
                i = end
                continue
            }

            // Triple-quoted strings (Kotlin / Python)
            if ((ch == '"' || ch == '\'') && i + 2 < len && text[i + 1] == ch && text[i + 2] == ch) {
                val triple = "$ch$ch$ch"
                val close = text.indexOf(triple, i + 3)
                val end = if (close >= 0) close + 3 else len
                addStyle(SpanStyle(color = scheme.string), i, end)
                i = end
                continue
            }

            // Single/double/template strings
            if (ch == '"' || ch == '\'' || (ch == '`' && (language == SupportedLanguage.JAVASCRIPT || language == SupportedLanguage.TYPESCRIPT))) {
                val end = scanQuotedString(text, i, ch)
                addStyle(SpanStyle(color = scheme.string), i, end)
                i = end
                continue
            }

            // Annotations / Decorators (@Override, @Composable, @dataclass)
            if (ch == '@' && i + 1 < len && isIdentifierStart(text[i + 1])) {
                var end = i + 1
                while (end < len && isIdentifierPart(text[end])) end++
                addStyle(SpanStyle(color = scheme.annotation), i, end)
                i = end
                continue
            }

            // Numbers
            if (ch in '0'..'9' && (i == 0 || !isIdentifierPart(text[i - 1]))) {
                var end = i + 1
                while (end < len && (text[end] in '0'..'9' || text[end] in 'a'..'f' || text[end] in 'A'..'F' || text[end] == '.' || text[end] == '_' || text[end] == 'x' || text[end] == 'X' || text[end] == 'L' || text[end] == 'f')) {
                    end++
                }
                addStyle(SpanStyle(color = scheme.number), i, end)
                i = end
                continue
            }

            // Identifiers & Keywords
            if (isIdentifierStart(ch)) {
                var end = i + 1
                while (end < len && isIdentifierPart(text[end])) end++
                val word = text.substring(i, end)
                val lookup = if (language == SupportedLanguage.SQL) word.uppercase() else word
                when {
                    lookup in keywords -> {
                        addStyle(SpanStyle(color = scheme.keyword, fontWeight = FontWeight.Medium), i, end)
                    }
                    word.length > 1 && word[0].isUpperCase() && word.any { it.isLowerCase() } -> {
                        addStyle(SpanStyle(color = scheme.typeName), i, end)
                    }
                }
                i = end
                continue
            }

            i++
        }
    }

    private fun AnnotatedString.Builder.highlightJson(
        text: String,
        scheme: SyntaxColorScheme,
    ) {
        val len = text.length
        var i = 0
        while (i < len) {
            val ch = text[i]
            when {
                ch == '"' -> {
                    val end = scanQuotedString(text, i, '"')
                    var j = end
                    while (j < len && text[j].isWhitespace()) j++
                    val isKey = j < len && text[j] == ':'
                    addStyle(
                        SpanStyle(color = if (isKey) scheme.jsonKey else scheme.string),
                        i,
                        end,
                    )
                    i = end
                }

                ch in '0'..'9' || (ch == '-' && i + 1 < len && text[i + 1] in '0'..'9') -> {
                    var end = i + 1
                    while (end < len && (text[end] in '0'..'9' || text[end] in setOf('.', 'e', 'E', '+', '-'))) {
                        end++
                    }
                    addStyle(SpanStyle(color = scheme.number), i, end)
                    i = end
                }

                ch == 't' && text.startsWith("true", i) -> {
                    addStyle(SpanStyle(color = scheme.keyword, fontWeight = FontWeight.Medium), i, i + 4)
                    i += 4
                }

                ch == 'f' && text.startsWith("false", i) -> {
                    addStyle(SpanStyle(color = scheme.keyword, fontWeight = FontWeight.Medium), i, i + 5)
                    i += 5
                }

                ch == 'n' && text.startsWith("null", i) -> {
                    addStyle(SpanStyle(color = scheme.keyword, fontWeight = FontWeight.Medium), i, i + 4)
                    i += 4
                }

                else -> i++
            }
        }
    }

    private fun AnnotatedString.Builder.highlightCss(
        text: String,
        scheme: SyntaxColorScheme,
    ) {
        val len = text.length
        var i = 0
        var insideBraces = 0

        while (i < len) {
            val ch = text[i]
            when {
                ch == '/' && i + 1 < len && text[i + 1] == '*' -> {
                    val closeIdx = text.indexOf("*/", i + 2)
                    val end = if (closeIdx >= 0) closeIdx + 2 else len
                    addStyle(SpanStyle(color = scheme.comment, fontStyle = FontStyle.Italic), i, end)
                    i = end
                }

                ch == '"' || ch == '\'' -> {
                    val end = scanQuotedString(text, i, ch)
                    addStyle(SpanStyle(color = scheme.string), i, end)
                    i = end
                }

                ch == '{' -> {
                    insideBraces++
                    i++
                }

                ch == '}' -> {
                    if (insideBraces > 0) insideBraces--
                    i++
                }

                ch == '@' -> {
                    var end = i + 1
                    while (end < len && (isIdentifierPart(text[end]) || text[end] == '-')) end++
                    addStyle(SpanStyle(color = scheme.annotation), i, end)
                    i = end
                }

                ch == '#' && insideBraces > 0 -> {
                    var end = i + 1
                    while (end < len && (text[end] in '0'..'9' || text[end] in 'a'..'f' || text[end] in 'A'..'F')) end++
                    addStyle(SpanStyle(color = scheme.number), i, end)
                    i = end
                }

                ch in '0'..'9' -> {
                    var end = i + 1
                    while (end < len && (text[end] in '0'..'9' || text[end] == '.' || text[end] in 'a'..'z' || text[end] == '%')) {
                        end++
                    }
                    addStyle(SpanStyle(color = scheme.number), i, end)
                    i = end
                }

                insideBraces > 0 && isIdentifierStart(ch) -> {
                    var end = i + 1
                    while (end < len && (isIdentifierPart(text[end]) || text[end] == '-')) end++
                    var k = end
                    while (k < len && text[k].isWhitespace()) k++
                    if (k < len && text[k] == ':') {
                        addStyle(SpanStyle(color = scheme.attribute), i, end)
                    }
                    i = end
                }

                insideBraces == 0 && (ch == '.' || ch == '#' || isIdentifierStart(ch)) -> {
                    var end = i + 1
                    while (end < len && (isIdentifierPart(text[end]) || text[end] == '-')) end++
                    addStyle(SpanStyle(color = scheme.tag, fontWeight = FontWeight.Medium), i, end)
                    i = end
                }

                else -> i++
            }
        }
    }

    private fun AnnotatedString.Builder.highlightMarkup(
        text: String,
        scheme: SyntaxColorScheme,
    ) {
        val len = text.length
        var i = 0
        while (i < len) {
            if (text.startsWith("<!--", i)) {
                val close = text.indexOf("-->", i + 4)
                val end = if (close >= 0) close + 3 else len
                addStyle(SpanStyle(color = scheme.comment, fontStyle = FontStyle.Italic), i, end)
                i = end
                continue
            }
            if (text[i] == '<') {
                val tagClose = text.indexOf('>', i + 1)
                val end = if (tagClose >= 0) tagClose + 1 else len
                var j = i + 1
                if (j < end && (text[j] == '/' || text[j] == '!')) j++
                val nameStart = j
                while (j < end && (text[j].isLetterOrDigit() || text[j] == '-' || text[j] == ':')) j++
                if (j > nameStart) {
                    addStyle(SpanStyle(color = scheme.tag, fontWeight = FontWeight.Medium), i, j)
                }
                // Highlight attributes and quoted values inside tag
                while (j < end) {
                    val c = text[j]
                    when {
                        c == '"' || c == '\'' -> {
                            val strEnd = scanQuotedString(text, j, c).coerceAtMost(end)
                            addStyle(SpanStyle(color = scheme.string), j, strEnd)
                            j = strEnd
                        }
                        c.isLetter() -> {
                            val attrStart = j
                            while (j < end && (text[j].isLetterOrDigit() || text[j] == '-' || text[j] == ':')) j++
                            addStyle(SpanStyle(color = scheme.attribute), attrStart, j)
                        }
                        else -> j++
                    }
                }
                i = end
                continue
            }
            i++
        }
    }

    private fun AnnotatedString.Builder.highlightMarkdown(
        text: String,
        scheme: SyntaxColorScheme,
    ) {
        var offset = 0
        var inCodeFence = false
        val lines = text.split('\n')
        for (idx in lines.indices) {
            val line = lines[idx]
            val trimmed = line.trimStart()
            val lineEnd = offset + line.length
            when {
                trimmed.startsWith("```") || trimmed.startsWith("~~~") -> {
                    inCodeFence = !inCodeFence
                    addStyle(SpanStyle(color = scheme.annotation), offset, lineEnd)
                }
                inCodeFence -> {
                    addStyle(SpanStyle(color = scheme.string), offset, lineEnd)
                }
                trimmed.startsWith("#") -> {
                    addStyle(SpanStyle(color = scheme.keyword, fontWeight = FontWeight.Bold), offset, lineEnd)
                }
                trimmed.startsWith(">") -> {
                    addStyle(SpanStyle(color = scheme.comment, fontStyle = FontStyle.Italic), offset, lineEnd)
                }
                else -> {
                    var i = 0
                    while (i < line.length) {
                        if (line[i] == '`') {
                            val close = line.indexOf('`', i + 1)
                            if (close > i) {
                                addStyle(SpanStyle(color = scheme.string), offset + i, offset + close + 1)
                                i = close + 1
                                continue
                            }
                        }
                        i++
                    }
                }
            }
            offset = lineEnd + 1
        }
    }

    private fun scanQuotedString(text: String, start: Int, quote: Char): Int {
        var i = start + 1
        while (i < text.length) {
            val ch = text[i]
            if (ch == '\\') {
                i += 2
                continue
            }
            if (ch == quote) return i + 1
            if (ch == '\n' && quote != '`') return i
            i++
        }
        return text.length
    }

    private fun findLineEnd(text: String, start: Int): Int {
        val idx = text.indexOf('\n', start)
        return if (idx >= 0) idx else text.length
    }

    private fun isIdentifierStart(ch: Char): Boolean = ch.isLetter() || ch == '_' || ch == '$'

    private fun isIdentifierPart(ch: Char): Boolean = ch.isLetterOrDigit() || ch == '_' || ch == '$'

    private fun keywordsFor(language: SupportedLanguage): Set<String> {
        return when (language) {
            SupportedLanguage.KOTLIN -> KOTLIN_KEYWORDS
            SupportedLanguage.JAVA -> JAVA_KEYWORDS
            SupportedLanguage.PYTHON -> PYTHON_KEYWORDS
            SupportedLanguage.JAVASCRIPT,
            SupportedLanguage.TYPESCRIPT,
            -> JS_KEYWORDS
            SupportedLanguage.C,
            SupportedLanguage.CPP,
            -> C_CPP_KEYWORDS
            SupportedLanguage.SQL -> SQL_KEYWORDS
            SupportedLanguage.YAML -> YAML_KEYWORDS
            else -> emptySet()
        }
    }

    private val KOTLIN_KEYWORDS = setOf(
        "package", "import", "class", "interface", "object", "fun", "val", "var",
        "if", "else", "when", "for", "while", "do", "return", "break", "continue",
        "try", "catch", "finally", "throw", "in", "is", "as", "null", "true", "false",
        "private", "public", "internal", "protected", "override", "open", "abstract",
        "sealed", "data", "enum", "companion", "suspend", "inline", "by", "this", "super",
    )

    private val JAVA_KEYWORDS = setOf(
        "package", "import", "class", "interface", "enum", "extends", "implements",
        "public", "private", "protected", "static", "final", "abstract", "void",
        "int", "long", "double", "float", "boolean", "char", "byte", "short",
        "if", "else", "switch", "case", "default", "for", "while", "do", "return",
        "break", "continue", "try", "catch", "finally", "throw", "throws", "new",
        "null", "true", "false", "this", "super", "instanceof", "synchronized",
    )

    private val PYTHON_KEYWORDS = setOf(
        "def", "class", "import", "from", "as", "return", "yield", "if", "elif", "else",
        "for", "while", "break", "continue", "pass", "try", "except", "finally", "raise",
        "with", "lambda", "async", "await", "in", "is", "not", "and", "or",
        "None", "True", "False", "global", "nonlocal", "assert", "del",
    )

    private val JS_KEYWORDS = setOf(
        "function", "const", "let", "var", "if", "else", "switch", "case", "default",
        "for", "while", "do", "break", "continue", "return", "try", "catch", "finally",
        "throw", "new", "class", "extends", "import", "export", "from", "async", "await",
        "typeof", "instanceof", "in", "of", "null", "undefined", "true", "false",
        "this", "super", "interface", "type", "enum", "implements",
    )

    private val C_CPP_KEYWORDS = setOf(
        "int", "long", "short", "char", "float", "double", "void", "bool", "auto",
        "const", "static", "extern", "struct", "union", "enum", "typedef", "sizeof",
        "if", "else", "switch", "case", "default", "for", "while", "do", "return",
        "break", "continue", "goto", "class", "public", "private", "protected",
        "virtual", "override", "namespace", "using", "template", "typename", "new",
        "delete", "nullptr", "true", "false", "this", "try", "catch", "throw",
    )

    private val SQL_KEYWORDS = setOf(
        "SELECT", "FROM", "WHERE", "INSERT", "INTO", "VALUES", "UPDATE", "SET", "DELETE",
        "CREATE", "TABLE", "DROP", "ALTER", "JOIN", "INNER", "LEFT", "RIGHT", "ON",
        "GROUP", "BY", "ORDER", "ASC", "DESC", "LIMIT", "AND", "OR", "NOT", "NULL",
        "AS", "PRIMARY", "KEY", "FOREIGN", "DISTINCT", "COUNT", "HAVING",
    )

    private val YAML_KEYWORDS = setOf("true", "false", "null", "yes", "no")
}
