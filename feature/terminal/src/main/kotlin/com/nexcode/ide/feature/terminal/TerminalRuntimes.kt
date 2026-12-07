package com.nexcode.ide.feature.terminal

import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

internal enum class RuntimeStatus(val title: String) {
    AVAILABLE("Available"),
    NOT_INSTALLED("Not installed"),
    UNSUPPORTED("Unsupported"),
    CONFIGURATION_REQUIRED("Configuration required"),
}

internal data class TerminalRuntime(val name: String, val status: RuntimeStatus, val detail: String)

internal object TerminalRuntimes {
    val systemPath = System.getenv("PATH")?.takeIf { it.isNotBlank() } ?: "/system/bin:/system/xbin"

    private data class Tool(val name: String, val binaries: List<String>, val arguments: List<String>)

    private val tools = listOf(
        Tool("Android shell", listOf("/system/bin/sh"), listOf("-c", "exit 0")),
        Tool("Bash", listOf("bash"), listOf("--version")),
        Tool("Python", listOf("python3", "python"), listOf("--version")),
        Tool("Node.js", listOf("node"), listOf("--version")),
        Tool("Git", listOf("git"), listOf("--version")),
        Tool("Toybox", listOf("toybox"), emptyList()),
    )

    fun detect(path: String = systemPath): List<TerminalRuntime> = tools.map { tool ->
        val candidates = tool.binaries.flatMap { binary ->
            if (binary.startsWith('/')) listOf(File(binary))
            else path.split(File.pathSeparator).filter { it.startsWith('/') }.map { File(it, binary) }
        }
        val existing = candidates.filter { it.isFile }
        val executable = existing.firstOrNull { it.canExecute() }
        when {
            executable == null && existing.isNotEmpty() -> TerminalRuntime(
                tool.name, RuntimeStatus.CONFIGURATION_REQUIRED, existing.first().absolutePath,
            )
            executable == null -> TerminalRuntime(
                tool.name, RuntimeStatus.NOT_INSTALLED, "No executable found on the terminal PATH.",
            )
            else -> verify(tool, executable)
        }
    }

    private fun verify(tool: Tool, executable: File): TerminalRuntime {
        val status = try {
            val builder = ProcessBuilder(listOf(executable.absolutePath) + tool.arguments)
                .redirectOutput(File("/dev/null"))
                .redirectError(File("/dev/null"))
            builder.environment().keys.retainAll(setOf("ANDROID_ROOT", "ANDROID_DATA", "PATH"))
            val process = builder.start()
            try {
                process.outputStream.close()
                if (process.waitFor(2, TimeUnit.SECONDS) && process.exitValue() == 0) {
                    RuntimeStatus.AVAILABLE
                } else {
                    RuntimeStatus.CONFIGURATION_REQUIRED
                }
            } finally {
                if (process.isAlive) process.destroyForcibly()
            }
        } catch (_: IOException) {
            RuntimeStatus.UNSUPPORTED
        } catch (_: SecurityException) {
            RuntimeStatus.CONFIGURATION_REQUIRED
        }
        return TerminalRuntime(tool.name, status, executable.absolutePath)
    }
}
