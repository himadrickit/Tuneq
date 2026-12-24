package com.tuneq.app

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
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
import kotlinx.serialization.builtins.serializer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Light · Dark · Dynamic (Material You). */
enum class ThemeMode { LIGHT, DARK, DYNAMIC }

/**
 * UI-facing EQ state. Audio lives in [EqEngine] (process-wide) so it
 * survives Activity death; this ViewModel only reads/writes prefs + flows.
 */
class TuneqViewModel(app: Application) : AndroidViewModel(app) {

    private val prefs = app.getSharedPreferences("tuneq", 0)

    private val _config = MutableStateFlow(loadConfig())
    val config: StateFlow<EngineConfig> = _config.asStateFlow()

    private val _presets = MutableStateFlow(loadPresets())
    val presets: StateFlow<List<Preset>> = _presets.asStateFlow()

    private val _capability = MutableStateFlow<com.tuneq.audio.EffectCapability?>(null)
    val capability: StateFlow<com.tuneq.audio.EffectCapability?> = _capability.asStateFlow()

    private val _bandCount = MutableStateFlow(BandCount.BAND_10)
    val bandCount: StateFlow<BandCount> = _bandCount.asStateFlow()

    private val _themeMode = MutableStateFlow(loadThemeMode())
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    private val _amoled = MutableStateFlow(prefs.getBoolean(KEY_AMOLED, false))
    val amoled: StateFlow<Boolean> = _amoled.asStateFlow()

    private val _importMessage = MutableStateFlow<String?>(null)
    val importMessage: StateFlow<String?> = _importMessage.asStateFlow()

    /** Preset ids shown as notification action buttons (max 3). */
    private val _notifPresets = MutableStateFlow(loadNotifPresetIds())
    val notifPresets: StateFlow<List<String>> = _notifPresets.asStateFlow()

    init {
        active = this
        viewModelScope.launch(Dispatchers.IO) {
            _capability.value = EqEngine.apply(_config.value)
            syncService()
        }
        runCatching {
            com.tuneq.app.service.EqForegroundService.refresh(getApplication())
        }
    }

    /**
     * Intentionally does NOT release [EqEngine] — the keep-alive service
     * owns process lifetime so EQ keeps working after the UI is closed.
     */
    override fun onCleared() {
        if (active === this) active = null
        super.onCleared()
    }

