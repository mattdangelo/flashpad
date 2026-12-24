package com.mattdangelo.flashpad

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mattdangelo.flashpad.ui.FlashPad
import com.mattdangelo.flashpad.ui.NoFlashlight
import com.mattdangelo.flashpad.ui.theme.FlashpadTheme

class MainActivity : ComponentActivity() {
    private val viewModel: FlashpadViewModel by viewModels { FlashpadViewModel.Factory }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge()
        WindowCompat.getInsetsController(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.navigationBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }

        setContent {
            FlashpadTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    if (viewModel.hasFlashlight) {
                        val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                        FlashPad(
                            brightness = uiState.brightness,
                            targetBrightness = uiState.targetBrightness,
                            presetCount = uiState.presets.size,
                            playing = uiState.playing,
                            recording = uiState.recording,
                            canRecord = uiState.canRecord,
                            onPadBrightnessChange = viewModel::setPadBrightness,
                            onPresetToggle = viewModel::togglePreset,
                            onPresetDelete = viewModel::deletePreset,
                            onRecordToggle = viewModel::toggleRecording
                        )
                    } else {
                        NoFlashlight()
                    }
                }
            }
        }
    }

    override fun onPause() {
        super.onPause()
        // Never leave the flashlight on while the app isn't in the foreground
        viewModel.turnOff()
    }
}
