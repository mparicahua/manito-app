package dev.manito.overlay

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.PixelFormat
import android.graphics.Point
import android.graphics.drawable.GradientDrawable
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.SystemClock
import android.util.Log
import android.util.TypedValue
import android.view.Display
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import dev.manito.AppContainer
import dev.manito.R
import dev.manito.core.ScreenArea
import dev.manito.core.SphereGeometry
import dev.manito.core.SphereLooks
import dev.manito.core.SphereSide
import dev.manito.core.VisionState
import dev.manito.ui.MainActivity
import dev.manito.ui.VisionStarterActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * La esfera flotante sobre las demás apps (RF-2, T3.4). Vive dentro del servicio de accesibilidad como ventana
 * `TYPE_ACCESSIBILITY_OVERLAY`: así no hace falta el permiso "Mostrar sobre otras apps" y la esfera dura lo mismo que
 * el servicio que hace los gestos. Se arrastra, se pega al borde más cercano, recuerda su lugar aunque gire la
 * pantalla y al tocarla abre su menú.
 */
class SphereOverlay(
    private val service: AccessibilityService,
    private val container: AppContainer,
) {
    private val windowManager = service.getSystemService(WindowManager::class.java)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val density = service.resources.displayMetrics.density
    private val sizePx = (SphereView.SIZE_DP * density).roundToInt()
    private val marginPx = (4 * density).roundToInt()

    private var sphere: SphereView? = null
    private var sphereParams: WindowManager.LayoutParams? = null
    private var menu: View? = null
    private var ticker: Job? = null

    /** Empieza a seguir el ajuste "esfera visible" del usuario. */
    fun start() {
        scope.launch {
            container.spherePrefs.visible.collect { visible -> if (visible) show() else hide() }
        }
    }

    /** El servicio se apaga: quita la esfera y el menú. */
    fun stop() {
        hide()
        scope.cancel()
    }

    /** Giró la pantalla: la esfera vuelve a su borde y a su altura relativa. */
    fun onConfigurationChanged() {
        closeMenu()
        val view = sphere ?: return
        val params = sphereParams ?: return
        placeAtSavedPosition(params)
        runCatching { windowManager.updateViewLayout(view, params) }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun show() {
        if (sphere != null) return
        val view = SphereView(service)
        view.setOnClickListener { toggleMenu() }
        val params =
            WindowManager.LayoutParams(
                sizePx,
                sizePx,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT,
            ).apply { gravity = Gravity.TOP or Gravity.START }
        placeAtSavedPosition(params)
        view.setOnTouchListener(DragListener(params))
        try {
            windowManager.addView(view, params)
        } catch (e: RuntimeException) {
            Log.w(TAG, "No se pudo mostrar la esfera", e)
            return
        }
        sphere = view
        sphereParams = params
        ticker = scope.launch { tick(view) }
    }

    private fun hide() {
        closeMenu()
        ticker?.cancel()
        ticker = null
        sphere?.let { runCatching { windowManager.removeView(it) } }
        sphere = null
        sphereParams = null
        container.controller.setSphereArea(null)
    }

    /**
     * Actualiza la esfera 10 veces por segundo con la visión encendida (el anillo que se vacía y el latido) y 2 veces
     * con ella apagada. Es una vista de 68 dp: no se nota en la batería.
     */
    private suspend fun tick(view: SphereView) {
        val controller = container.controller
        val window = controller.engineConfig.activationWindowMs
        while (scope.isActive) {
            val state = controller.state.value
            view.show(SphereLooks.of(state, controller.diagnostics.value, SystemClock.uptimeMillis(), window))
            delay(if (state.vision == VisionState.OFF) 500 else 100)
        }
    }

    private fun placeAtSavedPosition(params: WindowManager.LayoutParams) {
        val (width, height) = screenSize()
        val pixels = SphereGeometry.place(container.spherePrefs.position, sizePx, width, height, marginPx)
        params.x = pixels.x
        params.y = pixels.y
        // El clic del cursor no toca la esfera: el controlador sabe dónde está (RF-7).
        container.controller.setSphereArea(
            ScreenArea(pixels.x.toFloat(), pixels.y.toFloat(), (pixels.x + sizePx).toFloat(), (pixels.y + sizePx).toFloat()),
        )
    }

    /** Arrastra la esfera; si apenas se movió, es un toque y abre o cierra el menú. */
    private inner class DragListener(
        private val params: WindowManager.LayoutParams,
    ) : View.OnTouchListener {
        private val slop = ViewConfiguration.get(service).scaledTouchSlop
        private var downX = 0f
        private var downY = 0f
        private var startX = 0
        private var startY = 0
        private var dragging = false

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouch(
            view: View,
            event: MotionEvent,
        ): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX
                    downY = event.rawY
                    startX = params.x
                    startY = params.y
                    dragging = false
                }

                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downX
                    val dy = event.rawY - downY
                    if (!dragging && (abs(dx) > slop || abs(dy) > slop)) {
                        dragging = true
                        closeMenu()
                    }
                    if (dragging) {
                        params.x = startX + dx.roundToInt()
                        params.y = startY + dy.roundToInt()
                        runCatching { windowManager.updateViewLayout(view, params) }
                    }
                }

                MotionEvent.ACTION_UP -> {
                    if (dragging) {
                        val (width, height) = screenSize()
                        container.spherePrefs.position = SphereGeometry.snap(params.x, params.y, sizePx, width, height)
                        placeAtSavedPosition(params)
                        runCatching { windowManager.updateViewLayout(view, params) }
                    } else {
                        // El toque abre o cierra el menú por el OnClickListener, igual que con TalkBack.
                        view.performClick()
                    }
                }

                MotionEvent.ACTION_CANCEL -> dragging = false
            }
            return true
        }
    }

    private fun toggleMenu() {
        if (menu != null) closeMenu() else openMenu()
    }

    /** Menú de la esfera (RF-2.3): encender o apagar la visión, probar gestos, abrir Manito y ocultar la esfera. */
    @SuppressLint("ClickableViewAccessibility")
    private fun openMenu() {
        val sphereParams = sphereParams ?: return
        val visionOn = container.controller.state.value.vision != VisionState.OFF
        val panel =
            LinearLayout(service).apply {
                orientation = LinearLayout.VERTICAL
                val pad = dp(8)
                setPadding(pad, pad, pad, pad)
                background =
                    GradientDrawable().apply {
                        cornerRadius = dp(22).toFloat()
                        setColor(PANEL)
                    }
                elevation = dp(12).toFloat()
            }
        panel.addView(
            item(if (visionOn) R.string.sphere_menu_turn_off else R.string.sphere_menu_turn_on, primary = !visionOn) {
                if (visionOn) container.controller.stopVision() else startVision()
            },
        )
        panel.addView(item(R.string.sphere_menu_practice) { openApp(practice = true) })
        panel.addView(item(R.string.sphere_menu_open_app) { openApp(practice = false) })
        panel.addView(
            item(R.string.sphere_menu_hide) {
                // Ocultar la esfera también apaga la visión (RF-2.5).
                container.controller.stopVision()
                container.spherePrefs.setVisible(false)
                Toast.makeText(service, R.string.sphere_hidden_toast, Toast.LENGTH_LONG).show()
            },
        )
        val (width, _) = screenSize()
        val menuWidth = dp(240)
        val onLeft = container.spherePrefs.position.side == SphereSide.LEFT
        val params =
            WindowManager.LayoutParams(
                menuWidth,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT,
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = if (onLeft) sphereParams.x + sizePx + dp(4) else (sphereParams.x - menuWidth - dp(4)).coerceAtLeast(0)
                y = sphereParams.y
                if (x + menuWidth > width) x = (width - menuWidth).coerceAtLeast(0)
            }
        panel.setOnTouchListener { _, event ->
            if (event.actionMasked == MotionEvent.ACTION_OUTSIDE) closeMenu()
            false
        }
        try {
            windowManager.addView(panel, params)
        } catch (e: RuntimeException) {
            Log.w(TAG, "No se pudo abrir el menú de la esfera", e)
            return
        }
        menu = panel
        sphere?.menuOpen = true
    }

    private fun closeMenu() {
        menu?.let { runCatching { windowManager.removeView(it) } }
        menu = null
        sphere?.menuOpen = false
    }

    private fun item(
        text: Int,
        primary: Boolean = false,
        onClick: () -> Unit,
    ): TextView =
        TextView(service).apply {
            setText(text)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setTextColor(if (primary) ON_TURQUOISE else LIGHT_TEXT)
            minHeight = dp(52)
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), 0, dp(14), 0)
            if (primary) {
                background =
                    GradientDrawable().apply {
                        cornerRadius = dp(16).toFloat()
                        setColor(TURQUOISE)
                    }
            }
            isClickable = true
            isFocusable = true
            setOnClickListener {
                closeMenu()
                onClick()
            }
        }

    /**
     * Enciende la visión desde la esfera. En Android 14+ el servicio de cámara solo puede empezar con una pantalla de
     * la app visible, así que se abre la pantalla transparente que lo inicia y se cierra sola (design.md §6).
     */
    private fun startVision() {
        val intent =
            Intent(service, VisionStarterActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
        try {
            service.startActivity(intent)
        } catch (e: RuntimeException) {
            Log.w(TAG, "No se pudo abrir la pantalla que enciende la visión", e)
            Toast.makeText(service, R.string.sphere_start_failed, Toast.LENGTH_LONG).show()
        }
    }

    private fun openApp(practice: Boolean) {
        val intent =
            Intent(service, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(MainActivity.EXTRA_PRACTICE, practice)
        runCatching { service.startActivity(intent) }
    }

    private fun screenSize(): Pair<Int, Int> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.maximumWindowMetrics.bounds
            if (bounds.width() > 0 && bounds.height() > 0) return bounds.width() to bounds.height()
        }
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

    private fun dp(value: Int) = (value * density).roundToInt()

    private companion object {
        const val TAG = "Manito"
        const val PANEL = 0xFF1A1D24.toInt()
        const val TURQUOISE = 0xFF3DD9C1.toInt()
        const val ON_TURQUOISE = 0xFF0B1F1C.toInt()
        const val LIGHT_TEXT = 0xFFF2F4F7.toInt()
    }
}
