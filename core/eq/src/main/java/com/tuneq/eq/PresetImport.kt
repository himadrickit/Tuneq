package com.tuneq.eq

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Parses third-party / Poweramp-compatible graphic-EQ preset text into [EqState].
 *
 * Supported formats (Poweramp preset list → Import, AutoEQ downloads, etc.):
 *
 * 1. AutoEQ / Poweramp graphic `.txt`:
 *    ```
 *    Preamp: -6.2 dB
 *    Filter: ON 0.0 dB f 31 Hz
 *    Filter: ON 1.5 dB f 62 Hz
 *    ```
 *
 * 2. AutoEQ parametric lines:
 *    ```
 *    Filter: ON PK Fc 50 Hz Gain -2.00 dB Q 0.70
 *    ```
 *
 * 3. Plain `freq:gain_dB` or `freq gain_dB` lines:
 *    ```
 *    250: -2.5
 *    1000 1.0
 *    ```
 *
 * 4. JSON: `{"preampDb": -6.2, "filters": [{"hz": 31, "db": 0.0}, …]}`
 *    or a bare list of such filters.
 */
object PresetImport {

    data class Result(
        val name: String,
        val state: EqState,
    )

    private val preampRe = Regex("""(?i)preamp\s*[:=]\s*(-?\d+(?:\.\d+)?)\s*dB?""")
    // Filter: ON 1.5 dB f 62 Hz   |   Filter: ON 0.0 dB f 25.0 Hz
    private val graphicRe = Regex(
        """(?i)filter\s*:\s*ON\s+(-?\d+(?:\.\d+)?)\s*dB\s+f\s+(\d+(?:\.\d+)?)\s*Hz"""
    )
    // Filter: ON PK Fc 50 Hz Gain -2.00 dB Q 0.70
    private val parametricRe = Regex(
        """(?i)filter\s*:\s*ON\s+\w+\s+Fc\s+(\d+(?:\.\d+)?)\s*Hz\s+Gain\s+(-?\d+(?:\.\d+)?)\s*dB"""
    )
    // "31: 0.5" / "31 0.5" / "31,0.5"
    private val plainRe = Regex("""^\s*(\d+(?:\.\d+)?)\s*[:\t, ]\s*(-?\d+(?:\.\d+)?)\s*$""")

    fun parse(text: String, fallbackName: String = "Imported"): Result? {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return null

        // 4) JSON
        if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
            parseJson(trimmed, fallbackName)?.let { return it }
        }

        var preampDb = 0.0
        preampRe.find(trimmed)?.groupValues?.get(1)?.toDoubleOrNull()?.let { preampDb = it }

        // 2) parametric first (more specific), else 1) graphic, else 3) plain
        val fromParam = mutableListOf<Pair<Double, Double>>() // hz → dB
        parametricRe.findAll(trimmed).forEach { m ->
            val hz = m.groupValues[1].toDoubleOrNull() ?: return@forEach
            val db = m.groupValues[2].toDoubleOrNull() ?: return@forEach
            fromParam += hz to db
        }

        val fromGraphic = mutableListOf<Pair<Double, Double>>()
        graphicRe.findAll(trimmed).forEach { m ->
            val db = m.groupValues[1].toDoubleOrNull() ?: return@forEach
            val hz = m.groupValues[2].toDoubleOrNull() ?: return@forEach
            fromGraphic += hz to db
        }

        val fromPlain = mutableListOf<Pair<Double, Double>>()
        trimmed.lineSequence().forEach { line ->
            // skip AutoEQ headers / comments
            if (line.startsWith("Filter") || line.startsWith("Preamp") ||
                line.startsWith("#") || line.startsWith("AutoEQ") ||
                line.startsWith("Version") || line.startsWith("Reference")
            ) return@forEach
            plainRe.find(line)?.let { m ->
                val hz = m.groupValues[1].toDoubleOrNull() ?: return@forEach
                val db = m.groupValues[2].toDoubleOrNull() ?: return@forEach
                if (hz in 10.0..25000.0) fromPlain += hz to db
            }
        }

        val filters = when {
            fromGraphic.isNotEmpty() -> fromGraphic
            fromParam.isNotEmpty() -> fromParam
            fromPlain.isNotEmpty() -> fromPlain
            else -> return null
        }

