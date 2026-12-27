package com.mattdangelo.flashpad.ui

import android.view.RoundedCorner
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.AbsoluteRoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.mattdangelo.flashpad.PresetSlot
import com.mattdangelo.flashpad.R
import com.mattdangelo.flashpad.ui.theme.FlashpadTheme

internal val PAD_MARGIN = 22.dp
private val PAD_MIN_CORNER_RADIUS = 10.dp

// The radius of each of the pad's corners
private data class PadCorners(val topLeft: Dp, val topRight: Dp, val bottomRight: Dp, val bottomLeft: Dp) {
    val shape: Shape
        get() = AbsoluteRoundedCornerShape(topLeft, topRight, bottomRight, bottomLeft)
}

// Rounds the pad's corners to follow the display's rounded corners, inset by the pad margin
@Composable
private fun rememberPadCorners(): PadCorners {
    val view = LocalView.current
    val density = LocalDensity.current
    val configuration = LocalConfiguration.current

    return remember(view, density, configuration) {
        // The view isn't attached to a display in previews
        val display = view.display

        fun cornerRadius(position: Int): Dp {
            val displayRadius = with(density) { (display?.getRoundedCorner(position)?.radius ?: 0).toDp() }
            return (displayRadius - PAD_MARGIN).coerceAtLeast(PAD_MIN_CORNER_RADIUS)
        }

        PadCorners(
            topLeft = cornerRadius(RoundedCorner.POSITION_TOP_LEFT),
            topRight = cornerRadius(RoundedCorner.POSITION_TOP_RIGHT),
            bottomRight = cornerRadius(RoundedCorner.POSITION_BOTTOM_RIGHT),
            bottomLeft = cornerRadius(RoundedCorner.POSITION_BOTTOM_LEFT)
        )
    }
}

@Composable
fun FlashPad(
    brightness: Float,
    // Lights the sun's rays, so they show a whole SOS flash at once rather than one at a time as it fades in
    targetBrightness: Float,
    presetCount: Int,
    playing: PresetSlot?,
    recording: Boolean,
    canRecord: Boolean,
    onPadBrightnessChange: (Float) -> Unit,
    onPresetToggle: (PresetSlot) -> Unit,
    onPresetDelete: (Int) -> Unit,
    onRecordToggle: () -> Unit
) {
    val currentOnPadBrightnessChange by rememberUpdatedState(onPadBrightnessChange)
    val padDescription = stringResource(R.string.pad_description)
    val padCorners = rememberPadCorners()
    val leftToRight = LocalLayoutDirection.current == LayoutDirection.Ltr
    val statusBars = WindowInsets.statusBars

    Box(modifier = Modifier
        .fillMaxSize()
        .statusBarsPadding()
        // The status bar area already leaves a gap above the pad, so it needs no margin at the top
        .padding(start = PAD_MARGIN, end = PAD_MARGIN, bottom = PAD_MARGIN)
        .clip(padCorners.shape)
    ) {
        val padColor = lerp(Color.DarkGray, Color.LightGray, brightness)

        Box(contentAlignment = Alignment.Center, modifier = Modifier
            .fillMaxSize()
            .background(padColor)
            .semantics { contentDescription = padDescription }
            .pointerInput(Unit) {
                // The higher up the pad is pressed, the brighter the flashlight
                fun brightnessAt(change: PointerInputChange) =
                    ((size.height - change.position.y) / size.height).coerceIn(0F, 1F)

                awaitEachGesture {
                    val down = awaitFirstDown()
                    try {
                        var change: PointerInputChange? = down
                        while (change != null && change.pressed) {
                            currentOnPadBrightnessChange(brightnessAt(change))
                            change.consume()
                            change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                        }
                    } finally {
                        currentOnPadBrightnessChange(0F)
                    }
                }
            }
        ) {
            // The pad starts below the status bar but ends a margin above the bottom, so its middle is below the
            // window's. Raise the sun to the window's middle, where the splash screen draws it, so it doesn't jump.
            SunIcon(brightness = targetBrightness, padColor = padColor, modifier = Modifier.offset {
                IntOffset(0, (PAD_MARGIN.roundToPx() - statusBars.getTop(this)) / 2)
            })
        }
        Hotbar(
            presetCount = presetCount,
            playing = playing,
            recording = recording,
            canRecord = canRecord,
            onPresetToggle = onPresetToggle,
            onPresetDelete = onPresetDelete,
            onRecordToggle = onRecordToggle,
            // The hotbar starts on the right in right-to-left languages
            startCornerRadius = if (leftToRight) padCorners.topLeft else padCorners.topRight,
            endCornerRadius = if (leftToRight) padCorners.topRight else padCorners.topLeft,
            modifier = Modifier.align(Alignment.TopStart)
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF000000)
@Composable
private fun FlashPadPreview() {
    FlashpadTheme {
        FlashPad(
            brightness = 0.5F,
            targetBrightness = 0.5F,
            presetCount = 2,
            playing = null,
            recording = false,
            canRecord = true,
            onPadBrightnessChange = {},
            onPresetToggle = {},
            onPresetDelete = {},
            onRecordToggle = {}
        )
    }
}
