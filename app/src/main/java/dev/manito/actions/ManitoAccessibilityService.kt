package dev.manito.actions

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.content.res.Configuration
import android.view.accessibility.AccessibilityEvent
import dev.manito.ManitoApp
import dev.manito.overlay.SphereOverlay

/**
 * Servicio de accesibilidad de Manito (design.md §7, T2.6). Solo inyecta gestos cuando el usuario hace uno con la
 * mano; no lee el contenido de la pantalla. Al conectarse se registra en el controlador y muestra la esfera flotante
 * (RF-2), que vive aquí como ventana de accesibilidad.
 */
class ManitoAccessibilityService : AccessibilityService() {
    private val container get() = (application as ManitoApp).container
    private val controller get() = container.controller
    private var sphere: SphereOverlay? = null
    private var dispatcher: GestureDispatcher? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        val actions = GestureDispatcher(this, controller::onScrollDispatched, controller::onScreenshotResult, controller::onTapResult)
        dispatcher = actions
        controller.registerActions(actions)
        sphere = SphereOverlay(this, container).also { it.start() }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        sphere?.onConfigurationChanged()
    }

    override fun onUnbind(intent: Intent?): Boolean {
        disconnect()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        disconnect()
        super.onDestroy()
    }

    private fun disconnect() {
        controller.registerActions(null)
        dispatcher?.close()
        dispatcher = null
        sphere?.stop()
        sphere = null
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit
}
