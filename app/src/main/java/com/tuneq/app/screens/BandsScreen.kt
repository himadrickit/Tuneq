package com.tuneq.app.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.tuneq.app.R
import com.tuneq.app.TuneqViewModel
import com.tuneq.app.ui.components.EqCurve
import com.tuneq.app.ui.components.VerticalSliderFader
import com.tuneq.eq.BandCount
import com.tuneq.app.ui.components.noRippleClickable

/**
 * Bands tab: preamp + graphic EQ faders (movable) + Poweramp-style preset dropdown.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BandsScreen(vm: TuneqViewModel, onOpenSettings: () -> Unit) {
    val config by vm.config.collectAsState()
    val bandCount by vm.bandCount.collectAsState()
    val presets by vm.presets.collectAsState()
    var menuOpen by remember { mutableStateOf(false) }
    var presetQuery by remember { mutableStateOf("") }
    val currentName = presets.firstOrNull { it.id == config.presetId }?.name ?: "Custom"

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

        // Response curve
        EqCurve(
            state = config.eq,
            modifier = Modifier
                .fillMaxWidth()
                .height(90.dp)
                .padding(horizontal = 16.dp),
        )

        Spacer(Modifier.height(8.dp))

        // Fader strip: preamp + bands — horizontal scroll, each fader draggable
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(340.dp)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            // Preamp (left, labeled)
            VerticalSliderFader(
                label = "Pre",
                valueText = formatGain(config.eq.preampMb),
                value = config.eq.preampMb.toFloat(),
                onValueChange = { vm.setPreamp(it.toInt()) },
                enabled = config.eq.enabled,
                modifier = Modifier
                    .width(72.dp)
                    .fillMaxHeight(),
            )
            Box(
                Modifier
                    .width(1.dp)
                    .height(280.dp)
                    .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
            )
            config.eq.bands.forEachIndexed { i, band ->
                VerticalSliderFader(
                    label = formatHz(band.frequencyHz),
                    valueText = formatGain(band.gainMb),
                    value = band.gainMb.toFloat(),
                    onValueChange = { vm.setBandGain(i, it.toInt()) },
                    enabled = config.eq.enabled,
                    modifier = Modifier
                        .width(68.dp)
                        .fillMaxHeight(),
                )
            }
        }

        Spacer(Modifier.height(4.dp))

        // Band-count chips (small, secondary)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            BandCount.entries.forEach { bc ->
                Text(
                    text = "${bc.value}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (bandCount == bc) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .background(
                            if (bandCount == bc) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceVariant,
                            RoundedCornerShape(10.dp),
                        )
                        .noRippleClickable { vm.setBandCount(bc) }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
            Text(
                text = "Flat",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(10.dp))
                    .noRippleClickable { vm.flatten() }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }

        Spacer(Modifier.height(8.dp))
        HorizontalDivider(Modifier.padding(horizontal = 16.dp))

        // Preset dropdown — Poweramp-style: search + name + curve visual
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box {
                Row(
                    modifier = Modifier.noRippleClickable { menuOpen = true },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(currentName, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                    Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                }
                DropdownMenu(
                    expanded = menuOpen,
                    onDismissRequest = { menuOpen = false },
                    modifier = Modifier
                        .width(300.dp)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                ) {
                    // Search
                    androidx.compose.material3.OutlinedTextField(
                        value = presetQuery,
                        onValueChange = { presetQuery = it },
                        placeholder = { Text("Search presets") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                    )
                    HorizontalDivider(Modifier.padding(vertical = 4.dp))

                    val filtered = presets.filter {
                        presetQuery.isBlank() || it.name.contains(presetQuery, ignoreCase = true)
                    }
                    if (filtered.isEmpty()) {
                        Text(
                            text = "No matches",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }
                    filtered.forEach { p ->
                        val selected = config.presetId == p.id
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .noRippleClickable {
                                    vm.applyPreset(p)
                                    menuOpen = false
                                    presetQuery = ""
                                }
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = p.name,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (selected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurface,
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                if (selected) {
                                    Text(
                                        "✓",
                                        color = MaterialTheme.colorScheme.primary,
                                        style = MaterialTheme.typography.labelMedium,
                                    )
                                }
                            }
                            // Visual: mini response curve for this preset
                            EqCurve(
                                state = p.state,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(36.dp),
                            )
                        }
                    }
                    HorizontalDivider(Modifier.padding(vertical = 4.dp))
                    DropdownMenuItem(
                        text = { Text("Save current…", color = MaterialTheme.colorScheme.primary) },
                        onClick = {
                            menuOpen = false
                            presetQuery = ""
                            vm.saveCustomPreset("Custom ${presets.count { !it.builtin } + 1}")
                        },
                    )
                }
            }
            Text(
                text = if (config.eq.enabled) "EQ ON" else "EQ OFF",
                style = MaterialTheme.typography.labelSmall,
                color = if (config.eq.enabled) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), RoundedCornerShape(999.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }

        // Active preset chips (quick access, single row)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            presets.filter { it.builtin }.take(8).forEach { p ->
                val selected = config.presetId == p.id
                Text(
                    text = p.name,
                    style = MaterialTheme.typography.labelSmall,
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
    }
}

fun formatGain(mb: Int): String {
    val db = mb / 100.0
    return if (db > 0) "+%.1f".format(db) else "%.1f".format(db)
}

fun formatHz(hz: Int): String = when {
    hz >= 1000 -> {
        val k = hz / 1000.0
        if (hz % 1000 == 0) "${k.toInt()}k" else "%.1fk".format(k)
    }
    else -> "$hz"
}
