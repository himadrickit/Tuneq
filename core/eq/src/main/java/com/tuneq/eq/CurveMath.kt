package com.tuneq.eq

/**
 * Pure-Kotlin helpers for rendering band curves (UI preview) and
 * converting UI units → platform units. No Android imports — unit-testable.
 */
object CurveMath {
    /** Linear interpolation of gain (mB) at an arbitrary frequency for smooth UI paths. */
    fun gainAt(bands: List<EqBand>, frequencyHz: Double): Double {
        if (bands.isEmpty()) return 0.0
        if (bands.size == 1) return bands[0].gainMb.toDouble()
        val sorted = bands.sortedBy { it.frequencyHz }
        if (frequencyHz <= sorted.first().frequencyHz) return sorted.first().gainMb.toDouble()
        if (frequencyHz >= sorted.last().frequencyHz) return sorted.last().gainMb.toDouble()
        for (i in 0 until sorted.size - 1) {
            val a = sorted[i]
            val b = sorted[i + 1]
            val fa = a.frequencyHz.toDouble()
            val fb = b.frequencyHz.toDouble()
            if (frequencyHz in fa..fb) {
                // log-frequency interpolation feels more natural
                val la = kotlin.math.ln(fa)
                val lb = kotlin.math.ln(fb)
                val lf = kotlin.math.ln(frequencyHz)
                val u = if (lb - la == 0.0) 0.0 else (lf - la) / (lb - la)
                return a.gainMb + (b.gainMb - a.gainMb) * u
            }
        }
        return sorted.last().gainMb.toDouble()
    }

    /** dB from millibels. */
    fun mbToDb(mb: Int): Double = mb / 100.0

    fun dbLabel(mb: Int): String {
        val db = mbToDb(mb)
        return if (db > 0) "+%.1f dB".format(db) else if (db < 0) "%.1f dB".format(db) else "0 dB"
    }

    /** Map UI 0..100 → platform bass-boost strength 0..1000. */
    fun uiToStrength(ui: Int): Int = (ui.coerceIn(0, 100) * 10)

    /** LoudnessEnhancer wants millibels of gain; UI 0..100 → 0..1000 mB. */
    fun uiToLoudnessMb(ui: Int): Int = (ui.coerceIn(0, 100) * 10)
}
