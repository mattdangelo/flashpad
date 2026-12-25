package com.mattdangelo.flashpad

import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

// Morse code SOS timings in milliseconds, alternating flash on / flash off
private const val SOS_UNIT = 200L
internal val SOS_PATTERN = listOf(
    // S
    1, 1, 1, 1, 1, 3,
    // O
    3, 1, 3, 1, 3, 3,
    // S, followed by the gap before the pattern repeats
    1, 1, 1, 1, 1, 7
).map { it * SOS_UNIT }

// Each SOS flash fades in and out over a few short steps, taken from the start of each step of the pattern
internal const val SOS_RAMP_STEPS = 4
internal const val SOS_RAMP_STEP_DURATION = 10L

// As many recorded presets as fit in the hotbar next to SOS on a narrow phone
const val MAX_PRESETS = 4

// Recording stops (and saves) on its own after this long, in case the user forgets it's running
internal const val MAX_RECORDING_MS = 60_000L

// A preset in the hotbar: the built-in SOS, or one the user recorded
sealed interface PresetSlot {
    data object Sos : PresetSlot
    data class Recorded(val index: Int) : PresetSlot
}

data class FlashpadUiState(
    // The brightness the flashlight is set to, from 0 (off) to 1 (maximum)
    val brightness: Float = 0F,
    // The brightness the flashlight is heading to, the same as brightness except while an SOS flash fades in or out
    val targetBrightness: Float = 0F,
    val presets: List<Preset> = emptyList(),
    val playing: PresetSlot? = null,
    val recording: Boolean = false
) {
    val canRecord: Boolean
        get() = presets.size < MAX_PRESETS
}

class FlashpadViewModel(
    private val flashlightManager: FlashlightManager,
    private val presetStore: PresetStore,
    // Timestamps for recordings, in milliseconds
    private val clock: () -> Long = SystemClock::uptimeMillis
) : ViewModel() {
    private val _uiState = MutableStateFlow(FlashpadUiState())
    val uiState: StateFlow<FlashpadUiState> = _uiState.asStateFlow()

    val hasFlashlight: Boolean
        get() = flashlightManager.hasFlashlight

    // SOS flashes at the device's default brightness, like the system flashlight
    private val sosPreset = Preset(SOS_PATTERN.mapIndexed { index, duration ->
        FlashStep(if (index % 2 == 0) flashlightManager.defaultFlashlightBrightness else 0F, duration)
    })

    // Brightness requested by the pad, 0 while it isn't being pressed
    private var padBrightness = 0F

    // Brightness of the playing preset's current step, 0 while nothing is playing
    private var playbackBrightness = 0F
    // The brightness the playing preset's current step is heading to, while it fades in or out
    private var playbackTarget = 0F
    private var playbackJob: Job? = null
    private var playing: PresetSlot? = null

    private var recorder: PatternRecorder? = null
    private var recordingTimeoutJob: Job? = null

    init {
        viewModelScope.launch {
            presetStore.presets.collect { presets -> _uiState.update { it.copy(presets = presets) } }
        }
    }

    fun setPadBrightness(brightness: Float) {
        padBrightness = brightness
        recorder?.onBrightnessChange(brightness, clock())
        updateFlashlight()
    }

    // Plays a preset on a loop, or stops it if it's already playing. Only one preset plays at a time.
    fun togglePreset(slot: PresetSlot) {
        if (slot == playing) {
            stopPlayback()
            return
        }
        val preset = when (slot) {
            PresetSlot.Sos -> sosPreset
            is PresetSlot.Recorded -> _uiState.value.presets.getOrNull(slot.index) ?: return
        }
        // SOS has to work straight away, so playing anything abandons a recording rather than waiting on it
        cancelRecording()
        stopPlayback()
        play(slot, preset)
    }

    fun toggleRecording() {
        if (recorder != null) stopRecording() else startRecording()
    }

    fun deletePreset(index: Int) {
        val current = playing
        if (current is PresetSlot.Recorded) {
            when {
                current.index == index -> stopPlayback()
                // The presets after the deleted one move down a place
                current.index > index -> playing = PresetSlot.Recorded(current.index - 1)
            }
        }
        updateFlashlight()
        viewModelScope.launch { presetStore.delete(index) }
    }

    // Turns the flashlight off, e.g. when the app goes into the background
    fun turnOff() {
        stopPlayback()
        cancelRecording()
        setPadBrightness(0F)
    }

    override fun onCleared() {
        turnOff()
    }

    private fun play(slot: PresetSlot, preset: Preset) {
        playing = slot
        // Only SOS fades: recorded presets play back the presses just as the user made them
        val rampSteps = if (slot == PresetSlot.Sos) SOS_RAMP_STEPS else 0
        playbackJob = viewModelScope.launch {
            while (true) {
                for (step in preset.steps) {
                    val start = playbackBrightness
                    playbackTarget = step.brightness
                    for (i in 1..rampSteps) {
                        playbackBrightness = start + (step.brightness - start) * i / rampSteps
                        updateFlashlight()
                        delay(SOS_RAMP_STEP_DURATION)
                    }
                    playbackBrightness = step.brightness
                    updateFlashlight()
                    delay(step.durationMs - rampSteps * SOS_RAMP_STEP_DURATION)
                }
            }
        }
        updateFlashlight()
    }

    private fun stopPlayback() {
        val job = playbackJob ?: return
        job.cancel()
        playbackJob = null
        playing = null
        playbackBrightness = 0F
        playbackTarget = 0F
        // Hand the flashlight back to the pad
        updateFlashlight()
    }

    private fun startRecording() {
        if (!_uiState.value.canRecord) return
        stopPlayback()
        recorder = PatternRecorder().apply { onBrightnessChange(padBrightness, clock()) }
        recordingTimeoutJob = viewModelScope.launch {
            delay(MAX_RECORDING_MS)
            stopRecording()
        }
        updateFlashlight()
    }

    private fun stopRecording() {
        val preset = recorder?.finish(clock())
        endRecording()
        if (preset != null) viewModelScope.launch { presetStore.add(preset) }
    }

    private fun cancelRecording() {
        if (recorder != null) endRecording()
    }

    private fun endRecording() {
        recorder = null
        recordingTimeoutJob?.cancel()
        recordingTimeoutJob = null
        updateFlashlight()
    }

    private fun updateFlashlight() {
        // The brighter of the playing preset and the pad, so pressing the pad can only add light while a preset
        // plays: it shows through the gaps, and a dim step of a preset never overrides a brighter press
        val brightness = maxOf(playbackBrightness, padBrightness)
        flashlightManager.setFlashlightBrightness(brightness)
        _uiState.update {
            it.copy(
                brightness = brightness,
                targetBrightness = maxOf(playbackTarget, padBrightness),
                playing = playing,
                recording = recorder != null
            )
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val application = checkNotNull(this[APPLICATION_KEY])
                FlashpadViewModel(FlashlightManager.getInstance(application), PresetRepository.create(application))
            }
        }
    }
}
