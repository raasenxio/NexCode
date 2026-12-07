package com.nexcode.ide.feature.workspace

import com.nexcode.ide.core.model.ProjectTemplate
import com.nexcode.ide.core.model.RecentProject
import com.nexcode.ide.core.model.StorageAccessDiagnostics
import com.nexcode.ide.core.model.StorageOnboardingConfig
import com.nexcode.ide.core.model.StorageRootLocation
import com.nexcode.ide.core.model.WorkspaceNode
import com.nexcode.ide.core.storage.StorageOperationResult
import com.nexcode.ide.core.storage.WorkspaceFileValidator
import com.nexcode.ide.core.storage.WorkspaceStorageRepository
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

@OptIn(ExperimentalCoroutinesApi::class)
class WorkspaceViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `opening folder loads tree and supports create rename copy move delete`() = runTest {
        val repo = InMemoryWorkspaceRepository()
        val vm = WorkspaceViewModel(repo)

        vm.openFolderUri("/storage/emulated/0/demo")

        assertTrue(vm.uiState.value.activeProject.isOpen)
        assertEquals("demo", vm.uiState.value.activeProject.name)
        assertEquals(listOf("src", "README.md"), vm.uiState.value.visibleItems.map { it.node.name })

        // Expand src folder
        val srcNode = vm.uiState.value.visibleItems.first { it.node.name == "src" }.node
        vm.toggleFolderExpanded(srcNode)
        assertEquals(
            listOf("src", "Main.kt", "README.md"),
            vm.uiState.value.visibleItems.map { it.node.name },
        )

        // Create file inside src
        vm.confirmCreateFile(srcNode, "Helper.kt")
        assertTrue(vm.uiState.value.visibleItems.any { it.node.name == "Helper.kt" })

        // Rename Helper.kt -> Utils.kt
        val helper = vm.uiState.value.visibleItems.first { it.node.name == "Helper.kt" }.node
        vm.confirmRename(helper, "Utils.kt")
        assertTrue(vm.uiState.value.visibleItems.any { it.node.name == "Utils.kt" })
        assertFalse(vm.uiState.value.visibleItems.any { it.node.name == "Helper.kt" })

        // Copy Utils.kt to root
        val utils = vm.uiState.value.visibleItems.first { it.node.name == "Utils.kt" }.node
        val root = vm.uiState.value.rootNode!!
        vm.confirmTransferTo(utils, root, TransferMode.COPY)
        assertEquals(2, vm.uiState.value.visibleItems.count { it.node.name == "Utils.kt" })

        // Delete copied root/Utils.kt
        val rootUtils = vm.uiState.value.visibleItems.last { it.node.name == "Utils.kt" }.node
        vm.confirmDelete(rootUtils)
        assertEquals(1, vm.uiState.value.visibleItems.count { it.node.name == "Utils.kt" })

