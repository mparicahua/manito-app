package dev.manito

import android.app.Application
import android.os.SystemClock
import android.util.Log
import dev.manito.core.ManitoController
import dev.manito.gestures.EngineConfig
import dev.manito.overlay.SpherePrefs
import dev.manito.tile.ManitoTileService
import dev.manito.ui.permissions.PermissionPrefs
import dev.manito.vision.LandmarkRecorder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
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

/**
 * Objetos compartidos por la app, el servicio de cámara y el de accesibilidad. Los ajustes reales (DataStore) llegan
 * en la Fase 6; por ahora se usan los valores por defecto de la especificación.
 */
class AppContainer(
    app: Application,
) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val controller =
        ManitoController(
            scope = scope,
            now = SystemClock::uptimeMillis,
            engineConfig = EngineConfig(),
            autoOffMinutes = 2,
            naturalScroll = true,
            logger = { Log.i("Manito", it) },
        )

    val recorder = LandmarkRecorder(app, controller, scope)

    val spherePrefs = SpherePrefs(app)

    val permissionPrefs = PermissionPrefs(app)

    init {
        // El botón del menú rápido refleja la visión aunque la cambie la esfera, la notificación o el apagado
        // automático (RF-13.4).
        scope.launch {
            controller.state.map { it.vision }.distinctUntilChanged().collect { ManitoTileService.requestUpdate(app) }
        }
    }
}
