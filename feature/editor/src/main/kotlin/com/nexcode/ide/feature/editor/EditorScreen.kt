package com.nexcode.ide.feature.editor

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nexcode.ide.core.common.AppMetadata
import com.nexcode.ide.core.model.OpenDocument
import com.nexcode.ide.core.model.WorkspaceFileType
import com.nexcode.ide.core.ui.components.FileTypeIcon
import com.nexcode.ide.core.ui.components.NexcodeHorizontalDivider
import com.nexcode.ide.core.ui.components.NexcodeLogo
import com.nexcode.ide.core.ui.components.NexcodePanelCard
import com.nexcode.ide.core.ui.components.NexcodeSectionHeader
import com.nexcode.ide.core.ui.components.NexcodeTag
import com.nexcode.ide.core.ui.components.NexcodeVerticalDivider
import com.nexcode.ide.core.ui.theme.NexcodeCodeTypography
import com.nexcode.ide.core.ui.theme.NexcodeTheme
import com.nexcode.ide.feature.editor.editing.EditorIndentHelper
import com.nexcode.ide.feature.editor.editing.NexcodeSyntaxVisualTransformation
import com.nexcode.ide.feature.editor.editing.SyntaxColorScheme
import com.nexcode.ide.feature.editor.execution.RunResultPanel
import com.nexcode.ide.feature.editor.search.SearchEngine
import com.nexcode.ide.feature.editor.search.SearchField
import com.nexcode.ide.feature.editor.search.SearchOptionsRow

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditorScreen(
    viewModel: EditorViewModel,
    modifier: Modifier = Modifier,
    onOpenWorkspace: () -> Unit = {},
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = NexcodeTheme.colors


    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.backgroundPrimary),
    ) {
        if (state.isLoadingDocument) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp),
                color = colors.blueLuminous,
                trackColor = colors.backgroundSecondary,
            )
        }

        if (state.errorMessage != null) {
            EditorBanner(
                message = state.errorMessage.orEmpty(),
                isError = true,
                onDismiss = viewModel::dismissError,
            )
        } else if (state.statusNotice != null) {
            EditorBanner(
                message = state.statusNotice.orEmpty(),
                isError = false,
                onDismiss = viewModel::dismissNotice,
            )
        }

        val activeDoc = state.activeDocument
        if (activeDoc == null) {
            if (!state.isRunPanelMaximized || state.runResult == null) {
                NexcodeSectionHeader(
                    title = "CODE EDITOR",
                    subtitle = "No active document",
                    icon = Icons.Outlined.Code,
                    trailing = {
                        RunActionButton(
                            isRunning = state.isRunning,
                            onClick = viewModel::runActiveDocument,
                        )
                    },
                )
                NexcodeHorizontalDivider()

                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    item {
                        Surface(
                            color = colors.backgroundSecondary,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, colors.border),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    NexcodeLogo(size = 32.dp)
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column {
                                        Text(
                                            text = AppMetadata.APP_NAME,
                                            style = MaterialTheme.typography.titleLarge,
                                            color = colors.textPrimary,
                                        )
                                        Text(
                                            text = AppMetadata.SLOGAN,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.blueSoft,
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Select any file in Workspace to open it in multi-tab editing mode. Changes save directly back to your authorized device storage.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.textSecondary,
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Button(
                                    onClick = onOpenWorkspace,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = colors.bluePrimary,
                                        contentColor = colors.textPrimary,
                                    ),
                                    shape = RoundedCornerShape(6.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.FolderOpen,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Go to Workspace", fontWeight = FontWeight.Medium)
                                }
                            }
                        }
                    }

                    item {
                        NexcodePanelCard(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "Supported Source Languages",
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.textPrimary,
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                state.supportedLanguages.forEach { language ->
                                    NexcodeTag(
                                        label = language.displayName,
                                        accentColor = colors.blueSoft,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            state.runResult?.let { result ->
                RunResultPanel(
                    result = result,
                    openDocuments = state.openDocuments,
                    isMaximized = state.isRunPanelMaximized,
                    onRerun = viewModel::runActiveDocument,
                    onToggleMaximize = viewModel::toggleRunPanelMaximized,
                    onClose = viewModel::dismissRunResult,
                    onJumpToLocation = viewModel::jumpToLineAndColumn,
                    modifier = if (state.isRunPanelMaximized) {
                        Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    } else {
                        Modifier
                            .height(220.dp)
                            .fillMaxWidth()
                    },
                )
            }
        } else {
            val showEditorArea = !(state.isRunPanelMaximized && state.runResult != null)

            if (showEditorArea) {
                EditorTabBar(
                    documents = state.openDocuments,
                    activeDocumentId = activeDoc.id,
                    onSelectTab = viewModel::selectTab,
                    onCloseTab = viewModel::requestCloseTab,
                    onSaveActive = viewModel::saveActiveDocument,
                    onSaveAll = viewModel::saveAllDocuments,
                    onCloseOthers = { viewModel.closeOtherTabs(activeDoc.id) },
                    onCloseAll = viewModel::closeAllTabs,
                )
                NexcodeHorizontalDivider()

                EditorActionStrip(
                    languageLabel = activeDoc.language.displayName,
                    line = state.activeDocumentSummary.line,
                    column = state.activeDocumentSummary.column,
                    isFindOpen = state.findState.isVisible,
                    isRunning = state.isRunning,
                    onToggleFind = viewModel::toggleSearch,
                    onRun = viewModel::runActiveDocument,
                )
                NexcodeHorizontalDivider()

                AnimatedVisibility(visible = state.findState.isVisible) {
                    FindInFileBar(state.findState, viewModel)
                }

                DocumentEditorSurface(
                    document = activeDoc,
                    findState = state.findState,
                    onContentChange = viewModel::updateActiveContent,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                )

                QuickCodeToolbar(
                    onInsertTab = viewModel::insertTabOnActive,
                    onInsertSymbol = viewModel::insertSymbolOnActive,
                )
            }

            state.runResult?.let { result ->
                RunResultPanel(
                    result = result,
                    openDocuments = state.openDocuments,
                    isMaximized = state.isRunPanelMaximized,
                    onRerun = viewModel::runActiveDocument,
                    onToggleMaximize = viewModel::toggleRunPanelMaximized,
                    onClose = viewModel::dismissRunResult,
                    onJumpToLocation = viewModel::jumpToLineAndColumn,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun EditorActionStrip(
    languageLabel: String,
    line: Int,
    column: Int,
    isFindOpen: Boolean,
    isRunning: Boolean,
    onToggleFind: () -> Unit,
    onRun: () -> Unit,
) {
    val colors = NexcodeTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(38.dp)
            .background(colors.backgroundSecondary)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        NexcodeTag(
            label = languageLabel,
            accentColor = colors.blueSoft,
        )
        Text(
            text = "Ln $line, Col $column",
            style = NexcodeCodeTypography.TerminalDefault,
            color = colors.textSecondary,
            maxLines = 1,
        )
        Spacer(modifier = Modifier.weight(1f))
        IconButton(
            onClick = onToggleFind,
            modifier = Modifier.size(30.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.Search,
                contentDescription = "Find in File",
                tint = if (isFindOpen) colors.blueLuminous else colors.textSecondary,
                modifier = Modifier.size(18.dp),
            )
        }
        RunActionButton(
            isRunning = isRunning,
            onClick = onRun,
        )
    }
}

@Composable
private fun RunActionButton(
    isRunning: Boolean,
    onClick: () -> Unit,
) {
    val colors = NexcodeTheme.colors
    Surface(
        color = if (isRunning) colors.surfaceElevated else colors.bluePrimary,
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (isRunning) colors.border else colors.blueLuminous.copy(alpha = 0.7f),
        ),
        modifier = Modifier
            .height(28.dp)
            .clickable(enabled = !isRunning, onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            if (isRunning) {
                CircularProgressIndicator(
                    modifier = Modifier.size(13.dp),
                    strokeWidth = 2.dp,
                    color = colors.blueLuminous,
                )
            } else {
                Icon(
                    imageVector = Icons.Outlined.PlayArrow,
                    contentDescription = "Run Active File",
                    tint = colors.textPrimary,
                    modifier = Modifier.size(15.dp),
                )
            }
            Text(
                text = if (isRunning) "RUNNING" else "RUN",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = colors.textPrimary,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FindInFileBar(find: FindInFileState, viewModel: EditorViewModel) {
    val colors = NexcodeTheme.colors
    val iconColors = if (colors.isDark) {
        IconButtonDefaults.iconButtonColors(
            contentColor = colors.textSecondary,
            disabledContentColor = colors.textSecondary.copy(alpha = 0.38f),
        )
    } else {
        IconButtonDefaults.iconButtonColors()
    }
    val count = when {
        find.searching -> "Searching…"
        find.query.isEmpty() -> ""
        find.matches.isEmpty() -> "No matches"
        else -> "${find.activeMatchIndex + 1} of ${find.matches.size}${if (find.limited) "+" else ""}"
    }
    val canReplace = find.matches.isNotEmpty() && !find.searching && !find.replacing
    Column(
        modifier = Modifier.fillMaxWidth().background(colors.panel).padding(horizontal = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SearchField(
                find.query, viewModel::updateSearchQuery, "Find in File",
                SearchEngine.MAX_QUERY_LENGTH, Modifier.weight(1f),
            )
            IconButton(onClick = viewModel::closeSearch, colors = iconColors) {
                Icon(Icons.Outlined.Close, contentDescription = "Close Find")
            }
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            SearchOptionsRow(find.options, viewModel::updateSearchOptions)
            IconButton(
                onClick = viewModel::findPrevious,
                enabled = find.matches.isNotEmpty(),
                colors = iconColors,
            ) {
                Icon(Icons.Outlined.KeyboardArrowUp, contentDescription = "Previous Match")
            }
            IconButton(
                onClick = viewModel::findNext,
                enabled = find.matches.isNotEmpty(),
                colors = iconColors,
            ) {
                Icon(Icons.Outlined.KeyboardArrowDown, contentDescription = "Next Match")
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(count, color = colors.textSecondary, modifier = Modifier.weight(1f))
            TextButton(onClick = viewModel::toggleSearchReplacement) {
                Text(if (find.showReplacement) "Hide Replace" else "Show Replace")
            }
        }
        if (find.showReplacement) {
            SearchField(
                find.replacement, viewModel::updateSearchReplacement, "Replace with",
                SearchEngine.MAX_REPLACEMENT_LENGTH,
            )
            Row {
                TextButton(onClick = viewModel::replaceSearchMatch, enabled = canReplace) { Text("Replace") }
                TextButton(onClick = viewModel::replaceAllSearchMatches, enabled = canReplace && !find.limited) {
                    Text("Replace All")
                }
            }
        }
        find.error?.let { Text(it, color = colors.error) }
        find.notice?.let { Text(it, color = colors.textSecondary) }
        if (find.limited) Text("Result limit reached. Narrow the search to replace all.", color = colors.textSecondary)
    }
    NexcodeHorizontalDivider()
}

@Composable
private fun QuickCodeToolbar(
    onInsertTab: () -> Unit,
    onInsertSymbol: (String) -> Unit,
) {
    val colors = NexcodeTheme.colors
    val symbols = remember {
        listOf("TAB", "{}", "()", "[]", "<>", ";", ":", "\"\"", "''", "=", "/", ".", "|", "\\", "'")
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        NexcodeHorizontalDivider()
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp)
                .background(colors.backgroundSecondary),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items(symbols) { symbol ->
                Surface(
                    color = colors.surfaceElevated,
                    shape = RoundedCornerShape(4.dp),
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier
                        .height(26.dp)
                        .clickable {
                            if (symbol == "TAB") onInsertTab() else onInsertSymbol(symbol)
                        },
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 9.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = symbol,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = if (symbol == "TAB") colors.blueLuminous else colors.textPrimary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EditorTabBar(
    documents: List<OpenDocument>,
    activeDocumentId: String,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onSaveActive: () -> Unit,
    onSaveAll: () -> Unit,
    onCloseOthers: () -> Unit,
    onCloseAll: () -> Unit,
) {
    val colors = NexcodeTheme.colors
    var overflowExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(38.dp)
            .background(colors.backgroundSecondary),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LazyRow(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items(documents, key = { it.id }) { doc ->
                val isSelected = doc.id == activeDocumentId
                val fileType = WorkspaceFileType.fromFileName(doc.fileName, isDirectory = false)
                Column(
                    modifier = Modifier
                        .fillMaxHeight()
                        .background(if (isSelected) colors.backgroundPrimary else colors.backgroundSecondary)
                        .clickable { onSelectTab(doc.id) },
                ) {
                    Box(
                        modifier = Modifier
                            .widthIn(min = 96.dp)
                            .height(2.dp)
                            .background(if (isSelected) colors.bluePrimary else colors.backgroundSecondary),
                    )
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 10.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        FileTypeIcon(fileType = fileType, size = 15.dp)
                        Text(
                            text = doc.fileName,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                            ),
                            color = if (isSelected) colors.textPrimary else colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 150.dp),
                        )
                        if (doc.isModified) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .background(colors.blueLuminous, CircleShape),
                            )
                        }
                        IconButton(
                            onClick = { onCloseTab(doc.id) },
                            modifier = Modifier.size(22.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "Close ${doc.fileName}",
                                tint = colors.textSecondary,
                                modifier = Modifier.size(13.dp),
                            )
                        }
                    }
                }
                NexcodeVerticalDivider()
            }
        }

        val activeDoc = documents.firstOrNull { it.id == activeDocumentId }
        if (activeDoc?.isModified == true) {
            IconButton(
                onClick = onSaveActive,
                modifier = Modifier.size(32.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Save,
                    contentDescription = "Save Tab",
                    tint = colors.blueLuminous,
                    modifier = Modifier.size(17.dp),
                )
            }
        }

        Box {
            IconButton(
                onClick = { overflowExpanded = true },
                modifier = Modifier.size(32.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.MoreVert,
                    contentDescription = "Tab Options",
                    tint = colors.textSecondary,
                    modifier = Modifier.size(17.dp),
                )
            }

            DropdownMenu(
                expanded = overflowExpanded,
                onDismissRequest = { overflowExpanded = false },
                containerColor = colors.panel,
                border = BorderStroke(1.dp, colors.border),
            ) {
                DropdownMenuItem(
                    text = { Text("Save", color = colors.textPrimary) },
                    onClick = {
                        overflowExpanded = false
                        onSaveActive()
                    },
                )
                DropdownMenuItem(
                    text = { Text("Save All", color = colors.textPrimary) },
                    onClick = {
                        overflowExpanded = false
                        onSaveAll()
                    },
                )
                NexcodeHorizontalDivider()
                val canCloseOthers = documents.size > 1
                DropdownMenuItem(
                    enabled = canCloseOthers,
                    text = {
                        Text(
                            text = "Close Others",
                            color = if (canCloseOthers) colors.textPrimary else colors.muted.copy(alpha = 0.5f),
                        )
                    },
                    onClick = {
                        overflowExpanded = false
                        onCloseOthers()
                    },
                )
                DropdownMenuItem(
                    text = { Text("Close All", color = colors.textPrimary) },
                    onClick = {
                        overflowExpanded = false
                        onCloseAll()
                    },
                )
            }
        }
    }
}

@Composable
private fun DocumentEditorSurface(
    document: OpenDocument,
    findState: FindInFileState,
    onContentChange: (String, Int, Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NexcodeTheme.colors
    val density = LocalDensity.current
    val verticalScroll = rememberScrollState()
    val horizontalScroll = rememberScrollState()

    var textLayout by remember(document.id) { mutableStateOf<TextLayoutResult?>(null) }
    var textFieldValueState by remember(document.id) {
        mutableStateOf(
            TextFieldValue(
                text = document.content,
                selection = TextRange(
                    document.cursorOffset.coerceIn(0, document.content.length),
                    document.selectionEnd.coerceIn(0, document.content.length),
                ),
            ),
        )
    }

    val targetSelection = TextRange(
        document.cursorOffset.coerceIn(0, document.content.length),
        document.selectionEnd.coerceIn(0, document.content.length),
    )
    if (textFieldValueState.text != document.content || textFieldValueState.selection != targetSelection) {
        val keepComposition = if (textFieldValueState.text == document.content) {
            textFieldValueState.composition
        } else {
            null
        }
        textFieldValueState = textFieldValueState.copy(
            text = document.content,
            selection = targetSelection,
            composition = keepComposition,
        )
    }

    val lines = remember(document.content) { document.content.split('\n') }
    val lineCount = maxOf(1, lines.size)
    val activeLineIndex = remember(textFieldValueState.text, textFieldValueState.selection.start) {
        val safeCursor = textFieldValueState.selection.start.coerceIn(0, textFieldValueState.text.length)
        textFieldValueState.text.substring(0, safeCursor).count { it == '\n' }
    }

    LaunchedEffect(document.id, document.cursorOffset, findState.activeMatchIndex, textLayout?.layoutInput?.text) {
        val layout = textLayout ?: return@LaunchedEffect
        if (layout.lineCount == 0 || layout.layoutInput.text.text != document.content) return@LaunchedEffect
        val safeLine = activeLineIndex.coerceIn(0, layout.lineCount - 1)
        val lineTop = layout.getLineTop(safeLine).toInt()
        val lineBottom = layout.getLineBottom(safeLine).toInt()
        val viewportHeight = verticalScroll.viewportSize
        if (viewportHeight > 0) {
            val currentScroll = verticalScroll.value
            if (lineTop < currentScroll) {
                verticalScroll.animateScrollTo(lineTop.coerceAtLeast(0))
            } else if (lineBottom > currentScroll + viewportHeight) {
                verticalScroll.animateScrollTo((lineBottom - viewportHeight + 48).coerceAtLeast(0))
            }
        }
        val viewportWidth = horizontalScroll.viewportSize
        if (viewportWidth > 0) {
            val matchX = layout.getCursorRect(document.cursorOffset.coerceIn(0, document.content.length)).left.toInt()
            val currentX = horizontalScroll.value
            if (matchX < currentX || matchX >= currentX + viewportWidth) {
                horizontalScroll.scrollTo((matchX - viewportWidth / 3).coerceIn(0, horizontalScroll.maxValue))
            }
        }
    }

    val syntaxScheme = remember(colors.isDark, colors.textPrimary, colors.bluePrimary) {
        SyntaxColorScheme.forTheme(
            isDark = colors.isDark,
            primaryText = colors.textPrimary,
            bluePrimary = colors.bluePrimary,
        )
    }
    val visualTransformation = remember(
        document.language,
        document.content.length,
        syntaxScheme,
        findState.matches,
        findState.activeMatchIndex,
    ) {
        NexcodeSyntaxVisualTransformation(
            language = document.language,
            scheme = syntaxScheme,
            searchMatches = findState.matches.map { match ->
                if (match.start < match.end) match.start until match.end
                else if (match.start < document.content.length) match.start..match.start
                else (match.start - 1)..(match.start - 1)
            },
            activeMatchIndex = findState.activeMatchIndex,
        )
    }

    val defaultLineHeightDp = with(density) { NexcodeCodeTypography.EditorDefault.lineHeight.toDp() }
    val activeLineHighlightColor = colors.surfaceElevated.copy(alpha = 0.45f)

    Row(
        modifier = modifier
            .background(colors.backgroundPrimary)
            .verticalScroll(verticalScroll),
    ) {
        Column(
            modifier = Modifier
                .background(colors.backgroundSecondary)
                .padding(vertical = 10.dp),
            horizontalAlignment = Alignment.End,
        ) {
            val layout = textLayout
            for (lineIndex in 0 until lineCount) {
                val isActiveLine = lineIndex == activeLineIndex
                val rowHeightDp = if (layout != null && lineIndex < layout.lineCount) {
                    with(density) { (layout.getLineBottom(lineIndex) - layout.getLineTop(lineIndex)).toDp() }
                } else {
                    defaultLineHeightDp
                }
                Box(
                    modifier = Modifier
                        .widthIn(min = 42.dp)
                        .height(rowHeightDp)
                        .background(
                            if (isActiveLine) colors.bluePrimary.copy(alpha = 0.16f)
                            else colors.backgroundSecondary,
                        )
                        .padding(horizontal = 8.dp),
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    Text(
                        text = (lineIndex + 1).toString(),
                        style = NexcodeCodeTypography.EditorDefault.copy(
                            fontWeight = if (isActiveLine) FontWeight.SemiBold else FontWeight.Normal,
                        ),
                        color = if (isActiveLine) colors.blueLuminous else colors.muted,
                        textAlign = TextAlign.End,
                    )
                }
            }
        }

        NexcodeVerticalDivider()

        Box(
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(horizontalScroll)
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            BasicTextField(
                value = textFieldValueState,
                onValueChange = { updated ->
                    val processed = EditorIndentHelper.processEdit(
                        previousText = textFieldValueState.text,
                        previousSelection = textFieldValueState.selection,
                        updated = updated,
                        language = document.language,
                    )
                    textFieldValueState = processed
                    onContentChange(
                        processed.text,
                        processed.selection.start,
                        processed.selection.end,
                    )
                },
                textStyle = NexcodeCodeTypography.EditorDefault.copy(color = colors.textPrimary),
                cursorBrush = SolidColor(colors.blueLuminous),
                visualTransformation = visualTransformation,
                onTextLayout = { textLayout = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(min = 320.dp)
                    .drawBehind {
                        val layout = textLayout ?: return@drawBehind
                        if (layout.lineCount > 0) {
                            val safeLine = activeLineIndex.coerceIn(0, layout.lineCount - 1)
                            val top = layout.getLineTop(safeLine)
                            val bottom = layout.getLineBottom(safeLine)
                            drawRect(
                                color = activeLineHighlightColor,
                                topLeft = Offset(0f, top),
                                size = Size(size.width, (bottom - top).coerceAtLeast(1f)),
                            )
                        }
                    },
            )
        }
    }
}

@Composable
fun EditorCloseDialogs(state: EditorUiState, viewModel: EditorViewModel) {
    state.pendingCloseDocument?.let { dirtyDoc ->
        UnsavedChangesDialog(
            document = dirtyDoc,
            isClosing = state.isClosingDocuments,
            onSaveAndClose = { viewModel.confirmSaveAndClose(dirtyDoc.id) },
            onDiscard = { viewModel.confirmDiscardAndClose(dirtyDoc.id) },
            onCancel = viewModel::dismissClosePrompt,
        )
    }

    state.pendingBatchClose?.let { batchRequest ->
        BatchUnsavedChangesDialog(
            request = batchRequest,
            isClosing = state.isClosingDocuments,
            onSaveAllAndClose = viewModel::confirmBatchSaveAndClose,
            onDiscardAllAndClose = viewModel::confirmBatchDiscardAndClose,
            onCancel = viewModel::dismissBatchClosePrompt,
        )
    }
}

@Composable
private fun UnsavedChangesDialog(
    document: OpenDocument,
    isClosing: Boolean,
    onSaveAndClose: () -> Unit,
    onDiscard: () -> Unit,
    onCancel: () -> Unit,
) {
    val colors = NexcodeTheme.colors
    AlertDialog(
        onDismissRequest = { if (!isClosing) onCancel() },
        containerColor = colors.panel,
        shape = RoundedCornerShape(10.dp),
        title = {
            Text(
                text = "Unsaved Changes",
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary,
            )
        },
        text = {
            Text(
                text = "Do you want to save the changes you made to '${document.fileName}' before closing?",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary,
            )
        },
        confirmButton = {
            Button(
                onClick = onSaveAndClose,
                enabled = !isClosing,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.bluePrimary,
                    contentColor = colors.textPrimary,
                ),
                shape = RoundedCornerShape(6.dp),
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(onClick = onCancel, enabled = !isClosing) {
                    Text("Cancel", color = colors.textSecondary)
                }
                TextButton(onClick = onDiscard, enabled = !isClosing) {
                    Text("Discard", color = colors.error)
                }
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BatchUnsavedChangesDialog(
    request: BatchCloseRequest,
    isClosing: Boolean,
    onSaveAllAndClose: () -> Unit,
    onDiscardAllAndClose: () -> Unit,
    onCancel: () -> Unit,
) {
    val colors = NexcodeTheme.colors
    val namesPreview = request.dirtyDocuments.joinToString(separator = "\n") { "• ${it.fileName}" }

    AlertDialog(
        onDismissRequest = { if (!isClosing) onCancel() },
        containerColor = colors.panel,
        shape = RoundedCornerShape(10.dp),
        title = {
            Text(
                text = request.title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = colors.textPrimary,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = request.message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                )
                if (request.dirtyDocuments.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 140.dp)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        Text(
                            text = namesPreview,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textPrimary,
                        )
                    }
                }
            }
        },
        confirmButton = {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                TextButton(onClick = onCancel, enabled = !isClosing) {
                    Text("Cancel", color = colors.textSecondary)
                }
                TextButton(onClick = onDiscardAllAndClose, enabled = !isClosing) {
                    Text("Discard All & Close", color = colors.error)
                }
                Button(
                    onClick = onSaveAllAndClose,
                    enabled = !isClosing,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.bluePrimary,
                        contentColor = colors.textPrimary,
                    ),
                    shape = RoundedCornerShape(6.dp),
                ) {
                    Text("Save All & Close")
                }
            }
        },
    )
}

@Composable
private fun EditorBanner(
    message: String,
    isError: Boolean,
    onDismiss: () -> Unit,
) {
    val colors = NexcodeTheme.colors
    Surface(
        color = colors.surfaceElevated,
        border = BorderStroke(1.dp, if (isError) colors.error else colors.bluePrimary),
        shape = RoundedCornerShape(6.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textPrimary,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onDismiss) {
                Text("OK", color = if (isError) colors.error else colors.blueLuminous)
            }
        }
    }
}
