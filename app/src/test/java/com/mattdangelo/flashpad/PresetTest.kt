package com.mattdangelo.flashpad

import org.junit.Assert.assertEquals
import org.junit.Test

class PresetTest {
    private val presets = listOf(
        Preset(listOf(FlashStep(1F, 200), FlashStep(0F, 200))),
        Preset(listOf(FlashStep(0.4F, 500), FlashStep(0F, 1000)))
    )

    @Test
    fun `presets are written as compact text`() {
        assertEquals("100:200,0:200;40:500,0:1000", encodePresets(presets))
    }

    @Test
    fun `presets read back the same as they were written`() {
        assertEquals(presets, decodePresets(encodePresets(presets)))
    }

    @Test
    fun `no presets are written as empty text`() {
        assertEquals("", encodePresets(emptyList()))
        assertEquals(emptyList<Preset>(), decodePresets(""))
    }

    @Test
    fun `presets that can't be read are left out`() {
        assertEquals(listOf(presets[1]), decodePresets("abc;40:500,0:1000;100:0;150:200;100"))
    }

    @Test
    fun `brightness is rounded to whole percent but never down to off`() {
        assertEquals(0.7F, quantizeBrightness(0.7012F))
        assertEquals(0.01F, quantizeBrightness(0.001F))
        assertEquals(0F, quantizeBrightness(0F))
        assertEquals(1F, quantizeBrightness(1.5F))
    }
}
