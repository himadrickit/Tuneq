package com.tuneq.app.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.tuneq.app.EqEngine
import com.tuneq.app.TuneqViewModel
import com.tuneq.eq.BuiltinPresets
import com.tuneq.eq.EngineConfig
import com.tuneq.eq.Preset
import com.tuneq.eq.PresetCodec
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/**
 * Notification preset-action tap → apply preset and refresh the notification.
 * Uses the process-wide [EqEngine] so audio updates even with the UI closed.
 */
class PresetActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val presetId = intent.getStringExtra(EXTRA_PRESET_ID) ?: return
        val pending = goAsync()
        try {
            val prefs = context.getSharedPreferences("tuneq", 0)
            val preset = loadPresets(prefs).firstOrNull { it.id == presetId } ?: return

            val config = runCatching {
                PresetCodec.decode(prefs.getString("config", null) ?: error("empty"))
            }.getOrDefault(EngineConfig())

            val next = config.copy(eq = preset.state, presetId = preset.id)
            prefs.edit().putString("config", PresetCodec.encode(next)).apply()

            // 1) Sync live ViewModel if any (keeps Compose UI in step)
            TuneqViewModel.applyExternalConfig(next)
            // 2) Always push audio through the process-wide engine
            EqEngine.apply(next)

            // 3) Refresh notification (signature check makes this silent/no-op if unchanged)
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
    }
}
