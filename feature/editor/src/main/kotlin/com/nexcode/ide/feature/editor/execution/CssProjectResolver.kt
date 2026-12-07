package com.nexcode.ide.feature.editor.execution

import com.nexcode.ide.core.model.OpenDocument
import java.io.File

/**
 * Resolves an associated HTML document inside the open workspace or directory so a CSS file
 * can be previewed accurately with live unsaved styles applied.
 */
object CssProjectResolver {

    fun resolveForCss(
        cssDocument: OpenDocument,
        openDocuments: List<OpenDocument>,
    ): ExecutionResult {
        val candidates = collectHtmlCandidates(cssDocument, openDocuments)
        if (candidates.isEmpty()) {
            return ExecutionResult.MissingPrerequisite(
                title = cssDocument.fileName,
                message = "No HTML document found for CSS preview.",
            )
        }

        val cssFileName = cssDocument.fileName
        val selected = candidates.firstOrNull { candidate ->
            candidate.html.contains(cssFileName, ignoreCase = true)
        } ?: candidates.firstOrNull { candidate ->
            candidate.fileName.equals("index.html", ignoreCase = true) ||
                candidate.fileName.equals("index.htm", ignoreCase = true)
        } ?: candidates.first()

        val styledHtml = injectLiveCss(
            html = selected.html,
            cssFileName = cssFileName,
            cssContent = cssDocument.content,
        )

        return ExecutionResult.PreviewHtml(
            title = "${cssDocument.fileName} -> ${selected.fileName}",
            htmlContent = styledHtml,
            baseDirectoryPath = selected.baseDirPath,
            statusBanner = "CSS Preview: applied to '${selected.fileName}'.",
        )
    }

    internal fun injectLiveCss(
        html: String,
        cssFileName: String,
        cssContent: String,
    ): String {
        val escapedName = Regex.escape(cssFileName)
        val linkRegex = Regex(
            pattern = "<link\\b[^>]*href\\s*=\\s*[\"'][^\"']*${escapedName}[^\"']*[\"'][^>]*>",
            options = setOf(RegexOption.IGNORE_CASE),
        )
        val cleanedHtml = linkRegex.replace(html, "")
        val styleBlock = "<style data-nexcode-live=\"true\">\n$cssContent\n</style>"

        val headCloseIdx = cleanedHtml.indexOf("</head>", ignoreCase = true)
        if (headCloseIdx >= 0) {
            return buildString {
                append(cleanedHtml, 0, headCloseIdx)
                append(styleBlock)
                append('\n')
                append(cleanedHtml, headCloseIdx, cleanedHtml.length)
            }
        }
        return "$styleBlock\n$cleanedHtml"
    }

    private data class HtmlCandidate(
        val fileName: String,
        val path: String,
        val baseDirPath: String?,
        val html: String,
    )

    private fun collectHtmlCandidates(
        cssDocument: OpenDocument,
        openDocuments: List<OpenDocument>,
    ): List<HtmlCandidate> {
        val seenPaths = linkedSetOf<String>()
        val results = mutableListOf<HtmlCandidate>()

        fun addCandidate(name: String, path: String, baseDir: String?, html: String) {
            val normalizedPath = runCatching { File(path).canonicalPath }.getOrDefault(path)
            if (seenPaths.add(normalizedPath)) {
                results += HtmlCandidate(name, normalizedPath, baseDir, html)
            }
        }

        val cssParent = if (!cssDocument.uri.startsWith("content://")) {
            File(cssDocument.uri).parentFile
        } else {
            null
        }

        // 1. Check same folder first
        if (cssParent != null && cssParent.exists() && cssParent.isDirectory) {
            cssParent.listFiles().orEmpty()
                .filter { it.isFile && isHtmlFile(it.name) && it.canRead() }
                .sortedBy { it.name.lowercase() }
                .forEach { file ->
                    val content = findOpenContent(file, openDocuments) ?: runCatching {
                        file.readText(Charsets.UTF_8)
                    }.getOrNull()
                    if (content != null) {
                        addCandidate(file.name, file.absolutePath, file.parentFile?.absolutePath, content)
                    }
                }
        }

        // 2. Check open HTML tabs in editor
        openDocuments
            .filter { isHtmlFile(it.fileName) }
            .forEach { doc ->
                val baseDir = if (!doc.uri.startsWith("content://")) File(doc.uri).parentFile?.absolutePath else null
                addCandidate(doc.fileName, doc.uri, baseDir, doc.content)
            }

        // 3. Scan workspace root (bounded BFS)
        val workspaceRootPath = cssDocument.workspaceRootUri
        if (!workspaceRootPath.isNullOrBlank() && !workspaceRootPath.startsWith("content://")) {
            val rootDir = File(workspaceRootPath)
            if (rootDir.exists() && rootDir.isDirectory) {
                scanDirectoryForHtml(rootDir, maxFilesToVisit = 250).forEach { file ->
                    val content = findOpenContent(file, openDocuments) ?: runCatching {
                        file.readText(Charsets.UTF_8)
                    }.getOrNull()
                    if (content != null) {
                        addCandidate(file.name, file.absolutePath, file.parentFile?.absolutePath, content)
                    }
                }
            }
        }

        return results
    }

    private fun scanDirectoryForHtml(rootDir: File, maxFilesToVisit: Int): List<File> {
        val found = mutableListOf<File>()
        val queue = ArrayDeque<File>()
        queue += rootDir
        var visited = 0
        val skippedDirs = setOf(".git", "build", "node_modules", ".gradle", ".idea")

        while (queue.isNotEmpty() && visited < maxFilesToVisit) {
            val dir = queue.removeFirst()
            val children = dir.listFiles() ?: continue
            for (child in children) {
                if (visited >= maxFilesToVisit) break
                visited++
                if (child.isDirectory) {
                    if (child.name !in skippedDirs) {
                        queue += child
                    }
                } else if (child.isFile && isHtmlFile(child.name) && child.canRead()) {
                    found += child
                }
            }
        }
        return found.sortedBy { it.name.lowercase() }
    }

    private fun findOpenContent(file: File, openDocuments: List<OpenDocument>): String? {
        val targetPath = runCatching { file.canonicalPath }.getOrDefault(file.absolutePath)
        return openDocuments.firstOrNull { doc ->
            runCatching { File(doc.uri).canonicalPath }.getOrDefault(doc.uri) == targetPath
        }?.content
    }

    private fun isHtmlFile(name: String): Boolean {
        val ext = FileTypeDetector.detectExtension(name)
        return ext == "html" || ext == "htm"
    }
}
