package com.nexcode.ide.feature.editor

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.nexcode.ide.core.common.NexcodeDispatchers
import com.nexcode.ide.core.model.ActiveDocumentSummary
import com.nexcode.ide.core.model.OpenDocument
import com.nexcode.ide.core.model.SupportedLanguage
import com.nexcode.ide.core.model.WorkspaceNode
import com.nexcode.ide.core.storage.DocumentRecoveryStore
import com.nexcode.ide.core.storage.DocumentSnapshot
import com.nexcode.ide.core.storage.FileDocumentRecoveryRepository
import com.nexcode.ide.core.storage.LocalFileWorkspaceStorageRepository
import com.nexcode.ide.core.storage.NoOpDocumentRecoveryStore
import com.nexcode.ide.core.storage.StorageOperationResult
import com.nexcode.ide.core.storage.WorkspaceFileValidator
import com.nexcode.ide.core.storage.WorkspaceStorageRepository
import com.nexcode.ide.feature.editor.editing.EditorIndentHelper
import com.nexcode.ide.feature.editor.search.SearchEngine
import com.nexcode.ide.feature.editor.search.SearchMatch
import com.nexcode.ide.feature.editor.search.SearchOptions
import com.nexcode.ide.feature.editor.search.StageResult
import com.nexcode.ide.feature.editor.search.WorkspaceHit
import com.nexcode.ide.feature.editor.search.WorkspaceMatchGroup
import com.nexcode.ide.feature.editor.search.WorkspaceSearch
import com.nexcode.ide.feature.editor.search.searchDigest
import com.nexcode.ide.feature.editor.execution.ExecutionResult
import com.nexcode.ide.feature.editor.execution.RunManager
import com.nexcode.ide.feature.editor.execution.RuntimeRegistry
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import kotlin.time.Duration.Companion.milliseconds

data class FindInFileState(
    val isVisible: Boolean = false,
    val query: String = "",
    val options: SearchOptions = SearchOptions(),
    val replacement: String = "",
    val showReplacement: Boolean = false,
    val matches: List<SearchMatch> = emptyList(),
    val activeMatchIndex: Int = -1,
    val searching: Boolean = false,
    val replacing: Boolean = false,
    val limited: Boolean = false,
    val error: String? = null,
    val notice: String? = null,
)

private data class LocalSearchInput(
    val documentId: String,
    val content: String,
    val query: String,
    val options: SearchOptions,
)

data class BatchCloseRequest(
    val title: String,
    val message: String,
    val dirtyDocuments: List<OpenDocument>,
    val targetDocIds: Set<String>,
)

data class PendingSaveAsRequest(
    val sourceDocId: String,
    val sourceFileName: String,
    val targetDirectoryPath: String,
    val targetFileName: String,
    val targetPath: String,
    val workspaceRootUri: String? = null,
)

data class DocumentValidation(val document: OpenDocument, val result: ExecutionResult)

data class EditorUiState(
    val openDocuments: List<OpenDocument> = emptyList(),
    val activeDocumentId: String? = null,
    val activeDocumentSummary: ActiveDocumentSummary = ActiveDocumentSummary(),
    val supportedLanguages: List<SupportedLanguage> = SupportedLanguage.entries,
    val isLoadingDocument: Boolean = false,
    val pendingCloseDocument: OpenDocument? = null,
    val pendingBatchClose: BatchCloseRequest? = null,
    val isClosingDocuments: Boolean = false,
    val pendingSaveAsOverwrite: PendingSaveAsRequest? = null,
    val pendingRecoveryDocuments: List<OpenDocument> = emptyList(),
    val isDiscardingRecovery: Boolean = false,
    val recoveryError: String? = null,
    val findState: FindInFileState = FindInFileState(),
    val isRunning: Boolean = false,
    val runResult: ExecutionResult? = null,
    val isRunPanelMaximized: Boolean = false,
    val errorMessage: String? = null,
    val statusNotice: String? = null,
    val lastValidation: DocumentValidation? = null,
) {
    val activeDocument: OpenDocument?
        get() = openDocuments.firstOrNull { it.id == activeDocumentId }

    val openTabCount: Int
        get() = openDocuments.size

    val recoveredTabCount: Int
        get() = openDocuments.count { it.isRecovered }
}

private data class DocumentUndoHistory(
    val undoStack: ArrayDeque<String> = ArrayDeque(),
    val redoStack: ArrayDeque<String> = ArrayDeque(),
)

