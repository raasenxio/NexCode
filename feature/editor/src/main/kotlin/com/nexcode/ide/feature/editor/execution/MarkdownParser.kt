package com.nexcode.ide.feature.editor.execution

/**
 * Pure Kotlin Markdown parser for NEXCODE Markdown preview.
 */
object MarkdownParser {

    fun parse(fileName: String, content: String): ExecutionResult.PreviewMarkdown {
        val blocks = parseBlocks(content)
        return ExecutionResult.PreviewMarkdown(
            title = fileName,
            blocks = blocks,
            statusBanner = "Markdown Preview: rendered ${blocks.size} block(s).",
        )
    }

    fun parseBlocks(content: String): List<MarkdownBlock> {
        val lines = content.replace("\r\n", "\n").split('\n')
        val blocks = mutableListOf<MarkdownBlock>()
        var i = 0
        val paragraphBuffer = mutableListOf<String>()

        fun flushParagraph() {
            if (paragraphBuffer.isNotEmpty()) {
                val joined = paragraphBuffer.joinToString(" ").trim()
                if (joined.isNotEmpty()) {
                    blocks += MarkdownBlock.Paragraph(parseInline(joined))
                }
                paragraphBuffer.clear()
            }
        }

        while (i < lines.size) {
            val rawLine = lines[i]
            val trimmed = rawLine.trim()

            // Fenced code block
            if (trimmed.startsWith("```") || trimmed.startsWith("~~~")) {
                flushParagraph()
                val fence = if (trimmed.startsWith("```")) "```" else "~~~"
                val lang = trimmed.removePrefix(fence).trim().ifEmpty { null }
                val codeLines = mutableListOf<String>()
                i++
                while (i < lines.size && !lines[i].trim().startsWith(fence)) {
                    codeLines += lines[i]
                    i++
                }
                blocks += MarkdownBlock.CodeBlock(language = lang, code = codeLines.joinToString("\n"))
                i++
                continue
            }

            if (trimmed.isEmpty()) {
                flushParagraph()
                i++
                continue
            }

            // Horizontal divider
            if (isHorizontalRule(trimmed)) {
                flushParagraph()
                blocks += MarkdownBlock.Divider
                i++
                continue
            }

            // ATX Heading (# .. ######)
            val headingMatch = HEADING_REGEX.matchEntire(trimmed)
            if (headingMatch != null) {
                flushParagraph()
                val level = headingMatch.groupValues[1].length
                val text = headingMatch.groupValues[2].trim()
                blocks += MarkdownBlock.Heading(level = level, spans = parseInline(text))
                i++
                continue
            }

            // Blockquote
            if (trimmed.startsWith(">")) {
                flushParagraph()
                val quoteLines = mutableListOf<String>()
                while (i < lines.size && lines[i].trim().startsWith(">")) {
                    quoteLines += lines[i].trim().removePrefix(">").trimStart()
                    i++
                }
                blocks += MarkdownBlock.Blockquote(parseInline(quoteLines.joinToString(" ")))
                continue
            }

            // Unordered list item
            val bulletMatch = BULLET_REGEX.matchEntire(rawLine)
            if (bulletMatch != null) {
                flushParagraph()
                val leadingSpaces = bulletMatch.groupValues[1].length
                val itemText = bulletMatch.groupValues[2].trim()
                blocks += MarkdownBlock.BulletItem(
                    indent = (leadingSpaces / 2).coerceAtMost(4),
                    spans = parseInline(itemText),
                )
                i++
                continue
            }

            // Ordered list item
            val orderedMatch = ORDERED_REGEX.matchEntire(trimmed)
            if (orderedMatch != null) {
                flushParagraph()
                val num = orderedMatch.groupValues[1].toIntOrNull() ?: 1
                val itemText = orderedMatch.groupValues[2].trim()
                blocks += MarkdownBlock.OrderedItem(number = num, spans = parseInline(itemText))
                i++
                continue
            }

            paragraphBuffer += trimmed
            i++
        }

        flushParagraph()
        return blocks
    }

    fun parseInline(text: String): List<MarkdownSpan> {
        val spans = mutableListOf<MarkdownSpan>()
        val textBuffer = StringBuilder()
        var idx = 0

        fun flushText() {
            if (textBuffer.isNotEmpty()) {
                spans += MarkdownSpan.Text(textBuffer.toString())
                textBuffer.clear()
            }
        }

        while (idx < text.length) {
            // Inline code `...`
            if (text[idx] == '`') {
                val close = text.indexOf('`', idx + 1)
                if (close > idx + 1) {
                    flushText()
                    spans += MarkdownSpan.InlineCode(text.substring(idx + 1, close))
                    idx = close + 1
                    continue
                }
            }

            // Link [label](url)
            if (text[idx] == '[') {
                val closeBracket = text.indexOf(']', idx + 1)
                if (closeBracket > idx + 1 && closeBracket + 1 < text.length && text[closeBracket + 1] == '(') {
                    val closeParen = text.indexOf(')', closeBracket + 2)
                    if (closeParen > closeBracket + 2) {
                        flushText()
                        val label = text.substring(idx + 1, closeBracket)
                        val url = text.substring(closeBracket + 2, closeParen)
                        spans += MarkdownSpan.Link(label = label, url = url)
                        idx = closeParen + 1
                        continue
                    }
                }
            }

            // Bold **...** or __...__
            if (idx + 1 < text.length && ((text[idx] == '*' && text[idx + 1] == '*') || (text[idx] == '_' && text[idx + 1] == '_'))) {
                val marker = text.substring(idx, idx + 2)
                val close = text.indexOf(marker, idx + 2)
                if (close > idx + 2) {
                    flushText()
                    spans += MarkdownSpan.Bold(text.substring(idx + 2, close))
                    idx = close + 2
                    continue
                }
            }

            // Strikethrough ~~...~~
            if (idx + 1 < text.length && text[idx] == '~' && text[idx + 1] == '~') {
                val close = text.indexOf("~~", idx + 2)
                if (close > idx + 2) {
                    flushText()
                    spans += MarkdownSpan.Strikethrough(text.substring(idx + 2, close))
                    idx = close + 2
                    continue
                }
            }

            // Italic *...* or _..._
            if (text[idx] == '*' || text[idx] == '_') {
                val marker = text[idx]
                val close = text.indexOf(marker, idx + 1)
                if (close > idx + 1) {
                    flushText()
                    spans += MarkdownSpan.Italic(text.substring(idx + 1, close))
                    idx = close + 1
                    continue
                }
            }

            textBuffer.append(text[idx])
            idx++
        }

        flushText()
        return spans
    }

    private fun isHorizontalRule(trimmed: String): Boolean {
        if (trimmed.length < 3) return false
        val noSpaces = trimmed.replace(" ", "")
        return noSpaces.length >= 3 && (noSpaces.all { it == '-' } || noSpaces.all { it == '*' } || noSpaces.all { it == '_' })
    }

    private val HEADING_REGEX = Regex("^(#{1,6})\\s+(.+)$")
    private val BULLET_REGEX = Regex("^(\\s*)[-*+]\\s+(.+)$")
    private val ORDERED_REGEX = Regex("^(\\d+)\\.\\s+(.+)$")
}
