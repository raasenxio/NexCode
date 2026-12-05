package com.nexcode.ide.core.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nexcode.ide.core.ui.theme.NexcodeTheme

/**
 * Original NEXCODE geometric monogram:
 * A clean hexagonal/framed code prism representing `<N/>` in NEXCODE Blue.
 */
@Composable
fun NexcodeLogo(
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
) {
    val colors = NexcodeTheme.colors
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val strokeWidth = w * 0.11f

        drawRoundRect(
            color = colors.surfaceElevated,
            topLeft = Offset.Zero,
            size = Size(w, h),
            cornerRadius = CornerRadius(w * 0.24f, w * 0.24f),
        )
        drawRoundRect(
            color = colors.border,
            topLeft = Offset(0.5f, 0.5f),
            size = Size(w - 1f, h - 1f),
            cornerRadius = CornerRadius(w * 0.24f, w * 0.24f),
            style = Stroke(width = 1.dp.toPx()),
        )

        val nPath = Path().apply {
            moveTo(w * 0.28f, h * 0.74f)
            lineTo(w * 0.28f, h * 0.26f)
            lineTo(w * 0.72f, h * 0.74f)
            lineTo(w * 0.72f, h * 0.26f)
        }
        drawPath(
            path = nPath,
            brush = Brush.linearGradient(
                colors = listOf(colors.blueLuminous, colors.bluePrimary),
                start = Offset(0f, 0f),
                end = Offset(w, h),
            ),
            style = Stroke(
                width = strokeWidth,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            ),
        )

        drawCircle(
            color = colors.blueLuminous,
            radius = strokeWidth * 0.55f,
            center = Offset(w * 0.72f, h * 0.26f),
        )
    }
}
