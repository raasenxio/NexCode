package com.nexcode.ide.core.storage

import com.nexcode.ide.core.model.WorkspaceNode
import com.nexcode.ide.core.model.WorkspaceTreeItem

/**
 * Pure Kotlin helpers for validating file/folder names, sorting nodes, and flattening
 * the workspace directory tree for display.
 */
object WorkspaceFileValidator {

    private val forbiddenChars = charArrayOf('/', '\\', '\u0000', ':', '*', '?', '"', '<', '>', '|')

    fun validateEntryName(rawName: String): String? {
        val trimmed = rawName.trim()
        if (trimmed.isEmpty()) {
            return "Name cannot be empty."
        }
        if (trimmed == "." || trimmed == "..") {
            return "Name cannot be '.' or '..'."
        }
        if (trimmed.any { it in forbiddenChars }) {
            return "Name contains unsupported characters (/ \\ : * ? \" < > |)."
        }
        return null
    }

    fun hasNameCollision(
        siblings: List<WorkspaceNode>,
        candidateName: String,
        ignoringUri: String? = null,
    ): Boolean {
        val normalized = candidateName.trim().lowercase()
        return siblings.any { node ->
            node.uri != ignoringUri && node.name.lowercase() == normalized
        }
    }

    fun sortNodes(nodes: List<WorkspaceNode>): List<WorkspaceNode> {
        return nodes.sortedWith(
            compareByDescending<WorkspaceNode> { it.isDirectory }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.name },
        )
    }

    fun buildVisibleTree(
        rootNode: WorkspaceNode?,
        childrenByFolderUri: Map<String, List<WorkspaceNode>>,
        expandedFolderUris: Set<String>,
        loadingFolderUris: Set<String>,
    ): List<WorkspaceTreeItem> {
        if (rootNode == null) return emptyList()
        val result = mutableListOf<WorkspaceTreeItem>()

        fun appendChildren(parentUri: String) {
            val children = childrenByFolderUri[parentUri].orEmpty()
            for (child in children) {
                val isExpanded = child.isDirectory && child.uri in expandedFolderUris
                val isLoading = child.isDirectory && child.uri in loadingFolderUris
                val hasLoaded = child.isDirectory && childrenByFolderUri.containsKey(child.uri)
                result += WorkspaceTreeItem(
                    node = child,
                    isExpanded = isExpanded,
                    isLoading = isLoading,
                    hasChildrenLoaded = hasLoaded,
                )
                if (isExpanded) {
                    appendChildren(child.uri)
                }
            }
        }

        appendChildren(rootNode.uri)
        return result
    }

    fun buildCopyName(
        originalName: String,
        existingNames: Set<String>,
    ): String {
        val lowerExisting = existingNames.map { it.lowercase() }.toSet()
        if (originalName.lowercase() !in lowerExisting) return originalName

        val dotIndex = originalName.lastIndexOf('.')
        val (base, ext) = if (dotIndex > 0) {
            originalName.substring(0, dotIndex) to originalName.substring(dotIndex)
        } else {
            originalName to ""
        }

        var candidate = "${base}_copy$ext"
        var counter = 2
        while (candidate.lowercase() in lowerExisting) {
            candidate = "${base}_copy$counter$ext"
            counter++
        }
        return candidate
    }
}
