package com.mattdangelo.flashpad.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin

private const val SUN_RAY_COUNT = 8
private val SUN_ICON_SIZE = 192.dp
private val SUN_CIRCLE_RADIUS = 36.dp
private val SUN_RAY_START = 54.dp
private val SUN_RAY_END = 81.dp
private val SUN_STROKE_WIDTH = 6.5.dp

// A sun whose rays light up in steps as the brightness rises, with the circle lighting up at full brightness
@Composable
fun SunIcon(brightness: Float, padColor: Color, modifier: Modifier = Modifier) {
    // The brightness range is split into equal steps: the lowest lights no rays, each step above lights one more,
    // and the top step lights every ray and the circle
    val litRays = (brightness * (SUN_RAY_COUNT + 1)).toInt().coerceIn(0, SUN_RAY_COUNT)
    val circleLit = litRays == SUN_RAY_COUNT

    // Slightly darker than the pad when unlit, slightly lighter when lit
    val unlitColor = lerp(padColor, Color.Black, 0.15F)
    val litColor = lerp(padColor, Color.White, 0.35F)

    Canvas(modifier = modifier.size(SUN_ICON_SIZE)) {
        val strokeWidth = SUN_STROKE_WIDTH.toPx()

        drawCircle(
            color = if (circleLit) litColor else unlitColor,
            radius = SUN_CIRCLE_RADIUS.toPx(),
            style = Stroke(width = strokeWidth)
        )

        // Rays light up clockwise, starting from the top
        for (i in 0 until SUN_RAY_COUNT) {
            val angle = Math.toRadians(i * 360.0 / SUN_RAY_COUNT - 90.0)
            val direction = Offset(cos(angle).toFloat(), sin(angle).toFloat())
            drawLine(
                color = if (i < litRays) litColor else unlitColor,
                start = center + direction * SUN_RAY_START.toPx(),
                end = center + direction * SUN_RAY_END.toPx(),
                strokeWidth = strokeWidth,
                cap = StrokeCap.Round
            )
        }
    }
}
