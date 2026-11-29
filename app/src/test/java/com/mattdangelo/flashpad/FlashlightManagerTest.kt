package com.mattdangelo.flashpad

import android.hardware.camera2.CameraManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.whenever

class FlashlightManagerTest {
    private val cameraManager = mock<CameraManager>()
    private val torch = FlashlightManager.Torch(cameraId = "0", maxStrength = 10, defaultStrength = 4)

    @Test
    fun `does nothing on a device without a flashlight`() {
        val manager = FlashlightManager(cameraManager, torch = null)

        assertFalse(manager.hasFlashlight)
        manager.setFlashlightBrightness(1F)
        verifyNoInteractions(cameraManager)
    }

    @Test
    fun `normalizes the default brightness`() {
        val manager = FlashlightManager(cameraManager, torch)

        assertTrue(manager.hasFlashlight)
        assertEquals(0.4F, manager.defaultFlashlightBrightness, 0.0001F)
    }

    @Test
    fun `rounds any brightness above zero up to a strength level`() {
        val manager = FlashlightManager(cameraManager, torch)

        manager.setFlashlightBrightness(0.01F)
        verify(cameraManager).turnOnTorchWithStrengthLevel("0", 1)
    }

    @Test
    fun `turns the torch off at zero brightness`() {
        val manager = FlashlightManager(cameraManager, torch)

        manager.setFlashlightBrightness(1F)
        manager.setFlashlightBrightness(0F)
        verify(cameraManager).turnOnTorchWithStrengthLevel("0", 10)
        verify(cameraManager).setTorchMode("0", false)
    }

    @Test
    fun `skips updates that don't change the strength level`() {
        val manager = FlashlightManager(cameraManager, torch)

        manager.setFlashlightBrightness(0.51F)
        manager.setFlashlightBrightness(0.55F)
        manager.setFlashlightBrightness(0.6F)
        verify(cameraManager, times(1)).turnOnTorchWithStrengthLevel("0", 6)

        // Already off, so there's nothing to do
        FlashlightManager(cameraManager, torch).setFlashlightBrightness(0F)
        verify(cameraManager, never()).setTorchMode(any(), any())
    }

    @Test
    fun `follows torch changes made outside the app`() {
        val manager = FlashlightManager(cameraManager, torch)
        whenever(cameraManager.getTorchStrengthLevel("0")).thenReturn(4)

        // Turned on from Quick Settings, so turning it off again needs a call
        manager.torchCallback.onTorchModeChanged("0", true)
        manager.setFlashlightBrightness(0F)
        verify(cameraManager).setTorchMode("0", false)

        // Turned off from Quick Settings, so turning it back on needs a call
        manager.setFlashlightBrightness(1F)
        manager.torchCallback.onTorchModeChanged("0", false)
        manager.setFlashlightBrightness(1F)
        verify(cameraManager, times(2)).turnOnTorchWithStrengthLevel("0", 10)
    }
}
