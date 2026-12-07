package com.nexcode.ide.feature.editor

import com.nexcode.ide.core.common.NexcodeDispatchers
import com.nexcode.ide.core.model.ProjectTemplate
import com.nexcode.ide.core.model.RecentProject
import com.nexcode.ide.core.model.StorageAccessDiagnostics
import com.nexcode.ide.core.model.StorageOnboardingConfig
import com.nexcode.ide.core.model.WorkspaceNode
import com.nexcode.ide.core.model.SupportedLanguage
import com.nexcode.ide.core.storage.DocumentRecoveryStore
import com.nexcode.ide.core.storage.DocumentSnapshot
import com.nexcode.ide.core.storage.StorageOperationResult
import com.nexcode.ide.core.storage.WorkspaceStorageRepository
import com.nexcode.ide.feature.editor.execution.ExecutionResult
import com.nexcode.ide.feature.editor.execution.RunManager
import com.nexcode.ide.feature.editor.execution.RuntimeRegistry
import com.nexcode.ide.feature.editor.search.SearchOptions
import com.nexcode.ide.feature.editor.search.SearchOperation
import com.nexcode.ide.feature.editor.search.WorkspaceSearch
import com.nexcode.ide.feature.editor.search.WorkspaceSearchController
import com.nexcode.ide.feature.editor.search.WorkspaceSearchRequest
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class EditorViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `open multiple files, switch tabs, track dirty state, undo, redo, and save`() = runTest {
        val repo = FakeEditorStorageRepository(
            files = mutableMapOf(
                "content://file/Main.kt" to "fun main() {}",
                "content://file/README.md" to "# Hello",
            ),
        )
        val vm = EditorViewModel(repo)

        val mainNode = WorkspaceNode("content://file/Main.kt", "root", "Main.kt", isDirectory = false)
        val readmeNode = WorkspaceNode("content://file/README.md", "root", "README.md", isDirectory = false)

        vm.openDocument(mainNode)
        vm.openDocument(readmeNode)

        assertEquals(2, vm.uiState.value.openTabCount)
        assertEquals(readmeNode.uri, vm.uiState.value.activeDocumentId)

        // Switch back to Main.kt and edit
        vm.selectTab(mainNode.uri)
        vm.updateActiveContent("fun main() {\n    println(\"NEXCODE\")\n}", cursorOffset = 20)

        val edited = vm.uiState.value.activeDocument!!
        assertTrue(edited.isModified)
        assertTrue(vm.uiState.value.activeDocumentSummary.isModified)
        assertEquals(2, vm.uiState.value.activeDocumentSummary.line)

        // Undo & Redo
        vm.undoActive()
        assertFalse(vm.uiState.value.activeDocument!!.isModified)
        vm.redoActive()
        assertTrue(vm.uiState.value.activeDocument!!.isModified)

        // Attempting to close modified tab prompts confirmation instead of silent discard
        vm.requestCloseTab(mainNode.uri)
        assertNotNull(vm.uiState.value.pendingCloseDocument)
        vm.dismissClosePrompt()

        // Save writes physically to repository and clears dirty flag
        vm.saveActiveDocument()
        assertFalse(vm.uiState.value.activeDocument!!.isModified)
        assertEquals("fun main() {\n    println(\"NEXCODE\")\n}", repo.files[mainNode.uri])

        // Clean close succeeds without prompt
        vm.requestCloseTab(mainNode.uri)
        assertNull(vm.uiState.value.pendingCloseDocument)
        assertEquals(1, vm.uiState.value.openTabCount)
    }

    @Test
    fun `close others cancellation and discard preserve the active tab and originals`() = runTest {
        val first = "/workspace/first.txt"
        val second = "/workspace/second.txt"
        val repo = FakeEditorStorageRepository(mutableMapOf(first to "original", second to "active"))
        val vm = EditorViewModel(repo)
        vm.openDocument(WorkspaceNode(first, null, "first.txt", isDirectory = false))
        vm.updateActiveContent("unsaved", 7)
        vm.openDocument(WorkspaceNode(second, null, "second.txt", isDirectory = false))

        vm.closeOtherTabs(second)
        assertEquals(setOf(first), vm.uiState.value.pendingBatchClose?.targetDocIds)
        vm.dismissBatchClosePrompt()
        assertEquals(listOf("unsaved", "active"), vm.uiState.value.openDocuments.map { it.content })

        vm.closeOtherTabs(second)
        vm.confirmBatchDiscardAndClose()
        assertEquals(second, vm.uiState.value.activeDocumentId)
        assertEquals(listOf(second), vm.uiState.value.openDocuments.map { it.id })
        assertEquals("original", repo.files[first])
    }

    @Test
    fun `close all and save all isolate failures and close file can retry`() = runTest {
        val first = "/workspace/first.txt"
        val second = "/workspace/second.txt"
        val repo = FakeEditorStorageRepository(mutableMapOf(first to "one", second to "two"))
        val vm = EditorViewModel(repo)
        vm.openDocument(WorkspaceNode(first, null, "first.txt", isDirectory = false))
        vm.updateActiveContent("edit one", 8)
        vm.openDocument(WorkspaceNode(second, null, "second.txt", isDirectory = false))
        vm.updateActiveContent("edit two", 8)
        repo.failingWrites += second

        vm.saveAllDocuments()
        assertEquals("edit one", repo.files[first])
        assertEquals("two", repo.files[second])
        assertEquals(listOf(false, true), vm.uiState.value.openDocuments.map { it.isModified })
        assertNotNull(vm.uiState.value.errorMessage)

        vm.closeAllTabs()
        vm.confirmBatchSaveAndClose()
        assertEquals(listOf(second), vm.uiState.value.openDocuments.map { it.id })
        assertEquals("edit two", vm.uiState.value.activeDocument?.content)
        assertTrue(vm.uiState.value.activeDocument?.isModified == true)

        repo.failingWrites.clear()
        vm.requestCloseActiveTab()
        assertNotNull(vm.uiState.value.pendingCloseDocument)
        vm.confirmSaveAndClose(second)
        assertTrue(vm.uiState.value.openDocuments.isEmpty())
        assertEquals("edit two", repo.files[second])
    }

    @Test
    fun `close all leaves an edit made while saving open`() = runTest {
        val path = "/workspace/notes.txt"
        val repo = FakeEditorStorageRepository(mutableMapOf(path to "original"))
        val vm = EditorViewModel(repo)
        vm.openDocument(WorkspaceNode(path, null, "notes.txt", isDirectory = false))
        vm.updateActiveContent("first edit", 10)
        val write = CompletableDeferred<Unit>()
        repo.writeGate = write

        vm.closeAllTabs()
        vm.confirmBatchSaveAndClose()
        assertTrue(vm.uiState.value.isClosingDocuments)
        vm.updateActiveContent("newer edit", 10)
        write.complete(Unit)

        assertEquals("first edit", repo.files[path])
        assertEquals("newer edit", vm.uiState.value.activeDocument?.content)
        assertTrue(vm.uiState.value.activeDocument?.isModified == true)
    }

    @Test
    fun `recovery keeps missing originals and persists restored content until Save As`() = runTest {
        val missing = "/workspace/missing.txt"
        val existing = "/workspace/live.txt"
        val repo = FakeEditorStorageRepository(mutableMapOf(existing to "current disk text"))
        val snapshots = FakeRecoveryStore(
            snapshot(missing, "unsaved missing"),
            snapshot(existing, "unsaved existing"),
        )
        val vm = EditorViewModel(repo, recoveryStore = snapshots)

        assertTrue(vm.uiState.value.openDocuments.isEmpty())
        assertEquals(listOf(missing, existing), vm.uiState.value.pendingRecoveryDocuments.map { it.uri })
        vm.openDocument(WorkspaceNode(existing, null, "live.txt", isDirectory = false))
        assertTrue(vm.uiState.value.openDocuments.isEmpty())
        assertTrue(vm.restoreRecoveredDocument(missing))
        assertFalse(vm.restoreRecoveredDocument(missing))
        assertTrue(vm.restoreAllRecoveredDocuments())
        assertEquals(listOf(missing, existing), vm.uiState.value.openDocuments.map { it.uri })
        assertEquals("unsaved missing", vm.uiState.value.openDocuments.first().content)
        assertEquals("current disk text", vm.uiState.value.activeDocument?.savedContent)
        assertEquals(mapOf(existing to "current disk text"), repo.files)
        assertEquals(setOf(missing, existing), snapshots.snapshots.keys)
        val restarted = EditorViewModel(repo, recoveryStore = snapshots)
        assertEquals(2, restarted.uiState.value.pendingRecoveryDocuments.size)

        vm.saveDocumentAs(missing, "/workspace", "copy.txt")
        assertEquals("unsaved missing", repo.files["/workspace/copy.txt"])
        assertFalse(repo.files.containsKey(missing))
        assertEquals(setOf(existing), snapshots.snapshots.keys)
    }

    @Test
    fun `discarding recovery once or in bulk preserves originals across restart`() = runTest {
        val path = "/workspace/live.txt"
        val missing = "/workspace/missing.txt"
        val repo = FakeEditorStorageRepository(mutableMapOf(path to "original"))
        val store = FakeRecoveryStore(snapshot(path, "draft"), snapshot(missing, "missing draft"))
        val vm = EditorViewModel(repo, recoveryStore = store)

        store.failingRemovals += path
        vm.discardRecoveredDocument(path)
        assertNotNull(vm.uiState.value.recoveryError)
        assertEquals(2, vm.uiState.value.pendingRecoveryDocuments.size)

        store.failingRemovals.clear()
        vm.discardRecoveredDocument(path)
        assertEquals(listOf(missing), vm.uiState.value.pendingRecoveryDocuments.map { it.id })
        vm.discardAllRecoveredDocuments()
        assertTrue(vm.uiState.value.pendingRecoveryDocuments.isEmpty())
        assertTrue(EditorViewModel(repo, recoveryStore = store).uiState.value.pendingRecoveryDocuments.isEmpty())
        assertEquals(mapOf(path to "original"), repo.files)
    }

    @Test
    fun `debounced snapshots and overlapping flushes retain the latest edit without redundant writes`() = runTest {
        val path = "/workspace/live.txt"
        val repo = FakeEditorStorageRepository(mutableMapOf(path to "original"))
        val store = FakeRecoveryStore()
        val vm = EditorViewModel(repo, recoveryStore = store)
        vm.openDocument(WorkspaceNode(path, null, "live.txt", isDirectory = false))
        vm.updateActiveContent("before debounce", 2)
        testScheduler.advanceTimeBy(999)
        assertTrue(store.snapshots.isEmpty())
        testScheduler.advanceTimeBy(1)
        testScheduler.runCurrent()
        assertEquals("before debounce", store.snapshots[path]?.content)

        val firstWrite = CompletableDeferred<Unit>()
        store.saveGate = firstWrite
        vm.updateActiveContent("first background edit", 3)
        vm.flushRecoverySnapshots()
        vm.updateActiveContent("latest background edit", 4, 9)
        vm.flushRecoverySnapshots()
        vm.flushRecoverySnapshots()
        firstWrite.complete(Unit)
        testScheduler.advanceUntilIdle()

        assertEquals(listOf("before debounce", "first background edit", "latest background edit"), store.writes)
        assertEquals(4, store.snapshots[path]?.cursorOffset)
        assertEquals(9, store.snapshots[path]?.selectionEnd)
        assertEquals("original", repo.files[path])
    }

    @Test
    fun `discard and close cannot be undone by a queued background flush`() = runTest {
        val path = "/workspace/live.txt"
        val repo = FakeEditorStorageRepository(mutableMapOf(path to "original"))
        val store = FakeRecoveryStore()
        val vm = EditorViewModel(repo, recoveryStore = store)
        vm.openDocument(WorkspaceNode(path, null, "live.txt", isDirectory = false))
        vm.updateActiveContent("draft", 5)
        val write = CompletableDeferred<Unit>()
        store.saveGate = write
        vm.flushRecoverySnapshots()
        vm.closeAllTabs()
        vm.confirmBatchDiscardAndClose()
        vm.flushRecoverySnapshots()
        write.complete(Unit)
        testScheduler.advanceUntilIdle()

        assertTrue(vm.uiState.value.openDocuments.isEmpty())
        assertTrue(store.snapshots.isEmpty())
        assertEquals("original", repo.files[path])
    }

    @Test
    fun `folder stays open after a failed save and successful saves are reflected in their tabs`() = runTest {
        val root = "/workspace"
        val first = "$root/first.txt"
        val second = "$root/second.txt"
        val repo = FakeEditorStorageRepository(mutableMapOf(first to "one", second to "two"))
        val vm = EditorViewModel(repo)
        vm.openDocument(WorkspaceNode(first, root, "first.txt", isDirectory = false), root)
        vm.updateActiveContent("edit one", 8)
        vm.openDocument(WorkspaceNode(second, root, "second.txt", isDirectory = false), root)
        vm.updateActiveContent("edit two", 8)
        repo.failingWrites += second

        var result: Boolean? = null
        vm.closeDocumentsForWorkspace(root, saveModifiedFirst = true) { result = it }
        assertEquals(false, result)
        assertEquals(listOf(first, second), vm.uiState.value.openDocuments.map { it.id })
        assertEquals(listOf(false, true), vm.uiState.value.openDocuments.map { it.isModified })
        assertEquals("edit one", repo.files[first])
        assertEquals("two", repo.files[second])
    }

    @Test
    fun `Save As preserves changes made to the destination tab during overwrite`() = runTest {
        val source = "/workspace/source.txt"
        val target = "/workspace/target.txt"
        val repo = FakeEditorStorageRepository(mutableMapOf(source to "source", target to "target"))
        val vm = EditorViewModel(repo)
        vm.openDocument(WorkspaceNode(source, null, "source.txt", isDirectory = false))
        vm.openDocument(WorkspaceNode(target, null, "target.txt", isDirectory = false))
        val write = CompletableDeferred<Unit>()
        repo.writeGate = write

        vm.saveDocumentAs(source, "/workspace", "target.txt")
        vm.confirmSaveAsOverwrite()
        vm.selectTab(target)
        vm.updateActiveContent("new destination changes", 4)
        write.complete(Unit)

        assertEquals("source", repo.files[source])
        assertEquals("source", repo.files[target])
        assertEquals(listOf(source, target), vm.uiState.value.openDocuments.map { it.id })
        assertEquals("new destination changes", vm.uiState.value.activeDocument?.content)
        assertTrue(vm.uiState.value.activeDocument?.isModified == true)
    }

    @Test
    fun `closing folder protects modified project tabs and preserves standalone tabs`() = runTest {
        val projectRoot = "content://tree/demo"
        val repo = FakeEditorStorageRepository(
            files = mutableMapOf(
                "$projectRoot/Main.kt" to "fun main() {}",
                "content://standalone/Notes.txt" to "standalone note",
            ),
        )
        val vm = EditorViewModel(repo)

        val projectFile = WorkspaceNode("$projectRoot/Main.kt", projectRoot, "Main.kt", isDirectory = false)
        val standaloneFile = WorkspaceNode("content://standalone/Notes.txt", null, "Notes.txt", isDirectory = false)

        vm.openDocument(projectFile, workspaceRootUri = projectRoot)
        vm.openDocument(standaloneFile, workspaceRootUri = null)

        // Modify the project file
        vm.selectTab(projectFile.uri)
        vm.updateActiveContent("fun main() { println(1) }", cursorOffset = 5)

        val dirty = vm.getModifiedDocumentsForWorkspace(projectRoot)
        assertEquals(listOf("Main.kt"), dirty.map { it.fileName })

        // Discard and close project docs -> underlying file remains original, standalone stays open
        var completed = false
        vm.closeDocumentsForWorkspace(projectRoot, saveModifiedFirst = false) { completed = it }
        assertTrue(completed)
        assertEquals("fun main() {}", repo.files[projectFile.uri])
        assertEquals(listOf(standaloneFile.uri), vm.uiState.value.openDocuments.map { it.uri })

        // Re-open project file, modify, and save-and-close
        vm.openDocument(projectFile, workspaceRootUri = projectRoot)
        vm.updateActiveContent("fun main() { println(2) }", cursorOffset = 5)
        var savedAndClosed = false
        vm.closeDocumentsForWorkspace(projectRoot, saveModifiedFirst = true) { savedAndClosed = it }
        assertTrue(savedAndClosed)
        assertEquals("fun main() { println(2) }", repo.files[projectFile.uri])
        assertEquals(listOf(standaloneFile.uri), vm.uiState.value.openDocuments.map { it.uri })
    }

    @Test
    fun `search, tab and symbol insertion, jump to line, and runActiveDocument update state accurately`() = runTest {
        val repo = FakeEditorStorageRepository(
            files = mutableMapOf(
                "/tmp/data.json" to "{\n  \"name\": \"Nexcode\",\n  \"tag\": \"nexcode\"\n}",
            ),
        )
        val testDispatchers = NexcodeDispatchers(
            io = testDispatcher,
            default = testDispatcher,
            main = testDispatcher,
        )
        val vm = EditorViewModel(
            repository = repo,
            runManager = RunManager(
                runtimeRegistry = RuntimeRegistry(null),
                javaScriptExecutor = null,
                dispatchers = testDispatchers,
            ),
            searchDispatcher = testDispatcher,
        )
        val jsonNode = WorkspaceNode("/tmp/data.json", "/tmp", "data.json", isDirectory = false)
        vm.openDocument(jsonNode)

        // In-file search with case toggle and navigation
        vm.openSearch()
        vm.updateSearchQuery("nexcode")
        assertEquals(2, vm.uiState.value.findState.matches.size)
        assertEquals(0, vm.uiState.value.findState.activeMatchIndex)
        vm.findNext()
        assertEquals(1, vm.uiState.value.findState.activeMatchIndex)
        vm.findPrevious()
        assertEquals(0, vm.uiState.value.findState.activeMatchIndex)
        vm.toggleMatchCase()
        assertEquals(1, vm.uiState.value.findState.matches.size)
        vm.closeSearch()
        assertFalse(vm.uiState.value.findState.isVisible)

        // Run valid JSON
        vm.runActiveDocument()
        assertTrue(vm.uiState.value.runResult is ExecutionResult.ValidationSuccess)

        // Jump to line 2, column 3 and insert symbol / tab
        vm.jumpToLineAndColumn(2, 3)
        assertEquals(2, vm.uiState.value.activeDocumentSummary.line)
        assertEquals(3, vm.uiState.value.activeDocumentSummary.column)

        vm.insertTabOnActive()
        assertTrue(vm.uiState.value.activeDocument!!.content.contains("\n      \"name\""))

        vm.insertSymbolOnActive("{}")
        assertTrue(vm.uiState.value.activeDocument!!.isModified)

        // Running invalid JSON yields ValidationError
        vm.runActiveDocument()
        assertTrue(vm.uiState.value.runResult is ExecutionResult.ValidationError)

        vm.toggleRunPanelMaximized()
        assertTrue(vm.uiState.value.isRunPanelMaximized)
        vm.dismissRunResult()
        assertNull(vm.uiState.value.runResult)
        assertFalse(vm.uiState.value.isRunPanelMaximized)
    }

    @Test
    fun `local replacements update the unsaved buffer with one undo step per command`() = runTest {
        val path = "/workspace/main.txt"
        val repo = FakeEditorStorageRepository(mutableMapOf(path to "cat catalog Cat cat"))
        val recovery = FakeRecoveryStore()
        val vm = EditorViewModel(repo, recoveryStore = recovery, searchDispatcher = testDispatcher)
        vm.openDocument(WorkspaceNode(path, null, "main.txt", isDirectory = false))
        vm.updateActiveContent("cat catalog Cat cat\ncat", 0)
        vm.openReplace()
        vm.updateSearchQuery("cat")
        vm.updateSearchOptions(SearchOptions(matchCase = true, wholeWord = true))
        assertEquals(3, vm.uiState.value.findState.matches.size)
        vm.updateSearchReplacement("dog")
        vm.replaceSearchMatch()
        assertEquals("dog catalog Cat cat\ncat", vm.uiState.value.activeDocument?.content)
        vm.replaceAllSearchMatches()
        assertEquals("dog catalog Cat dog\ndog", vm.uiState.value.activeDocument?.content)
        assertEquals("Replaced 2 match(es).", vm.uiState.value.findState.notice)
        assertEquals("cat catalog Cat cat", repo.files[path])
        vm.undoActive()
        assertEquals("dog catalog Cat cat\ncat", vm.uiState.value.activeDocument?.content)
        vm.undoActive()
        assertEquals("cat catalog Cat cat\ncat", vm.uiState.value.activeDocument?.content)
        vm.redoActive()
        vm.redoActive()
        vm.flushRecoverySnapshots()
        assertEquals("dog catalog Cat dog\ndog", recovery.snapshots[path]?.content)
        vm.closeSearch()
        assertEquals("dog catalog Cat dog\ndog", vm.uiState.value.activeDocument?.content)
    }

    @Test
    fun `workspace scans buffers and filters and continues past unreadable files`() = runTest {
        val root = temporaryFolder.newFolder("workspace").canonicalFile
        val one = File(root, "one.kt").path
        val two = File(root, "two.kt").path
        val skipped = File(root, "unreadable.kt").path
        val large = File(root, "huge.kt").path
        val binary = File(root, "image.png").path
        val ignored = File(root, "build").path
        val excluded = File(root, "test.kt").path
        val outside = File(temporaryFolder.root, "outside.kt").canonicalPath
        val repo = FakeEditorStorageRepository(mutableMapOf(one to "old", two to "cat\ncat", excluded to "cat"))
        repo.searchListings[root.path] = listOf(
            fileNode(one), fileNode(two), fileNode(skipped),
            fileNode(large).copy(sizeBytes = 9_000_000), fileNode(binary), fileNode(excluded),
            fileNode(ignored).copy(isDirectory = true), fileNode(outside),
        )
        val outcome = WorkspaceSearch(repo).search(
            WorkspaceSearchRequest(root.path, "cat", SearchOptions(), include = "*.kt, *.png", exclude = "test.kt"),
            mapOf(one to "unsaved cat"),
        )
        assertEquals(listOf("one.kt", "two.kt"), outcome.groups.map { it.path })
        assertEquals(3, outcome.matches)
        assertEquals(listOf(1, 2), outcome.groups.last().hits.map { it.line })
        assertEquals(4, outcome.skipped)
        assertTrue(outcome.issues.any { it.contains("unreadable.kt") })
        assertTrue(repo.readPaths.none { it in setOf(one, large, binary, excluded, outside) })
        assertFalse(ignored in repo.listedPaths)
    }

    @Test
    fun `workspace cancellation aborts a suspended read and discards previous results`() = runTest {
        val root = temporaryFolder.newFolder("cancel").canonicalFile
        val path = File(root, "waiting.kt").path
        val repo = FakeEditorStorageRepository(mutableMapOf(path to "cat"))
        repo.searchListings[root.path] = listOf(fileNode(path))
        repo.readGate = CompletableDeferred()
        val vm = EditorViewModel(repo, searchDispatcher = testDispatcher)
        val controller = WorkspaceSearchController(vm, backgroundScope, testDispatcher)

        controller.submit(WorkspaceSearchRequest(root.path, "cat", SearchOptions()))
        testScheduler.runCurrent()
        assertEquals(SearchOperation.SEARCH, controller.state.value.operation)
        assertTrue(path in repo.readPaths)
        controller.cancel()
        assertTrue(controller.state.value.cancelled)
        repo.readGate?.complete(Unit)
        testScheduler.runCurrent()
        assertNull(controller.state.value.results)
    }

    @Test
    fun `workspace preview confirms selected edits as recoverable buffers and skips external conflicts`() = runTest {
        val root = temporaryFolder.newFolder("replace").canonicalFile
        val first = File(root, "first.kt").path
        val second = File(root, "second.kt").path
        val third = File(root, "third.kt").path
        val repo = FakeEditorStorageRepository(mutableMapOf(first to "old", second to "cat cat", third to "cat"))
        repo.searchListings[root.path] = listOf(fileNode(first), fileNode(second), fileNode(third))
        val recovery = FakeRecoveryStore()
        val editor = EditorViewModel(repo, recoveryStore = recovery, searchDispatcher = testDispatcher)
        editor.openDocument(fileNode(first), root.path)
        editor.updateActiveContent("cat", 0)
        val controller = WorkspaceSearchController(editor, backgroundScope, testDispatcher)
        controller.submit(WorkspaceSearchRequest(root.path, "cat", SearchOptions()))
        testScheduler.runCurrent()
        assertEquals(4, controller.state.value.results?.matches)
        controller.preview("dog")
        testScheduler.runCurrent()
        assertEquals("cat", editor.uiState.value.activeDocument?.content)
        assertEquals(1, editor.uiState.value.openDocuments.size)

        controller.select(second, setOf(1), false)
        repo.files[third] = "externally edited"
        // The replace operation must stay safe even if writing the original would fail.
        repo.failingWrites += second
        controller.apply()
        testScheduler.runCurrent()
        val applied = controller.state.value.staged
        assertEquals(listOf("first.kt", "second.kt"), applied?.files)
        assertEquals(2, applied?.matches)
        assertTrue(applied?.issues?.any { it.contains("third.kt") } == true)
        assertEquals(mapOf(first to "old", second to "cat cat", third to "externally edited"), repo.files)
        assertEquals("dog", recovery.snapshots[first]?.content)
        assertEquals("dog cat", recovery.snapshots[second]?.content)

        editor.selectTab(second)
        editor.undoActive()
        assertEquals("cat cat", editor.uiState.value.activeDocument?.content)
        editor.redoActive()
        assertEquals("dog cat", editor.uiState.value.activeDocument?.content)
        editor.saveAllDocuments()
        assertEquals("dog", repo.files[first])
        assertEquals("cat cat", repo.files[second])
        assertTrue(editor.uiState.value.activeDocument?.isModified == true)
    }

    private fun fileNode(path: String): WorkspaceNode =
        WorkspaceNode(path, File(path).parent, File(path).name, isDirectory = false)

    @Test
    fun `saveDocumentAs validates names, preserves original file, updates active tab and supports content uris`() = runTest {
        val repo = FakeEditorStorageRepository(
            files = mutableMapOf(
                "content://external/doc/source.txt" to "original content",
            ),
        )
        val vm = EditorViewModel(repo)
        val sourceNode = WorkspaceNode(
            uri = "content://external/doc/source.txt",
            parentUri = null,
            name = "source.txt",
            isDirectory = false,
        )
        vm.openDocument(sourceNode)
        vm.updateActiveContent("updated draft", cursorOffset = 7)

        // Invalid name is rejected without touching storage or tab
        vm.saveDocumentAs(
            docId = sourceNode.uri,
            targetDirectoryPath = "/workspace/demo",
            newFileName = "bad/name.kt",
        )
        assertNotNull(vm.uiState.value.errorMessage)
        assertEquals(sourceNode.uri, vm.uiState.value.activeDocumentId)
        assertEquals("original content", repo.files[sourceNode.uri])
        vm.dismissError()

        // Valid Save As to new local path updates tab, language, saved state and preserves original content://
        var callbackPath: String? = null
        vm.saveDocumentAs(
            docId = sourceNode.uri,
            targetDirectoryPath = "/workspace/demo",
            newFileName = "Main.kt",
            workspaceRootUri = "/workspace/demo",
            onSaved = { callbackPath = it },
        )

        val expectedTarget = "/workspace/demo/Main.kt"
        assertEquals(expectedTarget, callbackPath)
        assertEquals("original content", repo.files[sourceNode.uri])
        assertEquals("updated draft", repo.files[expectedTarget])
        val active = vm.uiState.value.activeDocument!!
        assertEquals(expectedTarget, active.id)
        assertEquals(expectedTarget, active.uri)
        assertEquals("Main.kt", active.fileName)
        assertEquals(SupportedLanguage.KOTLIN, active.language)
        assertEquals("/workspace/demo", active.workspaceRootUri)
        assertFalse(active.isModified)
        // Undo history is preserved on the renamed tab
        assertTrue(vm.uiState.value.activeDocumentSummary.canUndo)
    }

    @Test
    fun `saveDocumentAs prompts before overwriting existing file and handles cancel vs confirm`() = runTest {
        val repo = FakeEditorStorageRepository(
            files = mutableMapOf(
                "/workspace/demo/draft.txt" to "draft initial",
                "/workspace/demo/existing.txt" to "keep me safe",
            ),
        )
        val vm = EditorViewModel(repo)
        val draftNode = WorkspaceNode("/workspace/demo/draft.txt", "/workspace/demo", "draft.txt", isDirectory = false)
        vm.openDocument(draftNode, workspaceRootUri = "/workspace/demo")
        vm.updateActiveContent("new draft body", cursorOffset = 4)

        // Attempt Save As onto existing.txt -> should ask confirmation instead of overwriting
        vm.saveDocumentAs(
            docId = draftNode.uri,
            targetDirectoryPath = "/workspace/demo",
            newFileName = "existing.txt",
            workspaceRootUri = "/workspace/demo",
        )
        val pending = vm.uiState.value.pendingSaveAsOverwrite
        assertNotNull(pending)
        assertEquals("keep me safe", repo.files["/workspace/demo/existing.txt"])
        assertEquals(draftNode.uri, vm.uiState.value.activeDocumentId)

        // Cancel preserves original tab, modified content, and existing file
        vm.dismissSaveAsOverwrite()
        assertNull(vm.uiState.value.pendingSaveAsOverwrite)
        assertEquals("keep me safe", repo.files["/workspace/demo/existing.txt"])
        assertEquals("draft initial", repo.files[draftNode.uri])
        assertEquals(draftNode.uri, vm.uiState.value.activeDocumentId)
        assertTrue(vm.uiState.value.activeDocument!!.isModified)

        // Trigger again and confirm overwrite -> replaces existing.txt, keeps draft.txt intact
        vm.saveDocumentAs(
            docId = draftNode.uri,
            targetDirectoryPath = "/workspace/demo",
            newFileName = "existing.txt",
            workspaceRootUri = "/workspace/demo",
        )
        var overwrittenPath: String? = null
        vm.confirmSaveAsOverwrite { overwrittenPath = it }
        assertEquals("/workspace/demo/existing.txt", overwrittenPath)
        assertNull(vm.uiState.value.pendingSaveAsOverwrite)
        assertEquals("new draft body", repo.files["/workspace/demo/existing.txt"])
        assertEquals("draft initial", repo.files[draftNode.uri])
        assertEquals("/workspace/demo/existing.txt", vm.uiState.value.activeDocumentId)
        assertFalse(vm.uiState.value.activeDocument!!.isModified)
    }

    @Test
    fun `saveDocumentAs protects unsaved changes in another open tab and merges clean duplicate tab on overwrite`() = runTest {
        val repo = FakeEditorStorageRepository(
            files = mutableMapOf(
                "/workspace/demo/source.kt" to "val x = 1",
                "/workspace/demo/target.kt" to "val target = 0",
            ),
        )
        val vm = EditorViewModel(repo)
        val sourceNode = WorkspaceNode("/workspace/demo/source.kt", "/workspace/demo", "source.kt", isDirectory = false)
        val targetNode = WorkspaceNode("/workspace/demo/target.kt", "/workspace/demo", "target.kt", isDirectory = false)

        vm.openDocument(sourceNode)
        vm.openDocument(targetNode)

        // Dirty target.kt
        vm.selectTab(targetNode.uri)
        vm.updateActiveContent("val target = 999 // unsaved", cursorOffset = 5)

        // Switch to source.kt and try Save As target.kt -> must block and preserve target.kt's unsaved edits
        vm.selectTab(sourceNode.uri)
        vm.updateActiveContent("val x = 2", cursorOffset = 5)
        vm.saveDocumentAs(
            docId = sourceNode.uri,
            targetDirectoryPath = "/workspace/demo",
            newFileName = "target.kt",
        )
        assertNull(vm.uiState.value.pendingSaveAsOverwrite)
        assertTrue(vm.uiState.value.errorMessage.orEmpty().contains("unsaved changes"))
        assertEquals(2, vm.uiState.value.openTabCount)
        assertEquals("val target = 999 // unsaved", vm.uiState.value.openDocuments.first { it.id == targetNode.uri }.content)
        assertEquals("val target = 0", repo.files[targetNode.uri])

        // Now save target.kt so it is clean, then Save As from source.kt -> asks overwrite, then merges clean duplicate tab
        vm.dismissError()
        vm.selectTab(targetNode.uri)
        vm.saveActiveDocument()
        vm.selectTab(sourceNode.uri)
        vm.saveDocumentAs(
            docId = sourceNode.uri,
            targetDirectoryPath = "/workspace/demo",
            newFileName = "target.kt",
        )
        assertNotNull(vm.uiState.value.pendingSaveAsOverwrite)
        vm.confirmSaveAsOverwrite()

        assertEquals(1, vm.uiState.value.openTabCount)
        assertEquals(targetNode.uri, vm.uiState.value.activeDocumentId)
        assertEquals("val x = 2", repo.files[targetNode.uri])
        assertEquals("val x = 1", repo.files[sourceNode.uri])
    }
}

