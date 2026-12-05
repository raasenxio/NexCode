package com.nexcode.ide.feature.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nexcode.ide.core.ui.components.NexcodeHorizontalDivider
import com.nexcode.ide.core.ui.components.NexcodePanelCard
import com.nexcode.ide.core.ui.components.NexcodeSectionHeader
import com.nexcode.ide.core.ui.components.NexcodeTag
import com.nexcode.ide.core.ui.theme.NexcodeTheme

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    modifier: Modifier = Modifier,
    isDarkTheme: Boolean = true,
    onDarkThemeChanged: (Boolean) -> Unit = {},
    viewModel: SettingsViewModel = viewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = NexcodeTheme.colors

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.backgroundPrimary),
    ) {
        NexcodeSectionHeader(
            title = "SETTINGS",
            subtitle = state.selectedCategory.title,
            icon = Icons.Outlined.Settings,
            trailing = {
                NexcodeTag(label = "v${state.versionName}")
            },
        )
        NexcodeHorizontalDivider()

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SettingsCategory.entries.forEach { category ->
                        val selected = category == state.selectedCategory
                        Surface(
                            color = if (selected) colors.bluePrimary else colors.panel,
                            shape = RoundedCornerShape(6.dp),
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (selected) colors.blueLuminous else colors.border,
                            ),
                            modifier = Modifier.clickable { viewModel.selectCategory(category) },
                        ) {
                            Text(
                                text = category.title,
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.textPrimary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            )
                        }
                    }
                }
            }

            item {
                when (state.selectedCategory) {
                    SettingsCategory.APPEARANCE -> {
                        NexcodePanelCard(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "Appearance",
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.textPrimary,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "NEXCODE Blue Dark Theme",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.textPrimary,
                                    )
                                    Text(
                                        text = "Switch between NEXCODE Blue dark palette and light mode.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary,
                                    )
                                }
                                Switch(
                                    checked = isDarkTheme,
                                    onCheckedChange = {
                                        viewModel.setDarkTheme(it)
                                        onDarkThemeChanged(it)
                                    },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = colors.textPrimary,
                                        checkedTrackColor = colors.bluePrimary,
                                    ),
                                )
                            }
                        }
                    }

                    SettingsCategory.GENERAL -> {
                        NexcodePanelCard(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "Application Metadata",
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.textPrimary,
                            )
                            SettingInfoRow("Name", state.appName)
                            SettingInfoRow("Package", state.packageName)
                            SettingInfoRow("Version", state.versionName)
                            SettingInfoRow("Minimum SDK", "Android 8.0 (API ${state.minSdk})")
                        }
                    }

                    else -> {
                        NexcodePanelCard(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = state.selectedCategory.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.textPrimary,
                            )
                            Text(
                                text = state.selectedCategory.summary,
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textSecondary,
                            )
                            Text(
                                text = "DataStore-backed preference controls for this category connect alongside its corresponding feature module.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.muted,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingInfoRow(
    label: String,
    value: String,
) {
    val colors = NexcodeTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textPrimary,
        )
    }
}
