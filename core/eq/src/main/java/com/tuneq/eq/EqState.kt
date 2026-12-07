package com.tuneq.eq

import kotlinx.serialization.Serializable

/** Number of graphic-EQ bands supported by a profile. */
enum class BandCount(val value: Int) {
    BAND_5(5),
    BAND_10(10),
    BAND_15(15),
    BAND_31(31);

    companion object {
        fun from(v: Int): BandCount = entries.firstOrNull { it.value == v } ?: BAND_10
    }
}

/**
 * ISO-ish center frequencies (Hz) for common graphic EQ layouts.
 * 31-band uses the standard 1/3-octave set from 20 Hz … 20 kHz.
 */
object Frequencies {
    val BAND_5 = intArrayOf(60, 230, 910, 3600, 12000)
    val BAND_10 = intArrayOf(31, 62, 125, 250, 500, 1000, 2000, 4000, 8000, 16000)
    val BAND_15 = intArrayOf(
        25, 40, 63, 100, 160, 250, 400, 630, 1000, 1600, 2500, 4000, 6300, 10000, 16000
    )
    val BAND_31 = intArrayOf(
        20, 25, 31, 40, 50, 63, 80, 100, 125, 160, 200, 250, 315, 400, 500,
        630, 800, 1000, 1250, 1600, 2000, 2500, 3150, 4000, 5000, 6300, 8000,
        10000, 12500, 16000, 20000
    )

    fun forCount(count: BandCount): IntArray = when (count) {
        BandCount.BAND_5 -> BAND_5
        BandCount.BAND_10 -> BAND_10
        BandCount.BAND_15 -> BAND_15
        BandCount.BAND_31 -> BAND_31
    }
}

/** Per-band gain in millibels (Android Equalizer uses mB; ±1500 = ±15 dB). */
@Serializable
data class EqBand(val frequencyHz: Int, val gainMb: Int) {
    init {
        require(gainMb in MIN_MB..MAX_MB) { "gainMb out of range: $gainMb" }
    }

    companion object {
        const val MIN_MB = -1500
        const val MAX_MB = 1500
        val RANGE = MIN_MB..MAX_MB
    }
}

/** Full EQ state: preamp + band gains + enabled flag. Immutable — copy to change. */
@Serializable
data class EqState(
    val enabled: Boolean = true,
    val bandCount: BandCount = BandCount.BAND_10,
    val bands: List<EqBand> = defaultBands(BandCount.BAND_10),
    /** Global preamp offset in millibels (±1500), applied on top of every band. */
    val preampMb: Int = 0,
) {
    init {
        require(bands.size == bandCount.value) {
            "bands=${bands.size} != bandCount=${bandCount.value}"
        }
    }

    fun withGain(index: Int, gainMb: Int): EqState =
        copy(bands = bands.mapIndexed { i, b -> if (i == index) b.copy(gainMb = gainMb.coerceIn(EqBand.MIN_MB, EqBand.MAX_MB)) else b })

    fun withPreamp(mb: Int): EqState =
        copy(preampMb = mb.coerceIn(EqBand.MIN_MB, EqBand.MAX_MB))

    fun flat(): EqState = copy(bands = bands.map { it.copy(gainMb = 0) }, preampMb = 0)

    fun withBandCount(count: BandCount): EqState {
        val old = Frequencies.forCount(bandCount)
        val newFreqs = Frequencies.forCount(count)
        // Interpolate gains from old frequency grid onto the new grid.
        val newBands = newFreqs.map { f ->
            val gain = if (old.isEmpty()) 0 else {
                // nearest old band
                val nearest = old.minBy { kotlin.math.abs(it - f) }
                val idx = old.indexOf(nearest)
                bands.getOrNull(idx)?.gainMb ?: 0
            }
            EqBand(f, gain)
        }
        return copy(bandCount = count, bands = newBands)
    }

    companion object {
        fun defaultBands(count: BandCount): List<EqBand> =
            Frequencies.forCount(count).map { EqBand(it, 0) }

        val Flat = EqState()
    }
}

/** Named factory preset — free, local, no accounts. */
@Serializable
data class Preset(
    val id: String,
    val name: String,
    val state: EqState,
    val builtin: Boolean = false,
)

object BuiltinPresets {
    fun all(): List<Preset> {
        fun curve(vararg gains: Int): EqState {
            val freqs = Frequencies.BAND_10
            return EqState(
                enabled = true,
                bandCount = BandCount.BAND_10,
                bands = freqs.mapIndexed { i, f -> EqBand(f, gains.getOrElse(i) { 0 }) }
            )
        }
        return listOf(
            Preset("flat", "Flat", EqState.Flat, builtin = true),
            Preset("bass", "Bass boost", curve(600, 500, 250, 0, -100, 0, 0, 100, 200, 300), builtin = true),
            Preset("treble", "Treble", curve(-200, -100, 0, 0, 0, 100, 250, 400, 500, 600), builtin = true),
            Preset("vocal", "Vocal", curve(-300, -200, 0, 200, 400, 500, 400, 200, 0, -100), builtin = true),
            Preset("electronic", "Electronic", curve(500, 400, 100, 0, -200, 0, 100, 300, 450, 500), builtin = true),
            Preset("hiphop", "Hip-hop", curve(550, 450, 150, 0, -150, 0, 50, 150, 300, 400), builtin = true),
            Preset("rock", "Rock", curve(400, 300, 100, -100, -150, 0, 150, 300, 400, 450), builtin = true),
            Preset("jazz", "Jazz", curve(300, 200, 0, 100, 200, 200, 100, 0, 100, 300), builtin = true),
            Preset("classical", "Classical", curve(400, 300, 100, 0, 0, 0, 0, 100, 300, 400), builtin = true),
            Preset("loudness", "Loudness", curve(700, 500, 200, 0, -100, 0, 0, 200, 400, 600), builtin = true),
        )
    }
}
