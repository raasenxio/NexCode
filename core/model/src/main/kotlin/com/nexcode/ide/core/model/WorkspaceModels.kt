package com.nexcode.ide.core.model

/**
 * File type taxonomy for workspace icon differentiation and editor compatibility.
 */
enum class WorkspaceFileType(
    val badge: String,
    val isEditableText: Boolean,
) {
    FOLDER("DIR", false),
    HTML("HTML", true),
    CSS("CSS", true),
    JAVASCRIPT("JS", true),
    TYPESCRIPT("TS", true),
    PYTHON("PY", true),
    JAVA("JAVA", true),
    KOTLIN("KT", true),
    C("C", true),
    CPP("C++", true),
    JSON("JSON", true),
    XML("XML", true),
    MARKDOWN("MD", true),
    SQL("SQL", true),
    YAML("YML", true),
    IMAGE("IMG", false),
    CONFIG("CFG", true),
    TEXT("TXT", true),
    BINARY("BIN", false),
    ;

    companion object {
        private val configExtensions = setOf(
            "properties", "gradle", "toml", "ini", "env", "gitignore", "editorconfig", "cfg", "conf",
        )
        private val configFileNames = setOf(
            ".gitignore", ".editorconfig", ".env", "makefile", "dockerfile", "gradlew", "proguard-rules.pro",
        )
        private val imageExtensions = setOf("png", "jpg", "jpeg", "webp", "gif", "bmp", "ico", "svg")
        private val binaryExtensions = setOf(
            "apk", "aab", "jar", "aar", "dex", "so", "class", "zip", "tar", "gz", "7z", "rar",
            "pdf", "mp3", "wav", "ogg", "mp4", "mkv", "ttf", "otf", "woff", "woff2",
        )

        fun fromFileName(
            name: String,
            isDirectory: Boolean,
            mimeType: String? = null,
        ): WorkspaceFileType {
            if (isDirectory) return FOLDER
            val lower = name.lowercase()
            if (lower in configFileNames) return CONFIG
            val ext = lower.substringAfterLast('.', missingDelimiterValue = "")
            return when (ext) {
                "html", "htm" -> HTML
                "css", "scss", "sass" -> CSS
                "js", "mjs", "cjs", "jsx" -> JAVASCRIPT
                "ts", "tsx" -> TYPESCRIPT
                "py", "pyw" -> PYTHON
                "java" -> JAVA
                "kt", "kts" -> KOTLIN
                "c", "h" -> C
                "cpp", "cc", "cxx", "hpp", "hh" -> CPP
                "json", "jsonc" -> JSON
                "xml" -> XML
                "md", "markdown" -> MARKDOWN
                "sql" -> SQL
                "yml", "yaml" -> YAML
                in imageExtensions -> if (ext == "svg") XML else IMAGE
                in configExtensions -> CONFIG
                in binaryExtensions -> BINARY
                "txt", "log", "csv", "sh", "bat" -> TEXT
                else -> {
                    when {
                        mimeType?.startsWith("image/") == true -> IMAGE
                        mimeType?.startsWith("text/") == true -> TEXT
                        ext.isEmpty() -> TEXT
                        else -> TEXT
                    }
                }
            }
        }
    }
}

/**
 * Represents a file or directory inside an authorized SAF workspace tree.
 */
data class WorkspaceNode(
    val uri: String,
    val parentUri: String?,
    val name: String,
    val isDirectory: Boolean,
    val sizeBytes: Long = 0L,
    val lastModified: Long = 0L,
    val mimeType: String? = null,
    val depth: Int = 0,
) {
    val extension: String
        get() = if (isDirectory) "" else name.substringAfterLast('.', missingDelimiterValue = "").lowercase()

    val fileType: WorkspaceFileType
        get() = WorkspaceFileType.fromFileName(name = name, isDirectory = isDirectory, mimeType = mimeType)

    val language: SupportedLanguage
        get() = if (isDirectory) SupportedLanguage.PLAIN_TEXT else SupportedLanguage.fromExtension(extension)
}

/**
 * Flattened tree entry rendered in the Workspace explorer LazyColumn.
 */
data class WorkspaceTreeItem(
    val node: WorkspaceNode,
    val isExpanded: Boolean = false,
    val isLoading: Boolean = false,
    val hasChildrenLoaded: Boolean = false,
)

/**
 * Persisted reference to a previously opened SAF project directory.
 */
data class RecentProject(
    val name: String,
    val treeUri: String,
    val lastOpenedEpochMs: Long,
    val hasPersistedPermission: Boolean = true,
)

/**
 * Template presets for creating a new local project inside an authorized directory.
 */
enum class ProjectTemplate(
    val title: String,
    val description: String,
) {
    EMPTY("Empty Project", "Creates project folder with README.md"),
    WEB("Web Starter", "index.html, styles.css, and app.js"),
    KOTLIN("Kotlin Starter", "src/Main.kt and README.md"),
    PYTHON("Python Starter", "main.py, requirements.txt, and README.md"),
}

/**
 * Represents an open file tab inside the NEXCODE Code Editor.
 */
data class OpenDocument(
    val id: String,
    val uri: String,
    val fileName: String,
    val language: SupportedLanguage,
    val content: String,
    val savedContent: String,
    val workspaceRootUri: String? = null,
    val cursorOffset: Int = 0,
    val selectionEnd: Int = cursorOffset,
    val isSaving: Boolean = false,
    val lastSaveError: String? = null,
    val isRecovered: Boolean = false,
    val recoveredTimestampEpochMs: Long? = null,
) {
    val isModified: Boolean
        get() = content != savedContent || isRecovered
}

/**
 * Persisted storage onboarding & last active workspace configuration.
 */
data class StorageOnboardingConfig(
    val hasCompletedSetup: Boolean = false,
    val lastWorkspaceUri: String? = null,
    val wasAllFilesAccessGranted: Boolean = false,
)

/**
 * Quick-access root directory shown in the in-app storage browser.
 */
data class StorageRootLocation(
    val name: String,
    val path: String,
    val description: String,
    val requiresAllFilesAccess: Boolean = false,
)

/**
 * Evaluates Android storage capabilities and All-Files Access status.
 */
data class StorageAccessDiagnostics(
    val sdkInt: Int,
    val safSupported: Boolean,
    val persistedTreeCount: Int,
    val supportsManageExternalStorageApi: Boolean,
    val isManageExternalStorageDeclared: Boolean,
    val isManageExternalStorageGranted: Boolean,
    val isAllFilesAccessGranted: Boolean = isManageExternalStorageGranted,
    val activeStorageMode: String = if (isAllFilesAccessGranted) "All Files Access" else "App Sandbox (Limited)",
)
