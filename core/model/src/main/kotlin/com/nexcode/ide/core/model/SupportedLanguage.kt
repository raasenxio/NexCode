package com.nexcode.ide.core.model

/**
 * Languages supported by the NEXCODE editing & syntax highlighting architecture.
 */
enum class SupportedLanguage(
    val displayName: String,
    val extensions: List<String>,
) {
    HTML("HTML", listOf("html", "htm")),
    CSS("CSS", listOf("css")),
    JAVASCRIPT("JavaScript", listOf("js", "mjs", "cjs")),
    TYPESCRIPT("TypeScript", listOf("ts", "tsx")),
    PYTHON("Python", listOf("py")),
    JAVA("Java", listOf("java")),
    KOTLIN("Kotlin", listOf("kt", "kts")),
    C("C", listOf("c", "h")),
    CPP("C++", listOf("cpp", "cc", "cxx", "hpp")),
    JSON("JSON", listOf("json")),
    XML("XML", listOf("xml")),
    MARKDOWN("Markdown", listOf("md", "markdown")),
    SQL("SQL", listOf("sql")),
    YAML("YAML", listOf("yml", "yaml")),
    PLAIN_TEXT("Plain Text", listOf("txt", "log", "conf", "cfg")),
    ;

    companion object {
        fun fromExtension(extension: String): SupportedLanguage {
            val normalized = extension.trimStart('.').lowercase()
            return entries.firstOrNull { normalized in it.extensions } ?: PLAIN_TEXT
        }
    }
}