        val name = trimmed.lineSequence()
            .firstOrNull { it.startsWith("Note:") || it.startsWith("name:") || it.startsWith("Name:") }
            ?.substringAfter(':')
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: fallbackName

        return Result(name, buildState(filters, preampDb))
    }

    private fun parseJson(raw: String, fallbackName: String): Result? = runCatching {
        val json = PresetCodec.json
        // {"name": "...", "preampDb": -6.2, "filters": [{"hz":..,"db":..} or {"frequencyHz":..,"gainDb":..}]}
        val root = json.parseToJsonElement(raw)
        val obj = root as? kotlinx.serialization.json.JsonObject ?: return null

        val name = obj["name"]?.let { (it as? kotlinx.serialization.json.JsonPrimitive)?.content }
            ?: fallbackName
        val preampDb = obj["preampDb"]?.let { (it as? kotlinx.serialization.json.JsonPrimitive)?.content?.toDoubleOrNull() }
            ?: obj["preamp"]?.let { (it as? kotlinx.serialization.json.JsonPrimitive)?.content?.toDoubleOrNull() }
            ?: 0.0

        val arr = obj["filters"] as? kotlinx.serialization.json.JsonArray
            ?: obj["bands"] as? kotlinx.serialization.json.JsonArray
            ?: return null

        val filters = arr.mapNotNull { el ->
            val o = el as? kotlinx.serialization.json.JsonObject ?: return@mapNotNull null
            fun num(vararg keys: String): Double? = keys.firstNotNullOfOrNull { k ->
                (o[k] as? kotlinx.serialization.json.JsonPrimitive)?.content?.toDoubleOrNull()
            }
            val hz = num("hz", "frequencyHz", "freq", "f") ?: return@mapNotNull null
            val db = num("db", "gainDb", "gain", "g") ?: return@mapNotNull null
            // gainMb in our own export?
            val mb = num("gainMb")
            hz to (mb?.let { it / 100.0 } ?: db)
        }
        if (filters.isEmpty()) return null
        Result(name, buildState(filters, preampDb))
    }.getOrNull()

    /** Map (Hz, dB) filters onto the closest built-in band layout. */
    fun buildState(filters: List<Pair<Double, Double>>, preampDb: Double): EqState {
        // Prefer an exact (or near-exact) band-count match on frequencies
        val exact = BandCount.entries.firstOrNull { bc ->
            val freqs = Frequencies.forCount(bc)
            filters.size == freqs.size &&
                filters.sortedBy { it.first }.map { it.first }
                    .zip(freqs.sorted().map { it.toDouble() })
                    .all { (f, hz) -> abs(f - hz) / hz < 0.06 }
        }
        val count = exact ?: when {
            filters.size <= 5 -> BandCount.BAND_5
            filters.size <= 10 -> BandCount.BAND_10
            filters.size <= 15 -> BandCount.BAND_15
            else -> BandCount.BAND_31
        }
        val freqs = Frequencies.forCount(count)
        val gainsMb = IntArray(freqs.size)

        // If counts match, map sorted→sorted (AutoEQ order). Else nearest-frequency.
        if (filters.size == freqs.size) {
            val sortedF = filters.sortedBy { it.first }
            val order = freqs.withIndex().sortedBy { it.value }
            order.forEachIndexed { i, (idx, _) ->
                gainsMb[idx] = (sortedF[i].second * 100.0).roundToInt()
                    .coerceIn(EqBand.MIN_MB, EqBand.MAX_MB)
            }
        } else {
            for ((hz, db) in filters) {
                val idx = freqs.indices.minBy { abs(freqs[it] - hz) }
                // stronger filter wins if two map to the same band
                val mb = (db * 100.0).roundToInt().coerceIn(EqBand.MIN_MB, EqBand.MAX_MB)
                if (abs(mb) >= abs(gainsMb[idx])) gainsMb[idx] = mb
            }
        }

        val preampMb = (preampDb * 100.0).roundToInt().coerceIn(EqBand.MIN_MB, EqBand.MAX_MB)
        return EqState(
            enabled = true,
            bandCount = count,
            bands = freqs.mapIndexed { i, hz -> EqBand(hz, gainsMb[i]) },
            preampMb = preampMb,
        )
    }
}
