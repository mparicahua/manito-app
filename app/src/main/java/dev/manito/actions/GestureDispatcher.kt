package dev.manito.actions

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.media.AudioManager
import android.graphics.Point
import android.hardware.display.DisplayManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.Display
import dev.manito.core.GestureActions
import dev.manito.core.QuickAction
import dev.manito.gestures.NavTarget
import dev.manito.core.ScreenArea
import dev.manito.core.TapResult
import dev.manito.overlay.CursorOverlay
import dev.manito.core.Swipe
import dev.manito.core.SwipePlanner
import kotlin.math.min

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
    /** Cuenta cómo terminó el toque del cursor. */
    private val onTap: (TapResult) -> Unit = {},
) : GestureActions {
    private val main = Handler(Looper.getMainLooper())
    private var busySinceMs: Long? = null
    private val cursor = CursorOverlay(service)

    override fun showCursor(
        x: Float,
        y: Float,
        pressed: Boolean,
    ) {
        main.post {
            val (width, height) = screenSize()
            cursor.show(x * width, y * height, pressed)
        }
    }

    override fun hideCursor() {
        main.post { cursor.hide() }
    }

    /**
     * Toque corto donde apunta el cursor (RF-7). Con [area], solo si el punto cae dentro (botón de prueba). Con [avoid]
     * (la esfera), no toca si el punto cae encima o muy cerca: el menú de la esfera se abre con el dedo.
     */
    override fun tap(
        x: Float,
        y: Float,
        area: ScreenArea?,
        avoid: ScreenArea?,
    ) {
        main.post {
            val (width, height) = screenSize()
            val px = x * width
            val py = y * height
            if (area != null && (px < area.left || px > area.right || py < area.top || py > area.bottom)) {
                Log.i(TAG, "Clic fuera del botón de prueba: (${px.toInt()}, ${py.toInt()})")
                onTap(TapResult.OUTSIDE_TEST_BUTTON)
                return@post
            }
            if (avoid != null && avoid.contains(px, py, margin = SPHERE_MARGIN_DP * service.resources.displayMetrics.density)) {
                Log.i(TAG, "Clic sobre la esfera: no toco (${px.toInt()}, ${py.toInt()})")
                onTap(TapResult.ON_SPHERE)
                return@post
            }
            // Una línea de 1 px: un trazo de un solo punto puede contar como vacío.
            val path =
                Path().apply {
                    moveTo(px, py)
                    lineTo(px + 1f, py)
                }
            val gesture =
                GestureDescription
                    .Builder()
                    .addStroke(GestureDescription.StrokeDescription(path, 0, TAP_MS))
                    .build()
            Log.i(TAG, "Toque en (${px.toInt()}, ${py.toInt()}), pantalla ${width}x$height")
            val accepted =
                service.dispatchGesture(
                    gesture,
                    object : AccessibilityService.GestureResultCallback() {
                        override fun onCompleted(gestureDescription: GestureDescription?) {
                            Log.i(TAG, "Toque completado")
                            onTap(TapResult.DONE)
                        }

                        override fun onCancelled(gestureDescription: GestureDescription?) {
                            Log.w(TAG, "Android canceló el toque")
                            onTap(TapResult.FAILED)
                        }
                    },
                    main,
                )
            if (!accepted) {
                Log.w(TAG, "Android rechazó el toque")
                onTap(TapResult.FAILED)
            }
        }
    }

    /**
     * Un paso de zoom en el centro de la pantalla (RF-8): dos dedos que se separan para acercar o se juntan para alejar,
     * como un pellizco. Si el anterior todavía se ejecuta, se descarta.
     */
    override fun zoom(zoomIn: Boolean) {
        main.post {
            val since = busySinceMs
            if (since != null && SystemClock.uptimeMillis() - since < STUCK_MS) {
                Log.i(TAG, "Zoom descartado: el gesto anterior todavía se está ejecutando")
                return@post
            }
            val (width, height) = screenSize()
            val cx = width / 2f
            val cy = height / 2f
            val near = min(width, height) * ZOOM_NEAR
            val far = min(width, height) * ZOOM_FAR
            val (from, to) = if (zoomIn) near to far else far to near
            val first =
                Path().apply {
                    moveTo(cx - from, cy)
                    lineTo(cx - to, cy)
                }
            val second =
                Path().apply {
                    moveTo(cx + from, cy)
                    lineTo(cx + to, cy)
                }
            val gesture =
                GestureDescription
                    .Builder()
                    .addStroke(GestureDescription.StrokeDescription(first, 0, ZOOM_MS))
                    .addStroke(GestureDescription.StrokeDescription(second, 0, ZOOM_MS))
                    .build()
            busySinceMs = SystemClock.uptimeMillis()
            val accepted =
                service.dispatchGesture(
                    gesture,
                    object : AccessibilityService.GestureResultCallback() {
                        override fun onCompleted(gestureDescription: GestureDescription?) {
                            busySinceMs = null
                            Log.i(TAG, "Zoom ${if (zoomIn) "acercar" else "alejar"} completado")
                        }

                        override fun onCancelled(gestureDescription: GestureDescription?) {
                            busySinceMs = null
                            Log.w(TAG, "Android canceló el zoom")
                        }
                    },
                    main,
                )
            if (!accepted) {
                busySinceMs = null
                Log.w(TAG, "Android rechazó el zoom")
            }
        }
    }

    /** Pulgar arriba: Inicio; pulgar abajo: Volver (RF-15). Sin trazos, con las acciones globales de Android. */
    override fun navigate(target: NavTarget) {
        main.post {
            val action =
                when (target) {
                    NavTarget.HOME -> AccessibilityService.GLOBAL_ACTION_HOME
                    NavTarget.BACK -> AccessibilityService.GLOBAL_ACTION_BACK
                }
            val ok = service.performGlobalAction(action)
            Log.i(TAG, "Navegación $target: ${if (ok) "Android la aceptó" else "Android la rechazó"}")
        }
    }

    override fun systemAction(action: QuickAction) {
        val global =
            when (action) {
                QuickAction.RECENTS -> AccessibilityService.GLOBAL_ACTION_RECENTS
                QuickAction.NOTIFICATIONS -> AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS
                QuickAction.LOCK_SCREEN -> AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN
                QuickAction.HOME -> AccessibilityService.GLOBAL_ACTION_HOME
                QuickAction.BACK -> AccessibilityService.GLOBAL_ACTION_BACK
                QuickAction.SCREENSHOT -> AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT
                QuickAction.NONE -> return
            }
        main.post {
            val ok = service.performGlobalAction(global)
            Log.i(TAG, "Acción $action: ${if (ok) "Android la aceptó" else "Android la rechazó"}")
        }
    }

    /** Un paso del volumen multimedia (videos y música), con el control de volumen de Android a la vista (RF-8). */
    override fun volume(up: Boolean) {
        main.post {
            val audio = service.getSystemService(AudioManager::class.java) ?: return@post
            val direction = if (up) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER
            audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI)
            Log.i(TAG, "Volumen ${if (up) "arriba" else "abajo"}")
        }
    }

    /** Quita el cursor al desconectarse el servicio. */
    fun close() {
        main.post { cursor.hide() }
    }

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
        steady: Boolean,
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
            val swipe = SwipePlanner.plan(swipeUp, magnitude, width, height, area, steady)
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
        val stroke = GestureDescription.StrokeDescription(path, 0, swipe.durationMs)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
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
        const val TAP_MS = 60L

        /** Pellizco del zoom: de 8 % a 25 % del lado corto, a cada lado del centro, en 250 ms. */
        const val ZOOM_NEAR = 0.08f
        const val ZOOM_FAR = 0.25f
        const val ZOOM_MS = 250L

        /** Margen alrededor de la esfera en el que el clic tampoco toca (dp). */
        const val SPHERE_MARGIN_DP = 12f
    }
}
