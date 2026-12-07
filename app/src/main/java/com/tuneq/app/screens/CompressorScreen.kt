package com.tuneq.app.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.tuneq.app.R
import com.tuneq.app.TuneqViewModel
import com.tuneq.app.ui.components.LabeledSlider
import com.tuneq.app.ui.components.noRippleClickable
import com.tuneq.eq.CompressorConfig
import kotlin.math.ln
import kotlin.math.roundToInt

/**
 * Compressor tab — Poweramp-style option set as plain sliders:
 * Attack · Release · Ratio · Frequency · Threshold · Gain · Balance
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CompressorScreen(vm: TuneqViewModel, onOpenSettings: () -> Unit) {
    val config by vm.config.collectAsState()
    val c = config.compressor

    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("Compressor") },
            actions = {
                Box(
                    modifier = Modifier
                        .padding(horizontal = 8.dp)
                        .noRippleClickable { vm.setCompressor(CompressorConfig()) },
                ) {
                    Text("Reset", color = MaterialTheme.colorScheme.primary)
                }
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

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Enable compressor", style = MaterialTheme.typography.titleMedium)
                Switch(
                    checked = c.enabled,
                    onCheckedChange = { vm.setCompressor(c.copy(enabled = it)) },
                )
            }

            HorizontalDivider()

            LabeledSlider(
                label = "Attack",
                valueText = "%.1fms".format(c.attackMs),
                value = (c.attackMs - 0.5f) / (50f - 0.5f),
                onValueChange = { v -> vm.setCompressor(c.copy(attackMs = 0.5f + v * 49.5f)) },
                range = 0f..1f,
            )
            LabeledSlider(
                label = "Release",
                valueText = "%.1fms".format(c.releaseMs),
                value = (c.releaseMs - 5f) / (500f - 5f),
                onValueChange = { v -> vm.setCompressor(c.copy(releaseMs = 5f + v * 495f)) },
                range = 0f..1f,
            )
            LabeledSlider(
                label = "Ratio",
                valueText = "%.1f".format(c.ratio),
                value = (c.ratio - 1f) / (20f - 1f),
                onValueChange = { v -> vm.setCompressor(c.copy(ratio = 1f + v * 19f)) },
                range = 0f..1f,
            )
            LabeledSlider(
                label = "Frequency",
                valueText = "${c.frequencyHz}Hz",
                value = ((ln(c.frequencyHz.toDouble()) - ln(20.0)) /
                    (ln(20000.0) - ln(20.0))).toFloat(),
                onValueChange = { v ->
                    val hz = (20.0 * Math.exp(v * (ln(20000.0) - ln(20.0)))).roundToInt()
                    vm.setCompressor(c.copy(frequencyHz = hz.coerceIn(20, 20000)))
                },
                range = 0f..1f,
            )
            LabeledSlider(
                label = "Threshold",
                valueText = "%.1fdB".format(c.thresholdDb),
                value = (c.thresholdDb + 50f) / 50f,
                onValueChange = { v -> vm.setCompressor(c.copy(thresholdDb = -50f + v * 50f)) },
                range = 0f..1f,
            )
            LabeledSlider(
                label = "Gain",
                valueText = "%.1fdB".format(c.gainDb),
                value = c.gainDb / 35f,
                onValueChange = { v -> vm.setCompressor(c.copy(gainDb = v * 35f)) },
                range = 0f..1f,
            )

            HorizontalDivider()

            // Balance — L/R sit inside the track ends; Reset aligns with the label
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Balance", style = MaterialTheme.typography.titleSmall)
                    Box(
                        modifier = Modifier.noRippleClickable {
                            vm.setCompressor(c.copy(balance = 0f))
                        },
                    ) {
                        Text(
                            "Reset",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                Box(Modifier.fillMaxWidth()) {
                    Slider(
                        value = (c.balance + 1f) / 2f,
                        onValueChange = { v -> vm.setCompressor(c.copy(balance = v * 2f - 1f)) },
                        valueRange = 0f..1f,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .fillMaxWidth()
                            .padding(horizontal = 28.dp),
                    )
                    Text(
                        "L",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .padding(start = 4.dp),
                    )
                    Text(
                        "R",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = 4.dp),
                    )
                }
            }

            Text(
                text = "Compressor DSP applies on supported devices; controls persist with your session.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}
