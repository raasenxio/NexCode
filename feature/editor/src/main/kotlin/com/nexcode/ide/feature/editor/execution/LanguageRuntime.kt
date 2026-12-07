package com.nexcode.ide.feature.editor.execution

import android.content.Context
import com.nexcode.ide.core.model.OpenDocument
import com.nexcode.ide.core.model.SupportedLanguage
import java.io.File

sealed interface RuntimeAvailability {
    data class Available(val executablePath: String) : RuntimeAvailability
    data class Unavailable(val userMessage: String, val checkedDetails: String) : RuntimeAvailability
}

interface LanguageRuntime {
    val language: SupportedLanguage
    fun checkAvailability(): RuntimeAvailability
    suspend fun execute(document: OpenDocument): ExecutionResult
}

/**
 * Probes real executable locations on the Android device without simulating execution.
 * No bundled Python, Java, Kotlin, C, or C++ compiler/interpreter is assumed unless present.
 */
class NativeBinaryRuntimeProbe(
    private val context: Context?,
    override val language: SupportedLanguage,
    private val binaryNames: List<String>,
    private val unavailableMessage: String,
) : LanguageRuntime {

    override fun checkAvailability(): RuntimeAvailability {
        val searchDirs = buildList {
            context?.applicationInfo?.nativeLibraryDir?.let { add(File(it)) }
            context?.filesDir?.let { add(File(it, "toolchains/${language.name.lowercase()}/bin")) }
            System.getenv("PATH")
                ?.split(File.pathSeparator)
                ?.filter { it.isNotBlank() }
                ?.forEach { add(File(it)) }
        }

        for (dir in searchDirs) {
            if (!dir.exists() || !dir.isDirectory) continue
            for (binary in binaryNames) {
                val candidate = File(dir, binary)
                if (candidate.exists() && candidate.isFile && candidate.canExecute()) {
                    return RuntimeAvailability.Available(candidate.absolutePath)
                }
            }
        }

        return RuntimeAvailability.Unavailable(
            userMessage = unavailableMessage,
            checkedDetails = "Checked app toolchain and device PATH for ${binaryNames.joinToString(", ")}; no compatible binary is installed.",
        )
    }

    override suspend fun execute(document: OpenDocument): ExecutionResult {
        return when (val availability = checkAvailability()) {
            is RuntimeAvailability.Unavailable -> ExecutionResult.UnavailableRuntime(
                title = document.fileName,
                languageName = language.displayName,
                message = availability.userMessage,
                checkedDetails = availability.checkedDetails,
            )

            is RuntimeAvailability.Available -> {
                // Only reached when a real executable exists on the device.
                ExecutionResult.UnavailableRuntime(
                    title = document.fileName,
                    languageName = language.displayName,
                    message = "Executable found at ${availability.executablePath}, interactive toolchain runner requires Phase 6 terminal sandbox.",
                    checkedDetails = "Binary: ${availability.executablePath}",
                )
            }
        }
    }
}

class RuntimeRegistry(
    context: Context?,
) {
    private val runtimes: Map<SupportedLanguage, LanguageRuntime> = listOf(
        NativeBinaryRuntimeProbe(
            context = context,
            language = SupportedLanguage.PYTHON,
            binaryNames = listOf("python3", "python", "libpython3.so"),
            unavailableMessage = "Python runtime is not installed.",
        ),
        NativeBinaryRuntimeProbe(
            context = context,
            language = SupportedLanguage.JAVA,
            binaryNames = listOf("javac", "java"),
            unavailableMessage = "No compatible Java runtime found.",
        ),
        NativeBinaryRuntimeProbe(
            context = context,
            language = SupportedLanguage.KOTLIN,
            binaryNames = listOf("kotlinc"),
            unavailableMessage = "Kotlin compiler/runtime is not available on-device.",
        ),
        NativeBinaryRuntimeProbe(
            context = context,
            language = SupportedLanguage.C,
            binaryNames = listOf("clang", "gcc"),
            unavailableMessage = "C compiler is not available.",
        ),
        NativeBinaryRuntimeProbe(
            context = context,
            language = SupportedLanguage.CPP,
            binaryNames = listOf("clang++", "g++"),
            unavailableMessage = "C++ compiler is not available.",
        ),
    ).associateBy { it.language }

    fun getRuntime(language: SupportedLanguage): LanguageRuntime? = runtimes[language]
}
