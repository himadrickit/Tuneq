package com.tuneq.app.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.tuneq.app.R
import com.tuneq.app.TuneqViewModel
import com.tuneq.app.ui.components.EqCurve
import com.tuneq.audio.VisualizerSource
import kotlinx.coroutines.delay
import com.tuneq.app.ui.components.noRippleClickable

/**
 * Tone tab:
 *  1) visualizer + response curve as ONE element
 *  2) quick presets below
 *  3) Bass / Treble knobs with Limit on the side (Poweramp layout)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ToneScreen(vm: TuneqViewModel, onOpenSettings: () -> Unit) {
    val config by vm.config.collectAsState()
    val presets by vm.presets.collectAsState()
    val context = LocalContext.current

    var spectrum by remember { mutableStateOf(FloatArray(40)) }
    var live by remember { mutableStateOf(false) }
    var permGranted by remember {
        mutableStateOf(
            android.content.pm.PackageManager.PERMISSION_GRANTED ==
                androidx.core.content.ContextCompat.checkSelfPermission(
                    context, android.Manifest.permission.RECORD_AUDIO,
                ),
        )
    }
    val permLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
    ) { ok -> permGranted = ok }

    // Opt-in notification permission (Tone card) — never auto-prompted.
    // On grant: card clears itself and the notification posts immediately.
    var notifBannerDismissed by remember { mutableStateOf(false) }
    var notifGranted by remember {
        mutableStateOf(
            android.os.Build.VERSION.SDK_INT < 33 ||
                androidx.core.content.ContextCompat.checkSelfPermission(
                    context,
                    android.Manifest.permission.POST_NOTIFICATIONS,
                ) == android.content.pm.PackageManager.PERMISSION_GRANTED,
        )
    }
    val notifPermLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
    ) { ok ->
        if (ok) {
            notifGranted = true
            // Smooth: show the keep-alive notification right away
            runCatching {
                com.tuneq.app.service.EqForegroundService.start(context)
                com.tuneq.app.service.EqForegroundService.refresh(context)
            }
        }
    }

    LaunchedEffect(permGranted) {
        if (!permGranted) return@LaunchedEffect
        val src = VisualizerSource(context = context)
        // ALWAYS release the native Visualizer when this tab leaves composition —
        // leaking one per visit eventually crashes the process.
        try {
            var tries = 0
            while (tries < 4 && !src.available) {
                src.start()
                if (!src.available) {
                    tries++
                    delay(350)
                }
            }
            live = src.available
            while (true) {
                if (src.available) spectrum = src.snapshot() ?: spectrum
                delay(if (src.available) 33L else 300L)
            }
        } finally {
            src.stop()
            live = false
        }
    }

    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(stringResource(R.string.app_name)) },
            actions = {
                Box(
                    modifier = Modifier
                        .padding(8.dp)
                        .noRippleClickable(onOpenSettings),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Default.Settings, contentDescription = stringResource(R.string.settings))
                }
            },
        )

        // ── 1) Visualizer + preset/response viewer — one element ──
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .background(
                    MaterialTheme.colorScheme.surfaceContainerLow,
                    RoundedCornerShape(20.dp),
                )
                .height(200.dp),
        ) {
            SpectrumBars(
                values = spectrum,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(12.dp),
            )
            // response curve overlaid
            EqCurve(
                state = config.eq,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(12.dp),
            )
            Text(
                text = presets.firstOrNull { it.id == config.presetId }?.name ?: "Flat",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp),
            )
            if (!permGranted) {
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(999.dp))
                        .noRippleClickable { permLauncher.launch(android.Manifest.permission.RECORD_AUDIO) }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                ) {
                    Text("Enable live spectrum", color = MaterialTheme.colorScheme.primary)
                }
            } else if (!live) {
                Text(
                    text = if (permGranted) "Visualizer unavailable" else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.Center),
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        // ── 2) Quick presets ──
        Text(
            text = "Quick presets",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            presets.forEach { p ->
                val selected = config.presetId == p.id
                Text(
                    text = p.name,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .background(
                            if (selected) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceVariant,
                            RoundedCornerShape(999.dp),
                        )
                        .noRippleClickable { vm.applyPreset(p) }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }
        }

        Spacer(Modifier.height(16.dp))

        // ── 3) Bass · Treble knobs with Limit on the side ──
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LimitButton(
                enabled = config.extras.limiter,
                onClick = { vm.setLimiter(!config.extras.limiter) },
                modifier = Modifier.width(72.dp),
            )
            Spacer(Modifier.width(4.dp))
            KnobBox(
                label = "Bass",
                value = config.extras.bassBoost / 100f,
                display = "${config.extras.bassBoost}%",
                onChange = { vm.setBass((it * 100).toInt()) },
                accent = Color(0xFF34C759),
                modifier = Modifier.weight(1f),
            )
            KnobBox(
                label = "Treble",
                value = config.extras.treble / 100f,
                display = "${config.extras.treble}%",
                onChange = { vm.setTreble((it * 100).toInt()) },
                accent = Color(0xFF0A84FF),
                modifier = Modifier.weight(1f),
            )
        }

        Spacer(Modifier.height(8.dp))

        // Loudness + virtualizer as slim sliders under knobs
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MiniSlider(
                label = "Loudness",
                value = config.extras.loudness,
                onChange = vm::setLoudness,
            )
            MiniSlider(
                label = "Virtualizer",
                value = config.extras.virtualizer,
                onChange = vm::setVirtualizer,
            )
        }

        // Free space → push optional background card to the bottom
        Spacer(Modifier.weight(1f))

        if (!notifGranted && !notifBannerDismissed) {
            BackgroundNotifCard(
                onEnable = {
                    notifPermLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                },
                onDismiss = { notifBannerDismissed = true },
            )
        }

        Spacer(Modifier.height(14.dp))
    }
}

/**
 * Modern inline card in the Tone free-space — opt-in only, no system popup.
 * Lets people enable background/preset notifications when they choose.
 */
