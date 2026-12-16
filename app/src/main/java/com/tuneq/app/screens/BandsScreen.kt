package com.tuneq.app.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
 * Bands tab: preamp + graphic EQ faders + preset picker sheet
 * (Poweramp-style: full-width panel slides up from the bottom, scrollable).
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
    val listState = rememberLazyListState()

    Box(Modifier.fillMaxSize()) {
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

            // Preset trigger row — opens bottom-up sheet
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.noRippleClickable {
                        presetQuery = ""
                        menuOpen = true
                    },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        currentName,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Icon(
                        Icons.Default.ArrowDropDown,
                        contentDescription = "Choose preset",
                        tint = MaterialTheme.colorScheme.primary,
                    )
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

        // ── Preset picker: slides up from bottom (Poweramp-style) ─────────
        AnimatedVisibility(
            visible = menuOpen,
            enter = fadeIn(tween(180)) + slideInVertically(
                animationSpec = tween(280),
                initialOffsetY = { full -> full },
            ),
            exit = fadeOut(tween(140)) + slideOutVertically(
                animationSpec = tween(220),
                targetOffsetY = { full -> full },
            ),
            modifier = Modifier.fillMaxSize(),
        ) {
            // Scrim — tap outside to dismiss
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.45f))
                    .noRippleClickable {
                        menuOpen = false
                        presetQuery = ""
                    },
            ) {
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .fillMaxHeight(0.75f)
                        .navigationBarsPadding()
                        .background(
                            MaterialTheme.colorScheme.surfaceContainerHigh,
                            RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                        )
                        // Consume clicks so scrim doesn't dismiss when tapping the sheet
                        .noRippleClickable { }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    // Drag handle
                    Box(
                        Modifier
                            .align(Alignment.CenterHorizontally)
                            .width(40.dp)
                            .height(4.dp)
                            .background(
                                MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                                RoundedCornerShape(999.dp),
                            ),
                    )
                    Spacer(Modifier.height(12.dp))

                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "Presets",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .background(
                                    MaterialTheme.colorScheme.surfaceVariant,
                                    RoundedCornerShape(999.dp),
                                )
                                .noRippleClickable {
                                    menuOpen = false
                                    presetQuery = ""
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = "Close",
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    OutlinedTextField(
                        value = presetQuery,
                        onValueChange = { presetQuery = it },
                        placeholder = { Text("Search presets") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Spacer(Modifier.height(8.dp))

                    val filtered = presets.filter {
                        presetQuery.isBlank() || it.name.contains(presetQuery, ignoreCase = true)
                    }

                    if (filtered.isEmpty()) {
                        Text(
                            text = "No matches",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 12.dp),
                        )
                    } else {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            items(filtered, key = { it.id }) { p ->
                                val selected = config.presetId == p.id
                                Column(
                                    Modifier
                                        .fillMaxWidth()
                                        .background(
                                            if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                            else Color.Transparent,
                                            RoundedCornerShape(16.dp),
                                        )
                                        .noRippleClickable {
                                            vm.applyPreset(p)
                                            menuOpen = false
                                            presetQuery = ""
                                        }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                ) {
                                    Row(
                                        Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = p.name,
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                            color = if (selected) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.onSurface,
                                            style = MaterialTheme.typography.bodyLarge,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Text(
                                            text = "${p.state.bandCount.value} band",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        if (selected) {
                                            Spacer(Modifier.width(8.dp))
                                            Text(
                                                "✓",
                                                color = MaterialTheme.colorScheme.primary,
                                                style = MaterialTheme.typography.labelMedium,
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    EqCurve(
                                        state = p.state,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(40.dp),
                                    )
                                }
                            }

                            item { Spacer(Modifier.height(4.dp)) }
                            item {
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .background(
                                            MaterialTheme.colorScheme.primaryContainer,
                                            RoundedCornerShape(16.dp),
                                        )
                                        .noRippleClickable {
                                            menuOpen = false
                                            presetQuery = ""
                                            vm.saveCustomPreset(
                                                "Custom ${presets.count { !it.builtin } + 1}",
                                            )
                                        }
                                        .padding(horizontal = 16.dp, vertical = 14.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        "Save current as preset",
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        fontWeight = FontWeight.SemiBold,
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                }
                            }
                            item { Spacer(Modifier.height(8.dp)) }
                        }
                    }
                }
            }
        }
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
