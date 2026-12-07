package com.nexcode.ide.feature.editor.search

import com.google.re2j.Pattern
import com.google.re2j.PatternSyntaxException
import com.nexcode.ide.core.model.WorkspaceNode
import com.nexcode.ide.core.storage.StorageOperationResult
import com.nexcode.ide.core.storage.WorkspaceStorageRepository
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.io.IOException
import java.security.MessageDigest

internal data class WorkspaceSearchRequest(
    val root: String,
    val query: String,
    val options: SearchOptions,
    val include: String = "",
    val exclude: String = "",
)

internal data class WorkspaceHit(val match: SearchMatch, val line: Int, val snippet: String)

internal data class WorkspaceMatchGroup(
    val node: WorkspaceNode,
    val path: String,
    val digest: String,
    val hits: List<WorkspaceHit>,
)

internal data class WorkspaceSearchSummary(
    val groups: List<WorkspaceMatchGroup> = emptyList(),
    val searched: Int = 0,
    val skipped: Int = 0,
    val limited: Boolean = false,
    val issues: List<String> = emptyList(),
    val error: String? = null,
) {
    val matches: Int get() = groups.sumOf { it.hits.size }
}

internal data class ReplacementPreview(
    val file: WorkspaceMatchGroup,
    val changes: List<ReplacementPreviewLine>,
)

internal data class ReplacementPreviewLine(
    val index: Int,
    val hit: WorkspaceHit,
    val before: String,
    val replacement: String,
)

internal class WorkspaceSearch(private val storage: WorkspaceStorageRepository) {
    suspend fun search(
        request: WorkspaceSearchRequest,
        buffers: Map<String, String>,
        progress: (Int) -> Unit = {},
    ): WorkspaceSearchSummary {
        val root = workspaceRoot(request.root)
            ?: return WorkspaceSearchSummary(error = "The workspace location is unavailable.")
        val (compiled, filters) = try {
            SearchEngine.compile(request.query, request.options) to PathFilters(request.include, request.exclude)
        } catch (error: PatternSyntaxException) {
            return WorkspaceSearchSummary(error = "Invalid regular expression: ${error.description}.")
        } catch (error: IllegalArgumentException) {
            return WorkspaceSearchSummary(error = error.message ?: "Invalid search or filters.")
        }
        if (request.query.isEmpty()) return WorkspaceSearchSummary()

        val groups = mutableListOf<WorkspaceMatchGroup>()
        val issues = mutableListOf<String>()
        val directories = ArrayDeque<WorkspaceNode>()
        directories.add(WorkspaceNode(root.path, null, root.name, isDirectory = true))
        val visited = mutableSetOf<String>()
        var searched = 0
        var skipped = 0
        var entries = 0
        var found = 0
        var limited = false

        fun skip(path: String, reason: String) {
            skipped++
            if (issues.size < 12) issues += "$path: $reason"
        }

        scan@ while (directories.isNotEmpty()) {
            currentCoroutineContext().ensureActive()
            val directory = directories.removeLast()
            if (!isInside(root, directory.uri, allowRoot = true) || !visited.add(directory.uri)) continue

            val children = when (val listing = storage.listChildren(directory.uri, directory.depth + 1)) {
                is StorageOperationResult.Success -> listing.data
                is StorageOperationResult.Failure -> {
                    if (directory.uri == root.path) return WorkspaceSearchSummary(error = listing.message)
                    skip(directory.name, listing.message)
                    continue
                }
            }
            for (node in children) {
                currentCoroutineContext().ensureActive()
                if (++entries > MAX_ENTRIES) {
                    limited = true
                    break@scan
                }
                if (!isInside(root, node.uri)) {
                    skip(node.name, "outside the workspace or a linked path")
                    continue
                }
                val path = File(node.uri).relativeTo(root).invariantSeparatorsPath
                if (filters.excluded(path)) continue
                if (node.isDirectory) {
                    if (node.name.lowercase() in IGNORED_DIRECTORIES) continue
                    directories.add(node)
                    continue
                }
                if (!filters.included(path)) continue
                val buffer = buffers[node.uri]
                if (!node.fileType.isEditableText || (buffer == null && node.sizeBytes > SearchEngine.MAX_TEXT_LENGTH)) {
                    skip(path, "binary file or file exceeds the search size limit")
                    continue
                }

                val source = when (val read = readSource(root.path, node, buffer)) {
                    is StorageOperationResult.Success -> read.data
                    is StorageOperationResult.Failure -> {
                        skip(path, read.message)
                        continue
                    }
                }
                searched++
                if (searched % 8 == 0) progress(searched)
                val result = SearchEngine.find(
                    source, request.query, request.options, MAX_RESULTS - found, compiledPattern = compiled,
                )
                if (result.error != null) {
                    skip(path, result.error)
                    continue
                }
                if (result.matches.isNotEmpty()) {
                    groups += WorkspaceMatchGroup(node, path, searchDigest(source), formatHits(source, result.matches))
                    found += result.matches.size
                }
                if (result.limited || found >= MAX_RESULTS) {
                    limited = true
                    break@scan
                }
            }
        }
        return WorkspaceSearchSummary(groups.sortedBy { it.path }, searched, skipped, limited, issues)
    }

