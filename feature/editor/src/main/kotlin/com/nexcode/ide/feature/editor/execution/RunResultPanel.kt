package com.nexcode.ide.feature.editor.execution

import android.annotation.SuppressLint
import android.webkit.ConsoleMessage
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.ClickableText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloseFullscreen
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.OpenInFull
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.nexcode.ide.core.model.OpenDocument
import com.nexcode.ide.core.ui.components.NexcodeHorizontalDivider
import com.nexcode.ide.core.ui.components.NexcodePanelCard
import com.nexcode.ide.core.ui.components.NexcodeTag
import com.nexcode.ide.core.ui.theme.NexcodeCodeTypography
import com.nexcode.ide.core.ui.theme.NexcodeTheme

@Composable
fun RunResultPanel(
    result: ExecutionResult,
    openDocuments: List<OpenDocument>,
    isMaximized: Boolean,
    onRerun: () -> Unit,
    onToggleMaximize: () -> Unit,
    onClose: () -> Unit,
    onJumpToLocation: (Int, Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NexcodeTheme.colors

    val badgeLabel = when (result) {
        is ExecutionResult.PreviewHtml -> "HTML PREVIEW"
        is ExecutionResult.PreviewMarkdown -> "MARKDOWN"
        is ExecutionResult.ConsoleOutput -> if (result.isSuccess) "JS OUTPUT" else "JS ERROR"
        is ExecutionResult.ValidationSuccess -> "VALID JSON"
        is ExecutionResult.ValidationError -> "JSON ERROR"
        is ExecutionResult.MissingPrerequisite -> "PREREQUISITE"
        is ExecutionResult.UnavailableRuntime -> "RUNTIME"
        is ExecutionResult.UnsupportedFile -> "UNSUPPORTED"
    }

    val badgeColor = when (result) {
        is ExecutionResult.PreviewHtml,
        is ExecutionResult.PreviewMarkdown,
        -> colors.blueLuminous
        is ExecutionResult.ValidationSuccess -> colors.success
        is ExecutionResult.ConsoleOutput -> if (result.isSuccess) colors.success else colors.error
        is ExecutionResult.ValidationError -> colors.error
        is ExecutionResult.MissingPrerequisite,
        is ExecutionResult.UnavailableRuntime,
        is ExecutionResult.UnsupportedFile,
        -> colors.warning
    }

    val headerTitle = when (result) {
        is ExecutionResult.PreviewHtml -> result.title
        is ExecutionResult.PreviewMarkdown -> result.title
        is ExecutionResult.ConsoleOutput -> result.title
        is ExecutionResult.ValidationSuccess -> result.title
        is ExecutionResult.ValidationError -> result.title
        is ExecutionResult.MissingPrerequisite -> result.title
        is ExecutionResult.UnavailableRuntime -> result.title
        is ExecutionResult.UnsupportedFile -> result.title
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.backgroundSecondary),
    ) {
        NexcodeHorizontalDivider()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(38.dp)
                .background(colors.panel)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.PlayArrow,
                contentDescription = null,
                tint = badgeColor,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = headerTitle,
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            NexcodeTag(label = badgeLabel, accentColor = badgeColor)
            IconButton(
                onClick = onRerun,
                modifier = Modifier.size(28.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Refresh,
                    contentDescription = "Re-run",
                    tint = colors.textSecondary,
                    modifier = Modifier.size(16.dp),
                )
            }
            IconButton(
                onClick = onToggleMaximize,
                modifier = Modifier.size(28.dp),
            ) {
                Icon(
                    imageVector = if (isMaximized) Icons.Outlined.CloseFullscreen else Icons.Outlined.OpenInFull,
                    contentDescription = if (isMaximized) "Restore Panel" else "Maximize Panel",
                    tint = colors.textSecondary,
                    modifier = Modifier.size(15.dp),
                )
            }
            IconButton(
                onClick = onClose,
                modifier = Modifier.size(28.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = "Close Output",
                    tint = colors.textSecondary,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
        NexcodeHorizontalDivider()

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(colors.backgroundPrimary),
        ) {
            when (result) {
                is ExecutionResult.PreviewHtml -> HtmlWebViewPreview(
                    result = result,
                    openDocuments = openDocuments,
                )

                is ExecutionResult.PreviewMarkdown -> MarkdownPreviewBody(result = result)

                is ExecutionResult.ConsoleOutput -> ConsoleOutputBody(result = result)

                is ExecutionResult.ValidationSuccess -> ValidationSuccessBody(result = result)

                is ExecutionResult.ValidationError -> ValidationErrorBody(
                    result = result,
                    onJumpToLocation = onJumpToLocation,
                )

                is ExecutionResult.MissingPrerequisite -> DiagnosticMessageBody(
                    title = "Preview Prerequisite Missing",
                    message = result.message,
                    details = null,
                    isWarning = true,
                )

                is ExecutionResult.UnavailableRuntime -> DiagnosticMessageBody(
                    title = "${result.languageName} Runtime Unavailable",
                    message = result.message,
                    details = result.checkedDetails,
                    isWarning = true,
                )

                is ExecutionResult.UnsupportedFile -> DiagnosticMessageBody(
                    title = "Unsupported File Type",
                    message = result.message,
                    details = "Supported by RUN: HTML, CSS (with HTML), JavaScript, JSON, Markdown. Probes available for Python, Java, Kotlin, C, and C++.",
                    isWarning = false,
                )
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun HtmlWebViewPreview(
    result: ExecutionResult.PreviewHtml,
    openDocuments: List<OpenDocument>,
) {
    val colors = NexcodeTheme.colors
    val currentOpenDocs by rememberUpdatedState(openDocuments)
    val currentBaseDir by rememberUpdatedState(result.baseDirectoryPath)
    val consoleLogs = remember { mutableStateListOf<Pair<Boolean, String>>() }
    var showConsole by remember { mutableStateOf(false) }
    var lastLoadedHtml by remember { mutableStateOf<String?>(null) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.apply {
                stopLoading()
                destroy()
            }
            webViewRef = null
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.backgroundSecondary)
                .padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = result.statusBanner,
                style = MaterialTheme.typography.labelSmall,
                color = colors.blueSoft,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = if (showConsole) "Hide Console (${consoleLogs.size})" else "Console (${consoleLogs.size})",
                style = MaterialTheme.typography.labelSmall,
                color = if (consoleLogs.any { it.first }) colors.error else colors.textSecondary,
                modifier = Modifier
                    .clickable { showConsole = !showConsole }
                    .padding(start = 8.dp),
            )
        }
        NexcodeHorizontalDivider()

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        settings.javaScriptEnabled = true
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        settings.domStorageEnabled = false
                        settings.builtInZoomControls = true
                        settings.displayZoomControls = false
                        settings.cacheMode = WebSettings.LOAD_NO_CACHE
                        webViewClient = object : WebViewClient() {
                            override fun shouldInterceptRequest(
                                view: WebView?,
                                request: WebResourceRequest?,
                            ): WebResourceResponse? {
                                val url = request?.url?.toString() ?: return null
                                return HtmlPreviewEngine.interceptProjectAsset(
                                    requestUrl = url,
                                    baseDirectoryPath = currentBaseDir,
                                    openDocuments = currentOpenDocs,
                                )
                            }
                        }
                        webChromeClient = object : WebChromeClient() {
                            override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
                                if (consoleMessage != null) {
                                    val isErr = consoleMessage.messageLevel() == ConsoleMessage.MessageLevel.ERROR
                                    val msg = "${consoleMessage.message()} (Ln ${consoleMessage.lineNumber()})"
                                    consoleLogs.add(isErr to msg)
                                }
                                return true
                            }
                        }
                        webViewRef = this
                    }
                },
                update = { webView ->
                    if (lastLoadedHtml != result.htmlContent) {
                        lastLoadedHtml = result.htmlContent
                        consoleLogs.clear()
                        webView.loadDataWithBaseURL(
                            HtmlPreviewEngine.VIRTUAL_BASE_URL,
                            result.htmlContent,
                            "text/html",
                            "UTF-8",
                            null,
                        )
                    }
                },
            )
        }

        if (showConsole) {
            NexcodeHorizontalDivider()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(100.dp)
                    .background(colors.backgroundSecondary)
                    .verticalScroll(rememberScrollState())
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (consoleLogs.isEmpty()) {
                    Text(
                        text = "No console messages from page.",
                        style = NexcodeCodeTypography.TerminalDefault,
                        color = colors.muted,
                    )
                } else {
                    consoleLogs.forEach { (isError, message) ->
                        Text(
                            text = if (isError) "[ERROR] $message" else "[LOG] $message",
                            style = NexcodeCodeTypography.TerminalDefault,
                            color = if (isError) colors.error else colors.textPrimary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MarkdownPreviewBody(result: ExecutionResult.PreviewMarkdown) {
    val colors = NexcodeTheme.colors
    val uriHandler = LocalUriHandler.current
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.backgroundSecondary)
                .padding(horizontal = 10.dp, vertical = 5.dp),
        ) {
            Text(
                text = result.statusBanner,
                style = MaterialTheme.typography.labelSmall,
                color = colors.blueSoft,
            )
        }
        NexcodeHorizontalDivider()

        if (result.blocks.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Markdown document is empty.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(result.blocks) { block ->
                    when (block) {
                        is MarkdownBlock.Heading -> {
                            val fontSize = when (block.level) {
                                1 -> 20.sp
                                2 -> 17.sp
                                3 -> 15.sp
                                else -> 14.sp
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                MarkdownSpansText(
                                    spans = block.spans,
                                    baseStyle = MaterialTheme.typography.titleMedium.copy(
                                        fontSize = fontSize,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary,
                                    ),
                                    onOpenUrl = { url -> runCatching { uriHandler.openUri(url) } },
                                )
                                if (block.level <= 2) {
                                    NexcodeHorizontalDivider()
                                }
                            }
                        }

                        is MarkdownBlock.Paragraph -> {
                            MarkdownSpansText(
                                spans = block.spans,
                                baseStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.textPrimary),
                                onOpenUrl = { url -> runCatching { uriHandler.openUri(url) } },
                            )
                        }

                        is MarkdownBlock.BulletItem -> {
                            Row(
                                modifier = Modifier.padding(start = (block.indent * 12).dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = "•",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.blueLuminous,
                                )
                                MarkdownSpansText(
                                    spans = block.spans,
                                    baseStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.textPrimary),
                                    onOpenUrl = { url -> runCatching { uriHandler.openUri(url) } },
                                )
                            }
                        }

                        is MarkdownBlock.OrderedItem -> {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "${block.number}.",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = colors.blueLuminous,
                                )
                                MarkdownSpansText(
                                    spans = block.spans,
                                    baseStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.textPrimary),
                                    onOpenUrl = { url -> runCatching { uriHandler.openUri(url) } },
                                )
                            }
                        }

                        is MarkdownBlock.CodeBlock -> {
                            Surface(
                                color = colors.backgroundSecondary,
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, colors.border),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = (block.language ?: "code").uppercase(),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.blueSoft,
                                        )
                                        IconButton(
                                            onClick = { clipboard.setText(AnnotatedString(block.code)) },
                                            modifier = Modifier.size(22.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.ContentCopy,
                                                contentDescription = "Copy Code",
                                                tint = colors.textSecondary,
                                                modifier = Modifier.size(14.dp),
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = block.code,
                                        style = NexcodeCodeTypography.TerminalDefault,
                                        color = colors.textPrimary,
                                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    )
                                }
                            }
                        }

                        is MarkdownBlock.Blockquote -> {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(colors.panel, RoundedCornerShape(4.dp))
                                    .padding(10.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(3.dp)
                                        .height(18.dp)
                                        .background(colors.bluePrimary),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                MarkdownSpansText(
                                    spans = block.spans,
                                    baseStyle = MaterialTheme.typography.bodyMedium.copy(
                                        fontStyle = FontStyle.Italic,
                                        color = colors.textSecondary,
                                    ),
                                    onOpenUrl = { url -> runCatching { uriHandler.openUri(url) } },
                                )
                            }
                        }

                        MarkdownBlock.Divider -> NexcodeHorizontalDivider()
                    }
                }
            }
        }
    }
}