        // Move src/Utils.kt to root
        val srcUtils = vm.uiState.value.visibleItems.first { it.node.name == "Utils.kt" }.node
        vm.confirmTransferTo(srcUtils, root, TransferMode.MOVE)
        val movedUtils = vm.uiState.value.visibleItems.first { it.node.name == "Utils.kt" }.node
        assertEquals(root.uri, movedUtils.parentUri)
        assertNull(vm.uiState.value.errorMessage)
    }

    @Test
    fun `creating project populates template and opens workspace`() = runTest {
        val repo = InMemoryWorkspaceRepository()
        val vm = WorkspaceViewModel(repo)

        vm.confirmCreateProject("/storage/emulated/0/base", "WebSample", ProjectTemplate.WEB)

        assertTrue(vm.uiState.value.activeProject.isOpen)
        assertEquals("WebSample", vm.uiState.value.activeProject.name)
        val names = vm.uiState.value.visibleItems.map { it.node.name }
        assertTrue("index.html" in names)
        assertTrue("styles.css" in names)
        assertTrue("app.js" in names)
        assertNotNull(vm.uiState.value.rootNode)
    }

    @Test
    fun `first launch shows welcome screen and completes setup when permission granted on resume`() = runTest {
        val repo = InMemoryWorkspaceRepository(
            initialStartupConfig = StorageOnboardingConfig(
                hasCompletedSetup = false,
                lastWorkspaceUri = null,
                wasAllFilesAccessGranted = false,
            ),
            allFilesGrantedInitial = false,
        )
        val vm = WorkspaceViewModel(repo)

        assertTrue(vm.uiState.value.startupChecked)
        assertTrue(vm.uiState.value.requiresInitialSetup)
        assertFalse(vm.uiState.value.hasAllFilesAccess)
        assertFalse(vm.uiState.value.activeProject.isOpen)

        // Simulate returning after granting access in Android Settings
        vm.markAwaitingSettingsReturn()
        repo.allFilesGranted = true
        vm.refreshStoragePermissionState()

        assertFalse(vm.uiState.value.requiresInitialSetup)
        assertTrue(vm.uiState.value.hasAllFilesAccess)
        assertTrue(repo.getStartupConfig().hasCompletedSetup)
        assertTrue(repo.getStartupConfig().wasAllFilesAccessGranted)
        assertFalse(WorkspaceViewModel(repo).uiState.value.requiresInitialSetup)
    }

    @Test
    fun `returning without granting access keeps welcome and permits an explicit retry`() = runTest {
        val repo = InMemoryWorkspaceRepository(
            initialStartupConfig = StorageOnboardingConfig(),
            allFilesGrantedInitial = false,
        )
        val vm = WorkspaceViewModel(repo)

        vm.markAwaitingSettingsReturn()
        vm.refreshStoragePermissionState()

        assertTrue(vm.uiState.value.requiresInitialSetup)
        assertFalse(vm.uiState.value.awaitingSettingsReturn)
        assertFalse(vm.uiState.value.hasAllFilesAccess)
        assertFalse(vm.uiState.value.permissionRevokedBanner)
        assertFalse(repo.getStartupConfig().hasCompletedSetup)

        vm.markAwaitingSettingsReturn()
        repo.allFilesGranted = true
        vm.refreshStoragePermissionState()
        assertFalse(vm.uiState.value.requiresInitialSetup)
    }

    @Test
    fun `startup finishes onboarding if Android granted access while the app was stopped`() = runTest {
        val repo = InMemoryWorkspaceRepository(
            initialStartupConfig = StorageOnboardingConfig(),
            allFilesGrantedInitial = true,
        )
        val vm = WorkspaceViewModel(repo)

        assertTrue(vm.uiState.value.startupChecked)
        assertFalse(vm.uiState.value.requiresInitialSetup)
        assertTrue(repo.getStartupConfig().hasCompletedSetup)
        assertTrue(repo.getStartupConfig().wasAllFilesAccessGranted)
        assertFalse(vm.uiState.value.activeProject.isOpen)
    }

    @Test
    fun `existing setup without file access remains complete for Sandbox users`() = runTest {
        val config = StorageOnboardingConfig(hasCompletedSetup = true)
        val repo = InMemoryWorkspaceRepository(initialStartupConfig = config, allFilesGrantedInitial = false)
        val vm = WorkspaceViewModel(repo)

        vm.refreshStoragePermissionState()

        assertFalse(vm.uiState.value.requiresInitialSetup)
        assertFalse(vm.uiState.value.permissionRevokedBanner)
        assertEquals(config, repo.getStartupConfig())
        assertEquals(repo.getNexcodeSandboxPath(), vm.uiState.value.sandboxPath)
    }

    @Test
    fun `revoking All Files Access clears external workspace and shows revocation banner`() = runTest {
        val repo = InMemoryWorkspaceRepository(
            initialStartupConfig = StorageOnboardingConfig(
                hasCompletedSetup = true,
                lastWorkspaceUri = "/storage/emulated/0/demo",
                wasAllFilesAccessGranted = true,
            ),
            allFilesGrantedInitial = true,
        )
        val vm = WorkspaceViewModel(repo)

        assertTrue(vm.uiState.value.activeProject.isOpen)
        assertTrue(vm.uiState.value.hasAllFilesAccess)
        assertFalse(vm.uiState.value.permissionRevokedBanner)

        // User revokes MANAGE_EXTERNAL_STORAGE in System Settings and returns
        repo.allFilesGranted = false
        vm.refreshStoragePermissionState()

        assertFalse(vm.uiState.value.hasAllFilesAccess)
        assertTrue(vm.uiState.value.permissionRevokedBanner)
        assertFalse(vm.uiState.value.activeProject.isOpen)
        assertNotNull(vm.uiState.value.errorMessage)
    }

    @Test
    fun `subsequent launch restores persisted workspace and closeProject clears tree without deleting files`() = runTest {
        val repo = InMemoryWorkspaceRepository(
            initialStartupConfig = StorageOnboardingConfig(
                hasCompletedSetup = true,
                lastWorkspaceUri = "/storage/emulated/0/demo",
                wasAllFilesAccessGranted = true,
            ),
            allFilesGrantedInitial = true,
        )
        val vm = WorkspaceViewModel(repo)

        assertTrue(vm.uiState.value.startupChecked)
        assertFalse(vm.uiState.value.requiresInitialSetup)
        assertTrue(vm.uiState.value.activeProject.isOpen)
        assertEquals("demo", vm.uiState.value.activeProject.name)
        assertTrue(vm.uiState.value.visibleItems.isNotEmpty())

        // Switch workspace
        vm.openFolderUri("/storage/emulated/0/base")
        assertEquals("base", vm.uiState.value.activeProject.name)
        assertEquals("/storage/emulated/0/base", repo.getStartupConfig().lastWorkspaceUri)

        // Close folder: explorer clears, no active project, physical files remain untouched
        vm.closeProject()
        assertFalse(vm.uiState.value.activeProject.isOpen)
        assertNull(vm.uiState.value.rootNode)
        assertTrue(vm.uiState.value.visibleItems.isEmpty())
        assertNull(repo.getStartupConfig().lastWorkspaceUri)
        assertEquals("# Demo", repo.readTextFile("/storage/emulated/0/demo/README.md").let {
            (it as StorageOperationResult.Success).data
        })
    }
}

