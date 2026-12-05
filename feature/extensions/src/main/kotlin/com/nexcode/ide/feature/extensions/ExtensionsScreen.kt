package com.nexcode.ide.feature.extensions

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Extension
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
import com.nexcode.ide.core.ui.theme.NexcodeTheme

@Composable
fun ExtensionsScreen(
    modifier: Modifier = Modifier,
    viewModel: ExtensionsViewModel = viewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = NexcodeTheme.colors

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.backgroundPrimary),
    ) {
        NexcodeSectionHeader(
            title = "EXTENSIONS",
            subtitle = "${state.installedCount} installed modules",
            icon = Icons.Outlined.Extension,
            trailing = {
                NexcodeTag(label = "PHASE 7 REGISTRY")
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
                        text = "Verified Local Extension Architecture",
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.textPrimary,
                    )
                    Text(
                        text = "NEXCODE will never display a simulated marketplace. Extensions installed in Phase 7 require compatibility verification, explicit permission declarations, and offline state management.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                    )
                }
            }

            items(state.supportedDomains, key = { it.id }) { domain ->
                NexcodePanelCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = domain.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.blueSoft,
                    )
                    Text(
                        text = domain.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                    )
                }
            }
        }
    }
}
