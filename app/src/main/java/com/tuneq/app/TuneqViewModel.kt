package com.tuneq.app

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.tuneq.audio.EffectSession
import com.tuneq.eq.BandCount
import com.tuneq.eq.BuiltinPresets
import com.tuneq.eq.EngineConfig
import com.tuneq.eq.EqState
import com.tuneq.eq.ExtraEffects
import com.tuneq.eq.Preset
import com.tuneq.eq.PresetCodec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Single source of truth for EQ state. Persists to SharedPreferences as JSON
 * via [PresetCodec]; pushes to [EffectSession] on every change (debounced by
 * the caller for slider drags).
 */
class TuneqViewModel(app: Application) : AndroidViewModel(app) {

    private val prefs = app.getSharedPreferences("tuneq", 0)
    private val effects = EffectSession(0)

    private val _config = MutableStateFlow(loadConfig())
    val config: StateFlow<EngineConfig> = _config.asStateFlow()

    private val _presets = MutableStateFlow(loadPresets())
    val presets: StateFlow<List<Preset>> = _presets.asStateFlow()

    private val _capability = MutableStateFlow<com.tuneq.audio.EffectCapability?>(null)
    val capability = _capability.asStateFlow()

    private val _bandCount = MutableStateFlow(BandCount.BAND_10)
    val bandCount: StateFlow<BandCount> = _bandCount.asStateFlow()

    init {
        viewModelScope.launch(Dispatchers.IO) {
            effects.attach()
            _capability.value = effects.capability()
            push()
        }
    }

    fun setEnabled(enabled: Boolean) = updateConfig { it.copy(eq = it.eq.copy(enabled = enabled)) }

    fun setBandGain(index: Int, gainMb: Int) =
        updateConfig { it.copy(eq = it.eq.withGain(index, gainMb)) }

    fun setBandCount(count: BandCount) {
        _bandCount.value = count
        updateConfig { it.copy(eq = it.eq.withBandCount(count)) }
    }

    fun flatten() = updateConfig { it.copy(eq = it.eq.flat(), presetId = null) }

    fun setBass(ui: Int) = updateExtras { it.copy(bassBoost = ui.coerceIn(0, 100)) }
    fun setTreble(ui: Int) = updateExtras { it.copy(treble = ui.coerceIn(0, 100)) }
    fun setVirtualizer(ui: Int) = updateExtras { it.copy(virtualizer = ui.coerceIn(0, 100)) }
    fun setLoudness(ui: Int) = updateExtras { it.copy(loudness = ui.coerceIn(0, 100)) }
    fun setBalance(ui: Int) = updateExtras { it.copy(balance = ui.coerceIn(-100, 100)) }
    fun setLimiter(on: Boolean) = updateExtras { it.copy(limiter = on) }

    fun setPreamp(mb: Int) = updateConfig { it.copy(eq = it.eq.withPreamp(mb)) }

    fun setCompressor(c: com.tuneq.eq.CompressorConfig) =
        updateConfig { it.copy(compressor = c) }

    fun applyPreset(preset: Preset) {
        updateConfig {
            it.copy(eq = preset.state, presetId = preset.id, extras = it.extras)
        }
    }

    fun saveCustomPreset(name: String) {
        val id = "custom_${System.currentTimeMillis()}"
        val preset = Preset(id = id, name = name, state = _config.value.eq, builtin = false)
        _presets.update { list -> list + preset }
        persistPresets()
        updateConfig { it.copy(presetId = id) }
    }

    fun deletePreset(id: String) {
        _presets.update { list -> list.filterNot { it.id == id } }
        persistPresets()
        if (_config.value.presetId == id) {
            updateConfig { it.copy(presetId = null) }
        }
    }

    fun push() {
        val c = _config.value
        viewModelScope.launch(Dispatchers.IO) {
            effects.apply(c.eq, c.extras)
        }
    }

    private fun updateConfig(transform: (EngineConfig) -> EngineConfig) {
        _config.update(transform)
        persistConfig()
        push()
    }

    private fun updateExtras(transform: (ExtraEffects) -> ExtraEffects) {
        updateConfig { it.copy(extras = transform(it.extras)) }
    }

    private fun loadConfig(): EngineConfig =
        runCatching { PresetCodec.decode(prefs.getString("config", null) ?: error("empty")) }
            .getOrDefault(EngineConfig())

    private fun persistConfig() {
        prefs.edit().putString("config", PresetCodec.encode(_config.value)).apply()
    }

    private fun loadPresets(): List<Preset> {
        val custom = runCatching {
            val raw = prefs.getString("presets", null) ?: return@runCatching emptyList()
            kotlinx.serialization.json.Json.decodeFromString(
                kotlinx.serialization.builtins.ListSerializer(Preset.serializer()),
                raw,
            )
        }.getOrDefault(emptyList())
        return BuiltinPresets.all() + custom
    }

    private fun persistPresets() {
        val custom = _presets.value.filterNot { it.builtin }
        val raw = kotlinx.serialization.json.Json.encodeToString(
            kotlinx.serialization.builtins.ListSerializer(Preset.serializer()),
            custom,
        )
        prefs.edit().putString("presets", raw).apply()
    }

    override fun onCleared() {
        effects.release()
        super.onCleared()
    }
}
