package com.tuneq.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.tuneq.eq.CurveMath
import com.tuneq.eq.EqBand
import com.tuneq.eq.EqState

private const val GAIN_MIN = -1500f
private const val GAIN_MAX = 1500f

/**
 * Large vertical fader: wide track, big thumb node, dB + Hz labels.
 * Custom Canvas gestures consume the down-event immediately so the
 * parent verticalScroll cannot steal the drag (faders stay movable).
 */
@Composable
fun VerticalSliderFader(
    label: String,
    valueText: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    accent: Color = MaterialTheme.colorScheme.primary,
) {
    val v = value.coerceIn(GAIN_MIN, GAIN_MAX)
    val frac = ((v - GAIN_MIN) / (GAIN_MAX - GAIN_MIN)).coerceIn(0f, 1f)
    // Capture theme OUTSIDE Canvas (DrawScope is not composable)
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val outlineColor = MaterialTheme.colorScheme.outline

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = valueText,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
            color = if (v != 0f) accent else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            textAlign = TextAlign.Center,
        )
        Canvas(
            modifier = Modifier
                .weight(1f, fill = true)
                .fillMaxWidth()
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    fun setFromY(y: Float) {
                        val f = 1f - (y / size.height).coerceIn(0f, 1f)
                        onValueChange(GAIN_MIN + f * (GAIN_MAX - GAIN_MIN))
                    }
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume() // claim before parent scroll
                        setFromY(down.position.y)
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.pressed } ?: break
                            if (change.positionChanged()) {
                                setFromY(change.position.y)
                                change.consume()
                            }
                        }
                    }
                },
        ) {
            val w = size.width
            val h = size.height
            val trackW = (w * 0.42f).coerceAtLeast(14.dp.toPx())
            val trackX = (w - trackW) / 2f
            val thumbR = (w * 0.30f).coerceAtLeast(14.dp.toPx())
            val zeroY = h * (1f - ((0f - GAIN_MIN) / (GAIN_MAX - GAIN_MIN)))
            val curY = h * (1f - frac)

            // track
            drawRoundRect(
                color = trackColor,
                topLeft = Offset(trackX, 0f),
                size = Size(trackW, h),
                cornerRadius = CornerRadius(trackW / 2f),
            )
            // active fill zero→current
            val top = minOf(zeroY, curY)
            val bottom = maxOf(zeroY, curY)
            if (bottom - top > 2f) {
                drawRoundRect(
                    color = accent.copy(alpha = 0.9f),
                    topLeft = Offset(trackX, top),
                    size = Size(trackW, bottom - top),
                    cornerRadius = CornerRadius(trackW / 2f),
                )
            }
            // zero tick
            drawLine(
                color = outlineColor,
                start = Offset(w * 0.06f, zeroY),
                end = Offset(w * 0.94f, zeroY),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round,
            )
            // large thumb node
            val cx = w / 2f
            drawCircle(color = accent, radius = thumbR, center = Offset(cx, curY))
            drawCircle(color = Color.White, radius = thumbR * 0.38f, center = Offset(cx, curY))
            // subtle ring
            drawCircle(
                color = Color.White.copy(alpha = 0.35f),
                radius = thumbR,
                center = Offset(cx, curY),
                style = Stroke(width = 2.dp.toPx()),
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            textAlign = TextAlign.Center,
        )
    }
}

/** Legacy wrapper. */
@Composable
fun VerticalBandSlider(
    band: EqBand,
    enabled: Boolean,
    onGain: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    VerticalSliderFader(
        label = formatHzLocal(band.frequencyHz),
        valueText = formatGainLocal(band.gainMb),
        value = band.gainMb.toFloat(),
        onValueChange = { onGain(it.toInt()) },
        enabled = enabled,
        modifier = modifier,
    )
}

private fun formatGainLocal(mb: Int): String {
    val db = mb / 100.0
    return if (db > 0) "+%.1f".format(db) else "%.1f".format(db)
}

private fun formatHzLocal(hz: Int): String = when {
    hz >= 1000 -> "${hz / 1000}k"
    else -> "$hz"
}

/** Smooth log-frequency curve preview with per-band nodes. */
@Composable
fun EqCurve(
    state: EqState,
    modifier: Modifier = Modifier,
) {
    val primary = MaterialTheme.colorScheme.primary
    val outline = MaterialTheme.colorScheme.outline
    val grid = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val mid = h / 2f
        drawLine(grid, Offset(0f, h * 0.15f), Offset(w, h * 0.15f), strokeWidth = 1f)
        drawLine(outline, Offset(0f, mid), Offset(w, mid), strokeWidth = 1.5f)
        drawLine(grid, Offset(0f, h * 0.85f), Offset(w, h * 0.85f), strokeWidth = 1f)
        if (state.bands.isNotEmpty()) {
            val path = androidx.compose.ui.graphics.Path()
            val steps = 64
            val minF = 20.0
            val maxF = 20000.0
            for (i in 0..steps) {
                val t = i / steps.toDouble()
                val freq = minF * Math.pow(maxF / minF, t)
                val gainMb = CurveMath.gainAt(state.bands, freq) + state.preampMb
                val norm = (gainMb / 1500.0).coerceIn(-1.0, 1.0)
                val x = (t * w).toFloat()
                val y = (mid - norm * (h * 0.40)).toFloat()
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, color = primary, style = Stroke(width = 4f, cap = StrokeCap.Round))
            state.bands.forEach { b ->
                val t = (kotlin.math.ln(b.frequencyHz.toDouble()) - kotlin.math.ln(minF)) /
                    (kotlin.math.ln(maxF) - kotlin.math.ln(minF))
                val x = (t * w).toFloat()
                val norm = ((b.gainMb + state.preampMb) / 1500.0).coerceIn(-1.0, 1.0)
                val y = (mid - norm * (h * 0.40)).toFloat()
                drawCircle(color = primary, radius = 6f, center = Offset(x, y))
                drawCircle(color = Color.White, radius = 3f, center = Offset(x, y))
            }
        }
    }
}
