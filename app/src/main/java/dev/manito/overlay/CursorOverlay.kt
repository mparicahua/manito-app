package dev.manito.overlay

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PixelFormat
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import kotlin.math.roundToInt

/**
 * El cursor sobre las demás apps (RF-7, T5.4): un anillo turquesa que no recibe toques, para que el toque del clic
 * pase a la app de abajo. Se rellena mientras el pulgar está pegado (gatillo apretado). Se mueve desde el hilo
 * principal.
 */
class CursorOverlay(
    private val service: AccessibilityService,
) {
    private val windowManager = service.getSystemService(WindowManager::class.java)
    private val sizePx = (SIZE_DP * service.resources.displayMetrics.density).roundToInt()
    private var view: CursorView? = null
    private var params: WindowManager.LayoutParams? = null

    /** Pone el centro del cursor en ([xPx], [yPx]) de la pantalla. */
    fun show(
        xPx: Float,
        yPx: Float,
        pressed: Boolean,
    ) {
        val current = view ?: create() ?: return
        val layout = params ?: return
        layout.x = (xPx - sizePx / 2f).roundToInt()
        layout.y = (yPx - sizePx / 2f).roundToInt()
        current.thumbPressed = pressed
        runCatching { windowManager.updateViewLayout(current, layout) }
    }

    fun hide() {
        view?.let { runCatching { windowManager.removeView(it) } }
        view = null
        params = null
    }

    private fun create(): CursorView? {
        val cursor = CursorView(service)
        val layout =
            WindowManager.LayoutParams(
                sizePx,
                sizePx,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT,
            ).apply { gravity = Gravity.TOP or Gravity.START }
        return try {
            windowManager.addView(cursor, layout)
            view = cursor
            params = layout
            cursor
        } catch (e: RuntimeException) {
            Log.w("Manito", "No se pudo mostrar el cursor", e)
            null
        }
    }

    @SuppressLint("ViewConstructor")
    private class CursorView(
        context: Context,
    ) : View(context) {
        var thumbPressed = false
            set(value) {
                if (field != value) {
                    field = value
                    invalidate()
                }
            }

        private val density = resources.displayMetrics.density
        private val ring =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 3 * density
                color = TURQUOISE
            }
        private val shadow =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 5 * density
                color = SHADOW
            }
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

        init {
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        }

        override fun onDraw(canvas: Canvas) {
            val c = width / 2f
            val radius = c - 4 * density
            canvas.drawCircle(c, c, radius, shadow)
            canvas.drawCircle(c, c, radius, ring)
            fill.color = if (thumbPressed) TURQUOISE else DOT
            canvas.drawCircle(c, c, if (thumbPressed) radius - 2 * density else 3 * density, fill)
        }
    }

    private companion object {
        const val SIZE_DP = 36
        const val TURQUOISE = 0xFF3DD9C1.toInt()
        const val SHADOW = 0x99000000.toInt()
        const val DOT = 0xFFF2F4F7.toInt()
    }
}
