package com.nexcode.ide.feature.editor.execution

import com.nexcode.ide.core.model.SupportedLanguage

/**
 * Describes what NEXCODE RUN can perform for a given file extension.
 */
sealed interface ExecutionCapability {
    data object HtmlPreview : ExecutionCapability
    data object CssPreview : ExecutionCapability
    data object JavaScriptRuntime : ExecutionCapability
    data object JsonValidation : ExecutionCapability
    data object MarkdownPreview : ExecutionCapability
    data class ExternalRuntime(val language: SupportedLanguage) : ExecutionCapability
    data object Unsupported : ExecutionCapability
}

/**
 * Centralized file-type detection for NEXCODE RUN.
 */
object FileTypeDetector {

    fun detectExtension(fileName: String): String {
        return fileName.substringAfterLast('.', missingDelimiterValue = "").trim().lowercase()
    }

    fun detectCapability(fileName: String): ExecutionCapability {
        return when (detectExtension(fileName)) {
            "html", "htm" -> ExecutionCapability.HtmlPreview
            "css" -> ExecutionCapability.CssPreview
            "js", "mjs", "cjs" -> ExecutionCapability.JavaScriptRuntime
            "json" -> ExecutionCapability.JsonValidation
            "md", "markdown" -> ExecutionCapability.MarkdownPreview
            "py", "pyw" -> ExecutionCapability.ExternalRuntime(SupportedLanguage.PYTHON)
            "java" -> ExecutionCapability.ExternalRuntime(SupportedLanguage.JAVA)
            "kt", "kts" -> ExecutionCapability.ExternalRuntime(SupportedLanguage.KOTLIN)
            "c", "h" -> ExecutionCapability.ExternalRuntime(SupportedLanguage.C)
            "cpp", "cc", "cxx", "hpp", "hh" -> ExecutionCapability.ExternalRuntime(SupportedLanguage.CPP)
            else -> ExecutionCapability.Unsupported
        }
    }
}

sealed interface MarkdownSpan {
    data class Text(val text: String) : MarkdownSpan
    data class Bold(val text: String) : MarkdownSpan
    data class Italic(val text: String) : MarkdownSpan
    data class Strikethrough(val text: String) : MarkdownSpan
    data class InlineCode(val text: String) : MarkdownSpan
    data class Link(val label: String, val url: String) : MarkdownSpan
}

sealed interface MarkdownBlock {
    data class Heading(val level: Int, val spans: List<MarkdownSpan>) : MarkdownBlock
    data class Paragraph(val spans: List<MarkdownSpan>) : MarkdownBlock
    data class BulletItem(val indent: Int, val spans: List<MarkdownSpan>) : MarkdownBlock
    data class OrderedItem(val number: Int, val spans: List<MarkdownSpan>) : MarkdownBlock
    data class CodeBlock(val language: String?, val code: String) : MarkdownBlock
    data class Blockquote(val spans: List<MarkdownSpan>) : MarkdownBlock
    data object Divider : MarkdownBlock
}

/**
 * Unified result produced by NEXCODE RunManager.
 */
sealed interface ExecutionResult {
    data class PreviewHtml(
        val title: String,
        val htmlContent: String,
        val baseDirectoryPath: String?,
        val statusBanner: String,
    ) : ExecutionResult

    data class PreviewMarkdown(
        val title: String,
        val blocks: List<MarkdownBlock>,
        val statusBanner: String,
    ) : ExecutionResult

    data class ConsoleOutput(
        val title: String,
        val runtimeLabel: String,
        val stdout: List<String>,
        val stderr: List<String>,
        val returnValue: String? = null,
        val isSuccess: Boolean,
        val note: String? = null,
    ) : ExecutionResult

    data class ValidationSuccess(
        val title: String,
        val summary: String,
        val details: String,
    ) : ExecutionResult

    data class ValidationError(
        val title: String,
        val message: String,
        val line: Int?,
        val column: Int?,
    ) : ExecutionResult

    data class MissingPrerequisite(
        val title: String,
        val message: String,
    ) : ExecutionResult

    data class UnavailableRuntime(
        val title: String,
        val languageName: String,
        val message: String,
        val checkedDetails: String,
    ) : ExecutionResult

    data class UnsupportedFile(
        val title: String,
        val message: String,
    ) : ExecutionResult
}
