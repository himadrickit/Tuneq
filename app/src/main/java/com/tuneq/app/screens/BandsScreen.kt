package com.tuneq.app.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.tuneq.app.R
import com.tuneq.app.TuneqViewModel
import com.tuneq.app.ui.components.EqCurve
import com.tuneq.app.ui.components.VerticalSliderFader
import com.tuneq.eq.BandCount
import com.tuneq.eq.Preset
import com.tuneq.app.ui.components.noRippleClickable

/**
 * Bands tab: preamp + graphic EQ faders + full-screen preset sheet
 * (Rappi-style: covers the app, drag the header down to dismiss).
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

    // Save-with-name dialog (non-null = open, holds default name)
    var saveNameDraft by remember { mutableStateOf<String?>(null) }
    // Rename dialog (non-null = open)
    var renameTarget by remember { mutableStateOf<Preset?>(null) }
    var renameDraft by remember { mutableStateOf("") }

    fun closeSheet() {
        menuOpen = false
        presetQuery = ""
    }

    fun openSheet() {
        presetQuery = ""
        menuOpen = true
    }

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

            EqCurve(
                state = config.eq,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(90.dp)
                    .padding(horizontal = 16.dp),
            )

            Spacer(Modifier.height(8.dp))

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

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.noRippleClickable { openSheet() },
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

        // ── Preset sheet: nearly full-screen; ✕ / scrim close smoothly ──────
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
            // Dimmed scrim behind the sheet (bands barely peek at the top)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.55f))
                    .noRippleClickable { closeSheet() },
            ) {
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .fillMaxHeight(0.93f)
                        .background(
                            MaterialTheme.colorScheme.surfaceContainerHigh,
                            RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                        )
                        .navigationBarsPadding()
                        // Consume taps so scrim doesn't dismiss when tapping the sheet body
                        .noRippleClickable { }
                        .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp),
                ) {
                    // Decorative handle (not draggable)
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            Modifier
                                .width(44.dp)
                                .height(5.dp)
                                .background(
                                    MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                                    RoundedCornerShape(999.dp),
                                ),
                        )
                    }

                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(bottom = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "Presets",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .background(
                                    MaterialTheme.colorScheme.surfaceVariant,
                                    RoundedCornerShape(999.dp),
                                )
                                .noRippleClickable { closeSheet() },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = "Close",
                                modifier = Modifier.size(20.dp),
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
                                        .pointerInput(p) {
                                            detectTapGestures(
                                                onTap = {
                                                    vm.applyPreset(p)
                                                    closeSheet()
                                                },
                                                onLongPress = {
                                                    if (!p.builtin) {
                                                        renameTarget = p
                                                        renameDraft = p.name
                                                    }
                                                },
                                            )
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
                                            text = buildString {
                                                append("${p.state.bandCount.value} band")
                                                if (!p.builtin) append(" · hold to rename")
                                            },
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
                                            saveNameDraft =
                                                "Custom ${presets.count { !it.builtin } + 1}"
                                        }
                                        .padding(horizontal = 16.dp, vertical = 14.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        "Save current as preset…",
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

        // ── Save-as-name dialog ─────────────────────────────────────────
        saveNameDraft?.let { draft ->
            var text by remember(draft) { mutableStateOf(draft) }
            AlertDialog(
                onDismissRequest = { saveNameDraft = null },
                title = { Text("Save preset") },
                text = {
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it },
                        label = { Text("Preset name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            val name = text.trim().ifBlank {
                                "Custom ${presets.count { !it.builtin } + 1}"
                            }
                            vm.saveCustomPreset(name)
                            saveNameDraft = null
                            closeSheet()
                        },
                    ) { Text("Save") }
                },
                dismissButton = {
                    TextButton(onClick = { saveNameDraft = null }) { Text("Cancel") }
                },
            )
        }

        // ── Rename dialog (long-press a custom preset) ──────────────────
        renameTarget?.let { target ->
            AlertDialog(
                onDismissRequest = { renameTarget = null },
                title = { Text("Rename preset") },
                text = {
                    OutlinedTextField(
                        value = renameDraft,
                        onValueChange = { renameDraft = it },
                        label = { Text("Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            vm.renamePreset(target.id, renameDraft)
                            renameTarget = null
                        },
                    ) { Text("Rename") }
                },
                dismissButton = {
                    TextButton(onClick = { renameTarget = null }) { Text("Cancel") }
                },
            )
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
