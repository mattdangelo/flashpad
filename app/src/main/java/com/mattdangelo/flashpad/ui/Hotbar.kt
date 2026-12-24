package com.mattdangelo.flashpad.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.sp
import com.mattdangelo.flashpad.PresetSlot
import com.mattdangelo.flashpad.R
import com.mattdangelo.flashpad.ui.theme.FlashpadTheme
import kotlinx.coroutines.delay

private val RECORD_RED = Color(0xFFFF5252)
// Material's guidelines: 24dp icons, and touch targets at least 48dp square
private val RECORD_ICON_SIZE = 24.dp
private val MIN_TOUCH_TARGET = 48.dp
private val HOTBAR_FONT_SIZE = 20.sp
private val ITEM_PADDING = 4.dp

// The least distance from the pad's edges to the centre of the items at each end, for pads with small or square
// corners, where centring on the corner would push them against the edge
private val MIN_CORNER_INSET = 32.dp
private val RECORD_RING_WIDTH = 2.dp

// How long a long-pressed preset waits for the tap that confirms deleting it
private const val DELETE_CONFIRM_MS = 3000L

// The bar along the top of the pad: SOS, then the recorded presets, with the record button at the far end
@Composable
fun Hotbar(
    presetCount: Int,
    playing: PresetSlot?,
    recording: Boolean,
    canRecord: Boolean,
    onPresetToggle: (PresetSlot) -> Unit,
    onPresetDelete: (Int) -> Unit,
    onRecordToggle: () -> Unit,
    // The radii of the pad's top corners, at the hotbar's start and end
    startCornerRadius: Dp,
    endCornerRadius: Dp,
    modifier: Modifier = Modifier
) {
    // The record button is centred on the centre of its corner's curve, so its ring is concentric with the corner and
    // evenly spaced from it. SOS sits on the same line, as far in from its edge as the ring is from the other edge.
    val startInset = max(startCornerRadius, MIN_CORNER_INSET)
    val endInset = max(endCornerRadius, MIN_CORNER_INSET)
    val centreFromTop = max(startInset, endInset)

    // The preset that was long-pressed, which shows a cross until it's tapped again to delete it
    var pendingDelete by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(pendingDelete) {
        if (pendingDelete != null) {
            delay(DELETE_CONFIRM_MS)
            pendingDelete = null
        }
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .padding(
                start = startInset - RECORD_ICON_SIZE / 2 - ITEM_PADDING,
                top = centreFromTop - MIN_TOUCH_TARGET / 2,
                end = endInset - MIN_TOUCH_TARGET / 2
            )
    ) {
        // The presets scroll if they don't fit (e.g. with a very large font size), so the record button stays on screen
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .weight(1F)
                .horizontalScroll(rememberScrollState())
        ) {
            HotbarLabel(
                text = stringResource(R.string.sos),
                active = playing == PresetSlot.Sos,
                modifier = Modifier
                    // A switch, so screen readers announce it as one along with whether it's on
                    .toggleable(
                        value = playing == PresetSlot.Sos,
                        interactionSource = null,
                        indication = null,
                        role = Role.Switch,
                        onValueChange = {
                            pendingDelete = null
                            onPresetToggle(PresetSlot.Sos)
                        }
                    )
            )

            repeat(presetCount) { index ->
                val slot = PresetSlot.Recorded(index)
                val confirmingDelete = pendingDelete == index
                val description = if (confirmingDelete) {
                    stringResource(R.string.confirm_delete_preset, index + 1)
                } else {
                    stringResource(R.string.preset_description, index + 1)
                }

                HotbarLabel(
                    text = if (confirmingDelete) "✕" else (index + 1).toString(),
                    active = playing == slot,
                    color = if (confirmingDelete) RECORD_RED else null,
                    modifier = Modifier
                        .combinedClickable(
                            interactionSource = null,
                            indication = null,
                            role = Role.Switch,
                            onLongClickLabel = stringResource(R.string.delete_preset),
                            onLongClick = { pendingDelete = index },
                            onClick = {
                                pendingDelete = null
                                if (confirmingDelete) onPresetDelete(index) else onPresetToggle(slot)
                            }
                        )
                        .semantics {
                            contentDescription = description
                            toggleableState = ToggleableState(playing == slot)
                        }
                )
            }
        }

        val recordDescription = stringResource(R.string.record_preset)
        HotbarItem(
            modifier = Modifier
                .toggleable(
                    value = recording,
                    enabled = recording || canRecord,
                    interactionSource = null,
                    indication = null,
                    role = Role.Switch,
                    onValueChange = {
                        pendingDelete = null
                        onRecordToggle()
                    }
                )
                .semantics { contentDescription = recordDescription }
        ) {
            RecordIcon(recording = recording, enabled = recording || canRecord)
        }
    }
}

@Composable
private fun HotbarLabel(
    text: String,
    active: Boolean,
    modifier: Modifier = Modifier,
    color: Color? = null
) {
    HotbarItem(modifier = modifier) {
        Text(
            text = text,
            color = color ?: if (active) Color.White else Color.LightGray,
            fontSize = HOTBAR_FONT_SIZE,
            fontWeight = FontWeight.Bold
        )
    }
}

// Gives each item in the hotbar a touch target of at least the minimum size, with its content in the middle
@Composable
private fun HotbarItem(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .sizeIn(minWidth = MIN_TOUCH_TARGET, minHeight = MIN_TOUCH_TARGET)
            .padding(horizontal = ITEM_PADDING)
    ) {
        content()
    }
}

// A record button: a dot inside a ring. It turns red with a pulsing dot while recording, and fades out when there's
// no room for another preset.
@Composable
private fun RecordIcon(recording: Boolean, enabled: Boolean, modifier: Modifier = Modifier) {
    val dotAlpha = if (recording) {
        val pulse by rememberInfiniteTransition(label = "record pulse").animateFloat(
            initialValue = 1F,
            targetValue = 0.3F,
            animationSpec = infiniteRepeatable(tween(durationMillis = 700), RepeatMode.Reverse),
            label = "record dot alpha"
        )
        pulse
    } else {
        1F
    }
    val color = when {
        recording -> RECORD_RED
        enabled -> Color.LightGray
        else -> Color.LightGray.copy(alpha = 0.35F)
    }

    Canvas(modifier = modifier.size(RECORD_ICON_SIZE)) {
        val ringWidth = RECORD_RING_WIDTH.toPx()
        val radius = size.minDimension / 2
        drawCircle(color = color, radius = radius - ringWidth / 2, style = Stroke(width = ringWidth))
        drawCircle(color = color.copy(alpha = color.alpha * dotAlpha), radius = radius * 0.55F)
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF444444)
@Composable
private fun HotbarPreview() {
    FlashpadTheme {
        Hotbar(
            presetCount = 3,
            playing = PresetSlot.Recorded(1),
            recording = false,
            canRecord = true,
            onPresetToggle = {},
            onPresetDelete = {},
            onRecordToggle = {},
            startCornerRadius = 42.dp,
            endCornerRadius = 42.dp
        )
    }
}