    suspend fun readSource(rootPath: String, node: WorkspaceNode, buffer: String?): StorageOperationResult<String> {
        val root = workspaceRoot(rootPath)
        if (root == null || !isInside(root, node.uri)) {
            return StorageOperationResult.Failure("File is outside the workspace or its path changed.")
        }
        if (buffer != null) return StorageOperationResult.Success(buffer)
        return storage.readTextFile(node.uri)
    }

    suspend fun prepare(
        request: WorkspaceSearchRequest,
        file: WorkspaceMatchGroup,
        source: String,
        replacement: String,
        selected: Set<Int>,
    ): StorageOperationResult<List<SearchMatch>> {
        if (searchDigest(source) != file.digest) {
            return StorageOperationResult.Failure("File changed after the search. Search again.")
        }
        val found = SearchEngine.find(source, request.query, request.options, MAX_RESULTS, replacement)
        if (found.error != null) return StorageOperationResult.Failure(found.error)
        val matches = selected.sorted().map { index ->
            val expected = file.hits[index].match
            val actual = found.matches.getOrNull(index)
            if (actual == null || actual.start != expected.start || actual.end != expected.end) {
                return StorageOperationResult.Failure("Match locations changed. Search again.")
            }
            actual
        }
        return StorageOperationResult.Success(matches)
    }

    private fun formatHits(text: String, matches: List<SearchMatch>): List<WorkspaceHit> {
        var lineStart = 0
        var lineEnd = text.indexOf('\n').takeIf { it >= 0 } ?: text.length
        var line = 1
        return matches.map { match ->
            while (match.start > lineEnd) {
                lineStart = lineEnd + 1
                lineEnd = text.indexOf('\n', lineStart).takeIf { it >= 0 } ?: text.length
                line++
            }
            val previewStart = maxOf(lineStart, match.start - 45)
            val previewEnd = minOf(lineEnd, previewStart + 140)
            val prefix = if (previewStart > lineStart) "…" else ""
            val suffix = if (previewEnd < lineEnd) "…" else ""
            WorkspaceHit(match, line, prefix + text.substring(previewStart, previewEnd).trimEnd('\r') + suffix)
        }
    }

    internal companion object {
        const val MAX_RESULTS = 1_500
        private const val MAX_ENTRIES = 8_000
        private val IGNORED_DIRECTORIES = setOf(".git", ".gradle", "build", "node_modules")

        private fun workspaceRoot(path: String): File? {
            val file = File(path)
            if (!file.isAbsolute) return null
            val absolute = file.toPath().normalize().toFile()
            return try {
                absolute.takeIf { it.canonicalFile == it }
            } catch (_: IOException) {
                null
            }
        }

        fun contains(root: String, path: String): Boolean =
            workspaceRoot(root)?.let { isInside(it, path) } == true

        private fun isInside(root: File, path: String, allowRoot: Boolean = false): Boolean {
            val file = File(path)
            if (!file.isAbsolute) return false
            val absolute = file.toPath().normalize().toFile()
            if (!absolute.toPath().startsWith(root.toPath()) || (!allowRoot && absolute == root)) return false
            return try {
                absolute == absolute.canonicalFile
            } catch (_: IOException) {
                false
            }
        }
    }
}

internal fun searchDigest(text: String): String =
    MessageDigest.getInstance("SHA-256")
        .digest(text.toByteArray(Charsets.UTF_8))
        .joinToString("") { byte -> "%02x".format(byte) }

private class PathFilters(include: String, exclude: String) {
    private val includes = patterns(include)
    private val excludes = patterns(exclude)

    fun included(path: String): Boolean = includes.isEmpty() || includes.any { it.matches(path) }
    fun excluded(path: String): Boolean = excludes.any { it.matches(path) }

    private fun patterns(input: String): List<Pattern> {
        require(input.length <= 512) { "Filters are limited to 512 characters." }
        return input.split(',', ';').map(String::trim).filter(String::isNotEmpty).map { raw ->
            val glob = raw.replace('\\', '/').removePrefix("./")
            val regex = buildString {
                if ('/' !in glob) append("(?:.*/)?")
                var index = 0
                while (index < glob.length) {
                    when {
                        glob.startsWith("**/", index) -> {
                            append("(?:.*/)?")
                            index += 3
                        }
                        glob.startsWith("**", index) -> {
                            append(".*")
                            index += 2
                        }
                        else -> when (val char = glob[index++]) {
                            '*' -> append("[^/]*")
                            '?' -> append("[^/]")
                            else -> append(Pattern.quote(char.toString()))
                        }
                    }
                }
            }
            Pattern.compile(regex)
        }
    }

    private fun Pattern.matches(path: String): Boolean = matcher(path).matches()
}
