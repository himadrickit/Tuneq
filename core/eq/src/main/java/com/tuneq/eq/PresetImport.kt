package com.tuneq.eq

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Parses preset files into [EqState].
 *
 * Supported:
 *  1. Tuneq export JSON bundle (round-trip)
 *  2. AutoEQ / Poweramp **GraphicEQ** — `GraphicEQ: 20 -0.2; 21 -0.2; …`
 *  3. AutoEQ / Poweramp **ParametricEQ** — `Filter 1: ON PK Fc 31 Hz Gain 6.3 dB Q 1.41`
 *     (optional filter number; types PK/LS/HS/PEQ/…)
 *  4. Legacy graphic — `Preamp: -6.2 dB` + `Filter: ON 1.5 dB f 62 Hz`
 *  5. Plain lines — `250: -2.5` / `250 -2.5`
 *  6. JSON — `{preampDb, filters:[{hz,db}]}` or filters array
 */
object PresetImport {

    data class Result(
        val name: String,
        val state: EqState,
    )

    private val preampRe = Regex("""(?i)preamp\s*[:=]\s*(-?\d+(?:\.\d+)?)\s*dB?""")

    // GraphicEQ: 20 5.70; 25 5.45; …
    private val graphicEqHeaderRe = Regex("""(?i)GraphicEQ\s*:""")

    // Filter 1: ON PK Fc 31 Hz Gain 6.3 dB Q 1.41
    // Filter: ON PK Fc 50 Hz Gain -2.0 dB Q 0.70
    private val parametricRe = Regex(
        """(?i)Filter\s*(?:\d+)?\s*:\s*ON\s+\w+\s+Fc\s+(\d+(?:\.\d+)?)\s*Hz\s+Gain\s+(-?\d+(?:\.\d+)?)\s*dB"""
    )

    // Legacy: Filter: ON 1.5 dB f 62 Hz
    private val legacyGraphicRe = Regex(
        """(?i)Filter\s*(?:\d+)?\s*:\s*ON\s+(-?\d+(?:\.\d+)?)\s*dB\s+f\s+(\d+(?:\.\d+)?)\s*Hz"""
    )

    // "31: 0.5" / "31 0.5" / "31,0.5"
    private val plainRe = Regex("""^\s*(\d+(?:\.\d+)?)\s*[:\t, ]\s*(-?\d+(?:\.\d+)?)\s*$""")

    // freq + gain pairs inside a GraphicEQ body
    private val pairRe = Regex("""(-?\d+(?:\.\d+)?)\s+(-?\d+(?:\.\d+)?)""")

    // ── Tuneq bundle ────────────────────────────────────────────

    fun parseTuneqBundle(raw: String): List<Preset>? = runCatching {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        if (!trimmed.startsWith("[") && !trimmed.startsWith("{")) return null

        val json = PresetCodec.json
        val root = json.parseToJsonElement(trimmed)
        val elements = when (root) {
            is kotlinx.serialization.json.JsonArray -> root.toList()
            is kotlinx.serialization.json.JsonObject -> {
                val list = root["presets"] as? kotlinx.serialization.json.JsonArray
                when {
                    list != null -> list.toList()
                    root["state"] != null -> listOf(root)
                    else -> return null
                }
            }
            else -> return null
        }

        val presets = elements.mapNotNull { el ->
            val o = el as? kotlinx.serialization.json.JsonObject ?: return@mapNotNull null
            if (o["name"] == null || o["state"] == null) return@mapNotNull null
            runCatching { json.decodeFromJsonElement(Preset.serializer(), o) }.getOrNull()
        }
        presets.ifEmpty { null }
    }.getOrNull()

    fun toAutoEqText(state: EqState): String = buildString {
        append("Preamp: %.1f dB\n".format(state.preampMb / 100.0))
        state.bands.forEach { b ->
            append("Filter 1: ON PK Fc %d Hz Gain %.1f dB Q 1.41\n"
                .format(b.frequencyHz, b.gainMb / 100.0))
        }
    }

