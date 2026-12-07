package com.tuneq.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.unit.dp
import kotlin.math.atan2
import kotlin.math.sqrt

/**
 * Poweramp-style knob.
 *
 * Interaction: place finger anywhere on/near the dial and ROTATE —
 * value changes by the angular delta (clockwise ↑, counter-clockwise ↓),
 * continuous across the bottom dead zone, no snapping.
 * Display angle is always derived from value (270° sweep, 0 = bottom-left).
 *
 * Sweep mapping (same as drawArc startAngle 135°):
 *   value 0.0 → pointer at 7:30  (canvas −135° from 12 o'clock… see pointerDeg)
 *   value 0.5 → 12:00
 *   value 1.0 → 4:30
 */
@Composable
fun Knob(
    label: String,
    value: Float,
    display: String,
    onValueChange: (Float) -> Unit,
    accent: Color = MaterialTheme.colorScheme.primary,
    modifier: Modifier = Modifier,
) {
    val v = value.coerceIn(0f, 1f)
    // pointer angle: 0 = top, positive = clockwise; range −135 … +135
    val pointerDeg = -135f + 270f * v

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Canvas(
            modifier = Modifier
                .size(96.dp)
                .pointerInput(v) {
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val deadR = minOf(size.width, size.height) * 0.18f

                    /** Angle in degrees from 12 o'clock, clockwise positive, clamped ±180. */
                    fun angleAt(pos: Offset): Float {
                        val dx = pos.x - cx
                        val dy = pos.y - cy
                        // atan2(x, -y): 0 at top, + clockwise
                        return Math.toDegrees(atan2(dx.toDouble(), (-dy).toDouble())).toFloat()
                    }

                    fun radiusAt(pos: Offset): Float {
                        val dx = pos.x - cx
                        val dy = pos.y - cy
                        return sqrt(dx * dx + dy * dy)
                    }

                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()

                        // Local running value so multi-turn rotation stays smooth
                        // even before the parent recomposes.
                        var cur = v
                        var prevAngle = angleAt(down.position)
                        val startedInDeadZone = radiusAt(down.position) < deadR

                        // Tap-to-set only if the press was clearly on the arc
                        if (!startedInDeadZone) {
                            val a = angleAt(down.position).coerceIn(-135f, 135f)
                            cur = (a + 135f) / 270f
                            onValueChange(cur)
                            prevAngle = angleAt(down.position)
                        }

                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.pressed } ?: break
                            if (!change.positionChanged()) continue

                            val pos = change.position
                            val r = radiusAt(pos)
                            // Ignore jitter near the center hub
                            if (r < deadR) continue

                            val ang = angleAt(pos)
                            var delta = ang - prevAngle
                            // shortest-path angular delta (−180 … +180)
                            while (delta > 180f) delta -= 360f
                            while (delta < -180f) delta += 360f
                            prevAngle = ang

                            // 270° of rotation = full scale
                            cur = (cur + delta / 270f).coerceIn(0f, 1f)
                            onValueChange(cur)
                            change.consume()
                        }
                    }
                },
        ) {
            val stroke = 7.dp.toPx()
            val inset = stroke / 2 + 3.dp.toPx()
            val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
            val topLeft = Offset(inset, inset)

            // track: SVG-style start 135° (7:30), sweep 270° clockwise to 4:30
            drawArc(
                color = Color(0xFF2C2C30),
                startAngle = 135f,
                sweepAngle = 270f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
            drawArc(
                color = accent,
                startAngle = 135f,
                sweepAngle = 270f * v,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )

            val cx = size.width / 2f
            val cy = size.height / 2f
            val bodyR = size.minDimension / 2f - 12.dp.toPx()
            drawCircle(Color(0xFF1A1A1D), radius = bodyR, center = Offset(cx, cy))
            drawCircle(
                Color(0xFF3A3A40),
                radius = bodyR,
                center = Offset(cx, cy),
                style = Stroke(width = 1.dp.toPx()),
            )

            // Pointer at EXACTLY the value angle.
            // drawArc canvas: 0° = 3 o'clock; our pointerDeg: 0 = 12 o'clock → +90
            val canvasDeg = pointerDeg + 90f
            val rad = Math.toRadians(canvasDeg.toDouble())
            val r0 = bodyR * 0.30f
            val r1 = bodyR * 0.82f
            drawLine(
                color = Color.White,
                start = Offset(
                    cx + (r0 * kotlin.math.cos(rad)).toFloat(),
                    cy + (r0 * kotlin.math.sin(rad)).toFloat(),
                ),
                end = Offset(
                    cx + (r1 * kotlin.math.cos(rad)).toFloat(),
                    cy + (r1 * kotlin.math.sin(rad)).toFloat(),
                ),
                strokeWidth = 3.5.dp.toPx(),
                cap = StrokeCap.Round,
            )
            drawCircle(Color.White.copy(alpha = 0.9f), radius = 3.dp.toPx(), center = Offset(cx, cy))
        }
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
        Text(
            display,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun LabeledSlider(
    label: String,
    valueText: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    range: ClosedFloatingPointRange<Float>,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.titleSmall)
            Text(valueText, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        }
        Spacer(Modifier.height(4.dp))
        Slider(value = value, onValueChange = onValueChange, valueRange = range)
    }
}
