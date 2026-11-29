package com.mattdangelo.flashpad

import android.content.Context
import android.content.pm.PackageManager
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.util.Log
import kotlin.math.ceil

class FlashlightManager internal constructor(
    private val cameraManager: CameraManager,
    private val torch: Torch?
) {
    // The camera that owns the flashlight, and the strength levels it supports
    internal data class Torch(val cameraId: String, val maxStrength: Int, val defaultStrength: Int)

    companion object {
        private const val TAG = "FlashlightManager"

        @Volatile
        private var instance: FlashlightManager? = null

        fun getInstance(context: Context): FlashlightManager {
            return instance ?: synchronized(this) {
                instance ?: create(context.applicationContext).also { instance = it }
            }
        }

        private fun create(context: Context): FlashlightManager {
            val cameraManager = context.getSystemService(CameraManager::class.java)
            val hasFlash = context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_FLASH)
            val manager = FlashlightManager(cameraManager, if (hasFlash) findBackTorch(cameraManager) else null)

            // Keep track of the torch state when it is changed outside the app, e.g. from Quick Settings
            if (manager.hasFlashlight) {
                cameraManager.registerTorchCallback(context.mainExecutor, manager.torchCallback)
            }
            return manager
        }

        private fun findBackTorch(cameraManager: CameraManager): Torch? {
            try {
                for (id in cameraManager.cameraIdList) {
                    val characteristics = cameraManager.getCameraCharacteristics(id)
                    val flashAvailable = characteristics.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                    val lensFacing = characteristics.get(CameraCharacteristics.LENS_FACING)

                    if (flashAvailable && lensFacing == CameraCharacteristics.LENS_FACING_BACK) {
                        // Devices without brightness control report a single strength level
                        return Torch(
                            cameraId = id,
                            maxStrength = characteristics.get(CameraCharacteristics.FLASH_INFO_STRENGTH_MAXIMUM_LEVEL) ?: 1,
                            defaultStrength = characteristics.get(CameraCharacteristics.FLASH_INFO_STRENGTH_DEFAULT_LEVEL) ?: 1
                        )
                    }
                }
            } catch (e: CameraAccessException) {
                Log.e(TAG, "Unable to find a camera with a flashlight", e)
            }
            return null
        }
    }

    // The strength the torch is currently set to, 0 when it is off
    private var currentStrength = 0

    internal val torchCallback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            if (cameraId != torch?.cameraId) return
            currentStrength = if (enabled) cameraManager.getTorchStrengthLevel(cameraId) else 0
        }

        override fun onTorchStrengthLevelChanged(cameraId: String, newStrengthLevel: Int) {
            if (cameraId != torch?.cameraId) return
            currentStrength = newStrengthLevel
        }
    }

    val hasFlashlight: Boolean
        get() = torch != null

    // The device's default torch brightness, normalized to 0-1
    val defaultFlashlightBrightness: Float
        get() = torch?.let { it.defaultStrength.toFloat() / it.maxStrength } ?: 0F

    // Sets the flashlight brightness from 0 (off) to 1 (maximum strength)
    fun setFlashlightBrightness(brightness: Float) {
        val torch = torch ?: return
        // Round up so that any brightness above 0 turns the flashlight on
        val strength = ceil(brightness.coerceIn(0F, 1F) * torch.maxStrength).toInt()
        // Each change is a call to the camera service, so skip ones that wouldn't change anything
        if (strength == currentStrength) return

        try {
            if (strength == 0) {
                cameraManager.setTorchMode(torch.cameraId, false)
            } else {
                cameraManager.turnOnTorchWithStrengthLevel(torch.cameraId, strength)
            }
            currentStrength = strength
        } catch (e: CameraAccessException) {
            Log.e(TAG, "Unable to set the flashlight brightness", e)
        }
    }
}
