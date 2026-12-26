package dev.manito.ui

import android.Manifest
import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.net.Uri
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
import androidx.compose.runtime.LaunchedEffect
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
import dev.manito.core.ConsentDecision
import dev.manito.core.PermissionFlow
import dev.manito.core.PermissionStatus
import dev.manito.core.PermissionStep
import dev.manito.core.RestrictedSettings
import dev.manito.core.GestureCatalog
import dev.manito.core.TileLogic
import dev.manito.tile.ManitoTileService
import dev.manito.ui.gestures.GesturesScreen
import dev.manito.ui.home.HomeScreen
import dev.manito.ui.home.PermissionsSummary
import dev.manito.ui.home.RecorderUi
import dev.manito.ui.permissions.PermissionsActions
import dev.manito.ui.permissions.PermissionsScreen
import dev.manito.ui.permissions.PermissionsUi
import dev.manito.ui.practice.PracticeScreen
import dev.manito.ui.settings.SettingsScreen
import dev.manito.ui.theme.ManitoTheme
import dev.manito.vision.VisionService
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val container get() = (application as ManitoApp).container
    private val prefs get() = container.permissionPrefs

    /**
     * Si la pantalla de práctica está abierta. El modo práctica (sin acciones) solo vale mientras la app está en
     * primer plano: al salir con el botón Inicio hacia otra app, el scroll tiene que volver a funcionar.
     */
    private val practicing = mutableStateOf(false)

    /** Pantallas Gestos y Ajustes (Fase 6), abiertas desde Inicio. */
    private val page = mutableStateOf(Page.HOME)

    // Recorrido de permisos (Fase 4). Los permisos se vuelven a leer al volver de Ajustes (RF-1.3).
    private val permissionsOpen = mutableStateOf(false)
    private val cameraGranted = mutableStateOf(false)
    private val notificationsGranted = mutableStateOf(false)
    private val cameraBlocked = mutableStateOf(false)
    private val decision = mutableStateOf(ConsentDecision.NONE)
    private val skippedNotifications = mutableStateOf(false)

    /** Se abrió la pantalla de consentimiento al encender la visión (RF-14.3): con "Ahora no" la visión se enciende igual. */
    private val consentBeforeStart = mutableStateOf(false)

    private val cameraRequest =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            cameraGranted.value = granted
            cameraBlocked.value = !granted && !shouldShowRequestPermissionRationale(Manifest.permission.CAMERA)
        }

    private val notificationsRequest =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            notificationsGranted.value = granted
            if (!granted) skipNotifications()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val debuggable = (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        refreshPermissions()
        decision.value = prefs.accessibilityDecision
        skippedNotifications.value = prefs.skippedNotifications
        if (intent?.getBooleanExtra(EXTRA_PRACTICE, false) == true) practicing.value = true
        if (PermissionFlow.showOnLaunch(currentStatus(), decision.value, prefs.flowFinished)) permissionsOpen.value = true
        offerTileAfterFirstStart()
        val mayBeRestricted = RestrictedSettings.mayBlock(Build.VERSION.SDK_INT, installer())
        setContent {
            ManitoTheme {
                val state by container.controller.state.collectAsState()
                val status = currentStatus(state.accessibilityReady)
                if (permissionsOpen.value) {
                    val steps = PermissionFlow.steps(Build.VERSION.SDK_INT)
                    val current =
                        if (consentBeforeStart.value && !status.accessibility) {
                            PermissionStep.ACCESSIBILITY
                        } else {
                            PermissionFlow.current(steps, status, decision.value, skippedNotifications.value)
                        }
                    LaunchedEffect(current) { if (current == null) prefs.flowFinished = true }
                    BackHandler { closePermissions() }
                    PermissionsScreen(
                        ui = PermissionsUi(steps, current, status, decision.value, cameraBlocked.value, mayBeRestricted),
                        actions =
                            PermissionsActions(
                                onAllowCamera = { cameraRequest.launch(Manifest.permission.CAMERA) },
                                onOpenAppSettings = ::openAppSettings,
                                onAllowNotifications = ::requestNotifications,
                                onSkipNotifications = ::skipNotifications,
                                onAcceptAccessibility = ::acceptAccessibility,
                                onDeclineAccessibility = ::declineAccessibility,
                                onPractice = {
                                    closePermissions()
                                    showPractice(true)
                                },
                                onHome = ::closePermissions,
                            ),
                        modifier = Modifier.safeDrawingPadding(),
                    )
                } else if (practicing.value) {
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
                } else if (page.value == Page.GESTURES) {
                    val settings by container.settings.settings.collectAsState()
                    BackHandler { page.value = Page.HOME }
                    GesturesScreen(
                        settings = settings,
                        onToggle = { id -> container.settings.update { GestureCatalog.toggle(it, id) } },
                        onPractice = { showPractice(true) },
                        onSettings = { page.value = Page.SETTINGS },
                        onBack = { page.value = Page.HOME },
                        modifier = Modifier.safeDrawingPadding(),
                    )
                } else if (page.value == Page.SETTINGS) {
                    val settings by container.settings.settings.collectAsState()
                    BackHandler { page.value = Page.HOME }
                    SettingsScreen(
                        settings = settings,
                        onChange = container.settings::update,
                        onBack = { page.value = Page.HOME },
                        modifier = Modifier.safeDrawingPadding(),
                    )
                } else {
                    val recorderState by container.recorder.state.collectAsState()
                    val sphereVisible by container.spherePrefs.visible.collectAsState()
                    HomeScreen(
                        state = state,
                        cameraDenied = !status.camera,
                        onTurnOn = ::turnOn,
                        onTurnOff = { VisionService.stop(this) },
                        onOpenAccessibility = ::reviewPermissions,
                        onPractice = { showPractice(true) },
                        onGestures = { page.value = Page.GESTURES },
                        onSettings = { page.value = Page.SETTINGS },
                        sphereVisible = sphereVisible,
                        onSphereVisible = container.spherePrefs::setVisible,
                        onAddTile = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) ::requestAddTile else null,
                        modifier = Modifier.safeDrawingPadding(),
                        recorder = if (debuggable) RecorderUi(recorderState, container.recorder::record) else null,
                        permissions =
                            PermissionsSummary(
                                steps = PermissionFlow.steps(Build.VERSION.SDK_INT),
                                status = status,
                                decision = decision.value,
                                restricted =
                                    RestrictedSettings.explain(Build.VERSION.SDK_INT, installer(), decision.value, status.accessibility),
                                onReview = ::reviewPermissions,
                                onOpenAppSettings = ::openAppSettings,
                            ),
                    )
                }
            }
        }
    }

    private fun currentStatus(accessibility: Boolean = container.controller.state.value.accessibilityReady) =
        PermissionStatus(cameraGranted.value, notificationsGranted.value, accessibility)

    private fun refreshPermissions() {
        cameraGranted.value = hasCamera()
        notificationsGranted.value =
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (cameraGranted.value) cameraBlocked.value = false
    }

    private fun reviewPermissions() {
        consentBeforeStart.value = false
        permissionsOpen.value = true
    }

    private fun closePermissions() {
        prefs.flowFinished = true
        permissionsOpen.value = false
        consentBeforeStart.value = false
    }

    private fun requestNotifications() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationsRequest.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            skipNotifications()
        }
    }

    private fun skipNotifications() {
        skippedNotifications.value = true
        prefs.skippedNotifications = true
    }

    /** "Acepto, ir a Ajustes": solo con este botón se abren los Ajustes de Accesibilidad (RF-14.2). */
    private fun acceptAccessibility() {
        decision.value = ConsentDecision.ACCEPTED
        prefs.accessibilityDecision = ConsentDecision.ACCEPTED
        consentBeforeStart.value = false
        runCatching { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
    }

    /** "Ahora no": Manito sigue sin Accesibilidad; si venía de encender la visión, la enciende igual (RF-14.3). */
    private fun declineAccessibility() {
        decision.value = ConsentDecision.DECLINED
        prefs.accessibilityDecision = ConsentDecision.DECLINED
        if (consentBeforeStart.value) {
            closePermissions()
            VisionService.start(this)
        }
    }

    private fun openAppSettings() {
        runCatching {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
        }
    }

    /** Quién instaló la app: una tienda, o el instalador de paquetes si vino de un archivo APK. */
    private fun installer(): String? =
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                packageManager.getInstallSourceInfo(packageName).installingPackageName
            } else {
                @Suppress("DEPRECATION")
                packageManager.getInstallerPackageName(packageName)
            }
        }.getOrNull()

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
        refreshPermissions()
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

    /**
     * Enciende la visión. Sin cámara abre el recorrido de permisos, que explica antes para qué la usa (RF-14.5). Sin
     * Accesibilidad, y si el usuario no la aceptó, muestra antes la pantalla de consentimiento (RF-14.3).
     */
    private fun turnOn() {
        refreshPermissions()
        val accessibility = container.controller.state.value.accessibilityReady
        when {
            !cameraGranted.value -> reviewPermissions()
            PermissionFlow.askConsentBeforeGestures(accessibility, decision.value) -> {
                consentBeforeStart.value = true
                permissionsOpen.value = true
            }
            else -> VisionService.start(this)
        }
    }

    private fun hasCamera() =
        ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

    private enum class Page {
        HOME,
        GESTURES,
        SETTINGS,
    }

    companion object {
        /** Abre directo la pantalla Probar gestos (desde el menú de la esfera). */
        const val EXTRA_PRACTICE = "dev.manito.extra.PRACTICE"
    }
}