private class FakeEditorStorageRepository(
    val files: MutableMap<String, String>,
) : WorkspaceStorageRepository {
    override suspend fun openProjectTree(treeUriString: String): StorageOperationResult<WorkspaceNode> =
        StorageOperationResult.Failure("Unused")

    override suspend fun createProject(
        parentDirUriString: String,
        projectName: String,
        template: ProjectTemplate,
    ): StorageOperationResult<WorkspaceNode> = StorageOperationResult.Failure("Unused")

    override suspend fun listChildren(
        directoryUriString: String,
        depth: Int,
    ): StorageOperationResult<List<WorkspaceNode>> {
        listedPaths += directoryUriString
        searchListings[directoryUriString]?.let { return StorageOperationResult.Success(it) }
        val normalizedDir = directoryUriString.replace('\\', '/').trimEnd('/')
        val prefix = "$normalizedDir/"
        val nodes = files.keys
            .filter { path ->
                val norm = path.replace('\\', '/')
                norm.startsWith(prefix) && !norm.removePrefix(prefix).contains('/')
            }
            .map { path ->
                val name = path.substringAfterLast('/')
                WorkspaceNode(
                    uri = path,
                    parentUri = normalizedDir,
                    name = name,
                    isDirectory = false,
                    depth = depth,
                )
            }
        return StorageOperationResult.Success(nodes)
    }

    override suspend fun createFile(
        parentDirUriString: String,
        fileName: String,
        initialContent: String,
    ): StorageOperationResult<WorkspaceNode> = StorageOperationResult.Failure("Unused")

    override suspend fun createDirectory(
        parentDirUriString: String,
        folderName: String,
    ): StorageOperationResult<WorkspaceNode> = StorageOperationResult.Failure("Unused")

    override suspend fun renameNode(
        node: WorkspaceNode,
        newName: String,
    ): StorageOperationResult<WorkspaceNode> = StorageOperationResult.Failure("Unused")

    override suspend fun deleteNode(node: WorkspaceNode): StorageOperationResult<Unit> =
        StorageOperationResult.Success(Unit)

    override suspend fun copyNode(
        source: WorkspaceNode,
        targetDirectory: WorkspaceNode,
    ): StorageOperationResult<WorkspaceNode> = StorageOperationResult.Failure("Unused")

    override suspend fun moveNode(
        source: WorkspaceNode,
        targetDirectory: WorkspaceNode,
    ): StorageOperationResult<WorkspaceNode> = StorageOperationResult.Failure("Unused")

    override suspend fun resolveSingleDocument(documentUriString: String): StorageOperationResult<WorkspaceNode> =
        StorageOperationResult.Failure("Unused")

    val searchListings = mutableMapOf<String, List<WorkspaceNode>>()
    val listedPaths = mutableListOf<String>()
    val readPaths = mutableListOf<String>()
    var readGate: CompletableDeferred<Unit>? = null

    override suspend fun readTextFile(fileUriString: String): StorageOperationResult<String> {
        readPaths += fileUriString
        readGate?.await()
        val text = files[fileUriString] ?: return StorageOperationResult.Failure("Missing")
        return StorageOperationResult.Success(text)
    }

    val failingWrites = mutableSetOf<String>()
    var writeGate: CompletableDeferred<Unit>? = null

    override suspend fun writeTextFile(fileUriString: String, content: String): StorageOperationResult<Unit> {
        writeGate?.await()
        if (fileUriString in failingWrites) return StorageOperationResult.Failure("Write failed")
        files[fileUriString] = content
        return StorageOperationResult.Success(Unit)
    }

    override suspend fun getRecentProjects(): List<RecentProject> = emptyList()

    override suspend fun removeRecentProject(treeUriString: String): List<RecentProject> = emptyList()

    override fun hasPersistedPermission(treeUriString: String): Boolean = true

    override fun hasAllFilesAccess(): Boolean = true

    override fun getNexcodeSandboxPath(): String = "/data/user/0/com.nexcode.ide/files/workspaces"

    override fun getDefaultStorageRoots() = emptyList<com.nexcode.ide.core.model.StorageRootLocation>()

    override suspend fun getStartupConfig(): StorageOnboardingConfig = StorageOnboardingConfig(hasCompletedSetup = true)

    override suspend fun markOnboardingCompleted(workspaceUri: String?) = Unit

    override suspend fun saveLastWorkspaceUri(workspaceUri: String?) = Unit

    override suspend fun markAllFilesPermissionState(granted: Boolean) = Unit

    override fun evaluateStorageDiagnostics(): StorageAccessDiagnostics = StorageAccessDiagnostics(
        sdkInt = 35,
        safSupported = false,
        persistedTreeCount = 0,
        supportsManageExternalStorageApi = true,
        isManageExternalStorageDeclared = true,
        isManageExternalStorageGranted = true,
    )
}

private fun snapshot(uri: String, content: String) = DocumentSnapshot(
    documentId = uri,
    uri = uri,
    fileName = uri.substringAfterLast('/'),
    language = SupportedLanguage.fromExtension("txt"),
    content = content,
    savedContent = "original",
)

private class FakeRecoveryStore(vararg initialSnapshots: DocumentSnapshot) : DocumentRecoveryStore {
    val snapshots = initialSnapshots.associateBy { it.documentId }.toMutableMap()
    val writes = mutableListOf<String>()
    val failingRemovals = mutableSetOf<String>()
    var saveGate: CompletableDeferred<Unit>? = null

    override suspend fun saveSnapshot(snapshot: DocumentSnapshot) {
        saveGate?.also { saveGate = null }?.await()
        writes += snapshot.content
        snapshots[snapshot.documentId] = snapshot
    }

    override suspend fun removeSnapshot(documentId: String) {
        if (documentId in failingRemovals) throw IOException("Could not delete snapshot")
        snapshots.remove(documentId)
    }

    override suspend fun loadAllSnapshots(): List<DocumentSnapshot> = snapshots.values.toList()

    override suspend fun clearAllSnapshots() = snapshots.clear()
}
