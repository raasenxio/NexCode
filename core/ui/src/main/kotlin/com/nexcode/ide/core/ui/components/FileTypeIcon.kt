package com.nexcode.ide.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Css
import androidx.compose.material.icons.outlined.DataObject
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Html
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Javascript
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nexcode.ide.core.model.WorkspaceFileType
import com.nexcode.ide.core.ui.theme.NexcodeTheme

data class FileVisualSpec(
    val icon: ImageVector,
    val tint: Color,
    val shortBadge: String,
)

@Composable
fun rememberFileVisualSpec(
    fileType: WorkspaceFileType,
    isExpandedFolder: Boolean = false,
): FileVisualSpec {
    val colors = NexcodeTheme.colors
    return when (fileType) {
        WorkspaceFileType.FOLDER -> FileVisualSpec(
            icon = if (isExpandedFolder) Icons.Outlined.FolderOpen else Icons.Outlined.Folder,
            tint = colors.blueLuminous,
            shortBadge = "DIR",
        )
        WorkspaceFileType.HTML -> FileVisualSpec(
            icon = Icons.Outlined.Html,
            tint = Color(0xFFE37933),
            shortBadge = "HTML",
        )
        WorkspaceFileType.CSS -> FileVisualSpec(
            icon = Icons.Outlined.Css,
            tint = Color(0xFF42A5F5),
            shortBadge = "CSS",
        )
        WorkspaceFileType.JAVASCRIPT -> FileVisualSpec(
            icon = Icons.Outlined.Javascript,
            tint = Color(0xFFF0DB4F),
            shortBadge = "JS",
        )
        WorkspaceFileType.TYPESCRIPT -> FileVisualSpec(
            icon = Icons.Outlined.Code,
            tint = Color(0xFF3178C6),
            shortBadge = "TS",
        )
        WorkspaceFileType.PYTHON -> FileVisualSpec(
            icon = Icons.Outlined.Terminal,
            tint = Color(0xFF4B8BBE),
            shortBadge = "PY",
        )
        WorkspaceFileType.JAVA -> FileVisualSpec(
            icon = Icons.Outlined.Code,
            tint = Color(0xFFEA8C55),
            shortBadge = "JAVA",
        )
        WorkspaceFileType.KOTLIN -> FileVisualSpec(
            icon = Icons.Outlined.Code,
            tint = Color(0xFF9E7BFF),
            shortBadge = "KT",
        )
        WorkspaceFileType.C -> FileVisualSpec(
            icon = Icons.Outlined.Memory,
            tint = Color(0xFF649AD2),
            shortBadge = "C",
        )
        WorkspaceFileType.CPP -> FileVisualSpec(
            icon = Icons.Outlined.Memory,
            tint = Color(0xFF4E8EE0),
            shortBadge = "C++",
        )
        WorkspaceFileType.JSON -> FileVisualSpec(
            icon = Icons.Outlined.DataObject,
            tint = Color(0xFFD9B44A),
            shortBadge = "JSON",
        )
        WorkspaceFileType.XML -> FileVisualSpec(
            icon = Icons.Outlined.Code,
            tint = Color(0xFF66BB6A),
            shortBadge = "XML",
        )
        WorkspaceFileType.MARKDOWN -> FileVisualSpec(
            icon = Icons.Outlined.Description,
            tint = Color(0xFF82AAFF),
            shortBadge = "MD",
        )
        WorkspaceFileType.SQL -> FileVisualSpec(
            icon = Icons.Outlined.Storage,
            tint = Color(0xFF56C2C7),
            shortBadge = "SQL",
        )
        WorkspaceFileType.YAML -> FileVisualSpec(
            icon = Icons.Outlined.Tune,
            tint = Color(0xFFCB6D51),
            shortBadge = "YML",
        )
        WorkspaceFileType.IMAGE -> FileVisualSpec(
            icon = Icons.Outlined.Image,
            tint = Color(0xFFAB7DF8),
            shortBadge = "IMG",
        )
        WorkspaceFileType.CONFIG -> FileVisualSpec(
            icon = Icons.Outlined.Settings,
            tint = colors.textSecondary,
            shortBadge = "CFG",
        )
        WorkspaceFileType.TEXT -> FileVisualSpec(
            icon = Icons.AutoMirrored.Outlined.InsertDriveFile,
            tint = colors.textSecondary,
            shortBadge = "TXT",
        )
        WorkspaceFileType.BINARY -> FileVisualSpec(
            icon = Icons.AutoMirrored.Outlined.InsertDriveFile,
            tint = colors.muted,
            shortBadge = "BIN",
        )
    }
}

@Composable
fun FileTypeIcon(
    fileType: WorkspaceFileType,
    modifier: Modifier = Modifier,
    isExpandedFolder: Boolean = false,
    size: Dp = 18.dp,
) {
    val spec = rememberFileVisualSpec(fileType = fileType, isExpandedFolder = isExpandedFolder)
    Icon(
        imageVector = spec.icon,
        contentDescription = spec.shortBadge,
        tint = spec.tint,
        modifier = modifier.size(size),
    )
}

@Composable
fun FileTypeBadge(
    fileType: WorkspaceFileType,
    modifier: Modifier = Modifier,
) {
    val spec = rememberFileVisualSpec(fileType = fileType)
    Box(
        modifier = modifier
            .background(
                color = spec.tint.copy(alpha = 0.14f),
                shape = RoundedCornerShape(3.dp),
            )
            .padding(horizontal = 5.dp, vertical = 1.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = spec.shortBadge,
            color = spec.tint,
            fontSize = 9.sp,
            lineHeight = 11.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.SemiBold,
        )
    }
}
