package com.tuneq.eq

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EqStateTest {
    @Test
    fun flatDefaults() {
        val s = EqState.Flat
        assertEquals(10, s.bands.size)
        assertTrue(s.bands.all { it.gainMb == 0 })
    }

    @Test
    fun withGainClamps() {
        val s = EqState.Flat.withGain(0, 9999)
        assertEquals(EqBand.MAX_MB, s.bands[0].gainMb)
        val s2 = s.withGain(0, -9999)
        assertEquals(EqBand.MIN_MB, s2.bands[0].gainMb)
    }

    @Test
    fun bandCountChangePreservesGridSize() {
        val s = EqState.Flat.withBandCount(BandCount.BAND_31)
        assertEquals(31, s.bands.size)
        assertEquals(31, s.bandCount.value)
    }

    @Test
    fun presetRoundTrip() {
        val cfg = EngineConfig(eq = EqState.Flat.withGain(2, 300), presetId = "flat")
        val raw = PresetCodec.encode(cfg)
        val back = PresetCodec.decode(raw)
        assertEquals(cfg, back)
    }

    @Test
    fun curveEndsMatchBandGains() {
        val bands = listOf(EqBand(100, -500), EqBand(1000, 500))
        assertEquals(-500.0, CurveMath.gainAt(bands, 100.0), 0.01)
        assertEquals(500.0, CurveMath.gainAt(bands, 1000.0), 0.01)
    }
}
