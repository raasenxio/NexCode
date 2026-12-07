package com.nexcode.ide.feature.terminal

import com.termux.terminal.TextStyle
import java.io.IOException
import java.util.ArrayDeque
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class TerminalSessionTest {
    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun locationUsesFileUriAndFallsBackForDocumentProvider() {
        val root = temp.newFolder("my workspace")
        val privatePath = temp.newFolder("private").absolutePath
        assertEquals(root.absolutePath, terminalLocation(root.toURI().toString(), privatePath).directory)
        assertEquals(privatePath, terminalLocation(null, privatePath).directory)
        assertTrue(terminalLocation("content://test/tree/demo", privatePath).notice!!.contains("document provider"))
        assertEquals(privatePath, terminalLocation(root.resolve("missing").path, privatePath).directory)
    }

    @Test
    fun controlAndPasteEncodingAvoidImplicitSubmissionAndInjectedEscapes() {
        assertEquals(3, controlCodePoint('c'.code))
        assertEquals(4, controlCodePoint('D'.code))
        assertEquals(26, controlCodePoint('z'.code))
        assertEquals(12, controlCodePoint('l'.code))
        assertEquals("a b [201~", safePaste("a\r\nb\n\u0003\u001b[201~"))
        assertEquals(MAX_PASTE_CHARS, safePaste("a".repeat(MAX_PASTE_CHARS + 20)).length)
    }

    @Test
    fun emulatorHandlesAnsiUtf8CursorAndBoundedScrollback() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val process = FakeProcess()
        val session = TerminalSession(
            1, TerminalLocation("/test"), backgroundScope, { _, _, _ -> process }, emptyMap(),
            dispatcher, dispatcher, initialSize = TerminalSize(),
        )
        // Display the first chunk, then hold the fake PTY at EOF while the fake shell is alive.
        process.feed("\u001b[31mRed\u001b[0m é\r\nabc\bZ\r\nxy\rA")
        runCurrent()
        assertTrue(session.transcript().contains("Red é\nabZ\nAy"))
        assertEquals(1, TextStyle.decodeForeColor(session.emulator.screen.getStyleAt(0, 0)))
        process.feed((1..1_300).joinToString("") { "line-$it\r\n" })
        advanceTimeBy(16)
        runCurrent()
        assertTrue(session.transcript().contains("line-1300"))
        assertFalse(session.transcript().contains("line-1\n"))
        assertTrue(session.emulator.screen.activeTranscriptRows <= TerminalSession.SCROLLBACK_ROWS)
        session.clear()
        assertTrue(session.transcript().isBlank())
        session.close()
        runCurrent()
        assertTrue(process.closed)
        assertTrue(session.awaitClosed().let { process.closed })
    }

    @Test
    fun independentSessionsRouteStopKeysAndExitStatus() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val first = FakeProcess()
        val second = FakeProcess()
        val sessionOne = TerminalSession(1, TerminalLocation("/one"), backgroundScope, { path, _, _ ->
            assertEquals("/one", path)
            first
        }, emptyMap(), dispatcher, dispatcher, initialSize = TerminalSize())
        val sessionTwo = TerminalSession(2, TerminalLocation("/two"), backgroundScope, { _, _, _ -> second },
            emptyMap(), dispatcher, dispatcher, initialSize = TerminalSize())
        runCurrent()
        sessionOne.type("c", control = true)
        sessionOne.type("x", alt = true)
        sessionOne.key(android.view.KeyEvent.KEYCODE_DPAD_UP)
        sessionOne.stop()
        second.exit = 7
        advanceTimeBy(50)
        runCurrent()
        assertEquals(listOf("\u0003", "\u001bx", "\u001b[A"), first.input)
        assertEquals(1, first.interrupts)
        assertTrue(second.input.isEmpty())
        assertEquals(0, second.interrupts)
        assertEquals(7, sessionTwo.status.value.exitCode)
        assertTrue(second.closed)
        sessionOne.close()
        runCurrent()
        assertTrue(first.closed)
    }

    @Test
    fun shellWaitsForMeasuredGridAndPromptStaysOnFirstLine() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val process = FakeProcess()
        process.feed("$ ")
        val viewSize = TerminalSize(44, 5, 8, 16)
        var openedAt: TerminalSize? = null
        val session = TerminalSession(
            1, TerminalLocation("/test"), backgroundScope, { _, _, size ->
                openedAt = size
                process
            }, emptyMap(), dispatcher, dispatcher,
        )
        runCurrent()
        assertEquals(null, openedAt)
        session.resize(viewSize)
        runCurrent()
        assertEquals(viewSize, openedAt)
        assertEquals(0, session.emulator.cursorRow)
        assertEquals(0, session.viewportRow)
        session.resize(TerminalSize(71, 32, 8, 16))
        assertEquals(0, session.emulator.cursorRow)
        assertEquals("$", session.transcript())
        session.close()
        runCurrent()
        assertTrue(process.closed)
    }

    @Test
    fun quickKeysSendEachControlSequenceAndSymbolIndividually() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val process = FakeProcess()
        val session = TerminalSession(
            1, TerminalLocation("/test"), backgroundScope, { _, _, _ -> process }, emptyMap(),
            dispatcher, dispatcher, initialSize = TerminalSize(),
        )
        runCurrent()
        val ascii = listOf("\u001b", "\t", "\u001b[A", "\u001b[B", "\u001b[D", "\u001b[C",
            "\u001b[H", "\u001b[F")
        navigationKeys.zip(ascii).forEach { (key, sequence) ->
            assertTrue(session.key(key.code))
            advanceTimeBy(16)
            runCurrent()
            assertEquals(sequence, process.input.last())
        }
        assertTrue(session.key(android.view.KeyEvent.KEYCODE_ENTER))
        advanceTimeBy(16)
        runCurrent()
        assertEquals("\r", process.input.last())

        val expectedSymbols = "|/\\~-_$&><*'\"`!;=%:?"
        assertEquals(expectedSymbols, symbolKeys.joinToString(""))
        symbolKeys.forEach { symbol ->
            session.type(symbol.toString())
            advanceTimeBy(16)
            runCurrent()
            assertEquals(symbol.toString(), process.input.last())
        }
        session.close()
        runCurrent()
    }

    @Test
    fun processStartupErrorsReachTheSession() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val session = TerminalSession(1, TerminalLocation("/bad"), backgroundScope, { _, _, _ ->
            throw IOException("Permission denied")
        }, emptyMap(), dispatcher, dispatcher, initialSize = TerminalSize())
        runCurrent()
        assertEquals("Permission denied", session.status.value.error)
        assertFalse(session.status.value.running)
    }

    @Test
    fun runtimeProbeDistinguishesMissingAndNonExecutableFiles() {
        val path = temp.newFolder()
        path.resolve("node").writeText("invalid")
        path.resolve("node").setExecutable(false)
        val results = TerminalRuntimes.detect(path.path).associateBy { it.name }
        assertEquals(RuntimeStatus.NOT_INSTALLED, results.getValue("Python").status)
        if (!path.resolve("node").canExecute()) {
            assertEquals(RuntimeStatus.CONFIGURATION_REQUIRED, results.getValue("Node.js").status)
        }
    }

    private class FakeProcess : TerminalProcess {
        private val output = ArrayDeque<ByteArray>()
        val input = mutableListOf<String>()
        var interrupts = 0
        var exit: Int? = null
        var closed = false

        fun feed(text: String) { output.add(text.encodeToByteArray()) }
        override fun read(output: ByteArray, timeoutMs: Int): Int {
            val chunk = this.output.poll() ?: return -1
            chunk.copyInto(output)
            return chunk.size
        }
        override fun write(input: ByteArray, offset: Int): Int {
            this.input.add(input.decodeToString(offset))
            return input.size - offset
        }
        override fun resize(size: TerminalSize): Boolean = true
        override fun hasForegroundJob(): Boolean = true
        override fun interrupt(): Boolean { interrupts++; return true }
        override fun workingDirectory(): String = "/cwd"
        override fun exitStatus(): Int? = exit
        override fun close() { closed = true }
    }
}
