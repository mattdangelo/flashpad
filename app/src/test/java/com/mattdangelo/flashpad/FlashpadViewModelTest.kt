package com.mattdangelo.flashpad

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.kotlin.clearInvocations
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

@OptIn(ExperimentalCoroutinesApi::class)
class FlashpadViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val flashlightManager = mock<FlashlightManager> {
        on { hasFlashlight } doReturn true
        on { defaultFlashlightBrightness } doReturn 0.4F
    }
    private lateinit var viewModel: FlashpadViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        viewModel = FlashpadViewModel(flashlightManager)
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
    }

    @Test
    fun `SOS flashes at the default brightness and hands back to the pad when stopped`() = runTest(dispatcher) {
        viewModel.setPadBrightness(0.7F)
        viewModel.toggleSos()
        runCurrent()
        assertTrue(viewModel.uiState.value.sosActive)
        assertEquals(0.4F, viewModel.uiState.value.brightness)

        // First flash ends, then the gap before the next one
        advanceTimeBy(SOS_PATTERN[0] + 1)
        assertEquals(0.7F, viewModel.uiState.value.brightness)

        viewModel.toggleSos()
        assertFalse(viewModel.uiState.value.sosActive)
        assertEquals(0.7F, viewModel.uiState.value.brightness)
    }

    @Test
    fun `turning off stops SOS and the pad`() = runTest(dispatcher) {
        viewModel.setPadBrightness(0.7F)
        viewModel.toggleSos()
        runCurrent()
        clearInvocations(flashlightManager)

        viewModel.turnOff()

        verify(flashlightManager).setFlashlightBrightness(0F)
        assertEquals(FlashpadUiState(), viewModel.uiState.value)
    }

    @Test
    fun `reports whether the device has a flashlight`() {
        whenever(flashlightManager.hasFlashlight).thenReturn(false)
        assertFalse(viewModel.hasFlashlight)
    }
}