class EditorViewModel(
    private val repository: WorkspaceStorageRepository,
    private val runManager: RunManager = RunManager(
        runtimeRegistry = RuntimeRegistry(null),
        javaScriptExecutor = null,
    ),
    private val recoveryStore: DocumentRecoveryStore = NoOpDocumentRecoveryStore,
    private val autosaveDebounceMs: Long = DEFAULT_AUTOSAVE_DEBOUNCE_MS,
    private val snapshotMutex: Mutex = Mutex(),
    private val searchDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {

    private val _uiState = MutableStateFlow(EditorUiState())
    val uiState: StateFlow<EditorUiState> = _uiState.asStateFlow()

    private val histories = mutableMapOf<String, DocumentUndoHistory>()
    private val autosaveJobs = mutableMapOf<String, Job>()
    private val persistedSnapshots = mutableMapOf<String, DocumentSnapshot>()

    internal val workspaceSearch = WorkspaceSearch(repository)
    private val recoveryLoadJob = loadRecoverySnapshots()

    fun openDocument(
        node: WorkspaceNode,
        workspaceRootUri: String? = null,
        onOpened: (OpenDocument) -> Unit = {},
    ) {
        if (node.isDirectory) return
        val existing = _uiState.value.openDocuments.firstOrNull { it.uri == node.uri }
        if (existing != null) {
            selectTab(existing.id)
            onOpened(existing)
            return
        }

        if (!node.fileType.isEditableText) {
            _uiState.update {
                it.copy(errorMessage = "'${node.name}' is a ${node.fileType.badge} file and cannot be edited as text.")
            }
            return
        }

        viewModelScope.launch {
            recoveryLoadJob.join()
            if (_uiState.value.pendingRecoveryDocuments.any { it.id == node.uri || it.uri == node.uri }) {
                _uiState.update { it.copy(errorMessage = "Review recovery for '${node.name}' before opening the file.") }
                return@launch
            }
            _uiState.update { it.copy(isLoadingDocument = true, errorMessage = null, statusNotice = null) }
            when (val res = repository.readTextFile(node.uri)) {
                is StorageOperationResult.Failure -> {
                    _uiState.update {
                        it.copy(isLoadingDocument = false, errorMessage = res.message)
                    }
                }

                is StorageOperationResult.Success -> {
                    val alreadyOpen = _uiState.value.openDocuments.firstOrNull { it.uri == node.uri }
                    if (alreadyOpen != null) {
                        _uiState.update { it.copy(isLoadingDocument = false) }
                        selectTab(alreadyOpen.id)
                        onOpened(alreadyOpen)
                        return@launch
                    }
                    val doc = OpenDocument(
                        id = node.uri,
                        uri = node.uri,
                        fileName = node.name,
                        language = node.language,
                        content = res.data,
                        savedContent = res.data,
                        workspaceRootUri = workspaceRootUri,
                        cursorOffset = 0,
                        selectionEnd = 0,
                    )
                    histories[doc.id] = DocumentUndoHistory()
                    _uiState.update { state ->
                        val updatedDocs = state.openDocuments + doc
                        state.copy(
                            isLoadingDocument = false,
                            openDocuments = updatedDocs,
                            activeDocumentId = doc.id,
                            activeDocumentSummary = buildSummary(doc),
                        )
                    }
                    onOpened(doc)
                }
            }
        }
    }

    internal fun openWorkspaceSearchHit(
        root: String,
        group: WorkspaceMatchGroup,
        hit: WorkspaceHit,
    ) {
        viewModelScope.launch {
            if (!withContext(Dispatchers.IO) { WorkspaceSearch.contains(root, group.node.uri) }) {
                _uiState.update { it.copy(errorMessage = "This result is no longer inside the workspace.") }
                return@launch
            }
            openDocument(group.node, root) { opened ->
                viewModelScope.launch {
                    val matchesVersion = withContext(searchDispatcher) { searchDigest(opened.content) == group.digest }
                    val active = _uiState.value.activeDocument
                    if (active?.id != opened.id) return@launch
                    if (!matchesVersion || active.content != opened.content) {
                        _uiState.update { it.copy(errorMessage = "This result changed. Search the workspace again.") }
                        return@launch
                    }
                    updateActiveContent(active.content, hit.match.start, hit.match.end)
                }
            }
        }
    }

    internal suspend fun stageWorkspaceReplacement(
        node: WorkspaceNode,
        root: String,
        expectedOpenId: String?,
        source: String,
        updated: String,
        cursor: Int,
    ): StageResult {
        if (source == updated) return StageResult(false)
        recoveryLoadJob.join()
        val state = _uiState.value
        if (state.isClosingDocuments || state.isRunning) {
            return StageResult(false, "Finish the current editor operation and try again.")
        }
        val current = state.openDocuments.firstOrNull { it.uri == node.uri }
        if (current?.id != expectedOpenId || (current != null && (current.content != source || current.isSaving))) {
            return StageResult(false, "The open buffer changed or is being saved. Search again.")
        }
        if (state.pendingRecoveryDocuments.any { it.uri == node.uri }) {
            return StageResult(false, "Review the recovery copy before replacing this file.")
        }

        val document = current ?: OpenDocument(
            id = node.uri,
            uri = node.uri,
            fileName = node.name,
            language = node.language,
            content = source,
            savedContent = source,
            workspaceRootUri = root,
        )
        if (current == null) {
            _uiState.update { it.copy(openDocuments = it.openDocuments + document) }
        }
        editDocumentBuffer(document, updated, cursor, cursor)
        if (_uiState.value.activeDocumentId == null) selectTab(document.id)

        autosaveJobs.remove(document.id)?.cancel()
        val persisted = syncRecoverySnapshot(document.id)
        return StageResult(true, if (persisted) null else "Staged, but the recovery snapshot could not be written.")
    }

    fun openDocumentUri(uriString: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingDocument = true, errorMessage = null) }
            when (val nodeRes = repository.resolveSingleDocument(uriString)) {
                is StorageOperationResult.Failure -> {
                    _uiState.update { it.copy(isLoadingDocument = false, errorMessage = nodeRes.message) }
                }

                is StorageOperationResult.Success -> {
                    _uiState.update { it.copy(isLoadingDocument = false) }
                    openDocument(nodeRes.data)
                }
            }
        }
    }

    fun selectTab(docId: String) {
        _uiState.update { state ->
            val target = state.openDocuments.firstOrNull { it.id == docId } ?: return@update state
            state.copy(
                activeDocumentId = target.id,
                activeDocumentSummary = buildSummary(target),
                errorMessage = null,
            )
        }
    }

    fun updateActiveContent(
        newContent: String,
        cursorOffset: Int,
        selectionEnd: Int = cursorOffset,
    ) {
        val active = _uiState.value.activeDocument ?: return
        editDocumentBuffer(active, newContent, cursorOffset, selectionEnd)
    }

    private fun editDocumentBuffer(
        active: OpenDocument,
        newContent: String,
        cursorOffset: Int,
        selectionEnd: Int,
    ) {
        val clampedStart = cursorOffset.coerceIn(0, newContent.length)
        val clampedEnd = selectionEnd.coerceIn(0, newContent.length)

        if (newContent == active.content) {
            if (clampedStart == active.cursorOffset && clampedEnd == active.selectionEnd) return
            val updatedDoc = active.copy(cursorOffset = clampedStart, selectionEnd = clampedEnd)
            _uiState.update { state ->
                state.copy(
                    openDocuments = state.openDocuments.map { if (it.id == active.id) updatedDoc else it },
                    activeDocumentSummary = buildSummary(updatedDoc),
                )
            }
            return
        }

        val history = histories.getOrPut(active.id) { DocumentUndoHistory() }
        history.undoStack.addLast(active.content)
        if (history.undoStack.size > MAX_UNDO_STEPS) {
            history.undoStack.removeFirst()
        }
        history.redoStack.clear()

        val updatedDoc = active.copy(
            content = newContent,
            cursorOffset = clampedStart,
            selectionEnd = clampedEnd,
            lastSaveError = null,
        )
        _uiState.update { state ->
            state.copy(
                openDocuments = state.openDocuments.map { if (it.id == active.id) updatedDoc else it },
                activeDocumentSummary = if (state.activeDocumentId == active.id) {
                    buildSummary(updatedDoc)
                } else {
                    state.activeDocumentSummary
                },
            )
        }
        scheduleAutosaveSnapshot(updatedDoc)
    }

    fun insertTabOnActive() {
        val active = _uiState.value.activeDocument ?: return
        val updated = EditorIndentHelper.insertTab(
            text = active.content,
            selStart = active.cursorOffset,
            selEnd = active.selectionEnd,
        )
        updateActiveContent(updated.text, updated.selection.start, updated.selection.end)
    }

    fun insertSymbolOnActive(symbol: String) {
        val active = _uiState.value.activeDocument ?: return
        val updated = EditorIndentHelper.insertQuickSymbol(
            text = active.content,
            selStart = active.cursorOffset,
            selEnd = active.selectionEnd,
            symbol = symbol,
        )
        updateActiveContent(updated.text, updated.selection.start, updated.selection.end)
    }

    fun selectAllActive() {
        val active = _uiState.value.activeDocument ?: return
        updateActiveContent(active.content, 0, active.content.length)
    }

    fun jumpToLineAndColumn(line: Int, column: Int) {
        val active = _uiState.value.activeDocument ?: return
        val targetLine = line.coerceAtLeast(1)
        val targetCol = column.coerceAtLeast(1)
        val lines = active.content.split('\n')
        var offset = 0
        for (i in 0 until minOf(targetLine - 1, lines.size)) {
            offset += lines[i].length + 1
        }
        val lineText = lines.getOrElse(targetLine - 1) { "" }
        offset += (targetCol - 1).coerceIn(0, lineText.length)
        updateActiveContent(active.content, offset, offset)
    }

    fun undoActive() {
        val active = _uiState.value.activeDocument ?: return
        val history = histories[active.id] ?: return
        val previous = history.undoStack.removeLastOrNull() ?: return
        history.redoStack.addLast(active.content)

        val clampedCursor = active.cursorOffset.coerceIn(0, previous.length)
        val updatedDoc = active.copy(
            content = previous,
            cursorOffset = clampedCursor,
            selectionEnd = clampedCursor,
        )
        _uiState.update { state ->
            state.copy(
                openDocuments = state.openDocuments.map { if (it.id == active.id) updatedDoc else it },
                activeDocumentSummary = buildSummary(updatedDoc),
            )
        }
        scheduleAutosaveSnapshot(updatedDoc)
    }

    fun redoActive() {
        val active = _uiState.value.activeDocument ?: return
        val history = histories[active.id] ?: return
        val next = history.redoStack.removeLastOrNull() ?: return
        history.undoStack.addLast(active.content)

        val clampedCursor = active.cursorOffset.coerceIn(0, next.length)
        val updatedDoc = active.copy(
            content = next,
            cursorOffset = clampedCursor,
            selectionEnd = clampedCursor,
        )
        _uiState.update { state ->
            state.copy(
                openDocuments = state.openDocuments.map { if (it.id == active.id) updatedDoc else it },
                activeDocumentSummary = buildSummary(updatedDoc),
            )
        }
        scheduleAutosaveSnapshot(updatedDoc)
    }

    // --- In-document search and replace ---

    private var resolvedSearch: LocalSearchInput? = null

    private val findJob = viewModelScope.launch {
        var previousInput: LocalSearchInput? = null
        uiState.map(::localSearchInput).distinctUntilChanged().collectLatest { input ->
            val previous = previousInput
            previousInput = input
            resolvedSearch = null
            val document = _uiState.value.activeDocument
            _uiState.update { it.copy(findState = it.findState.copy(
                matches = emptyList(), activeMatchIndex = -1, error = null, limited = false,
                searching = input != null,
            )) }
            if (input == null || document == null) return@collectLatest
            val matches = withContext(searchDispatcher) {
                SearchEngine.find(input.content, input.query, input.options)
            }
            if (localSearchInput(_uiState.value) != input) return@collectLatest
            val next = matches.matches.indexOfFirst { it.start >= document.cursorOffset }
            val activeIndex = if (matches.matches.isEmpty()) -1 else next.coerceAtLeast(0)
            resolvedSearch = input
            _uiState.update { it.copy(findState = it.findState.copy(
                matches = matches.matches,
                activeMatchIndex = activeIndex,
                error = matches.error,
                limited = matches.limited,
                searching = false,
            )) }
            if (previous?.query != input.query || previous.options != input.options || previous.documentId != input.documentId) {
                val match = matches.matches.getOrNull(activeIndex) ?: return@collectLatest
                updateActiveContent(input.content, match.start, match.end)
            }
        }
    }

    private fun localSearchInput(state: EditorUiState): LocalSearchInput? {
        val find = state.findState
        val active = state.activeDocument ?: return null
        if (!find.isVisible || find.query.isEmpty()) return null
        return LocalSearchInput(active.id, active.content, find.query, find.options)
    }

    fun openSearch() = updateFind { it.copy(isVisible = true) }

    fun openReplace() = updateFind { it.copy(isVisible = true, showReplacement = true) }

    fun closeSearch() = updateFind {
        it.copy(isVisible = false, matches = emptyList(), activeMatchIndex = -1, notice = null)
    }

    fun toggleSearch() {
        if (_uiState.value.findState.isVisible) closeSearch() else openSearch()
    }

    fun updateSearchQuery(query: String) = updateFind {
        it.copy(query = query, isVisible = true, notice = null)
    }

    fun updateSearchReplacement(replacement: String) = updateFind {
        it.copy(replacement = replacement, notice = null)
    }

    fun toggleSearchReplacement() = updateFind { it.copy(showReplacement = !it.showReplacement) }

    fun updateSearchOptions(options: SearchOptions) = updateFind { it.copy(options = options, notice = null) }

    fun toggleMatchCase() = updateFind {
        it.copy(options = it.options.copy(matchCase = !it.options.matchCase), notice = null)
    }

    fun findNext() = selectFindMatch(1)

    fun findPrevious() = selectFindMatch(-1)

    private fun selectFindMatch(step: Int) {
        val find = _uiState.value.findState
        val active = _uiState.value.activeDocument ?: return
        if (find.searching || find.matches.isEmpty() || resolvedSearch != localSearchInput(_uiState.value)) return
        val index = (find.activeMatchIndex + step + find.matches.size) % find.matches.size
        val match = find.matches[index]
        updateFind { it.copy(activeMatchIndex = index) }
        updateActiveContent(active.content, match.start, match.end)
    }

    fun replaceSearchMatch() = replaceInActiveDocument(all = false)

    fun replaceAllSearchMatches() = replaceInActiveDocument(all = true)

    private fun replaceInActiveDocument(all: Boolean) {
        val state = _uiState.value
        val input = localSearchInput(state) ?: return
        val find = state.findState
        val chosen = find.matches.getOrNull(find.activeMatchIndex) ?: return
        if (find.searching || find.replacing || (all && find.limited) || resolvedSearch != input) return
        updateFind { it.copy(replacing = true, notice = null) }
        viewModelScope.launch {
            try {
                val result = withContext(searchDispatcher) {
                    val found = SearchEngine.find(input.content, input.query, input.options, replacement = find.replacement)
                    if (found.error != null) return@withContext Result.failure(IllegalArgumentException(found.error))
                    if (all && found.limited) {
                        return@withContext Result.failure(IllegalArgumentException("Narrow the search before Replace All."))
                    }
                    val selected = if (all) found.matches else found.matches.filter {
                        it.start == chosen.start && it.end == chosen.end
                    }
                    runCatching { SearchEngine.apply(input.content, selected) to selected }
                }
                val current = _uiState.value
                val active = current.activeDocument ?: return@launch
                if (localSearchInput(current) != input || active.isSaving ||
                    current.isRunning || current.isClosingDocuments
                ) {
                    updateFind { it.copy(notice = "The document changed. Review the matches and try again.") }
                    return@launch
                }
                result.onSuccess { (updated, selected) ->
                    val changed = selected.count {
                        input.content.substring(it.start, it.end) != it.replacement
                    }
                    val cursor = selected.firstOrNull()?.let { it.start + requireNotNull(it.replacement).length }
                        ?: active.cursorOffset
                    updateActiveContent(updated, cursor)
                    updateFind { it.copy(notice = "Replaced $changed match(es).") }
                }.onFailure { error ->
                    updateFind { it.copy(notice = error.message ?: "Replacement failed.") }
                }
            } finally {
                updateFind { it.copy(replacing = false) }
            }
        }
    }

    private fun updateFind(update: (FindInFileState) -> FindInFileState) {
        _uiState.update { it.copy(findState = update(it.findState)) }
    }

    // --- Intelligent RUN ---

    fun runActiveDocument() {
        viewModelScope.launch {
            val initialState = _uiState.value
            val initialActive = initialState.activeDocument
            _uiState.update {
                it.copy(
                    isRunning = true,
                    errorMessage = null,
                    statusNotice = null,
                )
            }

            var activeForRun = initialActive
            if (activeForRun != null && runManager.requiresControlledSaveBeforeRun(activeForRun)) {
                setDocumentSaving(activeForRun.id, isSaving = true, error = null)
                when (val saveRes = repository.writeTextFile(activeForRun.uri, activeForRun.content)) {
                    is StorageOperationResult.Failure -> {
                        setDocumentSaving(activeForRun.id, isSaving = false, error = saveRes.message)
                        _uiState.update {
                            it.copy(
                                isRunning = false,
                                errorMessage = "Cannot run '${activeForRun.fileName}' because saving unsaved changes failed: ${saveRes.message}",
                            )
                        }
                        return@launch
                    }

                    is StorageOperationResult.Success -> {
                        clearSnapshotNow(activeForRun.id)
                        val savedDoc = activeForRun.copy(
                            savedContent = activeForRun.content,
                            isSaving = false,
                            lastSaveError = null,
                            isRecovered = false,
                            recoveredTimestampEpochMs = null,
                        )
                        _uiState.update { state ->
                            val updatedDocs = state.openDocuments.map {
                                if (it.id == savedDoc.id) savedDoc else it
                            }
                            val updatedPendingRecovery = state.pendingRecoveryDocuments.filterNot {
                                it.id == savedDoc.id
                            }
                            state.copy(
                                openDocuments = updatedDocs,
                                pendingRecoveryDocuments = updatedPendingRecovery,
                                activeDocumentSummary = buildSummary(savedDoc),
                            )
                        }
                        activeForRun = savedDoc
                    }
                }
            }

            val latestDocs = _uiState.value.openDocuments
            val result = runManager.runDocument(
                activeDocument = activeForRun,
                openDocuments = latestDocs,
            )
            _uiState.update {
                it.copy(
                    isRunning = false,
                    runResult = result,
                    lastValidation = if (activeForRun != null &&
                        (result is ExecutionResult.ValidationError || result is ExecutionResult.ValidationSuccess)
                    ) DocumentValidation(activeForRun, result) else it.lastValidation,
                )
            }
        }
    }

    fun dismissRunResult() {
        _uiState.update {
            it.copy(
                runResult = null,
                isRunPanelMaximized = false,
            )
        }
    }

    fun toggleRunPanelMaximized() {
        _uiState.update { it.copy(isRunPanelMaximized = !it.isRunPanelMaximized) }
    }

    // --- Document Saving, Save As & Tab Management ---

    fun saveActiveDocument() {
        val activeId = _uiState.value.activeDocumentId
        if (activeId == null) {
            _uiState.update { it.copy(statusNotice = "No active document to save.") }
            return
        }
        saveDocument(activeId)
    }

    fun saveDocument(docId: String) {
        viewModelScope.launch {
            val doc = _uiState.value.openDocuments.firstOrNull { it.id == docId } ?: return@launch
            if (doc.isSaving || _uiState.value.isClosingDocuments) return@launch
            val error = saveDocumentContent(doc)
            _uiState.update { state ->
                if (error == null) {
                    state.copy(statusNotice = "Saved '${doc.fileName}'.")
                } else {
                    state.copy(errorMessage = "Save failed for '${doc.fileName}': $error")
                }
            }
        }
    }

    private suspend fun saveDocumentContent(doc: OpenDocument): String? {
        setDocumentSaving(doc.id, isSaving = true, error = null)
        return when (val result = repository.writeTextFile(doc.uri, doc.content)) {
            is StorageOperationResult.Failure -> {
                setDocumentSaving(doc.id, isSaving = false, error = result.message)
                result.message
            }

            is StorageOperationResult.Success -> {
                _uiState.update { state ->
                    val documents = state.openDocuments.map { current ->
                        if (current.id == doc.id) {
                            current.copy(
                                savedContent = doc.content,
                                isSaving = false,
                                lastSaveError = null,
                                isRecovered = false,
                                recoveredTimestampEpochMs = null,
                            )
                        } else {
                            current
                        }
                    }
                    val active = documents.firstOrNull { it.id == state.activeDocumentId }
                    state.copy(
                        openDocuments = documents,
                        activeDocumentSummary = active?.let(::buildSummary) ?: ActiveDocumentSummary(),
                    )
                }
                updateSnapshotAfterSave(doc.id)
                null
            }
        }
    }

    private suspend fun updateSnapshotAfterSave(docId: String) {
        autosaveJobs.remove(docId)?.cancel()
        syncRecoverySnapshot(docId)
    }

    fun saveDocumentAs(
        docId: String,
        targetDirectoryPath: String,
        newFileName: String,
        workspaceRootUri: String? = null,
        allowOverwrite: Boolean = false,
        onSaved: (String) -> Unit = {},
    ) {
        if (_uiState.value.openDocuments.none { it.id == docId }) return
        val validationError = WorkspaceFileValidator.validateEntryName(newFileName)
        if (validationError != null) {
            _uiState.update { it.copy(errorMessage = validationError) }
            return
        }
        val cleanName = newFileName.trim()
        val targetPath = resolveSaveAsTargetPath(targetDirectoryPath, cleanName)

        viewModelScope.launch {
            val doc = _uiState.value.openDocuments.firstOrNull { it.id == docId } ?: return@launch

            var matchingNode: WorkspaceNode? = null
            if (!targetDirectoryPath.trim().startsWith("content://", ignoreCase = true)) {
                when (val listRes = repository.listChildren(targetDirectoryPath, depth = 0)) {
                    is StorageOperationResult.Failure -> {
                        _uiState.update {
                            it.copy(
                                pendingSaveAsOverwrite = null,
                                errorMessage = listRes.message,
                            )
                        }
                        return@launch
                    }

                    is StorageOperationResult.Success -> {
                        matchingNode = listRes.data.firstOrNull { node ->
                            node.name.equals(cleanName, ignoreCase = true)
                        }
                        if (matchingNode?.isDirectory == true) {
                            _uiState.update {
                                it.copy(
                                    pendingSaveAsOverwrite = null,
                                    errorMessage = "A folder named '$cleanName' already exists in this directory.",
                                )
                            }
                            return@launch
                        }
                    }
                }
            }

            val isContentTarget = targetPath.startsWith("content://", ignoreCase = true)
            val resolvedTarget = if (!isContentTarget) {
                repository.resolveSingleDocument(targetPath)
            } else {
                null
            }
            if (resolvedTarget is StorageOperationResult.Success && resolvedTarget.data.isDirectory) {
                _uiState.update {
                    it.copy(
                        pendingSaveAsOverwrite = null,
                        errorMessage = "A folder named '$cleanName' already exists in this directory.",
                    )
                }
                return@launch
            }

            val candidateUri = matchingNode?.uri ?: targetPath
            if (_uiState.value.pendingRecoveryDocuments.any { it.uri == targetPath || it.uri == candidateUri }) {
                _uiState.update { it.copy(errorMessage = "Review recovery for '$cleanName' before replacing the file.") }
                return@launch
            }
            val existsOnDisk = matchingNode != null ||
                resolvedTarget is StorageOperationResult.Success ||
                (!isContentTarget &&
                    runCatching { File(targetPath).let { it.exists() && it.isFile } }.getOrDefault(false)) ||
                (isContentTarget && repository.readTextFile(targetPath) is StorageOperationResult.Success)

            fun findOpenDestination(): OpenDocument? =
                _uiState.value.openDocuments.firstOrNull { existing ->
                    existing.id != docId &&
                        (existing.id == targetPath || existing.uri == targetPath ||
                            existing.id == candidateUri || existing.uri == candidateUri)
                }

            val conflictingOpenDoc = findOpenDestination()
            if (conflictingOpenDoc != null && (conflictingOpenDoc.isModified || conflictingOpenDoc.isSaving)) {
                _uiState.update {
                    it.copy(
                        pendingSaveAsOverwrite = null,
                        errorMessage = "Cannot overwrite '${conflictingOpenDoc.fileName}' because it is open in another tab with unsaved changes or a save in progress. Save or close that tab first, or choose a different file name.",
                    )
                }
                return@launch
            }

            if (existsOnDisk && !allowOverwrite) {
                _uiState.update {
                    it.copy(
                        pendingSaveAsOverwrite = PendingSaveAsRequest(
                            sourceDocId = docId,
                            sourceFileName = doc.fileName,
                            targetDirectoryPath = targetDirectoryPath,
                            targetFileName = cleanName,
                            targetPath = targetPath,
                            workspaceRootUri = workspaceRootUri,
                        ),
                        errorMessage = null,
                    )
                }
                return@launch
            }

            val source = _uiState.value.openDocuments.firstOrNull { it.id == docId } ?: return@launch
            if (source.isSaving || _uiState.value.isClosingDocuments) return@launch
            setDocumentSaving(docId, isSaving = true, error = null)
            conflictingOpenDoc?.let { setDocumentSaving(it.id, isSaving = true, error = null) }
            when (val res = repository.writeTextFile(targetPath, source.content)) {
                is StorageOperationResult.Failure -> {
                    setDocumentSaving(docId, isSaving = false, error = res.message)
                    conflictingOpenDoc?.let { setDocumentSaving(it.id, isSaving = false, error = null) }
                    _uiState.update {
                        it.copy(
                            pendingSaveAsOverwrite = null,
                            errorMessage = "Save As failed for '$cleanName': ${res.message}",
                        )
                    }
                }

                is StorageOperationResult.Success -> {
                    val destination = findOpenDestination()
                    if (destination?.isModified == true) {
                        _uiState.update { state ->
                            val updatedDocs = state.openDocuments.map { current ->
                                when (current.id) {
                                    docId -> current.copy(isSaving = false)
                                    destination.id -> current.copy(savedContent = source.content, isSaving = false)
                                    else -> current
                                }
                            }
                            val active = updatedDocs.firstOrNull { it.id == state.activeDocumentId }
                            state.copy(
                                openDocuments = updatedDocs,
                                pendingSaveAsOverwrite = null,
                                activeDocumentSummary = active?.let(::buildSummary) ?: ActiveDocumentSummary(),
                                errorMessage = "Saved a copy as '$cleanName'. New edits in that tab are still unsaved.",
                            )
                        }
                        updateSnapshotAfterSave(destination.id)
                        onSaved(targetPath)
                        return@launch
                    }
                    val duplicateTabId = destination?.id ?: conflictingOpenDoc?.id

                    val extension = cleanName.substringAfterLast('.', missingDelimiterValue = "").lowercase()
                    val updatedLanguage = SupportedLanguage.fromExtension(extension)
                    val candidateRoot = workspaceRootUri ?: doc.workspaceRootUri
                    val resolvedWorkspaceRoot = candidateRoot?.takeIf { root ->
                        isPathInsideWorkspace(targetPath, root)
                    }

                    if (targetPath != docId) {
                        histories.remove(targetPath)
                        histories.remove(docId)?.let { histories[targetPath] = it }
                    }

                    _uiState.update { state ->
                        val updatedDocs = state.openDocuments
                            .filterNot {
                                it.id != docId && (it.id == targetPath || it.id == duplicateTabId)
                            }
                            .map { existing ->
                                if (existing.id == docId) {
                                    existing.copy(
                                        id = targetPath,
                                        uri = targetPath,
                                        fileName = cleanName,
                                        language = updatedLanguage,
                                        savedContent = source.content,
                                        workspaceRootUri = resolvedWorkspaceRoot,
                                        isSaving = false,
                                        lastSaveError = null,
                                        isRecovered = false,
                                        recoveredTimestampEpochMs = null,
                                    )
                                } else {
                                    existing
                                }
                            }
                        val nextActiveId = if (state.activeDocumentId == docId ||
                            state.activeDocumentId == targetPath ||
                            state.activeDocumentId == duplicateTabId
                        ) {
                            targetPath
                        } else {
                            state.activeDocumentId
                        }
                        val active = updatedDocs.firstOrNull { it.id == nextActiveId }
                        state.copy(
                            openDocuments = updatedDocs,
                            activeDocumentId = nextActiveId,
                            pendingSaveAsOverwrite = null,
                            pendingRecoveryDocuments = state.pendingRecoveryDocuments.filterNot {
                                it.id == docId || it.id == targetPath || it.id == duplicateTabId
                            },
                            activeDocumentSummary = active?.let(::buildSummary) ?: ActiveDocumentSummary(),
                            statusNotice = "Saved as '$cleanName'.",
                        )
                    }
                    if (syncRecoverySnapshot(targetPath)) {
                        (setOf(docId, duplicateTabId) - targetPath).filterNotNull().forEach {
                            updateSnapshotAfterSave(it)
                        }
                    }
                    onSaved(targetPath)
                }
            }
        }
    }

    fun confirmSaveAsOverwrite(onSaved: (String) -> Unit = {}) {
        val pending = _uiState.value.pendingSaveAsOverwrite ?: return
        _uiState.update { it.copy(pendingSaveAsOverwrite = null) }
        saveDocumentAs(
            docId = pending.sourceDocId,
            targetDirectoryPath = pending.targetDirectoryPath,
            newFileName = pending.targetFileName,
            workspaceRootUri = pending.workspaceRootUri,
            allowOverwrite = true,
            onSaved = onSaved,
        )
    }

    fun dismissSaveAsOverwrite() {
        _uiState.update { it.copy(pendingSaveAsOverwrite = null) }
    }

    private fun resolveSaveAsTargetPath(
        targetDirectoryPath: String,
        cleanName: String,
    ): String {
        val trimmedDir = targetDirectoryPath.trim()
        if (trimmedDir.startsWith("content://", ignoreCase = true)) {
            return "${trimmedDir.trimEnd('/')}/$cleanName"
        }
        val localDir = if (trimmedDir.startsWith("file://", ignoreCase = true)) {
            runCatching { File(java.net.URI(trimmedDir)) }
                .getOrElse { File(trimmedDir.removePrefix("file://")) }
        } else {
            File(trimmedDir)
        }
        if (localDir.exists()) {
            val targetFile = File(localDir, cleanName)
            return runCatching { targetFile.canonicalPath }.getOrDefault(targetFile.absolutePath)
        }
        val normalizedDir = localDir.path.replace('\\', '/').trimEnd('/')
        return if (normalizedDir.isEmpty()) cleanName else "$normalizedDir/$cleanName"
    }

    private fun isPathInsideWorkspace(
        path: String,
        workspaceRootUri: String,
    ): Boolean {
        if (path == workspaceRootUri) return true
        val normalizedRoot = workspaceRootUri.trimEnd('/', '\\')
        return path.startsWith("$normalizedRoot/") || path.startsWith("$normalizedRoot\\")
    }

    fun saveAllDocuments() {
        val modifiedDocs = _uiState.value.openDocuments.filter { it.isModified }
        if (modifiedDocs.isEmpty()) {
            _uiState.update { it.copy(statusNotice = "All open documents are already saved.") }
            return
        }
        viewModelScope.launch {
            if (_uiState.value.isClosingDocuments) return@launch
            var savedCount = 0
            val failures = mutableListOf<String>()
            for (original in modifiedDocs) {
                val doc = _uiState.value.openDocuments.firstOrNull { it.id == original.id } ?: continue
                if (!doc.isModified) continue
                val error = when {
                    _uiState.value.isClosingDocuments -> "Close in progress"
                    doc.isSaving -> "Save in progress"
                    else -> saveDocumentContent(doc)
                }
                if (error == null) savedCount++ else failures += "${doc.fileName}: $error"
            }
            _uiState.update { state ->
                when {
                    failures.isEmpty() -> state.copy(
                        statusNotice = "Saved $savedCount file(s).",
                    )
                    savedCount > 0 -> state.copy(
                        errorMessage = "Saved $savedCount file(s), but ${failures.size} failed: ${failures.joinToString("; ")}",
                    )
                    else -> state.copy(
                        errorMessage = "Failed to save ${failures.size} file(s): ${failures.joinToString("; ")}",
                    )
                }
            }
        }
    }

    fun requestCloseActiveTab() {
        val activeId = _uiState.value.activeDocumentId ?: return
        requestCloseTab(activeId)
    }

    fun requestCloseTab(docId: String) {
        val target = _uiState.value.openDocuments.firstOrNull { it.id == docId } ?: return
        if (_uiState.value.isClosingDocuments) return
        if (target.isModified || target.isSaving) {
            _uiState.update { it.copy(pendingCloseDocument = target) }
        } else {
            forceCloseTab(docId)
        }
    }

    fun confirmSaveAndClose(docId: String) {
        if (_uiState.value.pendingCloseDocument?.id != docId) return
        confirmTabClose(setOf(docId), save = true)
    }

    fun confirmDiscardAndClose(docId: String) {
        if (_uiState.value.pendingCloseDocument?.id != docId) return
        confirmTabClose(setOf(docId), save = false)
    }

    fun dismissClosePrompt() {
        if (!_uiState.value.isClosingDocuments) {
            _uiState.update { it.copy(pendingCloseDocument = null) }
        }
    }

    fun closeOtherTabs(keepDocId: String) {
        val docs = _uiState.value.openDocuments
        val targetDocs = docs.filter { it.id != keepDocId }
        if (targetDocs.isEmpty()) return
        if (_uiState.value.isClosingDocuments) return
        val dirtyOthers = targetDocs.filter { it.isModified || it.isSaving }
        if (dirtyOthers.isNotEmpty()) {
            _uiState.update {
                it.copy(
                    pendingBatchClose = BatchCloseRequest(
                        title = "Unsaved Changes",
                        message = "Closing other tabs will close ${dirtyOthers.size} modified file(s). Save changes before closing?",
                        dirtyDocuments = dirtyOthers,
                        targetDocIds = targetDocs.map { d -> d.id }.toSet(),
                    ),
                )
            }
            return
        }
        closeTargetTabs(targetDocs.map { it.id }.toSet())
    }

    fun closeAllTabs() {
        val docs = _uiState.value.openDocuments
        if (docs.isEmpty()) return
        if (_uiState.value.isClosingDocuments) return
        val dirtyDocs = docs.filter { it.isModified || it.isSaving }
        if (dirtyDocs.isNotEmpty()) {
            _uiState.update {
                it.copy(
                    pendingBatchClose = BatchCloseRequest(
                        title = "Unsaved Changes",
                        message = "Closing all tabs will close ${dirtyDocs.size} modified file(s). Save changes before closing?",
                        dirtyDocuments = dirtyDocs,
                        targetDocIds = docs.map { d -> d.id }.toSet(),
                    ),
                )
            }
            return
        }
        closeTargetTabs(docs.map { it.id }.toSet())
    }

    fun confirmBatchSaveAndClose() {
        val request = _uiState.value.pendingBatchClose ?: return
        confirmTabClose(request.targetDocIds, save = true)
    }

    fun confirmBatchDiscardAndClose() {
        val request = _uiState.value.pendingBatchClose ?: return
        confirmTabClose(request.targetDocIds, save = false)
    }

    fun dismissBatchClosePrompt() {
        if (!_uiState.value.isClosingDocuments) {
            _uiState.update { it.copy(pendingBatchClose = null) }
        }
    }

    private fun confirmTabClose(ids: Set<String>, save: Boolean) {
        closeDocuments(ids, save) {
            _uiState.update { it.copy(pendingCloseDocument = null, pendingBatchClose = null) }
        }
    }

    private fun closeDocuments(
        ids: Set<String>,
        save: Boolean,
        keepTabsOnSaveFailure: Boolean = false,
        onCompleted: (Boolean) -> Unit,
    ) {
        if (_uiState.value.isClosingDocuments) return
        _uiState.update { it.copy(isClosingDocuments = true) }
        viewModelScope.launch {
            val failures = mutableListOf<String>()
            val closableIds = mutableSetOf<String>()
            try {
                for (id in ids) {
                    val doc = _uiState.value.openDocuments.firstOrNull { it.id == id } ?: continue
                    val error = when {
                        doc.isSaving -> "Save in progress"
                        save && doc.isModified -> saveDocumentContent(doc)
                        !save && doc.isModified -> discardOpenDocument(doc.id)
                        else -> null
                    }
                    if (error != null) {
                        failures += "${doc.fileName}: $error"
                    } else if (save || !doc.isModified) {
                        closableIds += id
                    }
                }
                val changedDocs = _uiState.value.openDocuments.filter { it.id in closableIds && it.isModified }
                for (doc in changedDocs) {
                    closableIds.remove(doc.id)
                    failures += "${doc.fileName}: New changes arrived while closing"
                }
                if (closableIds.isNotEmpty() && (failures.isEmpty() || !keepTabsOnSaveFailure)) {
                    closeTargetTabs(closableIds)
                }
                if (failures.isNotEmpty()) {
                    _uiState.update {
                        it.copy(errorMessage = "Could not close ${failures.size} file(s): ${failures.joinToString("; ")}")
                    }
                }
                onCompleted(failures.isEmpty())
            } finally {
                _uiState.update { it.copy(isClosingDocuments = false) }
            }
        }
    }

    private suspend fun discardOpenDocument(docId: String): String? = snapshotMutex.withLock {
        withContext(NonCancellable) {
            try {
                removeSnapshotLocked(docId)
                closeTargetTabs(setOf(docId))
                null
            } catch (error: IOException) {
                error.message ?: "Could not remove the recovery snapshot"
            }
        }
    }

    // --- Autosave & Session Recovery ---

    fun flushRecoverySnapshots() {
        if (_uiState.value.openDocuments.isEmpty()) return
        autosaveJobs.values.forEach { it.cancel() }
        autosaveJobs.clear()
        // A finishing Activity can clear its ViewModel while the private write is suspended.
        viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) {
            withContext(NonCancellable) {
                snapshotMutex.withLock {
                    val ids = _uiState.value.openDocuments.map { it.id }
                    for (id in ids) syncRecoverySnapshotLocked(id)
                }
            }
        }
    }

    fun restoreRecoveredDocument(docId: String): Boolean = restoreRecoveredDocuments(setOf(docId))

    fun restoreAllRecoveredDocuments(): Boolean =
        restoreRecoveredDocuments(_uiState.value.pendingRecoveryDocuments.map { it.id }.toSet())

    private fun restoreRecoveredDocuments(ids: Set<String>): Boolean {
        val state = _uiState.value
        if (state.isDiscardingRecovery || state.isClosingDocuments) return false
        val requested = state.pendingRecoveryDocuments.filter { it.id in ids }
        val restored = requested.filter { recovered ->
            state.openDocuments.none { it.id == recovered.id || it.uri == recovered.uri }
        }
        if (restored.isEmpty()) return false

        restored.forEach { histories[it.id] = DocumentUndoHistory() }
        val restoredIds = restored.map { it.id }.toSet()
        val active = restored.first()
        _uiState.update {
            it.copy(
                openDocuments = it.openDocuments + restored,
                pendingRecoveryDocuments = it.pendingRecoveryDocuments.filterNot { doc -> doc.id in restoredIds },
                activeDocumentId = active.id,
                activeDocumentSummary = buildSummary(active),
                errorMessage = null,
                statusNotice = "Restored ${restored.size} document(s) with unsaved changes.",
            )
        }
        return true
    }

    fun discardRecoveredDocument(docId: String) {
        discardRecoveredDocuments(setOf(docId))
    }

    fun discardAllRecoveredDocuments() {
        discardRecoveredDocuments(_uiState.value.pendingRecoveryDocuments.map { it.id }.toSet())
    }

    private fun discardRecoveredDocuments(ids: Set<String>) {
        if (ids.isEmpty() || _uiState.value.isDiscardingRecovery) return
        _uiState.update { it.copy(isDiscardingRecovery = true, recoveryError = null) }
        viewModelScope.launch {
            try {
                for (doc in _uiState.value.pendingRecoveryDocuments.filter { it.id in ids }) {
                    try {
                        snapshotMutex.withLock {
                            withContext(NonCancellable) {
                                removeSnapshotLocked(doc.id)
                                _uiState.update { state ->
                                    state.copy(pendingRecoveryDocuments = state.pendingRecoveryDocuments.filterNot {
                                        it.id == doc.id
                                    })
                                }
                            }
                        }
                    } catch (_: IOException) {
                        _uiState.update { it.copy(recoveryError = "Could not discard '${doc.fileName}'. Try again.") }
                    }
                }
            } finally {
                _uiState.update { it.copy(isDiscardingRecovery = false) }
            }
        }
    }

    fun getModifiedDocumentsForWorkspace(workspaceRootUri: String): List<OpenDocument> {
        return _uiState.value.openDocuments.filter {
            isDocumentLinkedToWorkspace(it, workspaceRootUri) && it.isModified
        }
    }

    fun closeDocumentsForWorkspace(
        workspaceRootUri: String,
        saveModifiedFirst: Boolean,
        onCompleted: (Boolean) -> Unit = {},
    ) {
        val linkedIds = _uiState.value.openDocuments
            .filter { isDocumentLinkedToWorkspace(it, workspaceRootUri) }
            .map { it.id }
            .toSet()
        closeDocuments(
            ids = linkedIds,
            save = saveModifiedFirst,
            keepTabsOnSaveFailure = saveModifiedFirst,
            onCompleted = onCompleted,
        )
    }

    private fun isDocumentLinkedToWorkspace(
        doc: OpenDocument,
        workspaceRootUri: String,
    ): Boolean {
        if (doc.workspaceRootUri == workspaceRootUri) return true
        if (doc.uri == workspaceRootUri) return true
        val normalizedRoot = workspaceRootUri.trimEnd('/', '\\')
        if (doc.uri.startsWith("$normalizedRoot/") || doc.uri.startsWith("$normalizedRoot\\")) {
            return true
        }
        val rootTreePrefix = workspaceRootUri.substringBefore("/document/")
        val docTreePrefix = doc.uri.substringBefore("/document/")
        return rootTreePrefix.isNotBlank() &&
            rootTreePrefix != workspaceRootUri &&
            docTreePrefix == rootTreePrefix &&
            doc.uri.startsWith(workspaceRootUri)
    }

    fun onWorkspaceFileRenamed(
        oldUri: String,
        updatedNode: WorkspaceNode,
    ) {
        val oldDoc = _uiState.value.openDocuments.firstOrNull { it.uri == oldUri } ?: return
        val renamedDoc = oldDoc.copy(
            id = updatedNode.uri,
            uri = updatedNode.uri,
            fileName = updatedNode.name,
            language = updatedNode.language,
        )
        histories.remove(oldDoc.id)?.let { histories[renamedDoc.id] = it }
        _uiState.update { state ->
            val updatedDocs = state.openDocuments.map { if (it.id == oldDoc.id) renamedDoc else it }
            val newActiveId = if (state.activeDocumentId == oldDoc.id) renamedDoc.id else state.activeDocumentId
            val active = updatedDocs.firstOrNull { it.id == newActiveId }
            state.copy(
                openDocuments = updatedDocs,
                activeDocumentId = newActiveId,
                pendingRecoveryDocuments = state.pendingRecoveryDocuments.map {
                    if (it.id == oldDoc.id) renamedDoc else it
                },
                activeDocumentSummary = active?.let(::buildSummary) ?: ActiveDocumentSummary(),
            )
        }
        viewModelScope.launch {
            if (syncRecoverySnapshot(renamedDoc.id)) updateSnapshotAfterSave(oldDoc.id)
        }
    }

    fun onWorkspaceNodeDeleted(deletedUri: String) {
        val target = _uiState.value.openDocuments.firstOrNull { it.uri == deletedUri } ?: return
        if (!target.isModified) {
            forceCloseTab(target.id)
        } else {
            _uiState.update {
                it.copy(
                    statusNotice = "'${target.fileName}' was deleted from storage; unsaved copy kept open in editor.",
                )
            }
        }
    }

    fun dismissError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun dismissNotice() {
        _uiState.update { it.copy(statusNotice = null) }
    }

    private fun forceCloseTab(docId: String) {
        autosaveJobs.remove(docId)?.cancel()
        histories.remove(docId)
        _uiState.update { state ->
            val index = state.openDocuments.indexOfFirst { it.id == docId }
            if (index == -1) return@update state
            val updatedDocs = state.openDocuments.filterNot { it.id == docId }
            val newActive = if (state.activeDocumentId == docId) {
                updatedDocs.getOrNull((index - 1).coerceAtLeast(0))
            } else {
                updatedDocs.firstOrNull { it.id == state.activeDocumentId }
            }
            state.copy(
                openDocuments = updatedDocs,
                activeDocumentId = newActive?.id,
                pendingRecoveryDocuments = state.pendingRecoveryDocuments.filterNot { it.id == docId },
                activeDocumentSummary = newActive?.let(::buildSummary) ?: ActiveDocumentSummary(),
                runResult = if (state.activeDocumentId == docId) null else state.runResult,
            )
        }
    }

    private fun closeTargetTabs(targetDocIds: Set<String>) {
        targetDocIds.forEach { id ->
            autosaveJobs.remove(id)?.cancel()
            histories.remove(id)
        }
        _uiState.update { state ->
            val remaining = state.openDocuments.filterNot { it.id in targetDocIds }
            val activeStillOpen = remaining.firstOrNull { it.id == state.activeDocumentId }
            val nextActive = activeStillOpen ?: remaining.firstOrNull()
            state.copy(
                openDocuments = remaining,
                activeDocumentId = nextActive?.id,
                pendingRecoveryDocuments = state.pendingRecoveryDocuments.filterNot { it.id in targetDocIds },
                activeDocumentSummary = nextActive?.let(::buildSummary) ?: ActiveDocumentSummary(),
                runResult = if (state.activeDocumentId in targetDocIds) null else state.runResult,
            )
        }
    }

    private fun loadRecoverySnapshots(): Job = viewModelScope.launch {
        try {
            val snapshots = snapshotMutex.withLock {
                recoveryStore.loadAllSnapshots().also { loaded ->
                    loaded.forEach { persistedSnapshots[it.documentId] = it }
                }
            }
            val recoveredDocuments = snapshots.mapNotNull { snapshot ->
                val disk = repository.readTextFile(snapshot.uri)
                if (disk is StorageOperationResult.Success && disk.data == snapshot.content) {
                    return@mapNotNull null
                }
                OpenDocument(
                    id = snapshot.documentId,
                    uri = snapshot.uri,
                    fileName = snapshot.fileName,
                    language = snapshot.language,
                    content = snapshot.content,
                    savedContent = (disk as? StorageOperationResult.Success)?.data ?: snapshot.savedContent,
                    workspaceRootUri = snapshot.workspaceRootUri,
                    cursorOffset = snapshot.cursorOffset.coerceIn(0, snapshot.content.length),
                    selectionEnd = snapshot.selectionEnd.coerceIn(0, snapshot.content.length),
                    isRecovered = true,
                    recoveredTimestampEpochMs = snapshot.updatedAtEpochMs,
                )
            }
            _uiState.update { it.copy(pendingRecoveryDocuments = recoveredDocuments) }
            val recoveredIds = recoveredDocuments.map { it.id }.toSet()
            for (id in snapshots.map { it.documentId }.filterNot { it in recoveredIds }) {
                syncRecoverySnapshot(id)
            }
        } catch (error: IOException) {
            _uiState.update { it.copy(errorMessage = "Could not load recovery snapshots: ${error.message}") }
        }
    }

    private fun scheduleAutosaveSnapshot(doc: OpenDocument) {
        autosaveJobs.remove(doc.id)?.cancel()
        autosaveJobs[doc.id] = viewModelScope.launch {
            if (doc.isModified && autosaveDebounceMs > 0L) delay(autosaveDebounceMs.milliseconds)
            syncRecoverySnapshot(doc.id)
        }
    }

    private suspend fun syncRecoverySnapshot(docId: String): Boolean = snapshotMutex.withLock {
        withContext(NonCancellable) { syncRecoverySnapshotLocked(docId) }
    }

    // Resolve the latest buffer inside the lock so queued work cannot commit an older edit.
    private suspend fun syncRecoverySnapshotLocked(docId: String): Boolean {
        val state = _uiState.value
        if (state.pendingRecoveryDocuments.any { it.id == docId }) return true
        val snapshot = state.openDocuments.firstOrNull { it.id == docId && it.isModified }?.toSnapshot()
        val previous = persistedSnapshots[docId]
        if (previous?.copy(updatedAtEpochMs = 0L) == snapshot?.copy(updatedAtEpochMs = 0L)) return true

        return try {
            if (snapshot == null) {
                removeSnapshotLocked(docId)
            } else {
                recoveryStore.saveSnapshot(snapshot)
                persistedSnapshots[docId] = snapshot
            }
            true
        } catch (error: IOException) {
            _uiState.update { it.copy(errorMessage = "Could not update a recovery snapshot: ${error.message}") }
            false
        }
    }

    private suspend fun removeSnapshotLocked(docId: String) {
        recoveryStore.removeSnapshot(docId)
        persistedSnapshots.remove(docId)
    }

    private suspend fun clearSnapshotNow(docId: String) {
        autosaveJobs.remove(docId)?.cancel()
        snapshotMutex.withLock {
            withContext(NonCancellable) {
                try {
                    removeSnapshotLocked(docId)
                } catch (error: IOException) {
                    _uiState.update { it.copy(errorMessage = "Could not remove a recovery snapshot: ${error.message}") }
                }
            }
        }
    }

    private fun OpenDocument.toSnapshot(): DocumentSnapshot {
        return DocumentSnapshot(
            documentId = id,
            uri = uri,
            fileName = fileName,
            language = language,
            content = content,
            savedContent = savedContent,
            workspaceRootUri = workspaceRootUri,
            cursorOffset = cursorOffset,
            selectionEnd = selectionEnd,
            updatedAtEpochMs = System.currentTimeMillis(),
        )
    }

    private fun setDocumentSaving(
        docId: String,
        isSaving: Boolean,
        error: String?,
    ) {
        _uiState.update { state ->
            val updatedDocs = state.openDocuments.map {
                if (it.id == docId) it.copy(isSaving = isSaving, lastSaveError = error) else it
            }
            state.copy(openDocuments = updatedDocs)
        }
    }

    private fun buildSummary(doc: OpenDocument): ActiveDocumentSummary {
        val prefix = doc.content.substring(0, doc.cursorOffset.coerceIn(0, doc.content.length))
        val line = prefix.count { it == '\n' } + 1
        val lastNewline = prefix.lastIndexOf('\n')
        val column = if (lastNewline == -1) prefix.length + 1 else prefix.length - lastNewline
        val history = histories[doc.id]
        return ActiveDocumentSummary(
            fileName = doc.fileName,
            language = doc.language,
            isModified = doc.isModified,
            isRecovered = doc.isRecovered,
            line = line,
            column = column,
            canUndo = history?.undoStack?.isNotEmpty() == true,
            canRedo = history?.redoStack?.isNotEmpty() == true,
        )
    }

    companion object {
        private const val MAX_UNDO_STEPS = 100
        private const val DEFAULT_AUTOSAVE_DEBOUNCE_MS = 1_000L
        private val processSnapshotMutex = Mutex()

        fun factory(context: Context): ViewModelProvider.Factory {
            val appContext = context.applicationContext
            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return EditorViewModel(
                        repository = LocalFileWorkspaceStorageRepository(appContext),
                        runManager = RunManager.create(appContext),
                        recoveryStore = FileDocumentRecoveryRepository(appContext),
                        snapshotMutex = processSnapshotMutex,
                    ) as T
                }
            }
        }
    }
}