    fun setEnabled(enabled: Boolean) = updateConfig {
        it.copy(eq = it.eq.copy(enabled = enabled))
    }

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
        // Drop from notification actions if present
        if (_notifPresets.value.contains(id)) {
            setNotifPreset(id, false)
        }
        if (_config.value.presetId == id) {
            updateConfig { it.copy(presetId = null) }
        }
    }

    /** Rename a custom preset (builtins stay fixed). */
    fun renamePreset(id: String, newName: String): Boolean {
        val cleaned = PresetImport.cleanDisplayName(newName)
        if (cleaned.isBlank()) return false
        val target = _presets.value.firstOrNull { it.id == id } ?: return false
        if (target.builtin) return false
        // Allow keeping the same name; block only true collisions with others
        val taken = _presets.value.any { it.id != id && it.name.equals(cleaned, ignoreCase = true) }
        val finalName = if (taken) uniquePresetName(cleaned) else cleaned
        _presets.update { list ->
            list.map { if (it.id == id) it.copy(name = finalName) else it }
        }
        persistPresets()
        runCatching {
            com.tuneq.app.service.EqForegroundService.refresh(getApplication())
        }
        return true
    }

    fun importPresetText(displayName: String, text: String): Boolean {
        // 1) Tuneq export bundle (round-trip — may contain many presets)
        val bundle = PresetImport.parseTuneqBundle(text)
        if (!bundle.isNullOrEmpty()) {
            val ts = System.currentTimeMillis()
            val added = bundle.mapIndexed { i, p ->
                // Always new ids so re-import never collides; clean + unique names
                p.copy(
                    id = "imp_${ts}_$i",
                    name = uniquePresetName(PresetImport.cleanDisplayName(p.name)),
                    builtin = false,
                )
            }
            _presets.update { list -> list + added }
            persistPresets()
            val first = added.first()
            _bandCount.value = first.state.bandCount
            updateConfig { it.copy(eq = first.state, presetId = first.id) }
            _importMessage.value =
                if (added.size == 1) "Imported “${first.name}”"
                else "Imported ${added.size} presets"
            return true
        }

        // 2) Multi-preset JSON (Poweramp PEQ / .peq-settings arrays)
        val multi = PresetImport.parseJsonPresets(text, fallbackName = PresetImport.cleanDisplayName(displayName))
        if (!multi.isNullOrEmpty()) {
            val ts = System.currentTimeMillis()
            val added = multi.mapIndexed { i, r ->
                Preset(
                    id = "imp_${ts}_$i",
                    name = uniquePresetName(PresetImport.cleanDisplayName(r.name)),
                    state = r.state,
                    builtin = false,
                )
            }
            _presets.update { list -> list + added }
            persistPresets()
            val first = added.first()
            _bandCount.value = first.state.bandCount
            updateConfig { it.copy(eq = first.state, presetId = first.id) }
            _importMessage.value =
                if (added.size == 1) "Imported “${first.name}”"
                else "Imported ${added.size} presets"
            return true
        }

        // 3) Single third-party format (AutoEQ / Poweramp / plain)
        val fallback = PresetImport.cleanDisplayName(displayName)
        val result = PresetImport.parse(text, fallbackName = fallback)
        if (result == null) {
            _importMessage.value = "Unrecognized preset format"
            return false
        }
        val name = uniquePresetName(result.name)
        val id = "imported_${System.currentTimeMillis()}"
        val preset = Preset(id = id, name = name, state = result.state, builtin = false)
        _presets.update { list -> list + preset }
        persistPresets()
        _bandCount.value = result.state.bandCount
        updateConfig { it.copy(eq = result.state, presetId = id) }
        _importMessage.value = "Imported “$name”"
        return true
    }

    /** Avoids "Flat", "Flat", … — appends (2), (3)… when the name is taken. */
    private fun uniquePresetName(base: String): String {
        val taken = _presets.value.map { it.name.lowercase() }.toHashSet()
        val root = base.ifBlank { "Imported" }
        if (root.lowercase() !in taken) return root
        var i = 2
        while ("$root ($i)".lowercase() in taken) i++
        return "$root ($i)"
    }

    fun clearImportMessage() {
        _importMessage.value = null
    }

    fun reportImportError(message: String) {
        _importMessage.value = message
    }

    /** Tuneq JSON bundle — re-importable via Import (round-trip). */
    fun exportPresetsJson(): String = kotlinx.serialization.json.Json {
        prettyPrint = true
        encodeDefaults = true
    }.encodeToString(
        kotlinx.serialization.builtins.ListSerializer(Preset.serializer()),
        _presets.value,
    )

    /** Current EQ as AutoEQ / Poweramp `.txt` (Import accepts this too). */
    fun exportCurrentAutoEqText(): String =
        PresetImport.toAutoEqText(_config.value.eq)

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

    /** Toggle a preset in the notification quick-actions (max 3). */
    fun setNotifPreset(id: String, include: Boolean) {
        val current = _notifPresets.value.toMutableList()
        if (include) {
            if (!current.contains(id)) {
                if (current.size >= 3) current.removeAt(0) // FIFO, keep 3
                current.add(id)
            }
        } else {
            current.remove(id)
        }
        _notifPresets.value = current
        prefs.edit()
            .putString(
                KEY_NOTIF_PRESETS,
                kotlinx.serialization.json.Json.encodeToString(
                    kotlinx.serialization.builtins.ListSerializer(String.serializer()),
                    current,
                ),
            )
            .apply()
        runCatching {
            com.tuneq.app.service.EqForegroundService.refresh(getApplication())
        }
    }

    private fun withAutoPreamp(eq: EqState): EqState {
        val maxMb = eq.bands.maxOfOrNull { it.gainMb } ?: 0
        val preamp = if (maxMb > 0) -maxMb else 0
        return eq.copy(preampMb = preamp.coerceIn(EqBand.MIN_MB, EqBand.MAX_MB))
    }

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
            _capability.value = EqEngine.apply(c)
        }
    }

    private fun updateConfig(transform: (EngineConfig) -> EngineConfig) {
        _config.update(transform)
        persistConfig()
        push()
        syncService()
        runCatching {
            com.tuneq.app.service.EqForegroundService.refresh(getApplication())
        }
    }

    /**
     * EQ on → keep-alive service running (effects survive app close).
     * EQ off → stop the service: zero background cost after closing the app.
     */
    private fun syncService() {
        val app = getApplication<Application>()
        runCatching {
            if (_config.value.eq.enabled) {
                com.tuneq.app.service.EqForegroundService.start(app)
            } else {
                com.tuneq.app.service.EqForegroundService.stop(app)
                EqEngine.release()
            }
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
        runCatching {
            val raw = prefs.getString(KEY_THEME, null) ?: return@runCatching ThemeMode.DYNAMIC
            ThemeMode.valueOf(raw)
        }.getOrDefault(ThemeMode.DYNAMIC)

    private fun loadNotifPresetIds(): List<String> =
        runCatching {
            val raw = prefs.getString(KEY_NOTIF_PRESETS, null) ?: return@runCatching listOf("flat", "bass", "treble")
            kotlinx.serialization.json.Json.decodeFromString(
                kotlinx.serialization.builtins.ListSerializer(String.serializer()),
                raw,
            )
        }.getOrDefault(listOf("flat", "bass", "treble"))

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
        private const val KEY_NOTIF_PRESETS = "notif_presets"

        @Volatile
        private var active: TuneqViewModel? = null

        /**
         * Sync a live ViewModel after a notification preset tap.
         * Always safe to call — no-op when UI is closed.
         */
        fun applyExternalConfig(config: EngineConfig): Boolean {
            val vm = active ?: return false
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
