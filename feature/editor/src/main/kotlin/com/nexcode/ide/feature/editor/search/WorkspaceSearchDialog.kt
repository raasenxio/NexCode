package com.nexcode.ide.feature.editor.search

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowRight
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nexcode.ide.core.ui.components.NexcodeHorizontalDivider
import com.nexcode.ide.core.ui.theme.NexcodeTheme
import com.nexcode.ide.feature.editor.EditorViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WorkspaceSearchDialog(
    root: String,
    projectName: String,
    editor: EditorViewModel,
    onOpenEditor: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = NexcodeTheme.colors
    val scope = rememberCoroutineScope()
    val controller = remember(root, editor) { WorkspaceSearchController(editor, scope) }
    val state by controller.state.collectAsStateWithLifecycle()
    val focus = LocalFocusManager.current
    var query by remember(root) { mutableStateOf("") }
    var options by remember(root) { mutableStateOf(SearchOptions()) }
    var include by remember(root) { mutableStateOf("") }
    var exclude by remember(root) { mutableStateOf("") }
    var filterVisible by remember(root) { mutableStateOf(false) }
    var replacement by remember(root) { mutableStateOf("") }
    var replaceVisible by remember(root) { mutableStateOf(false) }
    var expanded by remember(root) { mutableStateOf(emptySet<String>()) }
    val applying = state.operation == SearchOperation.APPLY
    val busy = state.operation != null
    val selectedCount = state.selected.values.sumOf { it.size }
    val preview = state.preview
    val results = state.results
    val staged = state.staged

    Dialog(
        onDismissRequest = { if (!applying) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(0.96f).imePadding().fillMaxHeight(0.92f),
            color = colors.panel,
            shape = RoundedCornerShape(12.dp),
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Search in Workspace", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                        Text(projectName, color = colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    IconButton(onClick = onDismiss, enabled = !applying) {
                        Icon(Icons.Outlined.Close, contentDescription = "Close Workspace Search")
                    }
                }
                NexcodeHorizontalDivider()
                if (busy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = colors.blueLuminous)

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (preview == null && staged == null) {
                        item {
                            SearchField(query, {
                                query = it
                                controller.invalidate()
                            }, "Search", SearchEngine.MAX_QUERY_LENGTH)
                            SearchOptionsRow(options) {
                                options = it
                                controller.invalidate()
                            }
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                TextButton(onClick = { filterVisible = !filterVisible }) {
                                    Text(if (filterVisible) "Hide Filters" else "Files to Include / Exclude")
                                }
                                TextButton(onClick = {
                                    replaceVisible = !replaceVisible
                                    controller.clearPreview()
                                }) { Text(if (replaceVisible) "Hide Replace" else "Show Replace") }
                            }
                            if (filterVisible) {
                                SearchField(include, {
                                    include = it
                                    controller.invalidate()
                                }, "Include (e.g. *.kt, src/**)", 512)
                                SearchField(exclude, {
                                    exclude = it
                                    controller.invalidate()
                                }, "Exclude (e.g. *.test.js)", 512)
                            }
                            if (replaceVisible) {
                                SearchField(replacement, {
                                    replacement = it
                                    controller.clearPreview()
                                }, "Replace with", SearchEngine.MAX_REPLACEMENT_LENGTH)
                            }
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = {
                                    focus.clearFocus()
                                    expanded = emptySet()
                                    controller.submit(WorkspaceSearchRequest(root, query, options, include, exclude))
                                }, enabled = query.isNotEmpty() && !busy) { Text("Search") }
                                if (state.operation == SearchOperation.SEARCH) {
                                    TextButton(onClick = controller::cancel) { Text("Cancel Search") }
                                }
                                if (replaceVisible && results?.groups?.isNotEmpty() == true) {
                                    TextButton(onClick = {
                                        focus.clearFocus()
                                        controller.preview(replacement)
                                    }, enabled = !busy) { Text("Preview Replace") }
                                }
                            }
                        }
                    }

                    if (state.operation == SearchOperation.SEARCH) {
                        item { Text("Searching… ${state.progress} file(s) scanned", color = colors.textSecondary) }
                    } else if (state.operation == SearchOperation.PREVIEW) {
                        item { Text("Preparing preview…", color = colors.textSecondary) }
                    } else if (state.cancelled) {
                        item { Text("Search cancelled.", color = colors.textSecondary) }
                    }

                    if (staged != null) {
                        item {
                            Text("Staged ${staged.matches} replacement(s) in ${staged.files.size} file(s).", color = colors.textPrimary)
                            Text("Changes are in unsaved editor tabs. Use Save to write them to disk.", color = colors.textSecondary)
                            TextButton(onClick = {
                                controller.invalidate()
                                expanded = emptySet()
                            }) { Text("Search Again") }
                        }
                        items(staged.files) { Text(it, color = colors.textPrimary) }
                        items(staged.issues) { Text(it, color = colors.error) }
                    } else if (preview != null) {
                        item {
                            Text("Review Replacements", style = MaterialTheme.typography.titleSmall, color = colors.textPrimary)
                            Text(
                                "Choose which matches to change. Changes stay in editor tabs until saved.",
                                color = colors.textSecondary,
                            )
                            if (results?.limited == true) {
                                Text("The preview covers only the results shown by this search.", color = colors.textSecondary)
                            }
                            if (preview.isEmpty()) Text("No changes to stage.", color = colors.textSecondary)
                        }
                        preview.forEach { group ->
                            val selected = state.selected[group.file.node.uri].orEmpty()
                            val indices = group.changes.map { it.index }.toSet()
                            item(key = "preview:${group.file.path}") {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(
                                        checked = indices.all { it in selected },
                                        enabled = !applying,
                                        onCheckedChange = { controller.select(group.file.node.uri, indices, it) },
                                    )
                                    Text(group.file.path, color = colors.textPrimary, fontWeight = FontWeight.SemiBold)
                                }
                            }
                            items(group.changes, key = { "change:${group.file.path}:${it.index}" }) { change ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(
                                        checked = change.index in selected,
                                        enabled = !applying,
                                        onCheckedChange = {
                                            controller.select(group.file.node.uri, setOf(change.index), it)
                                        },
                                    )
                                    Column {
                                        Text("Line ${change.hit.line}  ${change.hit.snippet}", color = colors.textSecondary)
                                        Text("− ${change.before.ifEmpty { "(empty match)" }}", color = colors.error)
                                        Text("+ ${change.replacement.ifEmpty { "(empty text)" }}", color = colors.blueSoft)
                                    }
                                }
                            }
                        }
                        items(state.issues) { Text(it, color = colors.error) }
                    } else if (results != null) {
                        item {
                            if (results.error != null) {
                                Text(results.error, color = colors.error)
                            } else {
                                Text(
                                    "${results.matches}${if (results.limited) "+" else ""} matches in ${results.groups.size} files",
                                    color = colors.textPrimary,
                                )
                                if (results.limited) Text("Search limit reached. Narrow the query for more results.", color = colors.textSecondary)
                                if (results.skipped > 0) Text(
                                    "${results.skipped} entries skipped. ${results.searched} files scanned.",
                                    color = colors.textSecondary,
                                )
                            }
                        }
                        items(results.issues) { Text(it, color = colors.textSecondary) }
                        results.groups.forEach { group ->
                            val isExpanded = group.path in expanded
                            item(key = "file:" + group.path) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().clickable {
                                        expanded = if (isExpanded) expanded - group.path else expanded + group.path
                                    }.padding(vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        if (isExpanded) Icons.Outlined.KeyboardArrowDown else Icons.Outlined.KeyboardArrowRight,
                                        contentDescription = if (isExpanded) "Collapse file results" else "Expand file results",
                                        tint = colors.blueSoft,
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(group.node.name, color = colors.textPrimary)
                                        Text(group.path, color = colors.textSecondary, style = MaterialTheme.typography.bodySmall)
                                    }
                                    Text(group.hits.size.toString(), color = colors.blueSoft)
                                }
                            }
                            if (isExpanded) {
                                items(group.hits, key = { "hit:${group.path}:${it.match.start}:${it.match.end}" }) { hit ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth().clickable {
                                            editor.openWorkspaceSearchHit(root, group, hit)
                                            onOpenEditor()
                                        }.padding(vertical = 10.dp, horizontal = 12.dp),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Text(hit.line.toString(), color = colors.blueSoft)
                                        Text(hit.snippet, color = colors.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    }
                }

                if (preview != null) {
                    NexcodeHorizontalDivider()
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = controller::clearPreview, enabled = !applying) { Text("Back to Results") }
                        Button(onClick = controller::apply, enabled = !applying && selectedCount > 0) {
                            Text(if (applying) "Staging…" else "Confirm Replace ($selectedCount)")
                        }
                    }
                } else if (staged != null && staged.files.isNotEmpty()) {
                    TextButton(onClick = onOpenEditor) { Text("Open Editor") }
                }
            }
        }
    }
}
