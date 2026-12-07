package com.tuneq.app

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.tuneq.audio.EffectSession
import com.tuneq.eq.BandCount
import com.tuneq.eq.BuiltinPresets
import com.tuneq.eq.EqBand
import com.tuneq.eq.EngineConfig
import com.tuneq.eq.EqState
import com.tuneq.eq.ExtraEffects
import com.tuneq.eq.Preset
import com.tuneq.eq.PresetCodec
import com.tuneq.eq.PresetImport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Light · Dark · Dynamic (Material You). */
enum class ThemeMode { LIGHT, DARK, DYNAMIC }

/**
 * Single source of truth for EQ state. Persists to SharedPreferences as JSON
 * via [PresetCodec]; pushes to [EffectSession] on every change.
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

    private val _themeMode = MutableStateFlow(loadThemeMode())
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    private val _amoled = MutableStateFlow(prefs.getBoolean(KEY_AMOLED, false))
    val amoled: StateFlow<Boolean> = _amoled.asStateFlow()

    /** One-shot import result for the Settings toast/label. */
    private val _importMessage = MutableStateFlow<String?>(null)
    val importMessage: StateFlow<String?> = _importMessage.asStateFlow()

    init {
        active = this
        // ViewModel owns the EffectSession from now on
        runCatching {
            com.tuneq.app.service.PresetActionReceiver.releaseFallback()
        }
        viewModelScope.launch(Dispatchers.IO) {
            effects.attach()
            _capability.value = effects.capability()
            push()
        }
        // Sync notification once prefs are loaded
        runCatching {
            com.tuneq.app.service.EqForegroundService.refresh(getApplication())
        }
    }

    override fun onCleared() {
        if (active === this) active = null
        effects.release()
        super.onCleared()
    }

    fun setEnabled(enabled: Boolean) = updateConfig { it.copy(eq = it.eq.copy(enabled = enabled)) }

    fun setBandGain(index: Int, gainMb: Int) = applyEqChange {
        it.withGain(index, gainMb)
    }

    fun setBandCount(count: BandCount) {
        _bandCount.value = count
        applyEqChange { it.withBandCount(count) }
    }

    fun flatten() = updateConfig { it.copy(eq = it.eq.flat(), presetId = null) }

    fun setBass(ui: Int) = updateExtras { it.copy(bassBoost = ui.coerceIn(0, 100)) }
    fun setTreble(ui: Int) = updateExtras { it.copy(treble = ui.coerceIn(0, 100)) }
    fun setVirtualizer(ui: Int) = updateExtras { it.copy(virtualizer = ui.coerceIn(0, 100)) }
    fun setLoudness(ui: Int) = updateExtras { it.copy(loudness = ui.coerceIn(0, 100)) }
    fun setBalance(ui: Int) = updateExtras { it.copy(balance = ui.coerceIn(-100, 100)) }
    fun setLimiter(on: Boolean) = updateExtras { it.copy(limiter = on) }

    fun setPreamp(mb: Int) = applyEqChange { it.withPreamp(mb) }

    fun setAutoPreamp(on: Boolean) = updateConfig {
        it.copy(autoPreamp = on, eq = if (on) withAutoPreamp(it.eq) else it.eq)
    }

    fun setCompressor(c: com.tuneq.eq.CompressorConfig) =
        updateConfig { it.copy(compressor = c) }

    fun applyPreset(preset: Preset) {
        updateConfig {
            it.copy(eq = preset.state, presetId = preset.id, extras = it.extras)
        }
        _bandCount.value = preset.state.bandCount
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

    /**
     * Import a Poweramp / AutoEQ-compatible preset text file.
     * @return true on success; [importMessage] holds the outcome for the UI.
     */
    fun importPresetText(displayName: String, text: String): Boolean {
        val result = PresetImport.parse(text, fallbackName = displayName.ifBlank { "Imported" })
        if (result == null) {
            _importMessage.value = "Unrecognized preset format"
            return false
        }
        val id = "imported_${System.currentTimeMillis()}"
        val preset = Preset(id = id, name = result.name, state = result.state, builtin = false)
        _presets.update { list -> list + preset }
        persistPresets()
        _bandCount.value = result.state.bandCount
        updateConfig { it.copy(eq = result.state, presetId = id) }
        _importMessage.value = "Imported “${result.name}”"
        return true
    }

    fun clearImportMessage() {
        _importMessage.value = null
    }

    fun reportImportError(message: String) {
        _importMessage.value = message
    }

    /** JSON dump of every preset (builtin + custom) for file export. */
    fun exportPresetsJson(): String = kotlinx.serialization.json.Json.encodeToString(
        kotlinx.serialization.builtins.ListSerializer(Preset.serializer()),
        _presets.value,
    )

    /** Factory defaults: flat EQ, default extras/compressor, keep custom presets. */
    fun resetAll() {
        updateConfig { EngineConfig() }
        _bandCount.value = BandCount.BAND_10
    }

    fun setThemeMode(mode: ThemeMode) {
        _themeMode.value = mode
        prefs.edit().putString(KEY_THEME, mode.name).apply()
    }

    fun setAmoled(on: Boolean) {
        _amoled.value = on
        prefs.edit().putBoolean(KEY_AMOLED, on).apply()
    }

    /** Anti-clip: preamp = −max(0, highest band gain). */
    private fun withAutoPreamp(eq: EqState): EqState {
        val maxMb = eq.bands.maxOfOrNull { it.gainMb } ?: 0
        val preamp = if (maxMb > 0) -maxMb else 0
        return eq.copy(preampMb = preamp.coerceIn(EqBand.MIN_MB, EqBand.MAX_MB))
    }

    /** Apply an EqState transform, optionally re-running auto-preamp. */
    private fun applyEqChange(transform: (EqState) -> EqState) {
        updateConfig { cfg ->
            var eq = transform(cfg.eq)
            if (cfg.autoPreamp) eq = withAutoPreamp(eq)
            cfg.copy(eq = eq)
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
        // Keep notification title/preset actions in sync (cheap prefs read in service)
        runCatching {
            com.tuneq.app.service.EqForegroundService.refresh(getApplication())
        }
    }

    private fun updateExtras(transform: (ExtraEffects) -> ExtraEffects) {
        updateConfig { it.copy(extras = transform(it.extras)) }
    }

    private fun loadConfig(): EngineConfig =
        runCatching { PresetCodec.decode(prefs.getString(KEY_CONFIG, null) ?: error("empty")) }
            .getOrDefault(EngineConfig())

    private fun persistConfig() {
        prefs.edit().putString(KEY_CONFIG, PresetCodec.encode(_config.value)).apply()
    }

    private fun loadThemeMode(): ThemeMode =
        runCatching { ThemeMode.valueOf(prefs.getString(KEY_THEME, ThemeMode.DYNAMIC.name)!!) }
            .getOrDefault(ThemeMode.DYNAMIC)

    private fun loadPresets(): List<Preset> {
        val custom = runCatching {
            val raw = prefs.getString(KEY_PRESETS, null) ?: return@runCatching emptyList()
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
        prefs.edit().putString(KEY_PRESETS, raw).apply()
    }

    companion object {
        private const val KEY_CONFIG = "config"
        private const val KEY_PRESETS = "presets"
        private const val KEY_THEME = "themeMode"
        private const val KEY_AMOLED = "amoled"

        @Volatile
        private var active: TuneqViewModel? = null

        /**
         * Called by [com.tuneq.app.service.PresetActionReceiver] when a
         * notification preset button is tapped. Returns true if a live
         * ViewModel accepted the config (it owns the EffectSession).
         */
        fun applyExternalConfig(config: EngineConfig): Boolean {
            val vm = active ?: return false
            // Bounce to main — StateFlow updates from receiver thread
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                vm._config.value = config
                vm._bandCount.value = config.eq.bandCount
                vm.push()
                runCatching {
                    com.tuneq.app.service.EqForegroundService.refresh(vm.getApplication())
                }
            }
            return true
        }
    }
}
