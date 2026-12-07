package com.nexcode.ide.feature.terminal

import android.content.ClipboardManager
import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nexcode.ide.core.ui.components.NexcodeHorizontalDivider
import com.nexcode.ide.core.ui.components.NexcodeSectionHeader
import com.nexcode.ide.core.ui.theme.NexcodeCodeTypography
import com.nexcode.ide.core.ui.theme.NexcodeTheme

@Composable
fun TerminalScreen(
    viewModel: TerminalViewModel,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    onReturnToEditor: () -> Unit = {},
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val active = state.active
    val colors = NexcodeTheme.colors
    var switchMenu by remember { mutableStateOf(false) }
    var runtimeDialog by remember { mutableStateOf(false) }
    val canCreate = !state.opening && state.sessions.size < TerminalViewModel.MAX_SESSIONS

    Column(modifier.fillMaxSize().clipToBounds().background(colors.backgroundPrimary)) {
        if (!compact) {
            NexcodeSectionHeader(
                title = "TERMINAL",
                subtitle = "Android shell",
                icon = Icons.Outlined.Terminal,
                trailing = {
                    IconButton(onClick = onReturnToEditor) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back to Editor", tint = colors.textPrimary)
                    }
                },
            )
            NexcodeHorizontalDivider()
        }

        if (active == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                TextButton(onClick = viewModel::create, enabled = canCreate) {
                    Icon(Icons.Outlined.Add, contentDescription = null)
                    Text(if (state.opening) "Starting terminal…" else "New Terminal")
                }
            }
        } else key(active.session) {
            val session = active.session
            val status by session.status.collectAsStateWithLifecycle()
            val clipboard = LocalContext.current.getSystemService(ClipboardManager::class.java)
            var viewport by remember { mutableStateOf<TerminalViewport?>(null) }
            var ctrl by remember { mutableStateOf(false) }
            var alt by remember { mutableStateOf(false) }
            var manage by remember { mutableStateOf(false) }
            var action by remember { mutableStateOf<SessionAction?>(null) }
            var transcript by remember { mutableStateOf<String?>(null) }
            var multilinePaste by remember { mutableStateOf<String?>(null) }

            fun paste() {
                val clip = clipboard?.primaryClip ?: return
                if (clip.itemCount == 0) return
                val content = clip.getItemAt(0).text?.take(MAX_PASTE_CHARS)?.toString() ?: return
                if ('\n' in content || '\r' in content) multilinePaste = content
                else session.paste(content)
            }
            val type: (String, Boolean, Boolean) -> Unit = { text, physicalCtrl, physicalAlt ->
                if (text.isNotEmpty()) {
                    session.type(text, ctrl || physicalCtrl, alt || physicalAlt)
                    ctrl = false
                    alt = false
                }
            }
            val sendKey: (Int, Boolean, Boolean, Boolean) -> Boolean = { code, physicalCtrl, physicalAlt, shift ->
                session.key(code, ctrl || physicalCtrl, alt || physicalAlt, shift).also { handled ->
                    if (handled) {
                        ctrl = false
                        alt = false
                    }
                }
            }

            fun manageSession(item: SessionAction) {
                manage = false
                if (item == SessionAction.RENAME || status.running || status.starting) {
                    action = item
                } else if (item == SessionAction.CLOSE) {
                    viewModel.close(session)
                } else {
                    viewModel.restart(session)
                }
            }

            Row(
                Modifier.fillMaxWidth().background(colors.panel).padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f)) {
                    TextButton(
                        onClick = { switchMenu = true },
                        contentPadding = PaddingValues(horizontal = 6.dp),
                    ) {
                        Text(active.name, Modifier.weight(1f, fill = false),
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Icon(Icons.Outlined.ExpandMore, contentDescription = "Switch Terminal", modifier = Modifier.size(16.dp))
                    }
                    DropdownMenu(expanded = switchMenu, onDismissRequest = { switchMenu = false }) {
                        state.sessions.forEach { entry ->
                            DropdownMenuItem(
                                text = { Text(entry.name, color = if (entry == active) colors.blueLuminous else colors.textPrimary) },
                                onClick = {
                                    viewModel.select(entry.session.id)
                                    switchMenu = false
                                },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("New Terminal") },
                            onClick = {
                                viewModel.create()
                                switchMenu = false
                            },
                            enabled = canCreate,
                        )
                    }
                }
                IconButton(onClick = viewModel::create, enabled = canCreate, modifier = Modifier.size(44.dp)) {
                    Icon(Icons.Outlined.Add, contentDescription = "New Terminal",
                        tint = if (canCreate) colors.blueSoft else colors.muted)
                }
                val canStop = status.running && status.foregroundJob
                val stopColor = if (canStop) colors.warning else colors.muted
                if (compact) {
                    IconButton(onClick = session::stop, enabled = canStop, modifier = Modifier.size(44.dp)) {
                        Icon(Icons.Outlined.Stop, contentDescription = "Stop", tint = stopColor)
                    }
                } else {
                    TextButton(
                        onClick = session::stop,
                        enabled = canStop,
                        contentPadding = PaddingValues(horizontal = 6.dp),
                    ) {
                        Icon(Icons.Outlined.Stop, contentDescription = null, tint = stopColor, modifier = Modifier.size(18.dp))
                        Text("Stop", color = stopColor)
                    }
                }
                IconButton(onClick = { manageSession(SessionAction.CLOSE) }, modifier = Modifier.size(44.dp)) {
                    Icon(Icons.Outlined.DeleteOutline, contentDescription = "Close Terminal", tint = colors.textPrimary)
                }
                IconButton(onClick = { viewport?.showKeyboard() }, modifier = Modifier.size(44.dp)) {
                    Icon(Icons.Outlined.Keyboard, contentDescription = "Show keyboard", tint = colors.textPrimary)
                }
                Box {
                    IconButton(onClick = { manage = true }, modifier = Modifier.size(44.dp)) {
                        Icon(Icons.Outlined.MoreVert, contentDescription = "Terminal actions", tint = colors.textPrimary)
                    }
                    DropdownMenu(expanded = manage, onDismissRequest = { manage = false }) {
                        SessionAction.entries.forEach { item ->
                            DropdownMenuItem(
                                text = { Text(item.title) },
                                onClick = { manageSession(item) },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Clear Terminal") },
                            onClick = { session.clear(); manage = false },
                        )
                        DropdownMenuItem(
                            text = { Text("Select and Copy Output") },
                            onClick = { transcript = session.transcript(); manage = false },
                        )
                        DropdownMenuItem(
                            text = { Text("Paste") },
                            enabled = status.running,
                            onClick = { paste(); manage = false },
                        )
                        DropdownMenuItem(
                            text = { Text("Detect Runtimes") },
                            onClick = {
                                manage = false
                                runtimeDialog = true
                                viewModel.detectRuntimes()
                            },
                        )
                    }
                }
            }

            if (!compact || status.error != null || status.exitCode != null || session.location.notice != null) {
                val label = status.label()
                if (!compact) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 3.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(label, color = if (status.running) colors.success else colors.textSecondary,
                            style = MaterialTheme.typography.labelMedium)
                        Text(
                            if (status.cwdVerified) status.directory else "Start directory · ${status.directory}",
                            color = colors.textSecondary,
                            style = NexcodeCodeTypography.TerminalDefault,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                val message = status.error ?: session.location.notice ?: label
                if (status.error != null || session.location.notice != null || compact) {
                    Text(
                        message, Modifier.padding(horizontal = 10.dp, vertical = 2.dp),
                        color = if (status.error != null) colors.error else colors.textSecondary,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = if (compact) 1 else 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            NexcodeHorizontalDivider()
            TerminalGrid(
                session = session,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                onViewport = { viewport = it },
                onCharacter = type,
                onKey = sendKey,
                onSelectText = { transcript = session.transcript() },
                onPaste = ::paste,
            )
            NexcodeHorizontalDivider()
            TerminalQuickKeys(
                compact = compact,
                control = ctrl,
                alt = alt,
                onControl = { ctrl = !ctrl },
                onAlt = { alt = !alt },
                onKey = { sendKey(it, false, false, false) },
                onSymbol = { type(it.toString(), false, false) },
            )

            action?.let { item ->
                SessionDialog(
                    action = item,
                    name = active.name,
                    dismiss = { action = null },
                    confirm = { name ->
                        when (item) {
                            SessionAction.RENAME -> viewModel.rename(session.id, name)
                            SessionAction.RESTART -> viewModel.restart(session)
                            SessionAction.CLOSE -> viewModel.close(session)
                        }
                        action = null
                    },
                )
            }
            transcript?.let { output ->
                AlertDialog(
                    onDismissRequest = { transcript = null },
                    title = { Text("Terminal output") },
                    text = {
                        SelectionContainer {
                            Text(
                                output.ifEmpty { "No output yet." },
                                Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                                style = NexcodeCodeTypography.TerminalDefault,
                            )
                        }
                    },
                    confirmButton = { TextButton(onClick = { transcript = null }) { Text("Done") } },
                )
            }
            multilinePaste?.let { content ->
                AlertDialog(
                    onDismissRequest = { multilinePaste = null },
                    title = { Text("Paste multiline text?") },
                    text = { Text("Line breaks will be replaced with spaces. Press Enter to submit the input.") },
                    confirmButton = {
                        TextButton(onClick = { session.paste(content); multilinePaste = null }) { Text("Paste") }
                    },
                    dismissButton = {
                        TextButton(onClick = { multilinePaste = null }) { Text("Cancel") }
                    },
                )
            }
        }
    }
    if (runtimeDialog) {
        RuntimeDialog(state.runtimes) { runtimeDialog = false }
    }
}

@Composable
private fun TerminalGrid(
    session: TerminalSession,
    modifier: Modifier,
    onViewport: (TerminalViewport) -> Unit,
    onCharacter: (String, Boolean, Boolean) -> Unit,
    onKey: (Int, Boolean, Boolean, Boolean) -> Boolean,
    onSelectText: () -> Unit,
    onPaste: () -> Unit,
) {
    val colors = NexcodeTheme.colors
    val appearance = TerminalAppearance(
        colors.textPrimary.toArgb(), colors.backgroundPrimary.toArgb(),
        colors.blueLuminous.toArgb(), colors.isDark,
    )
    val revision by session.revision.collectAsStateWithLifecycle()
    AndroidView(
        modifier = modifier.clipToBounds(),
        factory = { context ->
            TerminalViewport(context).apply {
                val inset = (6 * resources.displayMetrics.density).toInt()
                setPadding(inset, inset / 2, inset, inset / 2)
                onViewport(this)
            }
        },
        update = { view ->
            view.onCharacter = onCharacter
            view.onKey = onKey
            view.onSelectText = onSelectText
            view.onPaste = onPaste
            view.bind(session, appearance)
            view.refresh(revision)
        },
    )
}

@Composable
private fun TerminalQuickKeys(
    compact: Boolean,
    control: Boolean,
    alt: Boolean,
    onControl: () -> Unit,
    onAlt: () -> Unit,
    onKey: (Int) -> Unit,
    onSymbol: (Char) -> Unit,
) {
    val colors = NexcodeTheme.colors
    var showSymbols by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().background(colors.backgroundSecondary)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (compact) {
                QuickKey(if (showSymbols) "Keys" else "Symbols", armed = showSymbols,
                    description = if (showSymbols) "Show control keys" else "Show symbols") {
                    showSymbols = !showSymbols
                }
            }
            Row(
                Modifier.weight(1f).horizontalScroll(rememberScrollState()).padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (compact && showSymbols) {
                    symbolKeys.forEach { symbol -> QuickKey(symbol.toString()) { onSymbol(symbol) } }
                } else {
                    QuickKey("CTRL", control, "Control modifier", onControl)
                    QuickKey("ALT", alt, "Alt modifier", onAlt)
                    QuickKey("Enter") { onKey(KeyEvent.KEYCODE_ENTER) }
                    navigationKeys.forEach { item -> QuickKey(item.label) { onKey(item.code) } }
                }
            }
        }
        if (!compact) {
            NexcodeHorizontalDivider()
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                symbolKeys.forEach { symbol -> QuickKey(symbol.toString()) { onSymbol(symbol) } }
            }
        }
    }
}

