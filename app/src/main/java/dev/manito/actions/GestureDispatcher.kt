package dev.manito.actions

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Point
import android.hardware.display.DisplayManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.Display
import dev.manito.core.GestureActions
import dev.manito.core.ScreenArea
import dev.manito.core.Swipe
import dev.manito.core.SwipePlanner

/**
 * Inyecta los gestos en la app que está en pantalla con `dispatchGesture` (design.md §7, T2.6). Si llega un gesto
 * mientras otro todavía se ejecuta, se descarta. Cada deslizamiento y su resultado quedan en Logcat (`Manito`).
 */
class GestureDispatcher(
    private val service: AccessibilityService,
    /** Cuenta si Android hizo el deslizamiento (para el registro y la notificación). */
    private val onResult: (Boolean) -> Unit,
    /** Cuenta si Android tomó la captura de pantalla. */
    private val onScreenshot: (Boolean) -> Unit,
) : GestureActions {
    private val main = Handler(Looper.getMainLooper())
    private var busySinceMs: Long? = null

    override fun screenshot() {
        main.post {
            // Camino distinto a dispatchGesture: ayuda a saber si el servicio de accesibilidad actúa.
            val ok = service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT)
            Log.i(TAG, "Captura de pantalla pedida: ${if (ok) "Android la aceptó" else "Android la rechazó"}")
            onScreenshot(ok)
        }
    }

    override fun scroll(
        swipeUp: Boolean,
        magnitude: Float,
        area: ScreenArea?,
    ) {
        main.post {
            val since = busySinceMs
            if (since != null) {
                // Si Android nunca avisó cómo terminó el anterior, no se bloquea para siempre.
                if (SystemClock.uptimeMillis() - since < STUCK_MS) {
                    Log.i(TAG, "Deslizamiento descartado: el anterior todavía se está ejecutando")
                    return@post
                }
                Log.w(TAG, "El deslizamiento anterior no terminó en ${STUCK_MS} ms; sigo")
            }
            val (width, height) = screenSize()
            val swipe = SwipePlanner.plan(swipeUp, magnitude, width, height, area)
            send(swipe, width, height)
        }
    }

    private fun send(
        swipe: Swipe,
        width: Int,
        height: Int,
    ) {
        val path =
            Path().apply {
                moveTo(swipe.startX, swipe.startY)
                lineTo(swipe.endX, swipe.endY)
            }
        val gesture =
            GestureDescription
                .Builder()
                .addStroke(GestureDescription.StrokeDescription(path, 0, swipe.durationMs))
                .build()
        Log.i(
            TAG,
            "Deslizamiento: (${swipe.startX.toInt()}, ${swipe.startY.toInt()}) → (${swipe.endX.toInt()}, " +
                "${swipe.endY.toInt()}) en ${swipe.durationMs} ms, pantalla ${width}x$height",
        )
        busySinceMs = SystemClock.uptimeMillis()
        val accepted =
            service.dispatchGesture(
                gesture,
                object : AccessibilityService.GestureResultCallback() {
                    override fun onCompleted(gestureDescription: GestureDescription?) {
                        busySinceMs = null
                        Log.i(TAG, "Deslizamiento completado")
                        onResult(true)
                    }

                    override fun onCancelled(gestureDescription: GestureDescription?) {
                        busySinceMs = null
                        Log.w(TAG, "Android canceló el deslizamiento")
                        onResult(false)
                    }
                },
                main,
            )
        if (!accepted) {
            busySinceMs = null
            Log.w(TAG, "Android rechazó el deslizamiento (dispatchGesture devolvió false)")
            onResult(false)
        }
    }

    /** Tamaño real de la pantalla en su orientación actual, barras del sistema incluidas. */
    private fun screenSize(): Pair<Int, Int> {
        val display = service.getSystemService(DisplayManager::class.java)?.getDisplay(Display.DEFAULT_DISPLAY)
        if (display != null) {
            val size = Point()
            @Suppress("DEPRECATION")
            display.getRealSize(size)
            if (size.x > 0 && size.y > 0) return size.x to size.y
        }
        val metrics = service.resources.displayMetrics
        return metrics.widthPixels to metrics.heightPixels
    }

    private companion object {
        const val TAG = "Manito"
        const val STUCK_MS = 1_000L
    }
}
