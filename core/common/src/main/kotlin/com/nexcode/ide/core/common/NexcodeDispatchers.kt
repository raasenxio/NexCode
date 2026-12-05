package com.nexcode.ide.core.common

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

/**
 * Central dispatcher abstraction so background I/O and CPU-intensive tasks
 * (file access, tokenization, search) stay off the main thread and remain testable.
 */
data class NexcodeDispatchers(
    val main: CoroutineDispatcher = Dispatchers.Main.immediate,
    val io: CoroutineDispatcher = Dispatchers.IO,
    val default: CoroutineDispatcher = Dispatchers.Default,
)
