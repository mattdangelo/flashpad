package com.mattdangelo.flashpad

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.kotlin.clearInvocations
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

// Keeps presets in memory, the way PresetRepository keeps them on disk
private class FakePresetStore : PresetStore {
    override val presets = MutableStateFlow(emptyList<Preset>())

    override suspend fun add(preset: Preset) {
        presets.value += preset
    }

    override suspend fun delete(index: Int) {
        presets.value = presets.value.filterIndexed { i, _ -> i != index }
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class FlashpadViewModelTest {
    private val rampDuration = SOS_RAMP_STEPS * SOS_RAMP_STEP_DURATION
    private val dispatcher = StandardTestDispatcher()
    private val flashlightManager = mock<FlashlightManager> {
        on { hasFlashlight } doReturn true
        on { defaultFlashlightBrightness } doReturn 0.4F
    }
    private val presetStore = FakePresetStore()
    private lateinit var viewModel: FlashpadViewModel

    private val flash = Preset(listOf(FlashStep(0.8F, 300), FlashStep(0F, 500)))

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        viewModel = FlashpadViewModel(flashlightManager, presetStore, clock = { dispatcher.scheduler.currentTime })
    }

    // A preset left playing loops forever, which would keep runTest advancing time until it times out
    private fun runViewModelTest(testBody: suspend TestScope.() -> Unit) = runTest(dispatcher) {
        testBody()
        viewModel.turnOff()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `pad brightness is passed to the flashlight`() {
        viewModel.setPadBrightness(0.7F)

        verify(flashlightManager).setFlashlightBrightness(0.7F)
        assertEquals(0.7F, viewModel.uiState.value.brightness)
        assertEquals(0.7F, viewModel.uiState.value.targetBrightness)
    }

    @Test
    fun `SOS flashes at the default brightness and hands back to the pad when stopped`() = runViewModelTest {
        viewModel.setPadBrightness(0.2F)
        viewModel.togglePreset(PresetSlot.Sos)
        runCurrent()
        assertEquals(PresetSlot.Sos, viewModel.uiState.value.playing)

        // The first flash fades in to the default brightness
        advanceTimeBy(rampDuration)
        assertEquals(0.4F, viewModel.uiState.value.brightness)

        // First flash ends and fades back to the pad for the gap before the next one
        advanceTimeBy(SOS_PATTERN[0])
        assertEquals(0.2F, viewModel.uiState.value.brightness)

        viewModel.togglePreset(PresetSlot.Sos)
        assertNull(viewModel.uiState.value.playing)
        assertEquals(0.2F, viewModel.uiState.value.brightness)
    }

    @Test
    fun `SOS flashes fade in and out without changing the pattern timing`() = runViewModelTest {
        viewModel.togglePreset(PresetSlot.Sos)
        runCurrent()

        // Partway through the fade in, the flashlight and the pad are between off and the default brightness
        val fadingIn = viewModel.uiState.value.brightness
        assertTrue(fadingIn > 0F && fadingIn < 0.4F)
        verify(flashlightManager).setFlashlightBrightness(fadingIn)
        // while the target is already the full flash
        assertEquals(0.4F, viewModel.uiState.value.targetBrightness)

        // The fade out starts when the first flash's time is up
        advanceTimeBy(SOS_PATTERN[0])
        runCurrent()
        val fadingOut = viewModel.uiState.value.brightness
        assertTrue(fadingOut > 0F && fadingOut < 0.4F)
        assertEquals(0F, viewModel.uiState.value.targetBrightness)

        advanceTimeBy(rampDuration)
        assertEquals(0F, viewModel.uiState.value.brightness)
    }

    @Test
    fun `pressing the pad while a preset plays can only make the flashlight brighter`() = runViewModelTest {
        presetStore.presets.value = listOf(Preset(listOf(FlashStep(0.05F, 300), FlashStep(0F, 500))))
        runCurrent()
        viewModel.togglePreset(PresetSlot.Recorded(0))
        runCurrent()
        assertEquals(0.05F, viewModel.uiState.value.brightness)

        // A dim step doesn't override a brighter press
        viewModel.setPadBrightness(0.7F)
        verify(flashlightManager).setFlashlightBrightness(0.7F)
        assertEquals(0.7F, viewModel.uiState.value.brightness)

        // Releasing the pad goes back to the preset
        viewModel.setPadBrightness(0F)
        assertEquals(0.05F, viewModel.uiState.value.brightness)
    }

    @Test
    fun `turning off stops SOS and the pad`() = runViewModelTest {
        viewModel.setPadBrightness(0.7F)
        viewModel.togglePreset(PresetSlot.Sos)
        runCurrent()
        clearInvocations(flashlightManager)

        viewModel.turnOff()

        verify(flashlightManager).setFlashlightBrightness(0F)
        assertEquals(FlashpadUiState(), viewModel.uiState.value)
    }

    @Test
    fun `recording saves the pad's brightness over time as a preset`() = runViewModelTest {
        runCurrent()
        viewModel.toggleRecording()
        assertTrue(viewModel.uiState.value.recording)

        advanceTimeBy(2000)
        viewModel.setPadBrightness(0.8F)
        advanceTimeBy(300)
        viewModel.setPadBrightness(0F)
        advanceTimeBy(500)
        viewModel.toggleRecording()
        runCurrent()

        assertFalse(viewModel.uiState.value.recording)
        assertEquals(listOf(flash), viewModel.uiState.value.presets)
    }

    @Test
    fun `a recording with no presses isn't saved`() = runViewModelTest {
        viewModel.toggleRecording()
        advanceTimeBy(1000)
        viewModel.toggleRecording()
        runCurrent()

        assertEquals(emptyList<Preset>(), viewModel.uiState.value.presets)
    }

    @Test
    fun `recording stops and saves on its own after the time limit`() = runViewModelTest {
        viewModel.toggleRecording()
        viewModel.setPadBrightness(1F)
        advanceTimeBy(MAX_RECORDING_MS + 1)

        assertFalse(viewModel.uiState.value.recording)
        assertEquals(listOf(Preset(listOf(FlashStep(1F, MAX_RECORDING_MS)))), viewModel.uiState.value.presets)
    }

    @Test
    fun `recorded presets play their steps on a loop`() = runViewModelTest {
        presetStore.presets.value = listOf(flash)
        runCurrent()

        viewModel.togglePreset(PresetSlot.Recorded(0))
        runCurrent()
        assertEquals(PresetSlot.Recorded(0), viewModel.uiState.value.playing)
        assertEquals(0.8F, viewModel.uiState.value.brightness)

        advanceTimeBy(301)
        assertEquals(0F, viewModel.uiState.value.brightness)

        // Back to the start of the pattern
        advanceTimeBy(500)
        assertEquals(0.8F, viewModel.uiState.value.brightness)
    }

    @Test
    fun `playing a preset stops the one that was playing`() = runViewModelTest {
        presetStore.presets.value = listOf(flash)
        runCurrent()
        viewModel.togglePreset(PresetSlot.Sos)
        runCurrent()

        viewModel.togglePreset(PresetSlot.Recorded(0))
        runCurrent()

        assertEquals(PresetSlot.Recorded(0), viewModel.uiState.value.playing)
        assertEquals(0.8F, viewModel.uiState.value.brightness)
    }

    @Test
    fun `recording stops playback, and playing abandons a recording`() = runViewModelTest {
        viewModel.togglePreset(PresetSlot.Sos)
        runCurrent()

        viewModel.toggleRecording()
        assertNull(viewModel.uiState.value.playing)

        viewModel.setPadBrightness(1F)
        advanceTimeBy(1000)
        viewModel.togglePreset(PresetSlot.Sos)
        runCurrent()

        assertFalse(viewModel.uiState.value.recording)
        assertEquals(PresetSlot.Sos, viewModel.uiState.value.playing)
        assertEquals(emptyList<Preset>(), viewModel.uiState.value.presets)
    }

    @Test
    fun `can't record once every slot is taken`() = runViewModelTest {
        presetStore.presets.value = List(MAX_PRESETS) { flash }
        runCurrent()

        assertFalse(viewModel.uiState.value.canRecord)
        viewModel.toggleRecording()
        assertFalse(viewModel.uiState.value.recording)
    }

    @Test
    fun `deleting a preset stops it if it's playing and keeps track of the one playing after it`() = runViewModelTest {
        presetStore.presets.value = listOf(flash, flash, flash)
        runCurrent()

        viewModel.togglePreset(PresetSlot.Recorded(2))
        runCurrent()
        viewModel.deletePreset(0)
        runCurrent()
        assertEquals(2, viewModel.uiState.value.presets.size)
        assertEquals(PresetSlot.Recorded(1), viewModel.uiState.value.playing)

        viewModel.deletePreset(1)
        runCurrent()
        assertEquals(1, viewModel.uiState.value.presets.size)
        assertNull(viewModel.uiState.value.playing)
    }

    @Test
    fun `reports whether the device has a flashlight`() {
        whenever(flashlightManager.hasFlashlight).thenReturn(false)
        assertFalse(viewModel.hasFlashlight)
    }
}
