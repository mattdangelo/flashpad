package com.mattdangelo.flashpad.ui

import android.view.RoundedCorner
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.AbsoluteRoundedCornerShape
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mattdangelo.flashpad.R
import com.mattdangelo.flashpad.ui.theme.FlashpadTheme

internal val PAD_MARGIN = 22.dp
private val PAD_MIN_CORNER_RADIUS = 10.dp

// Rounds the pad's corners to follow the display's rounded corners, inset by the pad margin
@Composable
private fun rememberPadShape(): Shape {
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

        AbsoluteRoundedCornerShape(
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
    sosActive: Boolean,
    onPadBrightnessChange: (Float) -> Unit,
    onSosToggle: () -> Unit
) {
    val currentOnPadBrightnessChange by rememberUpdatedState(onPadBrightnessChange)
    val padDescription = stringResource(R.string.pad_description)

    Box(modifier = Modifier
        .fillMaxSize()
        .statusBarsPadding()
        // The status bar area already leaves a gap above the pad, so it needs no margin at the top
        .padding(start = PAD_MARGIN, end = PAD_MARGIN, bottom = PAD_MARGIN)
        .clip(rememberPadShape())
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
            SunIcon(brightness = brightness, padColor = padColor)
        }
        Text(
            text = stringResource(R.string.sos),
            color = if (sosActive) Color.White else Color.LightGray,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .align(Alignment.TopStart)
                // A switch, so screen readers announce it as one along with whether it's on
                .toggleable(
                    value = sosActive,
                    interactionSource = null,
                    indication = null,
                    role = Role.Switch,
                    onValueChange = { onSosToggle() }
                )
                .padding(start = 24.dp, top = 16.dp, end = 16.dp, bottom = 16.dp)
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF000000)
@Composable
private fun FlashPadPreview() {
    FlashpadTheme {
        FlashPad(brightness = 0.5F, sosActive = false, onPadBrightnessChange = {}, onSosToggle = {})
    }
}
