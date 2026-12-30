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
import android.os.SystemClock
import android.provider.Settings
import android.widget.Toast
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
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import dev.manito.ManitoApp
import dev.manito.R
import dev.manito.core.ConsentDecision
import dev.manito.core.DeveloperUnlock
import dev.manito.core.PermissionFlow
import dev.manito.core.PermissionStatus
import dev.manito.core.PermissionStep
import dev.manito.core.GestureCatalog
import dev.manito.core.RestrictedSettings
import dev.manito.core.TileLogic
import dev.manito.core.VisionState
import dev.manito.tile.ManitoTileService
import dev.manito.tile.SphereTileService
import dev.manito.ui.gestures.GesturesScreen
import dev.manito.ui.help.HelpScreen
import dev.manito.ui.home.HomeScreen
import dev.manito.ui.home.HomeShortcuts
import dev.manito.ui.home.PermissionsSummary
import dev.manito.ui.permissions.PermissionsActions
import dev.manito.ui.permissions.PermissionsScreen
import dev.manito.ui.permissions.PermissionsUi
import dev.manito.ui.practice.PracticeScreen
import dev.manito.ui.practice.AccuracyUi
import dev.manito.core.AccuracyLog
import dev.manito.report.AccuracyStore
import dev.manito.ui.gestures.ActionsScreen
import dev.manito.ui.settings.CalibrationScreen
import dev.manito.gestures.calibration.Calibration
import dev.manito.gestures.calibration.CalibrationResult
import dev.manito.ui.settings.DeveloperUi
import dev.manito.ui.settings.SettingsScreen
import dev.manito.ui.settings.SphereSetting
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

    private val developerUnlock = DeveloperUnlock()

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
        pageFrom(intent)?.let {
            page.value = it
            practicing.value = it == Page.PRACTICE || it == Page.CALIBRATION
        }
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
                } else {
                    AppShell(page = page.value, onPage = ::go, modifier = Modifier.safeDrawingPadding()) { shown ->
                        when (shown) {
                            Page.PRACTICE -> {
                                val diagnostics by container.controller.diagnostics.collectAsState()
                                val frame by container.controller.lastFrame.collectAsState()
                                val log by container.controller.log.collectAsState()
                                val practice by container.controller.practice.collectAsState()
                                val attempts by container.accuracy.attempts.collectAsState()
                                val export by container.accuracy.export.collectAsState()
                                BackHandler { go(Page.HOME) }
                                PracticeScreen(
                                    state = state,
                                    diagnostics = diagnostics,
                                    frame = frame,
                                    practice = practice,
                                    log = log,
                                    onTurnOn = ::turnOn,
                                    onTextArea = container.controller::setPracticeArea,
                                    onTapArea = container.controller::setPracticeTapArea,
                                    accuracy =
                                        AccuracyUi(
                                            attempts = attempts,
                                            export = export,
                                            seen = practice.candidates.mapNotNull { AccuracyLog.poseOf(it.posture) },
                                            onAdd = container.accuracy::add,
                                            onUndo = container.accuracy::undo,
                                            onClear = container.accuracy::clear,
                                            onExport = { container.accuracy.exportReport(deviceLine()) },
                                            onShare = { (export as? AccuracyStore.Export.Saved)?.let { shareFiles(it.uris) } },
                                        ),
                                )
                            }

                            Page.GESTURES -> {
                                val settings by container.settings.settings.collectAsState()
                                BackHandler { go(Page.HOME) }
                                GesturesScreen(
                                    settings = settings,
                                    onToggle = { id -> container.settings.update { GestureCatalog.toggle(it, id) } },
                                    onSettings = { go(Page.SETTINGS) },
                                    onActions = { go(Page.ACTIONS) },
                                )
                            }

                            Page.ACTIONS -> {
                                val settings by container.settings.settings.collectAsState()
                                BackHandler { go(Page.GESTURES) }
                                ActionsScreen(
                                    actions = settings.actions,
                                    onChange = { map -> container.settings.update { it.copy(actions = map) } },
                                    onBack = { go(Page.GESTURES) },
                                )
                            }

                            Page.SETTINGS -> {
                                val settings by container.settings.settings.collectAsState()
                                val sphereVisible by container.spherePrefs.visible.collectAsState()
                                val developerOn by container.developerPrefs.enabled.collectAsState()
                                val recorderState by container.recorder.state.collectAsState()
                                BackHandler { go(Page.HOME) }
                                SettingsScreen(
                                    settings = settings,
                                    onChange = container.settings::update,
                                    sphere = SphereSetting(sphereVisible, state.accessibilityReady, container.spherePrefs::setVisible),
                                    developer =
                                        if (developerOn) {
                                            DeveloperUi(
                                                recorder = recorderState,
                                                visionOn = state.vision == VisionState.ACTIVE || state.vision == VisionState.PAUSED,
                                                onRecord = container.recorder::record,
                                                onShare = ::shareRecording,
                                                onDisable = { container.developerPrefs.setEnabled(false) },
                                            )
                                        } else {
                                            null
                                        },
                                    onVersionTap = ::onVersionTap,
                                    onCalibrate = { go(Page.CALIBRATION) },
                                )
                            }

                            Page.CALIBRATION -> {
                                val settings by container.settings.settings.collectAsState()
                                val recording by container.controller.calibration.collectAsState()
                                val diagnostics by container.controller.diagnostics.collectAsState()
                                val frame by container.controller.lastFrame.collectAsState()
                                val visionOn = state.vision == VisionState.ACTIVE || state.vision == VisionState.PAUSED
                                fun leave(to: Page) {
                                    container.controller.closeCalibration()
                                    go(to)
                                }
                                BackHandler { if (recording != null) container.controller.closeCalibration() else leave(Page.SETTINGS) }
                                CalibrationScreen(
                                    calibration = settings.calibration,
                                    recording = recording,
                                    visionOn = visionOn,
                                    frame = frame,
                                    livePosture = diagnostics.posture.takeIf { visionOn && diagnostics.handVisible },
                                    onTurnOn = ::turnOn,
                                    onRecord = { posture -> container.controller.startCalibration(posture, settings.calibration) },
                                    onSave = { view ->
                                        val saved = view.result as? CalibrationResult.Saved
                                        if (saved != null) {
                                            container.settings.update { it.copy(calibration = it.calibration.with(view.posture, saved.prototype)) }
                                        }
                                    },
                                    onClose = container.controller::closeCalibration,
                                    onReset = { posture ->
                                        container.controller.closeCalibration()
                                        container.settings.update {
                                            it.copy(calibration = if (posture == null) Calibration.EMPTY else it.calibration.without(posture))
                                        }
                                    },
                                    onPractice = { leave(Page.PRACTICE) },
                                    onBack = { leave(Page.SETTINGS) },
                                )
                            }

                            Page.HELP -> {
                                BackHandler { go(Page.HOME) }
                                HelpScreen(
                                    onBack = { go(Page.HOME) },
                                    onPractice = { go(Page.PRACTICE) },
                                    onWelcome = ::reviewPermissions,
                                )
                            }

                            Page.HOME -> {
                                val settings by container.settings.settings.collectAsState()
                                HomeScreen(
                                    state = state,
                                    cameraDenied = !status.camera,
                                    onTurnOn = ::turnOn,
                                    onTurnOff = { VisionService.stop(this) },
                                    shortcuts =
                                        HomeShortcuts(
                                            onGestures = { go(Page.GESTURES) },
                                            onPractice = { go(Page.PRACTICE) },
                                            onSettings = { go(Page.SETTINGS) },
                                            onHelp = { go(Page.HELP) },
                                            gesturesActive =
                                                stringResource(
                                                    R.string.gestures_active,
                                                    GestureCatalog.activeCount(settings),
                                                    GestureCatalog.entries.size,
                                                ),
                                            autoOff =
                                                settings.autoOffMinutes?.let { stringResource(R.string.home_auto_off, it) }
                                                    ?: stringResource(R.string.home_auto_off_never),
                                        ),
                                    onAddTile = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) ::requestAddTiles else null,
                                    permissions =
                                        PermissionsSummary(
                                            steps = PermissionFlow.steps(Build.VERSION.SDK_INT),
                                            status = status,
                                            decision = decision.value,
                                            restricted =
                                                RestrictedSettings.explain(
                                                    Build.VERSION.SDK_INT,
                                                    installer(),
                                                    decision.value,
                                                    status.accessibility,
                                                ),
                                            onReview = ::reviewPermissions,
                                            onOpenAppSettings = ::openAppSettings,
                                        ),
                                )
                            }
                        }
                    }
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
        pageFrom(intent)?.let(::go)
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

    /** Muestra el diálogo del sistema para añadir el botón "Manito" al menú rápido; luego, si se pide, el de Esfera. */
    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun requestAddTile(then: (() -> Unit)? = null) {
        runCatching {
            getSystemService(StatusBarManager::class.java).requestAddTileService(
                ComponentName(this, ManitoTileService::class.java),
                getString(R.string.tile_label),
                Icon.createWithResource(this, R.drawable.ic_stat_hand),
                mainExecutor,
            ) { then?.invoke() }
        }
    }

    /** Desde Inicio: ofrece los dos botones del menú rápido, uno tras otro (Android muestra un diálogo por botón). */
    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun requestAddTiles() {
        requestAddTile {
            runCatching {
                getSystemService(StatusBarManager::class.java).requestAddTileService(
                    ComponentName(this, SphereTileService::class.java),
                    getString(R.string.tile_sphere_label),
                    Icon.createWithResource(this, R.drawable.ic_sphere_eye),
                    mainExecutor,
                ) { }
            }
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

    /** Siete toques seguidos en la línea de abajo de Ajustes activan el modo desarrollador, como en Android. */
    private fun onVersionTap() {
        if (container.developerPrefs.enabled.value) {
            Toast.makeText(this, R.string.dev_already, Toast.LENGTH_SHORT).show()
            return
        }
        when (val result = developerUnlock.tap(SystemClock.uptimeMillis())) {
            DeveloperUnlock.Result.Unlocked -> {
                container.developerPrefs.setEnabled(true)
                Toast.makeText(this, R.string.dev_unlocked, Toast.LENGTH_LONG).show()
            }

            is DeveloperUnlock.Result.Counting ->
                if (result.left <= DeveloperUnlock.HINT_FROM) {
                    Toast.makeText(this, getString(R.string.dev_taps_left, result.left), Toast.LENGTH_SHORT).show()
                }
        }
    }

    /** Comparte una grabación del modo desarrollador (por ejemplo, a Drive o al correo). */
    /** Comparte el reporte de la prueba de precisión y sus puntos. */
    private fun shareFiles(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val send =
            Intent(Intent.ACTION_SEND_MULTIPLE)
                .setType("text/plain")
                .putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        runCatching { startActivity(Intent.createChooser(send, getString(R.string.recorder_share))) }
    }

    /** En qué equipo y versión se hizo la prueba, para la cabecera del reporte. */
    private fun deviceLine(): String {
        val version = runCatching { packageManager.getPackageInfo(packageName, 0).versionName }.getOrNull().orEmpty()
        return "Equipo: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}. Manito $version."
    }

    private fun shareRecording(uri: Uri) {
        val send =
            Intent(Intent.ACTION_SEND)
                .setType("application/json")
                .putExtra(Intent.EXTRA_STREAM, uri)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        runCatching { startActivity(Intent.createChooser(send, getString(R.string.recorder_share))) }
    }

    private fun showPractice(show: Boolean) = go(if (show) Page.PRACTICE else Page.HOME)

    /** La pantalla que pide quien abrió la app (el menú de la esfera), o `null`. */
    private fun pageFrom(intent: Intent?): Page? {
        val name = intent?.getStringExtra(EXTRA_PAGE) ?: return null
        return Page.entries.firstOrNull { it.name == name }
    }

    /**
     * Cambia de pantalla; el modo práctica vale en Probar gestos y en la calibración, para que un pulgar hecho ahí
     * no saque de la app.
     */
    private fun go(target: Page) {
        page.value = target
        practicing.value = target == Page.PRACTICE || target == Page.CALIBRATION
        container.controller.setPracticeMode(practicing.value)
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


    companion object {
        /** Abre directo una pantalla (el nombre de [Page]), desde el menú de la esfera. */
        const val EXTRA_PAGE = "dev.manito.extra.PAGE"
    }
}
