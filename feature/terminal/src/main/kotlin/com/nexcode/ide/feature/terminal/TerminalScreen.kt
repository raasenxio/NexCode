package com.nexcode.ide.feature.terminal

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nexcode.ide.core.ui.components.NexcodeHorizontalDivider
import com.nexcode.ide.core.ui.components.NexcodePanelCard
import com.nexcode.ide.core.ui.components.NexcodeSectionHeader
import com.nexcode.ide.core.ui.components.NexcodeTag
import com.nexcode.ide.core.ui.theme.NexcodeCodeTypography
import com.nexcode.ide.core.ui.theme.NexcodeTheme

@Composable
fun TerminalScreen(
    modifier: Modifier = Modifier,
    viewModel: TerminalViewModel = viewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = NexcodeTheme.colors

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.backgroundPrimary),
    ) {
        NexcodeSectionHeader(
            title = "TERMINAL",
            subtitle = "Android sandbox environment",
            icon = Icons.Outlined.Terminal,
            trailing = {
                NexcodeTag(label = "PHASE 6 RUNTIME")
            },
        )
        NexcodeHorizontalDivider()

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                NexcodePanelCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Detected Device Environment",
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.textPrimary,
                    )
                    EnvironmentRow(label = "WORKDIR", value = state.workingDirectory)
                    EnvironmentRow(label = "ANDROID", value = "${state.androidVersion} (API ${state.apiLevel})")
                    EnvironmentRow(label = "ABI", value = state.primaryAbi)
                    EnvironmentRow(label = "SESSION", value = if (state.sessionActive) "Active" else "Standby (Phase 6)")
                }
            }

            item {
                NexcodePanelCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Android Execution Boundaries",
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.textPrimary,
                    )
                    Text(
                        text = "NEXCODE respects Android process isolation and SELinux boundaries. Real sandboxed command execution, history, and session management will be connected in Phase 6 without simulating unsupported root/Linux calls.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                    )
                }
            }
        }
    }
}

@Composable
private fun EnvironmentRow(
    label: String,
    value: String,
) {
    val colors = NexcodeTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = label,
            style = NexcodeCodeTypography.TerminalDefault,
            color = colors.blueSoft,
        )
        Text(
            text = value,
            style = NexcodeCodeTypography.TerminalDefault,
            color = colors.textPrimary,
        )
    }
}
