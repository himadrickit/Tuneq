package com.tuneq.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Power symbol drawn locally — avoids material-icons-extended dependency.
 */
@Composable
fun PowerIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 28.dp,
) {
    Canvas(modifier.size(size)) {
        val stroke = this.size.minDimension * 0.10f
        val r = this.size.minDimension * 0.38f
        val c = Offset(this.size.width / 2f, this.size.height / 2f)
        // Arc gap at top (270°)
        drawArc(
            color = tint,
            startAngle = -60f,
            sweepAngle = 300f,
            useCenter = false,
            topLeft = Offset(c.x - r, c.y - r),
            size = androidx.compose.ui.geometry.Size(r * 2, r * 2),
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )
        // Vertical stem
        drawLine(
            color = tint,
            start = Offset(c.x, c.y - r - stroke * 0.2f),
            end = Offset(c.x, c.y - r * 0.15f),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
    }
}
