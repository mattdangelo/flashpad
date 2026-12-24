package com.mattdangelo.flashpad

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PatternRecorderTest {
    private val recorder = PatternRecorder()

    @Test
    fun `records each brightness and how long it was held`() {
        recorder.onBrightnessChange(1F, 1000)
        recorder.onBrightnessChange(0F, 1200)
        recorder.onBrightnessChange(0.5F, 1500)
        recorder.onBrightnessChange(0F, 2000)

        assertEquals(
            Preset(listOf(FlashStep(1F, 200), FlashStep(0F, 300), FlashStep(0.5F, 500), FlashStep(0F, 700))),
            recorder.finish(2700)
        )
    }

    @Test
    fun `starts at the first press`() {
        recorder.onBrightnessChange(0F, 0)
        recorder.onBrightnessChange(1F, 5000)
        recorder.onBrightnessChange(0F, 5300)

        assertEquals(Preset(listOf(FlashStep(1F, 300), FlashStep(0F, 100))), recorder.finish(5400))
    }

    @Test
    fun `positions that round to the same brightness are one step`() {
        recorder.onBrightnessChange(0.501F, 0)
        recorder.onBrightnessChange(0.502F, 100)
        recorder.onBrightnessChange(0.498F, 200)

        assertEquals(Preset(listOf(FlashStep(0.5F, 300))), recorder.finish(300))
    }

    @Test
    fun `changes within the same millisecond leave no step`() {
        recorder.onBrightnessChange(1F, 0)
        recorder.onBrightnessChange(0.3F, 300)
        recorder.onBrightnessChange(1F, 300)

        assertEquals(Preset(listOf(FlashStep(1F, 600))), recorder.finish(600))
    }

    @Test
    fun `nothing is kept without a press`() {
        recorder.onBrightnessChange(0F, 0)
        assertNull(recorder.finish(1000))
    }

    @Test
    fun `an accidental tap is not kept`() {
        recorder.onBrightnessChange(1F, 0)
        recorder.onBrightnessChange(0F, 50)
        assertNull(recorder.finish(MIN_RECORDING_MS - 1))
    }

    @Test
    fun `starts again empty after finishing`() {
        recorder.onBrightnessChange(1F, 0)
        recorder.finish(1000)

        recorder.onBrightnessChange(0.2F, 2000)
        assertEquals(Preset(listOf(FlashStep(0.2F, 500))), recorder.finish(2500))
    }
}
