package com.mattdangelo.flashpad

// Recordings shorter than this are most likely an accidental tap, so they aren't kept
internal const val MIN_RECORDING_MS = 250L

// Records the pad's brightness over time as the steps of a preset. Times are in milliseconds from any fixed point,
// e.g. SystemClock.uptimeMillis().
class PatternRecorder {
    private val steps = mutableListOf<FlashStep>()

    // The brightness of the step being recorded, null until the pad is first pressed
    private var stepBrightness: Float? = null
    private var stepStartMs = 0L

    fun onBrightnessChange(brightness: Float, timeMs: Long) {
        val level = quantizeBrightness(brightness)
        val current = stepBrightness

        if (current == null) {
            // Start at the first press, so the recording doesn't begin with the time it took to reach the pad
            if (level > 0F) startStep(level, timeMs)
            return
        }
        // Dragging reports many positions that round to the same brightness, and only changes need a step
        if (level == current) return

        endStep(timeMs)
        startStep(level, timeMs)
    }

    // Ends the recording, returning the preset, or null if there's nothing worth keeping.
    // The time since the last change becomes the final step, so the gap before stopping is the gap before a repeat.
    fun finish(timeMs: Long): Preset? {
        if (stepBrightness == null) return null
        endStep(timeMs)
        stepBrightness = null

        val preset = Preset(steps.toList())
        steps.clear()
        return preset.takeIf { it.durationMs >= MIN_RECORDING_MS }
    }

    private fun startStep(brightness: Float, timeMs: Long) {
        stepBrightness = brightness
        stepStartMs = timeMs
    }

    private fun endStep(timeMs: Long) {
        val brightness = stepBrightness ?: return
        val durationMs = timeMs - stepStartMs
        // Changes within the same millisecond leave nothing to play
        if (durationMs <= 0) return

        val last = steps.lastOrNull()
        if (last != null && last.brightness == brightness) {
            // A step that was too short to keep can leave two steps at the same brightness next to each other
            steps[steps.lastIndex] = last.copy(durationMs = last.durationMs + durationMs)
        } else {
            steps += FlashStep(brightness, durationMs)
        }
    }
}
