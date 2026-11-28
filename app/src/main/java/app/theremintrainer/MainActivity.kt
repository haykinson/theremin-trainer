package app.theremintrainer

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.theremintrainer.settings.SettingsStore
import app.theremintrainer.ui.TrainerScreen

class TrainerViewModel(app: Application) : AndroidViewModel(app) {
    val engine = TrainerEngine(app, SettingsStore(app))

    override fun onCleared() {
        engine.stop()
    }
}

class MainActivity : ComponentActivity() {
    private val viewModel: TrainerViewModel by viewModels()

    private val requestMic = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.engine.setPermissionGranted(granted)
        if (granted) viewModel.engine.start()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)

        setContent {
            val state by viewModel.engine.state.collectAsStateWithLifecycle()
            TrainerScreen(
                state = state,
                onKeyTap = viewModel.engine::onKeyTap,
                onSettingsChange = viewModel.engine::updateSettings,
                onSnapBack = viewModel.engine::snapBackView,
                onToggleMetronome = viewModel.engine::toggleMetronome,
                onChangeBpm = viewModel.engine::changeBpm,
                onRequestPermission = { requestMic.launch(Manifest.permission.RECORD_AUDIO) },
            )
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        // Hide the status and navigation bars; the window must be attached for this to stick.
        if (hasFocus) hideSystemBars()
    }

    private fun hideSystemBars() {
        WindowInsetsControllerCompat(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    override fun onStart() {
        super.onStart()
        if (hasMicPermission()) {
            viewModel.engine.start()
        } else {
            requestMic.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    override fun onStop() {
        // Stop listening and silence the tone whenever the app leaves the screen.
        viewModel.engine.stop()
        super.onStop()
    }

    private fun hasMicPermission() = ContextCompat.checkSelfPermission(
        this, Manifest.permission.RECORD_AUDIO
    ) == PackageManager.PERMISSION_GRANTED
}
