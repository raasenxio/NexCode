package com.nexcode.ide.feature.editor.execution

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.WebSettings
import android.webkit.WebView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import org.json.JSONTokener
import kotlin.coroutines.resume

interface JavaScriptExecutor {
    suspend fun execute(fileName: String, code: String): ExecutionResult
}

/**
 * Executes standalone JavaScript in an isolated, sandboxed WebView runtime.
 * Captures console output, return value, and real runtime/syntax exceptions without
 * exposing any native @JavascriptInterface or Node.js APIs.
 */
class WebViewJavaScriptExecutor(
    private val context: Context,
) : JavaScriptExecutor {

    @SuppressLint("SetJavaScriptEnabled")
    override suspend fun execute(fileName: String, code: String): ExecutionResult {
        return withContext(Dispatchers.Main.immediate) {
            var webView: WebView? = null
            try {
                val created = WebView(context).apply {
                    settings.javaScriptEnabled = true
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    settings.domStorageEnabled = false
                    settings.databaseEnabled = false
                    settings.blockNetworkLoads = true
                    settings.cacheMode = WebSettings.LOAD_NO_CACHE
                }
                webView = created

                val wrappedScript = buildWrapperScript(code)
                val rawResponse = withTimeoutOrNull(EXECUTION_TIMEOUT_MS) {
                    suspendCancellableCoroutine<String?> { cont ->
                        created.evaluateJavascript(wrappedScript) { value ->
                            if (cont.isActive) cont.resume(value)
                        }
                    }
                }

                if (rawResponse == null) {
                    return@withContext ExecutionResult.ConsoleOutput(
                        title = fileName,
                        runtimeLabel = RUNTIME_LABEL,
                        stdout = emptyList(),
                        stderr = listOf("Execution timed out after ${EXECUTION_TIMEOUT_MS / 1000}s."),
                        isSuccess = false,
                        note = BROWSER_RUNTIME_NOTE,
                    )
                }

                parseExecutionPayload(fileName, rawResponse)
            } catch (error: Throwable) {
                ExecutionResult.ConsoleOutput(
                    title = fileName,
                    runtimeLabel = RUNTIME_LABEL,
                    stdout = emptyList(),
                    stderr = listOf(error.message ?: "JavaScript runtime failed to initialize."),
                    isSuccess = false,
                    note = BROWSER_RUNTIME_NOTE,
                )
            } finally {
                webView?.apply {
                    stopLoading()
                    destroy()
                }
            }
        }
    }

    private fun buildWrapperScript(userCode: String): String {
        val quotedCode = JSONObject.quote(userCode)
        return """
            (function() {
              var __logs = [];
              var __errs = [];
              function __fmt(args) {
                return Array.prototype.slice.call(args).map(function(a) {
                  if (typeof a === 'object' && a !== null) {
                    try { return JSON.stringify(a); } catch (e) { return String(a); }
                  }
                  return String(a);
                }).join(' ');
              }
              var __origLog = console.log;
              var __origInfo = console.info;
              var __origWarn = console.warn;
              var __origErr = console.error;
              console.log = function() { __logs.push(__fmt(arguments)); };
              console.info = function() { __logs.push(__fmt(arguments)); };
              console.warn = function() { __logs.push('[WARN] ' + __fmt(arguments)); };
              console.error = function() { __errs.push(__fmt(arguments)); };
              var __ret = undefined;
              var __ok = true;
              try {
                __ret = (0, eval)($quotedCode);
              } catch (e) {
                __ok = false;
                __errs.push((e && e.name ? e.name + ': ' : '') + (e && e.message ? e.message : String(e)));
              } finally {
                console.log = __origLog;
                console.info = __origInfo;
                console.warn = __origWarn;
                console.error = __origErr;
              }
              var __retStr = null;
              if (__ret !== undefined) {
                if (typeof __ret === 'object' && __ret !== null) {
                  try { __retStr = JSON.stringify(__ret); } catch (e) { __retStr = String(__ret); }
                } else {
                  __retStr = String(__ret);
                }
              }
              return JSON.stringify({
                ok: __ok,
                logs: __logs,
                errors: __errs,
                result: __retStr
              });
            })();
        """.trimIndent()
    }

    private fun parseExecutionPayload(fileName: String, rawValue: String): ExecutionResult.ConsoleOutput {
        val unwrapped = runCatching {
            val token = JSONTokener(rawValue).nextValue()
            token as? String ?: rawValue
        }.getOrDefault(rawValue)

        return runCatching {
            val json = JSONObject(unwrapped)
            val ok = json.optBoolean("ok", false)
            val logsArray = json.optJSONArray("logs")
            val errsArray = json.optJSONArray("errors")
            val logs = buildList {
                if (logsArray != null) {
                    for (i in 0 until logsArray.length()) add(logsArray.optString(i))
                }
            }
            val errs = buildList {
                if (errsArray != null) {
                    for (i in 0 until errsArray.length()) add(errsArray.optString(i))
                }
            }
            val ret = if (json.isNull("result")) null else json.optString("result")
            val mentionsNodeApi = errs.any { msg ->
                msg.contains("require is not defined") ||
                    msg.contains("process is not defined") ||
                    msg.contains("module is not defined")
            }
            val note = if (mentionsNodeApi) {
                "$BROWSER_RUNTIME_NOTE Node.js APIs (require, fs, process) are not available."
            } else {
                BROWSER_RUNTIME_NOTE
            }
            ExecutionResult.ConsoleOutput(
                title = fileName,
                runtimeLabel = RUNTIME_LABEL,
                stdout = logs,
                stderr = errs,
                returnValue = ret,
                isSuccess = ok && errs.isEmpty(),
                note = note,
            )
        }.getOrElse {
            ExecutionResult.ConsoleOutput(
                title = fileName,
                runtimeLabel = RUNTIME_LABEL,
                stdout = emptyList(),
                stderr = listOf("Unexpected JS runtime output: $rawValue"),
                isSuccess = false,
                note = BROWSER_RUNTIME_NOTE,
            )
        }
    }

    companion object {
        private const val EXECUTION_TIMEOUT_MS = 5_000L
        private const val RUNTIME_LABEL = "JavaScript (WebView Runtime)"
        private const val BROWSER_RUNTIME_NOTE = "Executed in NEXCODE WebView JS runtime (browser environment, not Node.js)."
    }
}
