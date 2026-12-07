package com.nexcode.ide.feature.terminal

import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.ClassRule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NativePtyTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    companion object {
        private const val TEST_PROMPT = "NEXCODE_TEST_READY> "

        // Keep the instrumented process visible while it owns live PTYs.
        @ClassRule
        @JvmField
        val foregroundActivity = ActivityScenarioRule(NativePtyTestActivity::class.java)
    }

    @Test(timeout = 30_000)
    fun realShellSupportsFileCommandsAndReturnsItsExitCode() {
        val root = testDirectory(context.filesDir)
        open(root).use { shell ->
            shell.command("test -t 0 && test -t 1 && echo TTY_OK")
            shell.expect("\r\nTTY_OK\r\n")
            shell.command("pwd")
            shell.expect("\r\n" + root.canonicalPath + "\r\n")
            shell.command("mkdir 'test folder' && cd 'test folder' && pwd")
            shell.expect(root.canonicalPath + "/test folder\r\n")
            assertEquals(root.canonicalPath + "/test folder", shell.process.workingDirectory())
            shell.command("touch data && echo pty_value > data && cp data duplicate && mv duplicate moved && echo FILES_READY")
            shell.expect("\r\nFILES_READY\r\n")
            shell.command("ls | grep '^moved$'")
            shell.expect("\r\nmoved\r\n")
            shell.command("find . -name data")
            shell.expect("\r\n./data\r\n")
            shell.command("cat data | head -n 1 | tail -n 1")
            shell.expect("\r\npty_value\r\n")
            shell.command("NEXCODE_VALUE=verified; echo \"${'$'}NEXCODE_VALUE\"; export NEXCODE_VALUE; env | grep '^NEXCODE_VALUE='")
            shell.expect("\r\nverified\r\n")
            shell.expect("\r\nNEXCODE_VALUE=verified\r\n")
            shell.command("whoami && date && uname && echo SYSTEM_OK")
            shell.expect("\r\nSYSTEM_OK\r\n")
            shell.command("nexcode_nonexistent_command; echo status:${'$'}?")
            shell.expect("\r\nstatus:127\r\n")
            shell.command("printf '\\033[31mcolor\\033[0m\\n'; clear; echo CLEAR_OK")
            shell.expect("\u001b[31mcolor\u001b[0m")
            shell.expect("CLEAR_OK\r\n")
            shell.command("exit 23")
            assertEquals(23, shell.awaitExit())
        }
    }

    @Test(timeout = 30_000)
    fun foregroundInterruptKeepsShellAndOtherSessionsAlive() {
        val root = testDirectory(context.filesDir)
        open(root).use { first ->
            open(root).use { second ->
                first.send("stty -echo; echo TTY_NO_ECHO; cat; stty echo")
                first.expect("\r\nTTY_NO_ECHO\r\n")
                assertTrue(first.waitForJob())
                first.send("from_first")
                first.expect("from_first\r\n")
                assertTrue(first.process.interrupt())
                first.waitForPrompt()
                first.send("echo after_stop")
                first.expect("\r\nafter_stop\r\n")
                second.send("echo independent")
                second.expect("\r\nindependent\r\n")
                assertFalse(second.process.hasForegroundJob())
                first.send("cat")
                assertTrue(first.waitForJob())
                first.write(byteArrayOf(3))
                first.waitForPrompt()
                first.send("echo after_ctrl_c")
                first.expect("\r\nafter_ctrl_c\r\n")
                first.send("echo terminal_history")
                first.expect("\r\nterminal_history\r\n")
                first.write("\u001b[A\r".encodeToByteArray())
                first.expect("\r\nterminal_history\r\n")
                assertTrue(first.process.resize(TerminalSize(61, 17)))
                first.send("stty size")
                first.expect("\r\n17 61\r\n")
                first.send("cat && echo CTRL_D_OK")
                assertTrue(first.waitForJob())
                first.write(byteArrayOf(4))
                first.expect("\r\nCTRL_D_OK\r\n")
                first.command("exit 0")
                assertEquals(0, first.awaitExit())
            }
        }
    }

    @Test(timeout = 30_000)
    fun appAuthorizedExternalFilesAndRuntimeDetection() {
        val external = requireNotNull(context.getExternalFilesDir(null))
        val root = testDirectory(external)
        open(root).use { shell ->
            shell.send("echo external-ok > probe.txt && cat probe.txt")
            shell.expect("\r\nexternal-ok\r\n")
            assertEquals("external-ok", File(root, "probe.txt").readText().trim())
        }
        val report = TerminalRuntimes.detect()
        assertEquals(RuntimeStatus.AVAILABLE, report.first { it.name == "Android shell" }.status)
        println(report.joinToString { "${it.name}: ${it.status.title}" })
    }

    private fun testDirectory(parent: File): File =
        File(parent, "nexcode-pty-test-" + UUID.randomUUID()).also { assertTrue(it.mkdir()) }

    private fun open(root: File) = LiveShell(
        NativePty().open(root.absolutePath, mapOf(
            "PATH" to TerminalRuntimes.systemPath,
            "HOME" to root.absolutePath,
            "TERM" to "xterm-256color",
            "ENV" to "/dev/null",
            "HISTSIZE" to "200",
            "PS1" to TEST_PROMPT,
        ), TerminalSize()),
    )

    private class LiveShell(val process: TerminalProcess) : AutoCloseable {
        private val buffer = ByteArray(16384)
        private val transcript = StringBuilder()
        private var consumed = 0

        fun command(command: String) {
            expect(TEST_PROMPT)
            send(command)
        }

        fun send(command: String) {
            android.util.Log.i("NativePtyTest", "Sending: " + command)
            write((command + "\r").encodeToByteArray())
            android.util.Log.i("NativePtyTest", "PTY write completed")
        }

        fun write(bytes: ByteArray) {
            var offset = 0
            waitUntil("write") {
                val count = process.write(bytes, offset)
                assertTrue("PTY write failed", count >= 0)
                offset += count
                offset == bytes.size
            }
        }

        fun expect(value: String) {
            val label = value.trim()
            android.util.Log.i("NativePtyTest", "Awaiting output: " + label)
            waitUntil("output: " + value) {
                val buffered = transcript.indexOf(value, consumed)
                if (buffered >= 0) {
                    // Consecutive output lines share the CRLF delimiter.
                    val trailingDelimiterSize = if (value.endsWith("\r\n")) 2 else 0
                    consumed = buffered + value.length - trailingDelimiterSize
                    true
                } else {
                    val count = process.read(buffer, 40)
                    if (count > 0) transcript.append(buffer.decodeToString(endIndex = count))
                    false
                }
            }
            android.util.Log.i("NativePtyTest", "Observed output: " + label)
        }

        fun waitForJob(): Boolean {
            waitUntil("foreground process") { Thread.sleep(15); process.hasForegroundJob() }
            return true
        }

        fun waitForPrompt() {
            waitUntil("shell prompt") { Thread.sleep(15); !process.hasForegroundJob() }
        }

        fun awaitExit(): Int {
            var exit: Int? = null
            waitUntil("exit") {
                process.read(buffer, 40)
                exit = process.exitStatus()
                exit != null
            }
            return requireNotNull(exit)
        }

        private fun waitUntil(description: String, predicate: () -> Boolean) {
            val deadline = System.nanoTime() + 5_000_000_000L
            do {
                if (predicate()) return
            } while (System.nanoTime() < deadline)
            val diagnostic = "Timed out waiting for " + description + ". Output: " + transcript
            android.util.Log.e("NativePtyTest", diagnostic)
            throw AssertionError(diagnostic)
        }

        override fun close() = process.close()
    }
}
