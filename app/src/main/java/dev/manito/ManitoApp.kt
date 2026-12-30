package dev.manito

import android.app.Application
import android.os.SystemClock
import android.util.Log
import dev.manito.actions.Haptics
import dev.manito.core.ManitoController
import dev.manito.gestures.EngineConfig
import dev.manito.gestures.GestureEvent
import dev.manito.gestures.GestureOutcome
import dev.manito.overlay.SpherePrefs
import dev.manito.report.AccuracyStore
import dev.manito.settings.DeveloperPrefs
import dev.manito.settings.SettingsRepository
import dev.manito.tile.ManitoTileService
import dev.manito.tile.SphereTileService
import dev.manito.ui.permissions.PermissionPrefs
import dev.manito.vision.LandmarkRecorder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Aplicación de Manito con su contenedor de dependencias manual (design.md §1). */
class ManitoApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}

/** Objetos compartidos por la app, el servicio de cámara y el de accesibilidad. */
class AppContainer(
    app: Application,
) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** Ajustes guardados (Fase 6): se aplican al controlador cada vez que cambian, sin apagar la visión. */
    val settings = SettingsRepository(app)

    val developerPrefs = DeveloperPrefs(app)

    val controller =
        ManitoController(
            scope = scope,
            now = SystemClock::uptimeMillis,
            engineConfig = settings.settings.value.engineConfig(EngineConfig()),
            autoOffMinutes = settings.settings.value.autoOffMinutes,
            naturalScroll = true,
            logger = { Log.i("Manito", it) },
        )

    val recorder = LandmarkRecorder(app, controller, scope)

    /** La prueba de precisión de Probar gestos (T7.1). */
    val accuracy = AccuracyStore(app, controller, scope)

    val spherePrefs = SpherePrefs(app)

    val permissionPrefs = PermissionPrefs(app)

    private val haptics = Haptics(app)

    init {
        scope.launch { settings.settings.collect(controller::applySettings) }
        // Vibra un momento cada vez que un gesto actúa, si el ajuste está encendido.
        scope.launch {
            controller.diagnostics
                .map { it.lastOutcome }
                .distinctUntilChanged()
                .filterIsInstance<GestureOutcome.Accepted>()
                .filter { it.event.vibrates() }
                .collect { if (settings.settings.value.vibrate) haptics.tick() }
        }
        // El botón del menú rápido refleja la visión aunque la cambie la esfera, la notificación o el apagado
        // automático (RF-13.4).
        scope.launch {
            controller.state.map { it.vision }.distinctUntilChanged().collect { ManitoTileService.requestUpdate(app) }
        }
        // El botón "Esfera" refleja si la esfera se ve, la cambie quien la cambie, y si hay accesibilidad.
        scope.launch {
            combine(spherePrefs.visible, controller.state.map { it.accessibilityReady }) { visible, ready -> visible to ready }
                .distinctUntilChanged()
                .collect { SphereTileService.requestUpdate(app) }
        }
    }
}

/** Los movimientos continuos del cursor y lo que se apaga solo no vibran: solo los gestos que hacen algo. */
private fun GestureEvent.vibrates(): Boolean =
    this !is GestureEvent.CursorMoved && this !is GestureEvent.CursorHidden && this !is GestureEvent.Disarmed
