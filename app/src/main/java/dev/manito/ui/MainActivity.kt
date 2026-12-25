package dev.manito.ui

import android.Manifest
import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import dev.manito.ManitoApp
import dev.manito.R
import dev.manito.core.TileLogic
import dev.manito.tile.ManitoTileService
import dev.manito.ui.home.HomeScreen
import dev.manito.ui.home.RecorderUi
import dev.manito.ui.practice.PracticeScreen
import dev.manito.ui.theme.ManitoTheme
import dev.manito.vision.VisionService
import kotlinx.coroutines.launch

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
        if (intent?.getBooleanExtra(EXTRA_PRACTICE, false) == true) practicing.value = true
        offerTileAfterFirstStart()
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
                        onTapArea = container.controller::setPracticeTapArea,
                        modifier = Modifier.safeDrawingPadding(),
                    )
                } else {
                    val recorderState by container.recorder.state.collectAsState()
                    val sphereVisible by container.spherePrefs.visible.collectAsState()
                    HomeScreen(
                        state = state,
                        cameraDenied = cameraDenied.value,
                        onTurnOn = ::turnOn,
                        onTurnOff = { VisionService.stop(this) },
                        onOpenAccessibility = { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) },
                        onPractice = { showPractice(true) },
                        sphereVisible = sphereVisible,
                        onSphereVisible = container.spherePrefs::setVisible,
                        onAddTile = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) ::requestAddTile else null,
                        modifier = Modifier.safeDrawingPadding(),
                        recorder = if (debuggable) RecorderUi(recorderState, container.recorder::record) else null,
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(EXTRA_PRACTICE, false)) showPractice(true)
    }

    /** La primera vez que la visión se enciende bien, ofrece añadir el botón al menú rápido (RF-13.7, T3.7). */
    private fun offerTileAfterFirstStart() {
        lifecycleScope.launch {
            // Solo con Manito a la vista: el diálogo del sistema se pide en contexto.
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                container.controller.state.collect { state ->
                    val offer = TileLogic.shouldOfferTile(state.vision, container.spherePrefs.tileOffered, Build.VERSION.SDK_INT)
                    if (offer && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        container.spherePrefs.tileOffered = true
                        requestAddTile()
                    }
                }
            }
        }
    }

    /** Muestra el diálogo del sistema para añadir el botón "Manito" al menú rápido. */
    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun requestAddTile() {
        runCatching {
            getSystemService(StatusBarManager::class.java).requestAddTileService(
                ComponentName(this, ManitoTileService::class.java),
                getString(R.string.tile_label),
                Icon.createWithResource(this, R.drawable.ic_stat_hand),
                mainExecutor,
            ) { }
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

    companion object {
        /** Abre directo la pantalla Probar gestos (desde el menú de la esfera). */
        const val EXTRA_PRACTICE = "dev.manito.extra.PRACTICE"
    }
}
