package com.nexcode.ide.feature.editor.execution

/**
 * Strict RFC 8259 JSON syntax validator with exact 1-based line and column tracking.
 */
object JsonValidator {

    fun validate(fileName: String, content: String): ExecutionResult {
        if (content.isBlank()) {
            return ExecutionResult.ValidationError(
                title = fileName,
                message = "Invalid JSON syntax: document is empty.",
                line = 1,
                column = 1,
            )
        }

        val parser = StrictJsonParser(content)
        return try {
            val summary = parser.parseRoot()
            ExecutionResult.ValidationSuccess(
                title = fileName,
                summary = "Valid JSON syntax.",
                details = summary,
            )
        } catch (ex: JsonSyntaxException) {
            ExecutionResult.ValidationError(
                title = fileName,
                message = "Invalid JSON syntax: ${ex.detail}",
                line = ex.line,
                column = ex.column,
            )
        }
    }

    private class JsonSyntaxException(
        val detail: String,
        val line: Int,
        val column: Int,
    ) : RuntimeException(detail)

    private class StrictJsonParser(private val input: String) {
        private var pos = 0
        private var line = 1
        private var col = 1

        fun parseRoot(): String {
            skipWhitespace()
            if (isAtEnd()) {
                fail("Unexpected end of JSON input")
            }
            val rootKind = parseValue()
            skipWhitespace()
            if (!isAtEnd()) {
                fail("Unexpected trailing character '${peek()}'")
            }
            return rootKind
        }

        private fun parseValue(): String {
            skipWhitespace()
            if (isAtEnd()) fail("Expected JSON value")
            return when (val ch = peek()) {
                '{' -> parseObject()
                '[' -> parseArray()
                '"' -> {
                    parseString()
                    "Root type: String"
                }
                't' -> {
                    expectLiteral("true")
                    "Root type: Boolean (true)"
                }
                'f' -> {
                    expectLiteral("false")
                    "Root type: Boolean (false)"
                }
                'n' -> {
                    expectLiteral("null")
                    "Root type: Null"
                }
                '-', in '0'..'9' -> {
                    parseNumber()
                    "Root type: Number"
                }
                else -> fail("Unexpected token '$ch'")
            }
        }

        private fun parseObject(): String {
            advance() // '{'
            skipWhitespace()
            if (isAtEnd()) fail("Unterminated object '{'")
            if (peek() == '}') {
                advance()
                return "Root type: Object (0 keys)"
            }

            var keyCount = 0
            while (true) {
                skipWhitespace()
                if (isAtEnd() || peek() != '"') {
                    fail("Expected string property name in object")
                }
                parseString()
                keyCount++
                skipWhitespace()
                if (isAtEnd() || peek() != ':') {
                    fail("Expected ':' after property name")
                }
                advance() // ':'
                parseValue()
                skipWhitespace()
                if (isAtEnd()) fail("Unterminated object, expected ',' or '}'")
                when (peek()) {
                    ',' -> {
                        advance()
                        skipWhitespace()
                        if (!isAtEnd() && peek() == '}') {
                            fail("Trailing comma is not allowed in JSON object")
                        }
                    }
                    '}' -> {
                        advance()
                        return "Root type: Object ($keyCount ${if (keyCount == 1) "key" else "keys"})"
                    }
                    else -> fail("Expected ',' or '}' in object, found '${peek()}'")
                }
            }
        }

        private fun parseArray(): String {
            advance() // '['
            skipWhitespace()
            if (isAtEnd()) fail("Unterminated array '['")
            if (peek() == ']') {
                advance()
                return "Root type: Array (0 items)"
            }

            var itemCount = 0
            while (true) {
                parseValue()
                itemCount++
                skipWhitespace()
                if (isAtEnd()) fail("Unterminated array, expected ',' or ']'")
                when (peek()) {
                    ',' -> {
                        advance()
                        skipWhitespace()
                        if (!isAtEnd() && peek() == ']') {
                            fail("Trailing comma is not allowed in JSON array")
                        }
                    }
                    ']' -> {
                        advance()
                        return "Root type: Array ($itemCount ${if (itemCount == 1) "item" else "items"})"
                    }
                    else -> fail("Expected ',' or ']' in array, found '${peek()}'")
                }
            }
        }

        private fun parseString() {
            advance() // opening '"'
            while (!isAtEnd()) {
                val ch = peek()
                if (ch == '"') {
                    advance()
                    return
                }
                if (ch.code < 0x20) {
                    fail("Unescaped control character in string")
                }
                if (ch == '\\') {
                    advance()
                    if (isAtEnd()) fail("Unterminated escape sequence in string")
                    when (val esc = peek()) {
                        '"', '\\', '/', 'b', 'f', 'n', 'r', 't' -> advance()
                        'u' -> {
                            advance()
                            repeat(4) {
                                if (isAtEnd() || !isHexDigit(peek())) {
                                    fail("Invalid Unicode escape sequence \\uXXXX")
                                }
                                advance()
                            }
                        }
                        else -> fail("Invalid escape character '\\$esc'")
                    }
                } else {
                    advance()
                }
            }
            fail("Unterminated string literal")
        }

        private fun parseNumber() {
            if (peek() == '-') {
                advance()
                if (isAtEnd()) fail("Expected digit after '-'")
            }
            if (peek() == '0') {
                advance()
                if (!isAtEnd() && peek() in '0'..'9') {
                    fail("Leading zeros are not allowed in JSON numbers")
                }
            } else if (peek() in '1'..'9') {
                while (!isAtEnd() && peek() in '0'..'9') advance()
            } else {
                fail("Invalid number format")
            }

            if (!isAtEnd() && peek() == '.') {
                advance()
                if (isAtEnd() || peek() !in '0'..'9') {
                    fail("Expected digit after decimal point")
                }
                while (!isAtEnd() && peek() in '0'..'9') advance()
            }

            if (!isAtEnd() && (peek() == 'e' || peek() == 'E')) {
                advance()
                if (!isAtEnd() && (peek() == '+' || peek() == '-')) {
                    advance()
                }
                if (isAtEnd() || peek() !in '0'..'9') {
                    fail("Expected digit in number exponent")
                }
                while (!isAtEnd() && peek() in '0'..'9') advance()
            }
        }

        private fun expectLiteral(expected: String) {
            for (ch in expected) {
                if (isAtEnd() || peek() != ch) {
                    fail("Invalid literal, expected '$expected'")
                }
                advance()
            }
        }

        private fun skipWhitespace() {
            while (!isAtEnd()) {
                when (peek()) {
                    ' ', '\t', '\r', '\n' -> advance()
                    else -> return
                }
            }
        }

        private fun isHexDigit(ch: Char): Boolean {
            return ch in '0'..'9' || ch in 'a'..'f' || ch in 'A'..'F'
        }

        private fun isAtEnd(): Boolean = pos >= input.length

        private fun peek(): Char = input[pos]

        private fun advance(): Char {
            val ch = input[pos++]
            if (ch == '\n') {
                line++
                col = 1
            } else {
                col++
            }
            return ch
        }

        private fun fail(message: String): Nothing {
            throw JsonSyntaxException(message, line, col)
        }
    }
}
