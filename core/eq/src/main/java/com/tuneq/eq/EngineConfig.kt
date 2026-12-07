package com.tuneq.eq

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Extra system-effect knobs beyond the graphic EQ (UI-normalized 0..100). */
@Serializable
data class ExtraEffects(
    val bassBoost: Int = 0,       // 0..100 → Tone knob
    val treble: Int = 0,          // 0..100 → Tone knob
    val virtualizer: Int = 0,     // 0..100
    val loudness: Int = 0,        // 0..100
    val balance: Int = 0,         // -100..100 (L/R)
    val limiter: Boolean = false, // Limit toggle on Tone tab
) {
    val isDefault: Boolean
        get() = this == ExtraEffects()
}

/** Poweramp-style compressor option set. */
@Serializable
data class CompressorConfig(
    val enabled: Boolean = false,
    val attackMs: Float = 2.5f,      // 0.5..50
    val releaseMs: Float = 17f,      // 5..500
    val ratio: Float = 4f,           // 1..20
    val frequencyHz: Int = 20000,    // 20..20000
    val thresholdDb: Float = -20f,   // -50..0
    val gainDb: Float = 0f,          // 0..35
    val balance: Float = 0f,         // -1..1
    val volumePercent: Int = 100,    // 0..150
)

/** Everything the engine needs to render a session. */
@Serializable
data class EngineConfig(
    val eq: EqState = EqState.Flat,
    val extras: ExtraEffects = ExtraEffects(),
    val compressor: CompressorConfig = CompressorConfig(),
    val presetId: String? = null,
)

object PresetCodec {
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = false }

    fun encode(config: EngineConfig): String = json.encodeToString(EngineConfig.serializer(), config)

    fun decode(raw: String): EngineConfig = json.decodeFromString(EngineConfig.serializer(), raw)
}
