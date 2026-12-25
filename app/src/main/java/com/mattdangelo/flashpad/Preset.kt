package com.mattdangelo.flashpad

import kotlin.math.roundToInt

// One step of a flash pattern: hold the flashlight at a brightness (0 is off, 1 is maximum) for a duration
data class FlashStep(val brightness: Float, val durationMs: Long)

// A flash pattern, played on a loop. Its last step is the gap before the pattern repeats.
data class Preset(val steps: List<FlashStep>) {
    val durationMs: Long
        get() = steps.sumOf { it.durationMs }
}

// Presets store brightness in whole percent: finer than any torch's strength levels, and short to write down
private fun brightnessToPercent(brightness: Float): Int {
    if (brightness <= 0F) return 0
    // Any brightness above 0 turns the flashlight on, so it must not round down to 0
    return (brightness.coerceAtMost(1F) * 100).roundToInt().coerceAtLeast(1)
}

// Rounds a brightness to the precision presets store it at
fun quantizeBrightness(brightness: Float): Float = brightnessToPercent(brightness) / 100F

// Presets are saved as text: steps written "<percent>:<ms>" joined by commas, presets joined by semicolons,
// e.g. "100:200,0:200;40:500,0:1000"
private const val STEP_SEPARATOR = ","
private const val PRESET_SEPARATOR = ";"
private const val FIELD_SEPARATOR = ":"

fun encodePresets(presets: List<Preset>): String = presets.joinToString(PRESET_SEPARATOR) { preset ->
    preset.steps.joinToString(STEP_SEPARATOR) { "${brightnessToPercent(it.brightness)}$FIELD_SEPARATOR${it.durationMs}" }
}

// Leaves out any preset that can't be read, rather than losing all of them
fun decodePresets(text: String): List<Preset> =
    text.split(PRESET_SEPARATOR).filter { it.isNotEmpty() }.mapNotNull(::decodePreset)

private fun decodePreset(text: String): Preset? {
    val steps = text.split(STEP_SEPARATOR).map { step ->
        val (percent, duration) = step.split(FIELD_SEPARATOR).takeIf { it.size == 2 } ?: return null
        val brightness = percent.toIntOrNull()?.takeIf { it in 0..100 } ?: return null
        val durationMs = duration.toLongOrNull()?.takeIf { it > 0 } ?: return null
        FlashStep(brightness / 100F, durationMs)
    }
    return Preset(steps)
}