@Suppress("DEPRECATION")
@Composable
private fun MarkdownSpansText(
    spans: List<MarkdownSpan>,
    baseStyle: androidx.compose.ui.text.TextStyle,
    onOpenUrl: (String) -> Unit,
) {
    val colors = NexcodeTheme.colors
    val annotated = remember(spans, colors) {
        buildAnnotatedString {
            spans.forEach { span ->
                when (span) {
                    is MarkdownSpan.Text -> append(span.text)
                    is MarkdownSpan.Bold -> {
                        val start = length
                        append(span.text)
                        addStyle(SpanStyle(fontWeight = FontWeight.Bold), start, length)
                    }
                    is MarkdownSpan.Italic -> {
                        val start = length
                        append(span.text)
                        addStyle(SpanStyle(fontStyle = FontStyle.Italic), start, length)
                    }
                    is MarkdownSpan.Strikethrough -> {
                        val start = length
                        append(span.text)
                        addStyle(SpanStyle(textDecoration = TextDecoration.LineThrough), start, length)
                    }
                    is MarkdownSpan.InlineCode -> {
                        val start = length
                        append(" ${span.text} ")
                        addStyle(
                            SpanStyle(
                                fontFamily = FontFamily.Monospace,
                                background = colors.surfaceElevated,
                                color = colors.blueSoft,
                            ),
                            start,
                            length,
                        )
                    }
                    is MarkdownSpan.Link -> {
                        val start = length
                        append(span.label)
                        addStyle(
                            SpanStyle(
                                color = colors.blueLuminous,
                                textDecoration = TextDecoration.Underline,
                            ),
                            start,
                            length,
                        )
                        addStringAnnotation("URL", span.url, start, length)
                    }
                }
            }
        }
    }

    ClickableText(
        text = annotated,
        style = baseStyle,
        onClick = { offset ->
            annotated.getStringAnnotations("URL", offset, offset)
                .firstOrNull()?.let { onOpenUrl(it.item) }
        },
    )
}

