package com.nexcode.ide.feature.editor.execution

import android.content.Context
import com.nexcode.ide.core.common.NexcodeDispatchers
import com.nexcode.ide.core.model.OpenDocument
import kotlinx.coroutines.withContext

/**
 * Coordinates NEXCODE RUN requests: inspects the active document, resolves capability,
 * and delegates to the corresponding real preview, validator, or runtime.
 */
class RunManager(
    private val runtimeRegistry: RuntimeRegistry,
    private val javaScriptExecutor: JavaScriptExecutor?,
    private val dispatchers: NexcodeDispatchers = NexcodeDispatchers(),
) {
    fun requiresControlledSaveBeforeRun(document: OpenDocument?): Boolean {
        if (document == null || !document.isModified) return false
        return when (val capability = FileTypeDetector.detectCapability(document.fileName)) {
            is ExecutionCapability.ExternalRuntime -> {
                runtimeRegistry.getRuntime(capability.language)?.checkAvailability() is RuntimeAvailability.Available
            }
            else -> false
        }
    }

    suspend fun runDocument(
        activeDocument: OpenDocument?,
        openDocuments: List<OpenDocument>,
    ): ExecutionResult {
        if (activeDocument == null) {
            return ExecutionResult.MissingPrerequisite(
                title = "NEXCODE RUN",
                message = "No active file open. Open a file in the editor to run or preview it.",
            )
        }

        return when (val capability = FileTypeDetector.detectCapability(activeDocument.fileName)) {
            ExecutionCapability.HtmlPreview -> {
                HtmlPreviewEngine.preparePreview(activeDocument)
            }

            ExecutionCapability.CssPreview -> withContext(dispatchers.io) {
                CssProjectResolver.resolveForCss(activeDocument, openDocuments)
            }

            ExecutionCapability.JavaScriptRuntime -> {
                if (javaScriptExecutor == null) {
                    ExecutionResult.UnavailableRuntime(
                        title = activeDocument.fileName,
                        languageName = "JavaScript",
                        message = "JavaScript WebView runtime is unavailable in this environment.",
                        checkedDetails = "Android WebView Context is required.",
                    )
                } else {
                    javaScriptExecutor.execute(activeDocument.fileName, activeDocument.content)
                }
            }

            ExecutionCapability.JsonValidation -> withContext(dispatchers.default) {
                JsonValidator.validate(activeDocument.fileName, activeDocument.content)
            }

            ExecutionCapability.MarkdownPreview -> withContext(dispatchers.default) {
                MarkdownParser.parse(activeDocument.fileName, activeDocument.content)
            }

            is ExecutionCapability.ExternalRuntime -> withContext(dispatchers.io) {
                val runtime = runtimeRegistry.getRuntime(capability.language)
                if (runtime == null) {
                    ExecutionResult.UnavailableRuntime(
                        title = activeDocument.fileName,
                        languageName = capability.language.displayName,
                        message = "${capability.language.displayName} runtime is not available.",
                        checkedDetails = "No runtime handler registered.",
                    )
                } else {
                    runtime.execute(activeDocument)
                }
            }

            ExecutionCapability.Unsupported -> ExecutionResult.UnsupportedFile(
                title = activeDocument.fileName,
                message = "This file type is not supported by NEXCODE RUN.",
            )
        }
    }

    companion object {
        fun create(context: Context): RunManager {
            val appContext = context.applicationContext
            return RunManager(
                runtimeRegistry = RuntimeRegistry(appContext),
                javaScriptExecutor = WebViewJavaScriptExecutor(appContext),
            )
        }
    }
}
