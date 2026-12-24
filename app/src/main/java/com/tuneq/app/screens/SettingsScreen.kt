package com.tuneq.app.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
 * Settings — Available group (top), theme, import/export, preset repos, EQ, about.
 * No back button: bottom pill tabs navigate away.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(vm: TuneqViewModel) {
    val config by vm.config.collectAsState()
    val cap by vm.capability.collectAsState()
    val themeMode by vm.themeMode.collectAsState()
    val amoled by vm.amoled.collectAsState()
    val importMessage by vm.importMessage.collectAsState()
    val presets by vm.presets.collectAsState()
    val context = LocalContext.current

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val text = context.contentResolver.openInputStream(uri)?.use {
                it.readBytes().decodeToString()
            } ?: error("empty stream")
            val name = queryDisplayName(context, uri)
                ?: uri.lastPathSegment?.substringAfterLast('/')
                ?: "Imported"
            vm.importPresetText(name, text)
        }.onFailure { e ->
            vm.reportImportError(e.message ?: "Could not read file")
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val json = vm.exportPresetsJson()
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(json.toByteArray(Charsets.UTF_8))
            } ?: error("Could not open output")
            vm.reportImportError("Exported ${vm.presets.value.size} presets")
        }.onFailure { e ->
            vm.reportImportError(e.message ?: "Export failed")
        }
    }

    // Current EQ → AutoEQ .txt (Poweramp / AutoEQ compatible)
    val exportTxtLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain"),
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val txt = vm.exportCurrentAutoEqText()
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(txt.toByteArray(Charsets.UTF_8))
            } ?: error("Could not open output")
            vm.reportImportError("Exported current EQ as AutoEQ .txt")
        }.onFailure { e ->
            vm.reportImportError(e.message ?: "Export failed")
        }
    }

    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(stringResource(R.string.settings)) },
            // No navigationIcon — bottom tabs leave this screen
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp),
        ) {
            // ── Available — darker blob card, at the top ──────────
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Text(
                    text = "Available",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(bottom = 4.dp),
                )
                CapabilityLine("Equalizer", cap?.eq)
                CapabilityLine("Bass boost", cap?.bass)
                CapabilityLine("Virtualizer", cap?.virtualizer)
                CapabilityLine("Loudness", cap?.loudness)
            }

            HorizontalDivider(Modifier.padding(horizontal = 16.dp, vertical = 8.dp))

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
            // AMOLED monochrome — only available in explicit Dark mode
            if (themeMode == ThemeMode.DARK) {
                SettingToggle(
                    title = "AMOLED Black",
                    subtitle = "Monochrome — pure black & white",
                    checked = amoled,
                    onCheckedChange = { vm.setAmoled(it) },
                )
            }

            HorizontalDivider(Modifier.padding(horizontal = 16.dp, vertical = 10.dp))

            // ── Presets ──────────────────────────────────────────
            SectionTitle("Presets")
            ActionRow(
                title = "Import preset",
                subtitle = "Tuneq JSON · Poweramp / AutoEQ (.txt, .json, .pa-eq-preset)",
            ) {
                importLauncher.launch(arrayOf("*/*"))
            }
            ActionRow(
                title = "Export all presets",
                subtitle = "Tuneq JSON bundle — re-import restores everything",
            ) {
                val ver = runCatching {
                    context.packageManager.getPackageInfo(context.packageName, 0).versionName
                }.getOrNull() ?: "Delta"
                exportLauncher.launch("tuneq-presets-$ver.json")
            }
            ActionRow(
                title = "Export current as AutoEQ",
                subtitle = "Plain .txt — import into Poweramp / AutoEQ",
            ) {
                val ver = runCatching {
                    context.packageManager.getPackageInfo(context.packageName, 0).versionName
                }.getOrNull() ?: "Delta"
                exportTxtLauncher.launch("tuneq-eq-$ver.txt")
            }
            importMessage?.let { msg ->
                LaunchedEffect(msg) {
                    kotlinx.coroutines.delay(4_000)
                    vm.clearImportMessage()
                }
                Text(
                    text = msg,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (msg.startsWith("Imported") || msg.startsWith("Exported")) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.error
                    },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }

            HorizontalDivider(Modifier.padding(horizontal = 16.dp, vertical = 8.dp))

            // ── Top 5 preset repos (open in browser) ─────────────
            SectionTitle("Preset repos")
            PresetRepos.forEach { repo ->
                ActionRow(title = repo.first, subtitle = repo.second) {
                    runCatching {
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse(repo.second)),
                        )
                    }
                }
            }

            HorizontalDivider(Modifier.padding(horizontal = 16.dp, vertical = 8.dp))

            // ── Notification presets (quick actions) ─────────────
            SectionTitle("Notification presets")

            // Permission status — tap to (re)show the system dialog
            val notifPermLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission(),
            ) { }
            val notifGranted = Build.VERSION.SDK_INT < 33 ||
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) == PackageManager.PERMISSION_GRANTED
            ActionRow(
                title = if (notifGranted) "Notifications: allowed" else "Enable notifications",
                subtitle = if (notifGranted) {
                    "Quick-action buttons are visible in the notification"
                } else {
                    "Tap to show the system dialog — without it, preset buttons stay hidden"
                },
            ) {
                if (!notifGranted && Build.VERSION.SDK_INT >= 33) {
                    notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }

            Text(
                text = "Choose up to 3 presets as one-tap buttons in the notification",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            val notifIds by vm.notifPresets.collectAsState()
            presets.forEach { p ->
                val checked = notifIds.contains(p.id)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                    .noRippleClickable { vm.setNotifPreset(p.id, !checked) }
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        p.name,
                        modifier = Modifier.weight(1f),
                        color = if (checked) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        if (checked) "✓" else "",
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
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

            // ── App update (GitHub releases) ─────────────────────
            SectionTitle("Update")
            val currentVersion = remember(context) {
                runCatching {
                    context.packageManager.getPackageInfo(context.packageName, 0).versionName
                }.getOrNull() ?: "Delta 1"
            }
            var updateFound by remember { mutableStateOf<com.tuneq.app.UpdateChecker.Result?>(null) }
            var updateChecking by remember { mutableStateOf(true) }
            var updateError by remember { mutableStateOf(false) }
            var updateTick by remember { mutableStateOf(0) }

            LaunchedEffect(updateTick) {
                updateChecking = true
                updateError = false
                val latest = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    com.tuneq.app.UpdateChecker.checkForUpdate(currentVersion)
                }
                updateFound = latest
                updateChecking = false
                updateError = latest == null && updateTick > 0
            }

            when {
                updateChecking -> Text(
                    text = "Checking for updates…",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
                updateFound != null -> {
                    val found = updateFound!!
                    ActionRow(
                        title = "Update available — ${found.version}",
                        subtitle = "Installs over this version · no uninstall needed",
                    ) {
                        val url = found.apkUrl ?: found.pageUrl
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse(url)),
                            )
                        }
                    }
                }
                updateError -> ActionRow(
                    title = "Check for updates",
                    subtitle = "Couldn't reach GitHub — tap to retry",
                ) {
                    updateTick++
                }
                else -> Text(
                    text = "You're on the latest (v$currentVersion)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }

            HorizontalDivider(Modifier.padding(horizontal = 16.dp, vertical = 8.dp))

            // ── About ────────────────────────────────────────────
            Text(
                text = stringResource(R.string.about),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
            Text(
                text = "v$currentVersion · local presets · no ads · no account",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
    }
}

/** Real filename from the document provider (not the opaque URI segment). */
private fun queryDisplayName(context: android.content.Context, uri: Uri): String? =
    runCatching {
        context.contentResolver.query(
            uri,
            arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),
            null, null, null,
        )?.use { c ->
            val i = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
            if (i >= 0 && c.moveToFirst()) c.getString(i) else null
        }
    }.getOrNull()

/** Top community preset sources — open in the default browser. */
private val PresetRepos = listOf(
    "AutoEQ" to "https://github.com/jaakkopasanen/AutoEq",
    "Poweramp AutoEQ presets" to "https://github.com/YouHateMyFlow/PowerampEqualizer-AutoEq-presets",
    "Poweramp EQ forum" to "https://forum.powerampapp.com/forum/7-equalizer-app/",
    "squig.link (measurements)" to "https://squig.link",
    "r/oratory1990" to "https://www.reddit.com/r/oratory1990/",
)

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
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
            .padding(horizontal = 16.dp, vertical = 8.dp),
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
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(2.dp))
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
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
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
