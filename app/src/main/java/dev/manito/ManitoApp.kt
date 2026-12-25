package dev.manito

import android.app.Application
import android.os.SystemClock
import android.util.Log
import dev.manito.core.ManitoController
import dev.manito.gestures.EngineConfig
import dev.manito.vision.LandmarkRecorder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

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
}
