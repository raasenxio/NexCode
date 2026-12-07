package com.nexcode.ide.feature.terminal

import android.view.KeyEvent
import com.termux.terminal.KeyHandler
import com.termux.terminal.TerminalEmulator
import com.termux.terminal.TerminalOutput
import com.termux.terminal.TerminalSession as EmulatorSession
import com.termux.terminal.TerminalSessionClient
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class SessionStatus(
    val directory: String,
    val starting: Boolean = true,
    val running: Boolean = false,
    val foregroundJob: Boolean = false,
    val exitCode: Int? = null,
    val error: String? = null,
    val cwdVerified: Boolean = false,
)

internal class TerminalSession(
    val id: Int,
    val location: TerminalLocation,
    scope: CoroutineScope,
    private val provider: TerminalProcessProvider,
    private val environment: Map<String, String>,
    io: CoroutineDispatcher = Dispatchers.IO,
    private val ui: CoroutineDispatcher = Dispatchers.Main.immediate,
    initialSize: TerminalSize? = null,
) {
    private val requestedSize = AtomicReference(initialSize)
    private val firstSize = CompletableDeferred<TerminalSize>().also { ready ->
        initialSize?.let { ready.complete(it) }
    }
    private val interrupt = AtomicBoolean()
    private val input = Channel<ByteArray>(16)
    private val _status = MutableStateFlow(SessionStatus(location.directory))
    val status = _status.asStateFlow()
    private val _revision = MutableStateFlow(0)
    val revision = _revision.asStateFlow()
    var appearance: TerminalAppearance? = null
    var viewportRow = 0
        private set

    private var pasteBuffer: ByteArrayOutputStream? = null

    private val output = object : TerminalOutput() {
        override fun write(data: ByteArray, offset: Int, count: Int) {
            if (count !in 1..NativePty.IO_CHUNK) return
            val paste = pasteBuffer
            if (paste == null) enqueue(data.copyOfRange(offset, offset + count))
            else paste.write(data, offset, count)
        }
        override fun titleChanged(oldTitle: String?, newTitle: String?) = Unit
        override fun onCopyTextToClipboard(text: String?) = Unit
        override fun onPasteTextFromClipboard() = Unit
        override fun onBell() = Unit
        override fun onColorsChanged() = Unit
    }
    var emulator = createEmulator(initialSize ?: TerminalSize())
        private set

    private fun createEmulator(size: TerminalSize) = TerminalEmulator(
        output, size.columns, size.rows, size.cellWidth, size.cellHeight, SCROLLBACK_ROWS, EmulatorClient,
    )

    private val worker = scope.launch(io) {
        try {
            var size = firstSize.await()
            provider.open(location.directory, environment, size).use { process ->
                _status.update { it.copy(starting = false, running = true) }
                val bytes = ByteArray(NativePty.IO_CHUNK)
                var pending: ByteArray? = null
                var offset = 0
                var endedAt = 0L
                var lastMetadata = 0L
                while (currentCoroutineContext().isActive) {
                    if (endedAt == 0L) {
                        val desired = requestedSize.get()
                        if (desired != null && desired != size) {
                            if (!process.resize(desired)) throw IOException("Could not resize the Android PTY.")
                            size = desired
                        }
                        if (interrupt.getAndSet(false)) process.interrupt()
                        val next = pending ?: input.tryReceive().getOrNull()
                        if (next != null) {
                            val written = process.write(next, offset)
                            offset += written.coerceAtLeast(0)
                            pending = if (written >= 0 && offset < next.size) next else null
                            if (pending == null) offset = 0
                        }
                    }
                    val count = process.read(bytes, if (pending != null) 10 else 40)
                    if (count > 0) withContext(ui) {
                        emulator.append(bytes, count)
                        if (viewportRow < 0) scrollTo(viewportRow - emulator.scrollCounter)
                        emulator.clearScrollCounter()
                        redraw()
                    }

                    val now = System.nanoTime()
                    val exit = process.exitStatus()
                    if (exit != null && endedAt == 0L) endedAt = now
                    if (exit != null && (count <= 0 || now - endedAt >= 250_000_000L)) {
                        _status.update { it.copy(running = false, foregroundJob = false, exitCode = exit) }
                        break
                    }
                    if (now - lastMetadata >= 100_000_000L && exit == null) {
                        lastMetadata = now
                        val cwd = process.workingDirectory()
                        val job = process.hasForegroundJob()
                        _status.update {
                            it.copy(directory = cwd ?: it.directory, cwdVerified = cwd != null, foregroundJob = job)
                        }
                    }
                    if (count < 0) delay(15)
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            failure(error.message)
        } catch (_: LinkageError) {
            failure("The native terminal library is unavailable on this device.")
        } finally {
            input.cancel()
        }
    }

    private fun failure(message: String?) {
        _status.update {
            it.copy(starting = false, running = false, foregroundJob = false,
                error = message ?: "The terminal process failed.")
        }
    }

    fun close() {
        worker.cancel()
    }

    suspend fun awaitClosed() = worker.join()

    fun resize(size: TerminalSize) {
        val previous = requestedSize.getAndSet(size)
        if (previous == size) return
        if (previous == null) {
            emulator = createEmulator(size)
            appearance?.applyTo(this)
            firstSize.complete(size)
        } else {
            val previousHistory = emulator.screen.activeTranscriptRows
            emulator.resize(size.columns, size.rows, size.cellWidth, size.cellHeight)
            if (viewportRow < 0) {
                val historyChange = emulator.screen.activeTranscriptRows - previousHistory
                scrollTo(viewportRow - historyChange)
            }
        }
        redraw()
    }

    fun scrollTo(row: Int) {
        viewportRow = row.coerceIn(-emulator.screen.activeTranscriptRows, 0)
    }

    fun clear() {
        emulator.screen.clearTranscript()
        val erase = "\u001b[2J\u001b[H".encodeToByteArray()
        emulator.append(erase, erase.size)
        scrollTo(0)
        redraw()
    }

    fun transcript(): String = emulator.screen.transcriptText

    fun stop() {
        interrupt.set(true)
    }

    fun paste(text: String) {
        val cleaned = safePaste(text)
        if (cleaned.isEmpty()) return
        val bytes = ByteArrayOutputStream()
        pasteBuffer = bytes
        try {
            emulator.paste(cleaned)
        } finally {
            pasteBuffer = null
        }
        enqueue(bytes.toByteArray())
    }

    fun type(text: String, control: Boolean = false, alt: Boolean = false) {
        if (text.isEmpty()) return
        val codePoint = text.codePointAt(0)
        val first = if (control) controlCodePoint(codePoint) else codePoint
        val prefix = if (alt) "\u001b" else ""
        val suffix = safePaste(text.substring(Character.charCount(codePoint)))
        send(prefix + String(Character.toChars(first)) + suffix)
    }

    fun key(code: Int, control: Boolean = false, alt: Boolean = false, shift: Boolean = false): Boolean {
        val modifiers = (if (control) KeyHandler.KEYMOD_CTRL else 0) or
            (if (alt) KeyHandler.KEYMOD_ALT else 0) or (if (shift) KeyHandler.KEYMOD_SHIFT else 0)
        val sequence = KeyHandler.getCode(
            code, modifiers, emulator.isCursorKeysApplicationMode, emulator.isKeypadApplicationMode,
        ) ?: when (code) {
            KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> "\r"
            KeyEvent.KEYCODE_DEL -> "\u007f"
            else -> return false
        }
        send(sequence)
        return true
    }

    private fun send(text: String) {
        enqueue(text.encodeToByteArray())
    }

    private fun enqueue(bytes: ByteArray) {
        if (bytes.size !in 1..NativePty.IO_CHUNK) return
        if (_status.value.starting || _status.value.running) {
            if (input.trySend(bytes).isFailure && !worker.isCompleted) {
                _status.update { it.copy(error = "Terminal input is busy. Try again.") }
            }
        }
        if (viewportRow != 0) {
            scrollTo(0)
            redraw()
        }
    }

    private fun redraw() {
        _revision.update { it + 1 }
    }

    companion object {
        const val SCROLLBACK_ROWS = 1_000
    }
}

private object EmulatorClient : TerminalSessionClient {
    override fun onTextChanged(changedSession: EmulatorSession?) = Unit
    override fun onTitleChanged(changedSession: EmulatorSession?) = Unit
    override fun onSessionFinished(finishedSession: EmulatorSession?) = Unit
    override fun onCopyTextToClipboard(session: EmulatorSession?, text: String?) = Unit
    override fun onPasteTextFromClipboard(session: EmulatorSession?) = Unit
    override fun onBell(session: EmulatorSession?) = Unit
    override fun onColorsChanged(session: EmulatorSession?) = Unit
    override fun onTerminalCursorStateChange(state: Boolean) = Unit
    override fun getTerminalCursorStyle(): Int = TerminalEmulator.TERMINAL_CURSOR_STYLE_BLOCK
    override fun logError(tag: String?, message: String?) = Unit
    override fun logWarn(tag: String?, message: String?) = Unit
    override fun logInfo(tag: String?, message: String?) = Unit
    override fun logDebug(tag: String?, message: String?) = Unit
    override fun logVerbose(tag: String?, message: String?) = Unit
    override fun logStackTraceWithMessage(tag: String?, message: String?, e: Exception?) = Unit
    override fun logStackTrace(tag: String?, e: Exception?) = Unit
}
