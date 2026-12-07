package com.nexcode.ide.feature.editor.execution

import android.webkit.MimeTypeMap
import android.webkit.WebResourceResponse
import com.nexcode.ide.core.model.OpenDocument
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream

/**
 * Prepares HTML previews using the active in-memory document content and resolves
 * relative local project resources safely within the active directory/workspace.
 */
object HtmlPreviewEngine {

    const val VIRTUAL_BASE_URL = "https://nexcode.local/"

    fun preparePreview(document: OpenDocument): ExecutionResult.PreviewHtml {
        val baseDir = resolveLocalParentDir(document.uri)
        return ExecutionResult.PreviewHtml(
            title = document.fileName,
            htmlContent = document.content,
            baseDirectoryPath = baseDir,
            statusBanner = "HTML Preview: opening document...",
        )
    }

    /**
     * Resolves relative asset requests from WebView (e.g. styles.css, app.js, images)
     * strictly inside [baseDirectoryPath], blocking directory traversal outside the project.
     * In-memory unsaved open tabs take precedence over stale copies on disk.
     */
    fun interceptProjectAsset(
        requestUrl: String,
        baseDirectoryPath: String?,
        openDocuments: List<OpenDocument>,
    ): WebResourceResponse? {
        if (!requestUrl.startsWith(VIRTUAL_BASE_URL)) return null
        val relativeRaw = requestUrl.removePrefix(VIRTUAL_BASE_URL)
            .substringBefore('?')
            .substringBefore('#')
            .trimStart('/')
        if (relativeRaw.isEmpty() || baseDirectoryPath.isNullOrBlank()) return null

        val baseDir = runCatching { File(baseDirectoryPath).canonicalFile }.getOrNull() ?: return null
        val targetFile = runCatching { File(baseDir, relativeRaw).canonicalFile }.getOrNull() ?: return null

        val basePath = baseDir.absolutePath
        val targetPath = targetFile.absolutePath
        val insideBase = targetPath == basePath || targetPath.startsWith("$basePath${File.separator}")
        if (!insideBase) return null

        val mimeType = resolveMimeType(targetFile.name)
        val openMatch = openDocuments.firstOrNull { doc ->
            runCatching { File(doc.uri).canonicalFile.absolutePath }.getOrNull() == targetPath
        }
        if (openMatch != null) {
            return WebResourceResponse(
                mimeType,
                "UTF-8",
                ByteArrayInputStream(openMatch.content.toByteArray(Charsets.UTF_8)),
            )
        }

        if (!targetFile.exists() || !targetFile.isFile || !targetFile.canRead()) {
            return null
        }

        return runCatching {
            WebResourceResponse(mimeType, if (mimeType.startsWith("text/")) "UTF-8" else null, FileInputStream(targetFile))
        }.getOrNull()
    }

    private fun resolveLocalParentDir(uriOrPath: String): String? {
        if (uriOrPath.startsWith("content://")) return null
        val file = File(uriOrPath)
        return file.parentFile?.absolutePath
    }

    private fun resolveMimeType(fileName: String): String {
        return when (fileName.substringAfterLast('.', "").lowercase()) {
            "html", "htm" -> "text/html"
            "css" -> "text/css"
            "js", "mjs" -> "application/javascript"
            "json" -> "application/json"
            "svg" -> "image/svg+xml"
            "png" -> "image/png"
            "jpg", "jpeg" -> "image/jpeg"
            "webp" -> "image/webp"
            "gif" -> "image/gif"
            else -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(
                fileName.substringAfterLast('.', "").lowercase(),
            ) ?: "application/octet-stream"
        }
    }
}
