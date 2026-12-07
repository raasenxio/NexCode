package com.nexcode.ide.ui.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.nexcode.ide.core.ui.theme.NexcodeTheme
import com.nexcode.ide.feature.editor.DocumentValidation
import com.nexcode.ide.feature.editor.EditorUiState
import com.nexcode.ide.feature.editor.execution.ExecutionCapability
import com.nexcode.ide.feature.editor.execution.ExecutionResult
import com.nexcode.ide.feature.editor.execution.FileTypeDetector

@Composable
internal fun ProblemsPanel(
    editor: EditorUiState,
    workspaceRoot: String?,
    onOpenDiagnostic: (DocumentValidation) -> Unit,
) {
    val colors = NexcodeTheme.colors
    val activeDocument = editor.activeDocument
    val validation = editor.lastValidation?.takeIf { report ->
        val source = report.document
        val current = editor.openDocuments.firstOrNull { it.uri == source.uri }
        (source.workspaceRootUri == null || source.workspaceRootUri == workspaceRoot) &&
            (current == null || current.content == source.content)
    }
    val error = validation?.result as? ExecutionResult.ValidationError
    val source = validation?.document

    Column(
        Modifier.fillMaxSize()
            .background(colors.backgroundPrimary)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (error != null && source != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.ErrorOutline, contentDescription = null, tint = colors.error)
                    Text("1 Error", color = colors.error, style = MaterialTheme.typography.labelMedium)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = colors.textSecondary)
                    Text("0 Warnings", color = colors.textSecondary, style = MaterialTheme.typography.labelMedium)
                }
            }
            val line = error.line
            val column = error.column
            val location = buildString {
                append(source.fileName)
                if (line != null) append(" · Ln $line")
                if (column != null) append(", Col $column")
            }
            Column(
                Modifier.fillMaxWidth().background(colors.panel)
                    .clickable(enabled = line != null && line > 0) { onOpenDiagnostic(requireNotNull(validation)) }
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(location, color = colors.textPrimary, style = MaterialTheme.typography.titleSmall)
                Text(error.message, color = colors.textSecondary, style = MaterialTheme.typography.bodySmall)
            }
        } else {
            val message = when {
                activeDocument == null -> "Open a file to view available diagnostics."
                FileTypeDetector.detectCapability(activeDocument.fileName) != ExecutionCapability.JsonValidation ->
                    "No analyzer available for this file."
                source?.uri == activeDocument.uri && validation.result is ExecutionResult.ValidationSuccess ->
                    "No problems detected in this file."
                else -> "Run JSON validation to check this file."
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Info, contentDescription = null, tint = colors.textSecondary)
                Text(message, color = colors.textSecondary, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