@Composable
private fun QuickKey(
    label: String,
    armed: Boolean = false,
    description: String? = null,
    onClick: () -> Unit,
) {
    val colors = NexcodeTheme.colors
    Box(
        modifier = Modifier.widthIn(min = 44.dp)
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(if (armed) colors.surfaceElevated else colors.backgroundSecondary)
            .clickable(onClick = onClick)
            .semantics {
                if (description != null) contentDescription = description
                if (description?.endsWith("modifier") == true) selected = armed
            }
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = if (armed) colors.blueLuminous else colors.textPrimary,
            style = NexcodeCodeTypography.TerminalDefault)
    }
}

@Composable
fun TerminalStatusText(viewModel: TerminalViewModel, modifier: Modifier = Modifier) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val session = state.active?.session
    val label = if (session == null) {
        if (state.opening) "Starting terminal…" else "No active session"
    } else {
        val status by session.status.collectAsStateWithLifecycle()
        "${status.label()} · ${state.sessions.size} ${if (state.sessions.size == 1) "session" else "sessions"}"
    }
    Text(
        text = "$label · UTF-8",
        modifier = modifier,
        style = MaterialTheme.typography.labelSmall,
        color = NexcodeTheme.colors.textSecondary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

private fun SessionStatus.label(): String = when {
    starting -> "Starting"
    foregroundJob -> "Running"
    running -> "Shell ready"
    exitCode == null -> "Stopped"
    exitCode < 0 -> "Signal ${-exitCode}"
    else -> "Exit $exitCode"
}

private enum class SessionAction(val title: String) {
    RENAME("Rename Terminal"),
    RESTART("Restart Terminal"),
    CLOSE("Close Terminal"),
}

@Composable
private fun SessionDialog(
    action: SessionAction,
    name: String,
    dismiss: () -> Unit,
    confirm: (String) -> Unit,
) {
    var value by remember(action) { mutableStateOf(name) }
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(action.title) },
        text = {
            if (action == SessionAction.RENAME) {
                OutlinedTextField(value, { value = it.take(40) }, label = { Text("Session name") }, singleLine = true)
            } else {
                Text("This will interrupt processes in $name.")
            }
        },
        confirmButton = {
            TextButton(onClick = { confirm(value) }, enabled = value.isNotBlank()) {
                Text(action.title.substringBefore(' '))
            }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text("Cancel") } },
    )
}

@Composable
private fun RuntimeDialog(runtimes: List<TerminalRuntime>?, dismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text("Detected runtimes") },
        text = {
            Column(
                Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (runtimes == null) Text("Checking executables…")
                runtimes.orEmpty().forEach { runtime ->
                    Column {
                        Text("${runtime.name} · ${runtime.status.title}", style = MaterialTheme.typography.titleSmall)
                        Text(runtime.detail, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = dismiss) { Text("Done") } },
    )
}
