package com.tuneq.app.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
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
import com.tuneq.app.ui.components.noRippleClickable

/** Settings — top-corner destination (replaces the old limiter slot / bottom tab). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(vm: TuneqViewModel, onBack: () -> Unit) {
    val config by vm.config.collectAsState()
    val cap by vm.capability.collectAsState()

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

        // Balance lives only on the Compressor tab (single source of truth)
        HorizontalDivider(Modifier.padding(vertical = 8.dp))

        Text(
            text = "Effect engine",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )
        CapabilityLine("Equalizer", cap?.eq)
        CapabilityLine("Bass boost", cap?.bass)
        CapabilityLine("Virtualizer", cap?.virtualizer)
        CapabilityLine("Loudness", cap?.loudness)

        Spacer(Modifier.height(16.dp))
        HorizontalDivider()
        Text(
            text = stringResource(R.string.about),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(16.dp),
        )
        Text(
            text = "v0.1.0 · local presets · no ads · no account",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline,
            modifier = Modifier.padding(horizontal = 16.dp),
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
