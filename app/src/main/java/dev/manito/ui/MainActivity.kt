package dev.manito.ui

import android.Manifest
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import dev.manito.ManitoApp
import dev.manito.ui.home.HomeScreen
import dev.manito.ui.home.RecorderUi
import dev.manito.ui.practice.PracticeScreen
import dev.manito.ui.theme.ManitoTheme
import dev.manito.vision.VisionService

class MainActivity : ComponentActivity() {
    private val container get() = (application as ManitoApp).container
    private val cameraDenied = mutableStateOf(false)

    /**
     * Si la pantalla de práctica está abierta. El modo práctica (sin acciones) solo vale mientras la app está en
     * primer plano: al salir con el botón Inicio hacia otra app, el scroll tiene que volver a funcionar.
     */
    private val practicing = mutableStateOf(false)

    private val permissionRequest =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
            val cameraGranted = results[Manifest.permission.CAMERA] ?: hasCamera()
            cameraDenied.value = !cameraGranted
            if (cameraGranted) VisionService.start(this)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val debuggable = (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        setContent {
            ManitoTheme {
                val state by container.controller.state.collectAsState()
                if (practicing.value) {
                    val diagnostics by container.controller.diagnostics.collectAsState()
                    val frame by container.controller.lastFrame.collectAsState()
                    val log by container.controller.log.collectAsState()
                    BackHandler { showPractice(false) }
                    PracticeScreen(
                        state = state,
                        diagnostics = diagnostics,
                        frame = frame,
                        log = log,
                        onTurnOn = ::turnOn,
                        onBack = { showPractice(false) },
                        onTextArea = container.controller::setPracticeArea,
                        modifier = Modifier.safeDrawingPadding(),
                    )
                } else {
                    val recorderState by container.recorder.state.collectAsState()
                    HomeScreen(
                        state = state,
                        cameraDenied = cameraDenied.value,
                        onTurnOn = ::turnOn,
                        onTurnOff = { VisionService.stop(this) },
                        onOpenAccessibility = { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) },
                        onPractice = { showPractice(true) },
                        modifier = Modifier.safeDrawingPadding(),
                        recorder = if (debuggable) RecorderUi(recorderState, container.recorder::record) else null,
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        container.controller.setPracticeMode(practicing.value)
    }

    override fun onPause() {
        container.controller.setPracticeMode(false)
        super.onPause()
    }

    private fun showPractice(show: Boolean) {
        practicing.value = show
        container.controller.setPracticeMode(show)
    }

    private fun turnOn() {
        val missing =
            buildList {
                if (!hasCamera()) add(Manifest.permission.CAMERA)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.POST_NOTIFICATIONS) !=
                    PackageManager.PERMISSION_GRANTED
                ) {
                    add(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
        if (missing.isEmpty()) {
            VisionService.start(this)
        } else {
            permissionRequest.launch(missing.toTypedArray())
        }
    }

    private fun hasCamera() =
        ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
}
