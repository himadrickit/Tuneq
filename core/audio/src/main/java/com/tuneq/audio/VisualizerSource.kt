package com.tuneq.audio

import android.Manifest
import android.content.pm.PackageManager
import android.media.audiofx.Visualizer
import android.util.Log
import androidx.core.content.ContextCompat
import android.content.Context
import android.os.Build

/**
 * Wraps [android.media.audiofx.Visualizer] for spectrum bars.
 * Returns null snapshots until a waveform/FFT capture is valid.
 * Callers own the runtime mic/audio-capture permission on older APIs.
 */
class VisualizerSource(
    private val audioSessionId: Int = 0,
    private val context: Context? = null,
) {
    private var visualizer: Visualizer? = null

    var available: Boolean = false
        private set

    private var fft: ByteArray? = null
    private var waveform: ByteArray? = null

    fun start() {
        stop()
        runCatching {
            val v = Visualizer(audioSessionId)
            v.setEnabled(false)
            val range = Visualizer.getCaptureSizeRange()
            v.captureSize = range[1].coerceAtMost(1024)
            v.setDataCaptureListener(
                object : Visualizer.OnDataCaptureListener {
                    override fun onWaveFormDataCapture(
                        vis: Visualizer?,
                        wave: ByteArray?,
                        samplingRate: Int,
                    ) {
                        waveform = wave
                    }

                    override fun onFftDataCapture(
                        vis: Visualizer?,
                        fft: ByteArray?,
                        samplingRate: Int,
                    ) {
                        this@VisualizerSource.fft = fft
                    }
                },
                Visualizer.getMaxCaptureRate() / 2,
                true,
                true,
            )
            v.enabled = true
            visualizer = v
            available = true
        }.onFailure {
            Log.w(TAG, "Visualizer unavailable", it)
            available = false
        }
    }

    /**
     * 0..1 magnitudes for UI bars. Prefers FFT; falls back to waveform.
     * Returns null if nothing captured yet.
     */
    fun snapshot(bars: Int = 32): FloatArray? {
        val f = fft
        if (f != null && f.isNotEmpty()) {
            // FFT layout: byte 0 = DC magnitude, then interleaved re/im for bins 1..n/2-1, last = Nyquist
            val n = f.size
            val usable = (n - 2) / 2
            if (usable <= 0) return null
            val out = FloatArray(bars)
            for (i in 0 until bars) {
                val binStart = 1 + (i * usable) / bars
                val binEnd = 1 + ((i + 1) * usable) / bars
                var peak = 0f
                for (b in binStart until binEnd.coerceAtLeast(binStart + 1)) {
                    val re = f[2 * b].toInt()
                    val im = f[2 * b + 1].toInt()
                    val mag = kotlin.math.sqrt((re * re + im * im).toDouble()).toFloat()
                    if (mag > peak) peak = mag
                }
                // 0..255ish → 0..1 with soft log
                out[i] = (kotlin.math.log10(peak + 1f) / 2.5f).coerceIn(0f, 1f)
            }
            return out
        }
        val w = waveform
        if (w != null && w.isNotEmpty()) {
            val out = FloatArray(bars)
            for (i in 0 until bars) {
                val idx = (i * w.size) / bars
                val v = (w[idx].toInt() + 128) / 255f
                out[i] = v
            }
            return out
        }
        return null
    }

    fun stop() {
        runCatching {
            visualizer?.enabled = false
            visualizer?.release()
        }
        visualizer = null
        available = false
        fft = null
        waveform = null
    }

    companion object {
        private const val TAG = "TuneqVisualizer"

        fun hasCapturePermission(context: Context): Boolean =
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
    }
}
