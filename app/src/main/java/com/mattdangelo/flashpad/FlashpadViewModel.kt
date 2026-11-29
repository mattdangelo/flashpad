package com.mattdangelo.flashpad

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

data class FlashpadUiState(
    // The brightness the flashlight is set to, from 0 (off) to 1 (maximum)
    val brightness: Float = 0F,
    val sosActive: Boolean = false
)

class FlashpadViewModel(private val flashlightManager: FlashlightManager) : ViewModel() {
    private val _uiState = MutableStateFlow(FlashpadUiState())
    val uiState: StateFlow<FlashpadUiState> = _uiState.asStateFlow()

    val hasFlashlight: Boolean
        get() = flashlightManager.hasFlashlight

    // Brightness requested by the pad, 0 while it isn't being pressed
    private var padBrightness = 0F
    private var sosFlashOn = false
    private var sosJob: Job? = null

    fun setPadBrightness(brightness: Float) {
        padBrightness = brightness
        updateFlashlight()
    }

    fun toggleSos() {
        if (sosJob != null) stopSos() else startSos()
    }

    // Turns the flashlight off, e.g. when the app goes into the background
    fun turnOff() {
        stopSos()
        setPadBrightness(0F)
    }

    override fun onCleared() {
        turnOff()
    }

    private fun startSos() {
        sosJob = viewModelScope.launch {
            while (true) {
                for ((index, duration) in SOS_PATTERN.withIndex()) {
                    sosFlashOn = index % 2 == 0
                    updateFlashlight()
                    delay(duration)
                }
            }
        }
        updateFlashlight()
    }

    private fun stopSos() {
        val job = sosJob ?: return
        job.cancel()
        sosJob = null
        sosFlashOn = false
        // Hand the flashlight back to the pad
        updateFlashlight()
    }

    private fun updateFlashlight() {
        // SOS flashes take precedence over the pad
        val brightness = if (sosFlashOn) flashlightManager.defaultFlashlightBrightness else padBrightness
        flashlightManager.setFlashlightBrightness(brightness)
        _uiState.update { it.copy(brightness = brightness, sosActive = sosJob != null) }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                FlashpadViewModel(FlashlightManager.getInstance(checkNotNull(this[APPLICATION_KEY])))
            }
        }
    }
}