    /**
     * Turns a URI / filename / Note: value into a readable preset name.
     * Strips content-URI paths (`primary:Download/…`), compound extensions
     * (`.pa-eq-preset`, `.txt`, `.json`), and leftover punctuation.
     */
    fun cleanDisplayName(raw: String): String {
        var n = raw.trim()
        if (n.isEmpty()) return "Imported"
        // Content URI style only: "primary:Download/Name.txt" → "Name.txt"
        if (n.contains("://") || (n.contains(':') && (n.contains('/') || n.contains('\\')))) {
            n = n.substringAfterLast(':')
        }
        n = n.substringAfterLast('/').substringAfterLast('\\').ifBlank { n }
        // Compound / known extensions (longest first)
        val lower = n.lowercase()
        val exts = listOf(
            ".pa-eq-preset",
            ".peq-settings",
            ".poweramp-settings",
            ".txt",
            ".json",
            ".xml",
            ".eq",
            ".cfg",
        )
        for (ext in exts) {
            if (lower.endsWith(ext) && n.length > ext.length) {
                n = n.dropLast(ext.length)
                break
            }
        }
        // Underscores / dashes → space; collapse whitespace; trim punctuation
        n = n.replace(Regex("""[_\-\u2013\u2014]+"""), " ")
        n = n.replace(Regex("""\s+"""), " ").trim()
        n = n.trim(' ', '.', ',', ';', '_', '-')
        if (n.isEmpty()) return "Imported"
        // Soft cap so notification / list rows don't wrap forever
        return n.take(48).trim()
    }

    // ── Main entry ──────────────────────────────────────────────

    fun parse(text: String, fallbackName: String = "Imported"): Result? {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return null

        // 1) Tuneq export bundle
        parseTuneqBundle(trimmed)?.firstOrNull()?.let {
            return Result(it.name, it.state)
        }

        // 2) JSON — single PEQ object first, then multi-preset arrays
        if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
            parseJson(trimmed, fallbackName)?.let { return it }
            parseJsonPresets(trimmed, fallbackName)?.firstOrNull()?.let { return it }
        }

        val preampDb = preampRe.find(trimmed)?.groupValues?.get(1)?.toDoubleOrNull() ?: 0.0

        // 3) GraphicEQ: 20 x; 25 y; …
        val fromGraphicEq = parseGraphicEqBody(trimmed)

        // 4) Parametric Filter N: ON TYPE Fc …
        val fromParam = parametricRe.findAll(trimmed).mapNotNull { m ->
            val hz = m.groupValues[1].toDoubleOrNull() ?: return@mapNotNull null
            val db = m.groupValues[2].toDoubleOrNull() ?: return@mapNotNull null
            hz to db
        }.toMutableList()

        // 5) Legacy Filter: ON x dB f y Hz
        val fromLegacy = legacyGraphicRe.findAll(trimmed).mapNotNull { m ->
            val db = m.groupValues[1].toDoubleOrNull() ?: return@mapNotNull null
            val hz = m.groupValues[2].toDoubleOrNull() ?: return@mapNotNull null
            hz to db
        }.toMutableList()

        // 6) Plain freq:gain lines
        val fromPlain = mutableListOf<Pair<Double, Double>>()
        trimmed.lineSequence().forEach { line ->
            val t = line.trim()
            if (t.startsWith("Filter") || t.startsWith("Preamp") ||
                t.startsWith("GraphicEQ", ignoreCase = true) ||
                t.startsWith("#") || t.startsWith("AutoEQ") ||
                t.startsWith("Version") || t.startsWith("Reference") ||
                t.startsWith("Device") || t.startsWith("Include")
            ) return@forEach
            plainRe.find(t)?.let { m ->
                val hz = m.groupValues[1].toDoubleOrNull() ?: return@forEach
                val db = m.groupValues[2].toDoubleOrNull() ?: return@forEach
                if (hz in 10.0..25000.0) fromPlain += hz to db
            }
        }

        val filters = when {
            fromGraphicEq.isNotEmpty() -> fromGraphicEq
            fromParam.isNotEmpty() -> fromParam
            fromLegacy.isNotEmpty() -> fromLegacy
            fromPlain.isNotEmpty() -> fromPlain
            else -> return null
        }

        val name = trimmed.lineSequence()
            .map { it.trim() }
            .firstOrNull {
                it.startsWith("Note:", ignoreCase = true) ||
                    it.startsWith("name:", ignoreCase = true)
            }
            ?.substringAfter(':')
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?.let { cleanDisplayName(it) }
            ?: cleanDisplayName(fallbackName)