@Composable
private fun BackgroundNotifCard(
    onEnable: () -> Unit,
    onDismiss: () -> Unit,
) {
    val surface = MaterialTheme.colorScheme.surfaceContainerHigh
    val primary = MaterialTheme.colorScheme.primary
    val primaryContainer = MaterialTheme.colorScheme.primaryContainer
    val onPrimaryContainer = MaterialTheme.colorScheme.onPrimaryContainer
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .background(surface, RoundedCornerShape(22.dp))
            .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = "Background presets",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = onSurface,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = "A silent notification keeps EQ alive & lets you switch presets when the app is closed",
                style = MaterialTheme.typography.bodySmall,
                color = onSurfaceVariant,
            )
        }
        // Enable pill
        Box(
            modifier = Modifier
                .background(primaryContainer, RoundedCornerShape(999.dp))
                .noRippleClickable(onEnable)
                .padding(horizontal = 14.dp, vertical = 8.dp),
        ) {
            Text("Enable", style = MaterialTheme.typography.labelMedium, color = primary)
        }
        // Dismiss
        Box(
            modifier = Modifier
                .padding(4.dp)
                .noRippleClickable(onDismiss),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "✕",
                style = MaterialTheme.typography.labelLarge,
                color = onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun KnobBox(
    label: String,
    value: Float,
    display: String,
    onChange: (Float) -> Unit,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    com.tuneq.app.ui.components.LabeledSlider(
        label = label,
        valueText = display,
        value = value,
        onValueChange = onChange,
        range = 0f..1f,
        modifier = modifier,
    )
}

@Composable
private fun LimitButton(enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .width(64.dp)
                .height(64.dp)
                .background(
                    if (enabled) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceVariant,
                    RoundedCornerShape(18.dp),
                )
                .noRippleClickable(onClick),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "Limit",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = if (enabled) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            text = if (enabled) "ON" else "OFF",
            style = MaterialTheme.typography.labelSmall,
            color = if (enabled) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun MiniSlider(label: String, value: Int, onChange: (Int) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.width(88.dp),
        )
        Slider(
            value = value.toFloat(),
            onValueChange = { onChange(it.toInt()) },
            valueRange = 0f..100f,
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary,
            ),
            modifier = Modifier.weight(1f),
        )
        Text(
            text = "$value%",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(40.dp),
        )
    }
}

@Composable
private fun SpectrumBars(values: FloatArray, modifier: Modifier = Modifier) {
    val primary = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
    val secondary = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f)
    Canvas(modifier) {
        val n = values.size.coerceAtLeast(1)
        val gap = 3f
        val barW = (size.width - gap * (n - 1)) / n
        values.forEachIndexed { i, v ->
            val bh = (v.coerceIn(0f, 1f)) * size.height
            val x = i * (barW + gap)
            drawLine(
                color = if (i % 2 == 0) primary else secondary,
                start = Offset(x + barW / 2, size.height),
                end = Offset(x + barW / 2, size.height - bh),
                strokeWidth = barW,
                cap = StrokeCap.Round,
            )
        }
    }
}
