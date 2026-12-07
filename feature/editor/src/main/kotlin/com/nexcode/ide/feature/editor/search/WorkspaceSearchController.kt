package com.nexcode.ide.feature.editor.search

import com.nexcode.ide.core.storage.StorageOperationResult
import com.nexcode.ide.feature.editor.EditorViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class StageResult(val changed: Boolean, val issue: String? = null)
internal data class StagedReplacement(val files: List<String>, val matches: Int, val issues: List<String>)

internal enum class SearchOperation {
    SEARCH, PREVIEW, APPLY,
}

internal data class WorkspaceSearchUiState(
    val operation: SearchOperation? = null,
    val request: WorkspaceSearchRequest? = null,
    val results: WorkspaceSearchSummary? = null,
    val preview: List<ReplacementPreview>? = null,
    val selected: Map<String, Set<Int>> = emptyMap(),
    val replacement: String = "",
    val issues: List<String> = emptyList(),
    val staged: StagedReplacement? = null,
    val progress: Int = 0,
    val cancelled: Boolean = false,
)

internal class WorkspaceSearchController(
    private val editor: EditorViewModel,
    private val scope: CoroutineScope,
    private val worker: CoroutineDispatcher = Dispatchers.Default,
) {
    private val search = editor.workspaceSearch
    private val _state = MutableStateFlow(WorkspaceSearchUiState())
    val state = _state.asStateFlow()
    private var job: Job? = null

    fun invalidate() {
        if (_state.value.operation == SearchOperation.APPLY) return
        job?.cancel()
        _state.value = WorkspaceSearchUiState()
    }

    fun clearPreview() {
        if (_state.value.operation == SearchOperation.APPLY) return
        if (_state.value.operation == SearchOperation.PREVIEW) job?.cancel()
        _state.update { it.copy(
            operation = if (it.operation == SearchOperation.PREVIEW) null else it.operation,
            preview = null, selected = emptyMap(), staged = null, issues = emptyList(),
        ) }
    }

    fun cancel() {
        if (_state.value.operation != SearchOperation.SEARCH) return
        invalidate()
        _state.update { it.copy(cancelled = true) }
    }

    fun submit(request: WorkspaceSearchRequest) {
        if (request.query.isEmpty() || _state.value.operation == SearchOperation.APPLY) return
        invalidate()
        val buffers = editor.uiState.value.openDocuments.associate { it.uri to it.content }
        _state.value = WorkspaceSearchUiState(operation = SearchOperation.SEARCH, request = request)
        job = scope.launch {
            val result = withContext(worker) {
                search.search(request, buffers) { count -> _state.update { it.copy(progress = count) } }
            }
            _state.update { it.copy(operation = null, results = result) }
        }
    }

    fun preview(replacement: String) {
        val current = _state.value
        val request = current.request ?: return
        val results = current.results ?: return
        if (results.groups.isEmpty() || current.operation != null) return
        _state.update { it.copy(operation = SearchOperation.PREVIEW, preview = null, staged = null) }
        job = scope.launch {
            val (previews, issues) = withContext(worker) {
                val items = mutableListOf<ReplacementPreview>()
                val errors = mutableListOf<String>()
                for (file in results.groups) {
                    currentCoroutineContext().ensureActive()
                    val buffer = editor.uiState.value.openDocuments.firstOrNull { it.uri == file.node.uri }
                    val source = when (val loaded = search.readSource(request.root, file.node, buffer?.content)) {
                        is StorageOperationResult.Success -> loaded.data
                        is StorageOperationResult.Failure -> {
                            errors += "${file.path}: ${loaded.message}"
                            continue
                        }
                    }
                    val selected = file.hits.indices.toSet()
                    when (val result = search.prepare(request, file, source, replacement, selected)) {
                        is StorageOperationResult.Success -> {
                            val changes = result.data.mapIndexedNotNull { index, match ->
                                val inserted = requireNotNull(match.replacement)
                                val removed = source.substring(match.start, match.end)
                                if (removed == inserted) null else ReplacementPreviewLine(
                                    index = index,
                                    hit = file.hits[index],
                                    before = abbreviate(removed),
                                    replacement = abbreviate(inserted),
                                )
                            }
                            if (changes.isNotEmpty()) items += ReplacementPreview(file, changes)
                        }
                        is StorageOperationResult.Failure -> errors += "${file.path}: ${result.message}"
                    }
                }
                items.toList() to errors.toList()
            }
            _state.update { it.copy(
                operation = null,
                preview = previews,
                selected = previews.associate { group ->
                    group.file.node.uri to group.changes.map { it.index }.toSet()
                },
                replacement = replacement,
                issues = issues,
            ) }
        }
    }

    fun select(uri: String, indices: Set<Int>, checked: Boolean) {
        if (_state.value.operation != null) return
        _state.update { current ->
            val selected = current.selected[uri].orEmpty()
            val updated = if (checked) selected + indices else selected - indices
            current.copy(selected = current.selected + (uri to updated))
        }
    }

    fun apply() {
        val snapshot = _state.value
        val request = snapshot.request ?: return
        val preview = snapshot.preview ?: return
        if (snapshot.operation != null || snapshot.selected.values.none { it.isNotEmpty() }) return
        _state.update { it.copy(operation = SearchOperation.APPLY) }
        job = scope.launch {
            val changedFiles = mutableListOf<String>()
            val issues = snapshot.issues.toMutableList()
            var matches = 0
            var loadedCharacters = 0L
            for (group in preview) {
                currentCoroutineContext().ensureActive()
                val file = group.file
                val selected = snapshot.selected[file.node.uri].orEmpty()
                if (selected.isEmpty()) continue
                val buffer = editor.uiState.value.openDocuments.firstOrNull { it.uri == file.node.uri }
                val candidate = withContext(worker) {
                    prepareBuffer(request, file, buffer?.content, snapshot.replacement, selected)
                }
                val prepared = when (candidate) {
                    is StorageOperationResult.Success -> candidate.data
                    is StorageOperationResult.Failure -> {
                        issues += "${file.path}: ${candidate.message}"
                        continue
                    }
                }
                val newCharacters = prepared.updated.length.toLong() + if (buffer == null) prepared.source.length else 0
                if (loadedCharacters + newCharacters > MAX_NEW_BUFFER_CHARACTERS ||
                    (buffer == null && editor.uiState.value.openDocuments.size >= MAX_OPEN_DOCUMENTS)
                ) {
                    issues += "${file.path}: open buffer limit reached. Save and close tabs before retrying."
                    continue
                }
                val result = editor.stageWorkspaceReplacement(
                    file.node, request.root, buffer?.id, prepared.source, prepared.updated, prepared.cursor,
                )
                if (result.changed) {
                    changedFiles += file.path
                    matches += selected.size
                    loadedCharacters += newCharacters
                }
                result.issue?.let { issues += "${file.path}: $it" }
            }
            _state.update { it.copy(
                operation = null,
                results = null,
                preview = null,
                selected = emptyMap(),
                staged = StagedReplacement(changedFiles, matches, issues),
                issues = emptyList(),
            ) }
        }
    }

    private data class PreparedBuffer(val source: String, val updated: String, val cursor: Int)

    private suspend fun prepareBuffer(
        request: WorkspaceSearchRequest,
        file: WorkspaceMatchGroup,
        buffer: String?,
        replacement: String,
        selected: Set<Int>,
    ): StorageOperationResult<PreparedBuffer> {
        val source = when (val loaded = search.readSource(request.root, file.node, buffer)) {
            is StorageOperationResult.Success -> loaded.data
            is StorageOperationResult.Failure -> return loaded
        }
        val edits = when (val prepared = search.prepare(request, file, source, replacement, selected)) {
            is StorageOperationResult.Success -> prepared.data
            is StorageOperationResult.Failure -> return prepared
        }
        return try {
            StorageOperationResult.Success(
                PreparedBuffer(source, SearchEngine.apply(source, edits), edits.first().start),
            )
        } catch (error: IllegalArgumentException) {
            StorageOperationResult.Failure(error.message ?: "Replacement failed.")
        }
    }

    private fun abbreviate(value: String): String =
        if (value.length > 160) value.take(160) + "…" else value

    private companion object {
        const val MAX_NEW_BUFFER_CHARACTERS = 4L * 1024 * 1024
        const val MAX_OPEN_DOCUMENTS = 80
    }
}