private class InMemoryWorkspaceRepository(
    initialStartupConfig: StorageOnboardingConfig = StorageOnboardingConfig(
        hasCompletedSetup = true,
        lastWorkspaceUri = null,
        wasAllFilesAccessGranted = true,
    ),
    allFilesGrantedInitial: Boolean = true,
) : WorkspaceStorageRepository {
    private val nodes = linkedMapOf<String, WorkspaceNode>()
    private val contents = linkedMapOf<String, String>()
    private val recents = mutableListOf<RecentProject>()
    private var startupConfig = initialStartupConfig
    var allFilesGranted: Boolean = allFilesGrantedInitial

    init {
        val root = WorkspaceNode("/storage/emulated/0/demo", null, "demo", isDirectory = true, depth = 0)
        val src = WorkspaceNode("/storage/emulated/0/demo/src", root.uri, "src", isDirectory = true, depth = 0)
        val readme = WorkspaceNode("/storage/emulated/0/demo/README.md", root.uri, "README.md", isDirectory = false, depth = 0)
        val main = WorkspaceNode("/storage/emulated/0/demo/src/Main.kt", src.uri, "Main.kt", isDirectory = false, depth = 1)
        listOf(root, src, readme, main).forEach { nodes[it.uri] = it }
        contents[readme.uri] = "# Demo"
        contents[main.uri] = "fun main() {}"

        nodes["/storage/emulated/0/base"] = WorkspaceNode("/storage/emulated/0/base", null, "base", isDirectory = true, depth = 0)
    }

    override suspend fun openProjectTree(treeUriString: String): StorageOperationResult<WorkspaceNode> {
        val root = nodes[treeUriString] ?: return StorageOperationResult.Failure("Not found")
        recents.removeAll { it.treeUri == treeUriString }
        recents.add(0, RecentProject(root.name, root.uri, System.currentTimeMillis(), true))
        startupConfig = startupConfig.copy(hasCompletedSetup = true, lastWorkspaceUri = treeUriString)
        return StorageOperationResult.Success(root)
    }

    override suspend fun createProject(
        parentDirUriString: String,
        projectName: String,
        template: ProjectTemplate,
    ): StorageOperationResult<WorkspaceNode> {
        val dirUri = "$parentDirUriString/$projectName"
        val dir = WorkspaceNode(dirUri, parentDirUriString, projectName, isDirectory = true, depth = 0)
        nodes[dirUri] = dir
        val starterFiles = when (template) {
            ProjectTemplate.EMPTY -> listOf("README.md")
            ProjectTemplate.WEB -> listOf("README.md", "index.html", "styles.css", "app.js")
            ProjectTemplate.KOTLIN -> listOf("README.md")
            ProjectTemplate.PYTHON -> listOf("README.md", "main.py", "requirements.txt")
        }
        starterFiles.forEach { name ->
            val fUri = "$dirUri/$name"
            nodes[fUri] = WorkspaceNode(fUri, dirUri, name, isDirectory = false, depth = 1)
            contents[fUri] = ""
        }
        startupConfig = startupConfig.copy(hasCompletedSetup = true, lastWorkspaceUri = dirUri)
        return StorageOperationResult.Success(dir)
    }

    override suspend fun listChildren(
        directoryUriString: String,
        depth: Int,
    ): StorageOperationResult<List<WorkspaceNode>> {
        val children = nodes.values.filter { it.parentUri == directoryUriString }
            .map { it.copy(depth = depth) }
        return StorageOperationResult.Success(WorkspaceFileValidator.sortNodes(children))
    }

    override suspend fun createFile(
        parentDirUriString: String,
        fileName: String,
        initialContent: String,
    ): StorageOperationResult<WorkspaceNode> {
        val uri = "$parentDirUriString/$fileName"
        val node = WorkspaceNode(uri, parentDirUriString, fileName, isDirectory = false)
        nodes[uri] = node
        contents[uri] = initialContent
        return StorageOperationResult.Success(node)
    }

    override suspend fun createDirectory(
        parentDirUriString: String,
        folderName: String,
    ): StorageOperationResult<WorkspaceNode> {
        val uri = "$parentDirUriString/$folderName"
        val node = WorkspaceNode(uri, parentDirUriString, folderName, isDirectory = true)
        nodes[uri] = node
        return StorageOperationResult.Success(node)
    }

    override suspend fun renameNode(
        node: WorkspaceNode,
        newName: String,
    ): StorageOperationResult<WorkspaceNode> {
        val updated = node.copy(uri = "${node.parentUri}/$newName", name = newName)
        nodes.remove(node.uri)
        nodes[updated.uri] = updated
        contents.remove(node.uri)?.let { contents[updated.uri] = it }
        return StorageOperationResult.Success(updated)
    }

    override suspend fun deleteNode(node: WorkspaceNode): StorageOperationResult<Unit> {
        nodes.remove(node.uri)
        contents.remove(node.uri)
        return StorageOperationResult.Success(Unit)
    }

    override suspend fun copyNode(
        source: WorkspaceNode,
        targetDirectory: WorkspaceNode,
    ): StorageOperationResult<WorkspaceNode> {
        val newUri = "${targetDirectory.uri}/${source.name}"
        val copied = source.copy(uri = newUri, parentUri = targetDirectory.uri)
        nodes[newUri] = copied
        contents[source.uri]?.let { contents[newUri] = it }
        return StorageOperationResult.Success(copied)
    }

    override suspend fun moveNode(
        source: WorkspaceNode,
        targetDirectory: WorkspaceNode,
    ): StorageOperationResult<WorkspaceNode> {
        val newUri = "${targetDirectory.uri}/${source.name}"
        val moved = source.copy(uri = newUri, parentUri = targetDirectory.uri)
        nodes.remove(source.uri)
        nodes[newUri] = moved
        contents.remove(source.uri)?.let { contents[newUri] = it }
        return StorageOperationResult.Success(moved)
    }

    override suspend fun resolveSingleDocument(documentUriString: String): StorageOperationResult<WorkspaceNode> {
        return nodes[documentUriString]?.let { StorageOperationResult.Success(it) }
            ?: StorageOperationResult.Failure("Not found")
    }

    override suspend fun readTextFile(fileUriString: String): StorageOperationResult<String> {
        return StorageOperationResult.Success(contents[fileUriString].orEmpty())
    }

    override suspend fun writeTextFile(fileUriString: String, content: String): StorageOperationResult<Unit> {
        contents[fileUriString] = content
        return StorageOperationResult.Success(Unit)
    }

    override suspend fun getRecentProjects(): List<RecentProject> = recents.toList()

    override suspend fun removeRecentProject(treeUriString: String): List<RecentProject> {
        recents.removeAll { it.treeUri == treeUriString }
        return recents.toList()
    }

    override fun hasPersistedPermission(treeUriString: String): Boolean {
        return allFilesGranted || treeUriString.startsWith("/data/user/0/com.nexcode.ide")
    }

    override fun hasAllFilesAccess(): Boolean = allFilesGranted

    override fun getNexcodeSandboxPath(): String = "/data/user/0/com.nexcode.ide/files/workspaces"

    override fun getDefaultStorageRoots(): List<StorageRootLocation> {
        return listOf(
            StorageRootLocation(
                name = "NEXCODE Sandbox",
                path = getNexcodeSandboxPath(),
                description = "App-private workspaces",
                requiresAllFilesAccess = false,
            ),
        )
    }

    override suspend fun getStartupConfig(): StorageOnboardingConfig = startupConfig

    override suspend fun markOnboardingCompleted(workspaceUri: String?) {
        startupConfig = startupConfig.copy(
            hasCompletedSetup = true,
            lastWorkspaceUri = workspaceUri ?: startupConfig.lastWorkspaceUri,
        )
    }

    override suspend fun saveLastWorkspaceUri(workspaceUri: String?) {
        startupConfig = startupConfig.copy(
            hasCompletedSetup = true,
            lastWorkspaceUri = workspaceUri,
        )
    }

    override suspend fun markAllFilesPermissionState(granted: Boolean) {
        if (granted) {
            startupConfig = startupConfig.copy(wasAllFilesAccessGranted = true)
        }
    }

    override fun evaluateStorageDiagnostics(): StorageAccessDiagnostics = StorageAccessDiagnostics(
        sdkInt = 35,
        safSupported = false,
        persistedTreeCount = 1,
        supportsManageExternalStorageApi = true,
        isManageExternalStorageDeclared = true,
        isManageExternalStorageGranted = allFilesGranted,
        isAllFilesAccessGranted = allFilesGranted,
    )
}