@Composable
private fun ConsoleOutputBody(result: ExecutionResult.ConsoleOutput) {
    val colors = NexcodeTheme.colors
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.Code,
                contentDescription = null,
                tint = if (result.isSuccess) colors.success else colors.error,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = result.runtimeLabel,
                style = MaterialTheme.typography.labelMedium,
                color = colors.blueSoft,
            )
        }

        if (result.stdout.isEmpty() && result.stderr.isEmpty() && result.returnValue == null) {
            Text(
                text = "Execution completed with no output.",
                style = NexcodeCodeTypography.TerminalDefault,
                color = colors.textSecondary,
            )
        } else {
            Surface(
                color = colors.backgroundSecondary,
                shape = RoundedCornerShape(6.dp),
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    result.stdout.forEach { line ->
                        Text(
                            text = line,
                            style = NexcodeCodeTypography.TerminalDefault,
                            color = colors.textPrimary,
                        )
                    }
                    result.stderr.forEach { err ->
                        Text(
                            text = err,
                            style = NexcodeCodeTypography.TerminalDefault,
                            color = colors.error,
                        )
                    }
                    result.returnValue?.let { ret ->
                        Text(
                            text = "=> $ret",
                            style = NexcodeCodeTypography.TerminalDefault,
                            color = colors.blueSoft,
                        )
                    }
                }
            }
        }

        result.note?.let { note ->
            Text(
                text = note,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
        }
    }
}

