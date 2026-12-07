package com.nexcode.ide.feature.terminal

import android.system.Os
import java.io.Closeable
import java.io.IOException

internal data class TerminalSize(
    val columns: Int = 80,
    val rows: Int = 24,
    val cellWidth: Int = 8,
    val cellHeight: Int = 16,
) {
    val width get() = (columns * cellWidth).coerceIn(1, 65535)
    val height get() = (rows * cellHeight).coerceIn(1, 65535)
}

internal interface TerminalProcess : Closeable {
    fun read(output: ByteArray, timeoutMs: Int): Int
    fun write(input: ByteArray, offset: Int): Int
    fun resize(size: TerminalSize): Boolean
    fun hasForegroundJob(): Boolean
    fun interrupt(): Boolean
    fun workingDirectory(): String?
    fun exitStatus(): Int?
}

internal fun interface TerminalProcessProvider {
    fun open(directory: String, environment: Map<String, String>, size: TerminalSize): TerminalProcess
}

/** Each handle is confined to its I/O coroutine, including close and waitpid. */
internal class NativePty : TerminalProcessProvider {
    init {
        loadLibrary()
    }

    override fun open(directory: String, environment: Map<String, String>, size: TerminalSize): TerminalProcess {
        require(environment.size in 1..32)
        val vars = environment.map { (key, value) ->
            require(key.isNotBlank() && '=' !in key)
            "$key=$value".nativeString()
        }.toTypedArray()
        val handle = startNative(directory.nativeString(), vars, size.rows, size.columns, size.width, size.height)
        if (handle < 0) throw IOException("Could not start the Android PTY.")
        return Process(handle.toInt(), (handle ushr 32).toInt())
    }

    private inner class Process(private val fd: Int, private val pid: Int) : TerminalProcess {
        private var status: Int? = null
        private var reaped = false
        private var closed = false

        override fun read(output: ByteArray, timeoutMs: Int): Int {
            require(output.size in 1..IO_CHUNK && timeoutMs in 0..100)
            return readNative(fd, output, output.size, timeoutMs)
        }

        override fun write(input: ByteArray, offset: Int): Int {
            require(input.size in 1..IO_CHUNK && offset in input.indices)
            return writeNative(fd, input, offset)
        }

        override fun resize(size: TerminalSize): Boolean =
            resizeNative(fd, size.rows, size.columns, size.width, size.height)

        override fun hasForegroundJob(): Boolean = !reaped && hasForegroundNative(fd, pid)
        override fun interrupt(): Boolean = !reaped && interruptNative(fd, pid)

        override fun workingDirectory(): String? = runCatching {
            Os.readlink("/proc/$pid/cwd")
        }.getOrNull()?.takeIf { it.startsWith('/') }

        override fun exitStatus(): Int? {
            if (reaped) return status
            return when (val result = statusNative(pid)) {
                Int.MIN_VALUE -> null
                Int.MAX_VALUE -> {
                    reaped = true
                    throw IOException("Android did not report a shell exit status.")
                }
                else -> result.also {
                    reaped = true
                    status = it
                }
            }
        }

        override fun close() {
            if (closed) return
            closed = true
            closeNative(fd, pid, reaped)
        }
    }

    private external fun startNative(
        cwd: ByteArray, vars: Array<ByteArray>, rows: Int, cols: Int, width: Int, height: Int,
    ): Long
    private external fun readNative(fd: Int, output: ByteArray, capacity: Int, timeout: Int): Int
    private external fun writeNative(fd: Int, input: ByteArray, offset: Int): Int
    private external fun resizeNative(fd: Int, rows: Int, cols: Int, width: Int, height: Int): Boolean
    private external fun hasForegroundNative(fd: Int, shell: Int): Boolean
    private external fun interruptNative(fd: Int, shell: Int): Boolean
    private external fun statusNative(pid: Int): Int
    private external fun closeNative(fd: Int, pid: Int, reaped: Boolean)

    companion object {
        private val loaded by lazy { System.loadLibrary("nexcode_pty") }
        private fun loadLibrary() = loaded
        const val IO_CHUNK = 16_384

        private fun String.nativeString(): ByteArray {
            require('\u0000' !in this)
            return encodeToByteArray().also { require(it.size in 1 until 8192) }
        }
    }
}
