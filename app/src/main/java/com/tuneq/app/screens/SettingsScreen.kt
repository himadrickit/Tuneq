package com.tuneq.app.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.tuneq.app.R
import com.tuneq.app.ThemeMode
import com.tuneq.app.TuneqViewModel
import com.tuneq.app.ui.components.noRippleClickable

/**
 * Settings — theme, preset import, necessary EQ options, effect capabilities, about.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(vm: TuneqViewModel, onBack: () -> Unit) {
    val config by vm.config.collectAsState()
    val cap by vm.capability.collectAsState()
    val themeMode by vm.themeMode.collectAsState()
    val amoled by vm.amoled.collectAsState()
    val importMessage by vm.importMessage.collectAsState()
    val context = LocalContext.current

    val systemDark = isSystemInDarkTheme()
    val showAmoled = when (themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.DYNAMIC -> systemDark
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val text = context.contentResolver.openInputStream(uri)?.use {
                it.readBytes().decodeToString()
            } ?: error("empty stream")
            val name = uri.lastPathSegment?.substringAfterLast('/') ?: "Imported"
            vm.importPresetText(name, text)
        }.onFailure { e ->
            vm.reportImportError(e.message ?: "Could not read file")
        }
    }

    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(stringResource(R.string.settings)) },
            navigationIcon = {
                Box(
                    modifier = Modifier
                        .padding(8.dp)
                        .noRippleClickable(onBack),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
            },
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp),
        ) {
            // ── Theme ────────────────────────────────────────────
            SectionTitle("Theme")
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ThemeChip("Light", themeMode == ThemeMode.LIGHT, Modifier.weight(1f)) {
                    vm.setThemeMode(ThemeMode.LIGHT)
                }
                ThemeChip("Dark", themeMode == ThemeMode.DARK, Modifier.weight(1f)) {
                    vm.setThemeMode(ThemeMode.DARK)
                }
                ThemeChip("Dynamic", themeMode == ThemeMode.DYNAMIC, Modifier.weight(1f)) {
                    vm.setThemeMode(ThemeMode.DYNAMIC)
                }
            }
            if (showAmoled) {
                SettingToggle(
                    title = "AMOLED",
                    subtitle = "Pure black & white (saves battery)",
                    checked = amoled && when (themeMode) {
                        ThemeMode.LIGHT -> false
                        else -> true
                    },
                    onCheckedChange = { vm.setAmoled(it) },
                )
            }

            HorizontalDivider(Modifier.padding(horizontal = 16.dp, vertical = 8.dp))

            // ── Presets ──────────────────────────────────────────
            SectionTitle("Presets")
            ActionRow(
                title = "Import preset",
                subtitle = "Poweramp / AutoEQ (.txt, .pa-eq-preset, .json)",
            ) {
                importLauncher.launch(arrayOf("*/*"))
            }
            importMessage?.let { msg ->
                Text(
                    text = msg,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (msg.startsWith("Imported")) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.error
                    },
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }

            HorizontalDivider(Modifier.padding(horizontal = 16.dp, vertical = 8.dp))

            // ── Necessary EQ settings ────────────────────────────
            SectionTitle("EQ")
            SettingToggle(
                title = "Auto preamp",
                subtitle = "Lower preamp so boosts never clip",
                checked = config.autoPreamp,
                onCheckedChange = { vm.setAutoPreamp(it) },
            )
            if (config.autoPreamp) {
                Text(
                    text = "Preamp: ${config.eq.preampMb / 100.0} dB",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
            SettingToggle(
                title = "Limit",
                subtitle = "Limiter toggle (Tone tab)",
                checked = config.extras.limiter,
                onCheckedChange = { vm.setLimiter(it) },
            )
            ActionRow(
                title = "Reset all",
                subtitle = "Flat EQ · default effects (keeps saved presets)",
            ) {
                vm.resetAll()
            }

            HorizontalDivider(Modifier.padding(horizontal = 16.dp, vertical = 8.dp))

            // ── Effect engine ────────────────────────────────────
            SectionTitle("Effect engine")
            CapabilityLine("Equalizer", cap?.eq)
            CapabilityLine("Bass boost", cap?.bass)
            CapabilityLine("Virtualizer", cap?.virtualizer)
            CapabilityLine("Loudness", cap?.loudness)

            HorizontalDivider(Modifier.padding(horizontal = 16.dp, vertical = 8.dp))

            // ── About ────────────────────────────────────────────
            Text(
                text = stringResource(R.string.about),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
            Text(
                text = "v0.1.0 · local presets · no ads · no account",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
    )
}

@Composable
private fun ThemeChip(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val bg = if (selected) MaterialTheme.colorScheme.primaryContainer
    else MaterialTheme.colorScheme.surfaceVariant
    val fg = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
    else MaterialTheme.colorScheme.onSurfaceVariant
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(bg)
            .noRippleClickable(onClick)
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = fg,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        )
    }
}

@Composable
private fun SettingToggle(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun ActionRow(title: String, subtitle: String, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .noRippleClickable(onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary)
        Text(
            subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun CapabilityLine(label: String, ok: Boolean?) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, modifier = Modifier.weight(1f))
        Text(
            text = when (ok) {
                true -> "Available"
                false -> "Unavailable"
                null -> "…"
            },
            style = MaterialTheme.typography.labelSmall,
            color = when (ok) {
                true -> MaterialTheme.colorScheme.primary
                false -> MaterialTheme.colorScheme.error
                null -> MaterialTheme.colorScheme.outline
            },
        )
    }
}
