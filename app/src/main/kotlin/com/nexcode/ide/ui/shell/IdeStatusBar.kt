package com.nexcode.ide.ui.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nexcode.ide.core.model.IdeSection
import com.nexcode.ide.core.ui.components.NexcodeHorizontalDivider
import com.nexcode.ide.core.ui.theme.NexcodeTheme

@Composable
fun IdeStatusBar(
    state: IdeShellState,
    onToggleBottomPanel: () -> Unit,
    onDismissStatusMessage: () -> Unit,
    modifier: Modifier = Modifier,
    terminalStatus: @Composable (() -> Unit)? = null,
) {
    val colors = NexcodeTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.panel),
    ) {
        NexcodeHorizontalDivider()
        if (state.statusMessage != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.surfaceElevated)
                    .clickable { onDismissStatusMessage() }
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = state.statusMessage,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.blueSoft,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "DISMISS",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary,
                )
            }
            NexcodeHorizontalDivider()
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(26.dp)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = state.activeSection.title.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.blueLuminous,
                )
                if (state.activeSection != IdeSection.TERMINAL) {
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = if (state.isBottomPanelOpen) "PANEL: ON" else "PANEL: OFF",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (state.isBottomPanelOpen) colors.blueSoft else colors.textSecondary,
                        modifier = Modifier.clickable { onToggleBottomPanel() },
                    )
                }
            }

            if (state.activeSection == IdeSection.TERMINAL) {
                terminalStatus?.invoke()
            } else {
                Text(
                    text = state.activeDocument.fileName
                        ?.let { "$it • Ln ${state.activeDocument.line}, Col ${state.activeDocument.column}" }
                        ?: "UTF-8 • Ready",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