        return Result(name, buildState(filters, preampDb))
    }

    /**
     * Body after `GraphicEQ:` — semicolon (or newline) separated `freq gain` pairs.
     * Stops at Filter / Preamp / next section headers.
     */
    private fun parseGraphicEqBody(text: String): List<Pair<Double, Double>> {
        val header = graphicEqHeaderRe.find(text) ?: return emptyList()
        val start = header.range.last + 1
        var end = text.length
        for (kw in listOf("Filter", "Preamp", "Note:", "Device:", "Include:")) {
            val i = text.indexOf(kw, start, ignoreCase = true)
            if (i >= 0 && i < end) end = i
        }
        val body = text.substring(start, end)
        return pairRe.findAll(body).mapNotNull { m ->
            val hz = m.groupValues[1].toDoubleOrNull() ?: return@mapNotNull null
            val db = m.groupValues[2].toDoubleOrNull() ?: return@mapNotNull null
            if (hz in 10.0..25000.0) hz to db else null
        }.toList()
    }

    private fun parseJson(raw: String, fallbackName: String): Result? {
        val obj = runCatching { PresetCodec.json.parseToJsonElement(raw) }.getOrNull()
            as? kotlinx.serialization.json.JsonObject ?: return null
        return parseJsonObjectElement(obj, fallbackName)
    }

    /**
     * Poweramp Equalizer **PEQ** JSON — one object or an array of them
     * (`.peq-settings` / long-press export). Shape:
     * `{ "name": "…", "preamp": -6.5, "parametric": true,
     *    "bands": [{ "type": 3, "frequency": 31, "q": 1.41, "gain": 6.3 }] }`
     * Also accepts `{presets:[…]}` wrappers and Tuneq-style `filters`.
     */
    fun parseJsonPresets(raw: String, fallbackName: String): List<Result>? = runCatching {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        if (!trimmed.startsWith("{") && !trimmed.startsWith("[")) return null

        val root = PresetCodec.json.parseToJsonElement(trimmed)
        val elements: List<kotlinx.serialization.json.JsonElement> = when (root) {
            is kotlinx.serialization.json.JsonArray -> root.toList()
            is kotlinx.serialization.json.JsonObject -> {
                val list = root["presets"] as? kotlinx.serialization.json.JsonArray
                when {
                    list != null -> list.toList()
                    // Skip Tuneq bundles (handled earlier — they have "state")
                    root["state"] != null -> return null
                    else -> listOf(root)
                }
            }
            else -> return null
        }

        elements.mapNotNull { el ->
            val o = el as? kotlinx.serialization.json.JsonObject ?: return@mapNotNull null
            parseJsonObjectElement(o, fallbackName)
        }.ifEmpty { null }
    }.getOrNull()

    /** Single PEQ / AutoEQ-JSON object → [Result] (name + graphic-mapped state). */
    private fun parseJsonObjectElement(
        obj: kotlinx.serialization.json.JsonObject,
        fallbackName: String,
    ): Result? {
        val name = obj["name"]?.let { (it as? kotlinx.serialization.json.JsonPrimitive)?.content }
            ?.takeIf { it.isNotBlank() }
            ?: fallbackName

        fun primitiveDouble(vararg keys: String): Double? = keys.firstNotNullOfOrNull { k ->
            when (val v = obj[k]) {
                is kotlinx.serialization.json.JsonPrimitive -> v.content.toDoubleOrNull()
                else -> null
            }
        }
        val preampDb = primitiveDouble("preampDb", "preamp", "preamp_db") ?: 0.0

        val arr = obj["filters"] as? kotlinx.serialization.json.JsonArray
            ?: obj["bands"] as? kotlinx.serialization.json.JsonArray
            ?: return null

        val filters = arr.mapNotNull { el ->
            val o = el as? kotlinx.serialization.json.JsonObject ?: return@mapNotNull null
            fun num(vararg keys: String): Double? = keys.firstNotNullOfOrNull { k ->
                (o[k] as? kotlinx.serialization.json.JsonPrimitive)?.content?.toDoubleOrNull()
            }
            val hz = num("hz", "frequencyHz", "frequency", "freq", "f") ?: return@mapNotNull null
            val db = num("db", "gainDb", "gain", "g") ?: return@mapNotNull null
            val mb = num("gainMb")
            if (hz !in 10.0..25000.0) return@mapNotNull null
            hz to (mb?.let { it / 100.0 } ?: db)
        }
        if (filters.isEmpty()) return null
        return Result(cleanDisplayName(name), buildState(filters, preampDb))
    }

    /** Map (Hz, dB) filters onto the closest built-in band layout. */
    fun buildState(filters: List<Pair<Double, Double>>, preampDb: Double): EqState {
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
