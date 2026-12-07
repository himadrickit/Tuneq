package com.tuneq.app.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.tuneq.app.TuneqViewModel
import com.tuneq.eq.BuiltinPresets
import com.tuneq.eq.EngineConfig
import com.tuneq.eq.Preset
import com.tuneq.eq.PresetCodec
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/**
 * Handles notification preset-action taps.
 *
 * Writes the new config to SharedPreferences, then hands off:
 * 1) live [TuneqViewModel] if the process UI is alive (it owns the EffectSession),
 * 2) otherwise a short-lived EffectSession so audio still updates,
 * 3) always re-posts the notification.
 *
 * Does NOT start heavy work on the main thread beyond prefs I/O (tiny).
 */
class PresetActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val presetId = intent.getStringExtra(EXTRA_PRESET_ID) ?: return
        val pending = goAsync()
        try {
            val prefs = context.getSharedPreferences("tuneq", 0)
            val presets = loadPresets(prefs)
            val preset = presets.firstOrNull { it.id == presetId } ?: return

            val config = runCatching {
                PresetCodec.decode(prefs.getString("config", null) ?: error("empty"))
            }.getOrDefault(EngineConfig())

            val next = config.copy(eq = preset.state, presetId = preset.id)
            prefs.edit().putString("config", PresetCodec.encode(next)).apply()

            // Prefer the live ViewModel (single EffectSession owner)
            val handled = TuneqViewModel.applyExternalConfig(next)
            if (!handled) {
                // UI gone — keep a process-level session so audio still updates
                runCatching {
                    if (fallbackSession == null) {
                        fallbackSession = com.tuneq.audio.EffectSession(0).attach()
                    }
                    fallbackSession?.apply(next.eq, next.extras)
                }
            }

            EqForegroundService.refresh(context)
        } finally {
            pending.finish()
        }
    }

    private fun loadPresets(prefs: android.content.SharedPreferences): List<Preset> {
        val custom = runCatching {
            val raw = prefs.getString("presets", null) ?: return@runCatching emptyList()
            Json.decodeFromString(ListSerializer(Preset.serializer()), raw)
        }.getOrDefault(emptyList())
        return BuiltinPresets.all() + custom
    }

    companion object {
        const val EXTRA_PRESET_ID = "preset_id"

        /** Used only when no ViewModel is alive; released when one starts. */
        @Volatile
        private var fallbackSession: com.tuneq.audio.EffectSession? = null

        fun releaseFallback() {
            runCatching {
                fallbackSession?.release()
            }
            fallbackSession = null
        }
    }
}
