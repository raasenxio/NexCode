package com.nexcode.ide.core.storage

/**
 * Local storage & All Files Access contracts.
 * Phase 2 manages device storage via MANAGE_EXTERNAL_STORAGE (API 30+) / legacy
 * external storage permissions (API 26-29) and direct java.io.File operations,
 * with a private app sandbox fallback when general access is not granted.
 */
interface StorageAccessState {
    val hasPersistedTreePermission: Boolean
    val sandboxRootPath: String
}

sealed interface StorageOperationResult<out T> {
    data class Success<T>(val data: T) : StorageOperationResult<T>
    data class Failure(val message: String, val cause: Throwable? = null) : StorageOperationResult<Nothing>
}
