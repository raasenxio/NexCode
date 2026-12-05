package com.nexcode.ide.core.storage

/**
 * Storage Access Framework (SAF) & local sandbox storage contracts.
 * Phase 2 implements the full SAF DocumentFile tree, persisted URI permissions,
 * and atomic document read/write operations.
 */
interface StorageAccessState {
    val hasPersistedTreePermission: Boolean
    val sandboxRootPath: String
}

sealed interface StorageOperationResult<out T> {
    data class Success<T>(val data: T) : StorageOperationResult<T>
    data class Failure(val message: String, val cause: Throwable? = null) : StorageOperationResult<Nothing>
}
