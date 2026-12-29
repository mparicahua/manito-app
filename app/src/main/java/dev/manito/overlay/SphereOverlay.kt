package dev.manito.overlay

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.PixelFormat
import android.graphics.Typeface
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
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import dev.manito.AppContainer
import dev.manito.R
import dev.manito.core.ScreenArea
import dev.manito.core.SphereGeometry
import dev.manito.core.SphereIcon
import dev.manito.core.SphereLooks
import dev.manito.core.SphereSide
import dev.manito.core.SphereSize
import dev.manito.core.VisionState
import dev.manito.ui.MainActivity
import dev.manito.ui.Page
import dev.manito.ui.VisionStarterActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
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
    /** Lado de la ventana de la esfera: el círculo del ajuste "Tamaño de la esfera" más el anillo. */
    private var sizePx = windowPx(container.settings.settings.value.sphereSize)
    private val marginPx = (4 * density).roundToInt()

    private var sphere: SphereView? = null
    private var sphereParams: WindowManager.LayoutParams? = null
    private var menu: View? = null
    private var ticker: Job? = null
    private var badge: Badge? = null

    /** Empieza a seguir el ajuste "esfera visible" del usuario. */
    fun start() {
        scope.launch {
            combine(container.spherePrefs.visible, container.settings.settings.map { it.sphereSize }) { visible, size ->
                visible to size
            }.distinctUntilChanged()
                .collect { (visible, size) ->
                    val newSize = windowPx(size)
                    if (newSize != sizePx) {
                        // Cambió el tamaño: se vuelve a crear la ventana con el nuevo lado.
                        hide()
                        sizePx = newSize
                    }
                    if (visible) show() else hide()
                }
        }
    }

    private fun windowPx(size: SphereSize) = ((size.dp + SphereView.RING_SPACE_DP) * density).roundToInt()

    /** El servicio se apaga: quita la esfera y el menú. */
    fun stop() {
        hide()
        scope.cancel()
    }

    /** Giró la pantalla: la esfera vuelve a su borde y a su altura relativa. */
    fun onConfigurationChanged() {
        closeMenu()
        showBadge(null)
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
        badge?.remove()
        badge = null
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
            val look = SphereLooks.of(state, controller.diagnostics.value, SystemClock.uptimeMillis(), window)
            view.show(look)
            showBadge(if (menu == null) SphereLooks.badge(look) else null)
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
                        showBadge(null)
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

    /**
     * Menú de la esfera (RF-2.3, diseño "Menú de la esfera"): encabezado con el estado de la visión, encender o
     * apagar, Gestos, Probar gestos, Ajustes y ocultar la esfera.
     */
    @SuppressLint("ClickableViewAccessibility")
    private fun openMenu() {
        val sphereParams = sphereParams ?: return
        showBadge(null)
        val vision = container.controller.state.value.vision
        val visionOn = vision != VisionState.OFF
        val panel =
            LinearLayout(service).apply {
                orientation = LinearLayout.VERTICAL
                val pad = dp(8)
                setPadding(pad, pad, pad, pad)
                background = rounded(PANEL, 24, stroke = LINE)
                elevation = dp(12).toFloat()
            }
        panel.addView(menuHeader(vision))
        panel.addView(
            if (visionOn) {
                item(R.string.sphere_menu_turn_off, R.drawable.ic_power) { container.controller.stopVision() }
            } else {
                item(R.string.sphere_menu_turn_on, R.drawable.ic_eye, primary = true) { startVision() }
            },
        )
        panel.addView(item(R.string.sphere_menu_gestures, R.drawable.ic_nav_gestures) { openApp(Page.GESTURES) })
        panel.addView(item(R.string.sphere_menu_practice, R.drawable.ic_nav_practice) { openApp(Page.PRACTICE) })
        panel.addView(item(R.string.sphere_menu_settings, R.drawable.ic_nav_settings) { openApp(Page.SETTINGS) })
        panel.addView(
            View(service).apply {
                setBackgroundColor(LINE)
                layoutParams =
                    LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1)).apply {
                        setMargins(dp(8), dp(2), dp(8), dp(2))
                    }
            },
        )
        panel.addView(
            item(R.string.sphere_menu_hide, R.drawable.ic_eye_off, muted = true) {
                // Ocultar la esfera también apaga la visión (RF-2.5).
                container.controller.stopVision()
                container.spherePrefs.setVisible(false)
                Toast.makeText(service, R.string.sphere_hidden_toast, Toast.LENGTH_LONG).show()
            },
        )
        val (width, _) = screenSize()
        val menuWidth = dp(250)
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

    /** "Manito" y, a la derecha, un punto de color con el estado de la visión. */
    private fun menuHeader(vision: VisionState): View =
        LinearLayout(service).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(8), dp(10), dp(10))
            addView(
                TextView(service).apply {
                    setText(R.string.home_title)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                    setTextColor(LIGHT_TEXT)
                    typeface = font(R.font.space_grotesk_bold)
                },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
            )
            val (dot, status) =
                when (vision) {
                    VisionState.OFF -> GRAY_DOT to R.string.sphere_menu_status_off
                    VisionState.PAUSED -> AMBER to R.string.sphere_menu_status_paused
                    else -> TURQUOISE to R.string.sphere_menu_status_on
                }
            addView(
                View(service).apply { background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(dot) } },
                LinearLayout.LayoutParams(dp(8), dp(8)).apply { marginEnd = dp(8) },
            )
            addView(
                TextView(service).apply {
                    setText(status)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    setTextColor(MUTED_TEXT)
                    typeface = font(R.font.inter_regular)
                },
            )
        }

    private fun closeMenu() {
        menu?.let { runCatching { windowManager.removeView(it) } }
        menu = null
        sphere?.menuOpen = false
    }

    private fun item(
        text: Int,
        icon: Int,
        primary: Boolean = false,
        muted: Boolean = false,
        onClick: () -> Unit,
    ): TextView =
        TextView(service).apply {
            setText(text)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            val color =
                when {
                    primary -> ON_TURQUOISE
                    muted -> SOFT_TEXT
                    else -> LIGHT_TEXT
                }
            setTextColor(color)
            typeface = font(if (primary) R.font.inter_semibold else R.font.inter_medium)
            minHeight = dp(if (primary) 56 else 52)
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), 0, dp(14), 0)
            compoundDrawablePadding = dp(12)
            ContextCompat.getDrawable(service, icon)?.mutate()?.let { drawable ->
                drawable.setTint(
                    when {
                        primary -> ON_TURQUOISE
                        muted -> MUTED_TEXT
                        else -> TURQUOISE
                    },
                )
                drawable.setBounds(0, 0, dp(22), dp(22))
                setCompoundDrawablesRelative(drawable, null, null, null)
            }
            if (primary) background = rounded(TURQUOISE, 16)
            isClickable = true
            isFocusable = true
            setOnClickListener {
                closeMenu()
                onClick()
            }
        }

    /** Muestra el cartelito con [icon] junto a la esfera, o lo esconde con `null`. */
    private fun showBadge(icon: SphereIcon?) {
        if (icon == null) {
            badge?.hide()
            return
        }
        val current = badge ?: Badge().also { badge = it }
        current.show(icon)
    }

    /**
     * El cartelito del diseño "Visión encendida": junto a la esfera, el icono del gesto, lo que hizo y con qué pose.
     * No recibe toques, así que no estorba al dedo ni al clic del cursor.
     */
    private inner class Badge {
        private val iconView =
            ImageView(service).apply { setColorFilter(TURQUOISE) }
        private val action =
            TextView(service).apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                setTextColor(LIGHT_TEXT)
                typeface = font(R.font.inter_semibold)
                maxLines = 1
            }
        private val pose =
            TextView(service).apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setTextColor(MUTED_TEXT)
                typeface = font(R.font.inter_regular)
                maxLines = 1
            }
        private val view =
            LinearLayout(service).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(10), dp(10), dp(12), dp(10))
                background = rounded(BADGE, 18, stroke = TURQUOISE_LINE)
                elevation = dp(10).toFloat()
                val tile =
                    FrameLayout(service).apply {
                        background = rounded(TURQUOISE_TILE, 13)
                        addView(iconView, FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER))
                    }
                addView(tile, LinearLayout.LayoutParams(dp(40), dp(40)).apply { marginEnd = dp(10) })
                addView(
                    LinearLayout(service).apply {
                        orientation = LinearLayout.VERTICAL
                        addView(action)
                        addView(pose)
                    },
                )
            }
        private val params =
            WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT,
            ).apply { gravity = Gravity.TOP or Gravity.START }
        private var shown: SphereIcon? = null
        private var attached = false

        fun show(icon: SphereIcon) {
            if (icon == shown && attached) return
            val sphereParams = sphereParams ?: return
            iconView.setImageResource(sphereIconDrawable(icon))
            val (actionText, poseText) = badgeText(icon)
            action.setText(actionText)
            pose.setText(poseText)
            view.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
            val onLeft = container.spherePrefs.position.side == SphereSide.LEFT
            params.x =
                if (onLeft) {
                    sphereParams.x + sizePx + dp(6)
                } else {
                    (sphereParams.x - view.measuredWidth - dp(6)).coerceAtLeast(0)
                }
            params.y = (sphereParams.y + sizePx / 2 - view.measuredHeight / 2).coerceAtLeast(0)
            if (attached) {
                runCatching { windowManager.updateViewLayout(view, params) }
            } else {
                try {
                    windowManager.addView(view, params)
                    attached = true
                } catch (e: RuntimeException) {
                    Log.w(TAG, "No se pudo mostrar el cartelito del gesto", e)
                    return
                }
            }
            view.contentDescription = service.getString(actionText)
            shown = icon
        }

        fun hide() {
            if (!attached) return
            runCatching { windowManager.removeView(view) }
            attached = false
            shown = null
        }

        fun remove() = hide()
    }

    private fun rounded(
        color: Int,
        radiusDp: Int,
        stroke: Int? = null,
    ) = GradientDrawable().apply {
        cornerRadius = dp(radiusDp).toFloat()
        setColor(color)
        stroke?.let { setStroke(dp(1), it) }
    }

    private fun font(res: Int): Typeface? = runCatching { ResourcesCompat.getFont(service, res) }.getOrNull()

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

    private fun openApp(page: Page) {
        val intent =
            Intent(service, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(MainActivity.EXTRA_PAGE, page.name)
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

    /** Lo que dice el cartelito de cada gesto: la acción y la pose. */
    private fun badgeText(icon: SphereIcon): Pair<Int, Int> =
        when (icon) {
            SphereIcon.ARROW_UP -> R.string.badge_scroll_up to R.string.badge_scroll_up_pose
            SphereIcon.ARROW_DOWN -> R.string.badge_scroll_down to R.string.badge_scroll_down_pose
            SphereIcon.CAMERA -> R.string.badge_screenshot to R.string.badge_screenshot_pose
            SphereIcon.TAP -> R.string.badge_click to R.string.badge_click_pose
            SphereIcon.VOLUME_UP -> R.string.badge_volume_up to R.string.badge_volume_up_pose
            SphereIcon.VOLUME_DOWN -> R.string.badge_volume_down to R.string.badge_volume_down_pose
            SphereIcon.HOME -> R.string.badge_home to R.string.badge_home_pose
            SphereIcon.BACK -> R.string.badge_back to R.string.badge_back_pose
            SphereIcon.ZOOM_IN -> R.string.badge_zoom_in to R.string.badge_zoom_in_pose
            SphereIcon.ZOOM_OUT -> R.string.badge_zoom_out to R.string.badge_zoom_out_pose
        }

    private companion object {
        const val TAG = "Manito"
        const val PANEL = 0xFF1A1D24.toInt()
        const val TURQUOISE = 0xFF3DD9C1.toInt()
        const val ON_TURQUOISE = 0xFF0B1F1C.toInt()
        const val LIGHT_TEXT = 0xFFF2F4F7.toInt()
        const val SOFT_TEXT = 0xFFC9D0DC.toInt()
        const val MUTED_TEXT = 0xFF9AA3B2.toInt()
        const val LINE = 0xFF262B35.toInt()
        const val GRAY_DOT = 0xFF5A6272.toInt()
        const val AMBER = 0xFFFFB067.toInt()
        const val BADGE = 0xFF14171C.toInt()
        const val TURQUOISE_LINE = 0xFF2A6B62.toInt()
        const val TURQUOISE_TILE = 0xFF16332F.toInt()
    }
}