@Composable
private fun ValidationSuccessBody(result: ExecutionResult.ValidationSuccess) {
    val colors = NexcodeTheme.colors
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        NexcodePanelCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.CheckCircle,
                    contentDescription = null,
                    tint = colors.success,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = result.summary,
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.textPrimary,
                )
            }
            Text(
                text = result.details,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
        }
    }
}

@Composable
private fun ValidationErrorBody(
    result: ExecutionResult.ValidationError,
    onJumpToLocation: (Int, Int) -> Unit,
) {
    val colors = NexcodeTheme.colors
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        NexcodePanelCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.ErrorOutline,
                    contentDescription = null,
                    tint = colors.error,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = "Invalid JSON syntax.",
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.error,
                )
            }
            Text(
                text = result.message,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textPrimary,
            )
            if (result.line != null && result.column != null) {
                Text(
                    text = "Location: Line ${result.line}, Column ${result.column}",
                    style = NexcodeCodeTypography.TerminalDefault,
                    color = colors.blueSoft,
                )
                Button(
                    onClick = { onJumpToLocation(result.line, result.column) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.bluePrimary,
                        contentColor = colors.textPrimary,
                    ),
                    shape = RoundedCornerShape(6.dp),
                ) {
                    Text("Jump to Line ${result.line}")
                }
            }
        }
    }
}

@Composable
private fun DiagnosticMessageBody(
    title: String,
    message: String,
    details: String?,
    isWarning: Boolean,
) {
    val colors = NexcodeTheme.colors
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
    ) {
        NexcodePanelCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = if (isWarning) Icons.Outlined.WarningAmber else Icons.Outlined.Info,
                    contentDescription = null,
                    tint = if (isWarning) colors.warning else colors.blueSoft,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.textPrimary,
                )
            }
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textPrimary,
            )
            details?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                )
            }
        }
    }
}
