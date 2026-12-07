package com.nexcode.ide.feature.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nexcode.ide.core.ui.components.NexcodeHorizontalDivider
import com.nexcode.ide.core.ui.theme.NexcodeTheme

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DocumentRecoveryDialog(
    state: EditorUiState,
    viewModel: EditorViewModel,
    onRestored: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = NexcodeTheme.colors
    val enabled = !state.isDiscardingRecovery

    AlertDialog(
        onDismissRequest = { if (enabled) onDismiss() },
        containerColor = colors.panel,
        shape = RoundedCornerShape(10.dp),
        title = { Text("Document Recovery", color = colors.textPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Restore unsaved changes to the editor. Use Save or Save As to keep them.",
                    color = colors.textSecondary,
                )
                state.recoveryError?.let { Text(it, color = colors.error) }
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 280.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(state.pendingRecoveryDocuments, key = { it.id }) { document ->
                        Column {
                            Text(
                                document.fileName,
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.textPrimary,
                            )
                            Text(
                                document.uri,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                            )
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(
                                    onClick = {
                                        if (viewModel.restoreRecoveredDocument(document.id)) onRestored()
                                    },
                                    enabled = enabled,
                                ) {
                                    Text("Restore", color = colors.blueSoft)
                                }
                                TextButton(
                                    onClick = { viewModel.discardRecoveredDocument(document.id) },
                                    enabled = enabled,
                                ) {
                                    Text("Discard", color = colors.error)
                                }
                            }
                            NexcodeHorizontalDivider()
                        }
                    }
                }
            }
        },
        confirmButton = {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
            ) {
                TextButton(onClick = onDismiss, enabled = enabled) {
                    Text("Review Later", color = colors.textSecondary)
                }
                TextButton(onClick = viewModel::discardAllRecoveredDocuments, enabled = enabled) {
                    Text("Discard All", color = colors.error)
                }
                Button(
                    onClick = { if (viewModel.restoreAllRecoveredDocuments()) onRestored() },
                    enabled = enabled,
                    shape = RoundedCornerShape(6.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.bluePrimary,
                        contentColor = colors.textPrimary,
                    ),
                ) {
                    Text("Restore All")
                }
            }
        },
    )
}
