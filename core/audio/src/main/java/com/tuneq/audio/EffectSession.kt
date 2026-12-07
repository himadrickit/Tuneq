package com.tuneq.audio

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.Virtualizer
import android.util.Log
import com.tuneq.eq.EqState
import com.tuneq.eq.ExtraEffects

/**
 * Binds Android system audio effects to one [audioSessionId].
 *
 * Typical use: audioSessionId = 0 for system-wide output shaping,
 * or a MediaSession / AudioTrack session id for per-app control.
 *
 * All failures are swallowed into [available*] flags — OEM ROMs differ.
 */
class EffectSession(
    private val audioSessionId: Int = 0,
) {
    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var virtualizer: Virtualizer? = null
    private var loudness: LoudnessEnhancer? = null

    var availableEq: Boolean = false
        private set
    var availableBass: Boolean = false
        private set
    var availableVirt: Boolean = false
        private set
    var availableLoud: Boolean = false
        private set

    val supportedBandRange: IntRange
        get() = equalizer?.let {
            val r = it.bandLevelRange
            r[0].toInt()..r[1].toInt()
        } ?: (-1500..1500)

    fun attach(): EffectSession {
        release()
        equalizer = runCatching {
            Equalizer(0, audioSessionId).apply { enabled = true }
        }.onSuccess { availableEq = true }
            .onFailure { Log.w(TAG, "Equalizer unavailable", it) }
            .getOrNull()

        bassBoost = runCatching {
            BassBoost(0, audioSessionId).apply { enabled = false }
        }.onSuccess { availableBass = true }
            .onFailure { Log.w(TAG, "BassBoost unavailable", it) }
            .getOrNull()

        virtualizer = runCatching {
            Virtualizer(0, audioSessionId).apply { enabled = false }
        }.onSuccess { availableVirt = true }
            .onFailure { Log.w(TAG, "Virtualizer unavailable", it) }
            .getOrNull()

        loudness = runCatching {
            LoudnessEnhancer(audioSessionId).apply { enabled = false }
        }.onSuccess { availableLoud = true }
            .onFailure { Log.w(TAG, "LoudnessEnhancer unavailable", it) }
            .getOrNull()

        return this
    }

    fun apply(eq: EqState, extras: ExtraEffects) {
        applyEq(eq)
        applyExtras(extras)
    }

    fun applyEq(eq: EqState) {
        val ez = equalizer ?: return
        runCatching {
            ez.enabled = eq.enabled
            if (!eq.enabled) return@runCatching
            val range = ez.bandLevelRange
            val lo = range[0].toInt()
            val hi = range[1].toInt()
            val platformBands = ez.numberOfBands.toInt()
            val src = eq.bands
            for (p in 0 until platformBands) {
                val freq = runCatching { ez.getBandFreqRange(p.toShort()) }.getOrNull()
                val base = if (freq != null && src.isNotEmpty()) {
                    val mid = (freq[0].toLong() + freq[1].toLong()) / 2L
                    src.minBy { kotlin.math.abs(it.frequencyHz.toLong() - mid) }.gainMb
                } else {
                    src.getOrNull(p)?.gainMb ?: 0
                }
                // preamp is a global offset (mB) applied to every band
                val targetMb = base + eq.preampMb
                val clamped = targetMb.coerceIn(lo, hi)
                ez.setBandLevel(p.toShort(), clamped.toShort())
            }
        }.onFailure { Log.w(TAG, "applyEq failed", it) }
    }

    fun applyExtras(extras: ExtraEffects) {
        // Re-create if a previous release raced us
        if (bassBoost == null && bassBoostFailed.not()) attachOnceMissing()

        bassBoost?.let { bb ->
            runCatching {
                val strength = extras.bassBoost.coerceIn(0, 1000).toShort()
                if (strength > 0) {
                    bb.setStrength(strength)
                    bb.enabled = true
                    // setStrength can require enabled first on some OEMs — set again
                    bb.setStrength(strength)
                } else {
                    bb.enabled = false
                }
                Log.d(TAG, "bass strength=$strength enabled=${bb.enabled}")
            }.onFailure { Log.w(TAG, "bass", it) }
        }

        virtualizer?.let { v ->
            runCatching {
                val strength = extras.virtualizer.coerceIn(0, 1000).toShort()
                if (strength > 0) {
                    v.setStrength(strength)
                    v.enabled = true
                    v.setStrength(strength)
                } else {
                    v.enabled = false
                }
                Log.d(TAG, "virt strength=$strength enabled=${v.enabled}")
            }.onFailure { Log.w(TAG, "virt", it) }
        }

        loudness?.let { l ->
            runCatching {
                // LoudnessEnhancer target gain is millibels; UI 0..100 → 0..1000 mB
                val mb = extras.loudness.coerceIn(0, 1000)
                if (mb > 0) {
                    l.setTargetGain(mb)
                    l.enabled = true
                    l.setTargetGain(mb)
                } else {
                    l.enabled = false
                }
                Log.d(TAG, "loud gainMb=$mb enabled=${l.enabled}")
            }.onFailure { Log.w(TAG, "loud", it) }
        }
    }

    private var bassBoostFailed = false
    private var virtFailed = false
    private var loudFailed = false

    private fun attachOnceMissing() {
        if (bassBoost == null && !bassBoostFailed) {
            bassBoost = runCatching {
                BassBoost(0, audioSessionId).apply { enabled = false }
            }.onSuccess { availableBass = true }
                .onFailure {
                    bassBoostFailed = true
                    Log.w(TAG, "BassBoost re-attach failed", it)
                }
                .getOrNull()
        }
        if (virtualizer == null && !virtFailed) {
            virtualizer = runCatching {
                Virtualizer(0, audioSessionId).apply { enabled = false }
            }.onSuccess { availableVirt = true }
                .onFailure {
                    virtFailed = true
                    Log.w(TAG, "Virtualizer re-attach failed", it)
                }
                .getOrNull()
        }
        if (loudness == null && !loudFailed) {
            loudness = runCatching {
                LoudnessEnhancer(audioSessionId).apply { enabled = false }
            }.onSuccess { availableLoud = true }
                .onFailure {
                    loudFailed = true
                    Log.w(TAG, "Loudness re-attach failed", it)
                }
                .getOrNull()
        }
    }

    fun capability(): EffectCapability =
        EffectCapability(availableEq, availableBass, availableVirt, availableLoud)

    fun release() {
        listOf(equalizer, bassBoost, virtualizer, loudness).forEach { fx ->
            runCatching {
                fx?.enabled = false
                fx?.release()
            }
        }
        equalizer = null
        bassBoost = null
        virtualizer = null
        loudness = null
        availableEq = false
        availableBass = false
        availableVirt = false
        availableLoud = false
        bassBoostFailed = false
        virtFailed = false
        loudFailed = false
    }

    companion object {
        private const val TAG = "TuneqEffects"
    }
}

data class EffectCapability(
    val eq: Boolean,
    val bass: Boolean,
    val virtualizer: Boolean,
    val loudness: Boolean,
)
