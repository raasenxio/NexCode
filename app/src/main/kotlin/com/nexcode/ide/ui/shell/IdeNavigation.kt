package com.nexcode.ide.ui.shell

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ViewSidebar
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.FolderCopy
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nexcode.ide.core.model.IdeSection
import com.nexcode.ide.core.ui.components.NexcodeHorizontalDivider
import com.nexcode.ide.core.ui.components.NexcodeVerticalDivider
import com.nexcode.ide.core.ui.theme.NexcodeTheme

private fun IdeSection.icon(): ImageVector = when (this) {
    IdeSection.WORKSPACE -> Icons.Outlined.FolderCopy
    IdeSection.EDITOR -> Icons.Outlined.Code
    IdeSection.TERMINAL -> Icons.Outlined.Terminal
    IdeSection.EXTENSIONS -> Icons.Outlined.Extension
    IdeSection.SETTINGS -> Icons.Outlined.Settings
}

@Composable
fun IdeBottomNavBar(
    activeSection: IdeSection,
    onSelectSection: (IdeSection) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NexcodeTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.backgroundSecondary),
    ) {
        NexcodeHorizontalDivider()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IdeSection.entries.forEach { section ->
                val selected = section == activeSection
                val tint by animateColorAsState(
                    targetValue = if (selected) colors.blueLuminous else colors.textSecondary,
                    label = "navTint",
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { onSelectSection(section) }
                        .padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = section.icon(),
                        contentDescription = section.title,
                        tint = tint,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = section.shortTitle,
                        style = MaterialTheme.typography.labelMedium,
                        color = tint,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
fun IdeActivityRail(
    activeSection: IdeSection,
    isSideExplorerOpen: Boolean,
    onSelectSection: (IdeSection) -> Unit,
    onToggleSideExplorer: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NexcodeTheme.colors
    Row(
        modifier = modifier
            .fillMaxHeight()
            .background(colors.backgroundSecondary),
    ) {
        Column(
            modifier = Modifier
                .width(54.dp)
                .fillMaxHeight()
                .padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                IdeSection.entries.forEach { section ->
                    val selected = section == activeSection
                    val tint by animateColorAsState(
                        targetValue = if (selected) colors.blueLuminous else colors.textSecondary,
                        label = "railTint",
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .clickable { onSelectSection(section) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .height(26.dp)
                                .background(
                                    if (selected) colors.bluePrimary else colors.backgroundSecondary,
                                ),
                        )
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = section.icon(),
                                contentDescription = section.title,
                                tint = tint,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }
            }

            IconButton(
                onClick = onToggleSideExplorer,
                modifier = Modifier.size(40.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ViewSidebar,
                    contentDescription = "Toggle Side Explorer",
                    tint = if (isSideExplorerOpen) colors.blueLuminous else colors.textSecondary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        NexcodeVerticalDivider()
    }
}
