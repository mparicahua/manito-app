package dev.manito.actions

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent
import dev.manito.ManitoApp

/**
 * Servicio de accesibilidad de Manito (design.md §7, T2.6). Solo inyecta gestos cuando el usuario hace uno con la
 * mano; no lee el contenido de la pantalla. Al conectarse se registra en el controlador.
 */
class ManitoAccessibilityService : AccessibilityService() {
    private val controller get() = (application as ManitoApp).container.controller

    override fun onServiceConnected() {
        super.onServiceConnected()
        controller.registerActions(GestureDispatcher(this, controller::onScrollDispatched, controller::onScreenshotResult))
    }

    override fun onUnbind(intent: Intent?): Boolean {
        controller.registerActions(null)
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        controller.registerActions(null)
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit
}
