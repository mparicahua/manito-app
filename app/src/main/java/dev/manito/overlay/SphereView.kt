package dev.manito.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.SystemClock
import android.view.View
import androidx.annotation.DrawableRes
import androidx.core.content.ContextCompat
import dev.manito.R
import dev.manito.core.SphereIcon
import dev.manito.core.SphereLook
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

/**
 * La esfera flotante (RF-2.4) dibujada con un `View` simple, más liviano que Compose en una ventana flotante
 * (design.md §10). Colores del diseño "Estados de la esfera": gris apagada, contorno turquesa mirando, turquesa con
 * anillo que se vacía armada, ámbar en pausa y el icono del gesto un momento cuando lo reconoce.
 */
@SuppressLint("ViewConstructor")
class SphereView(
    context: Context,
) : View(context) {
    var look: SphereLook = SphereLook.Off
        private set

    /** Mientras el menú está abierto la esfera muestra una X para cerrarlo. */
    var menuOpen: Boolean = false
        set(value) {
            field = value
            invalidate()
        }

    private val density = resources.displayMetrics.density
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val text =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT_BOLD
        }
    private val arcBounds = RectF()
    // Los iconos de los gestos salen de SphereIcon: uno nuevo queda cargado solo, sin olvidarlo aquí (el volumen
    // salía en blanco porque faltaba en esta lista).
    private val icons =
        (
            listOf(
                R.drawable.ic_sphere_hand,
                R.drawable.ic_sphere_eye,
                R.drawable.ic_sphere_pause,
                R.drawable.ic_sphere_close,
            ) + SphereIcon.entries.map(::sphereIconDrawable) + R.drawable.ic_help
        ).associateWith { ContextCompat.getDrawable(context, it)?.mutate() }

    init {
        isClickable = true
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
        updateDescription()
    }

    /** Cambia lo que muestra; solo vuelve a dibujar si algo cambió o si tiene que latir. */
    fun show(look: SphereLook) {
        val pulsing = (look as? SphereLook.Looking)?.handVisible == true || (look as? SphereLook.Armed)?.handVisible == true
        if (look == this.look && !pulsing) return
        if (look::class != this.look::class) {
            this.look = look
            updateDescription()
        } else {
            this.look = look
        }
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val outer = min(width, height) / 2f
        val core = outer - RING_DP * density
        if (menuOpen) {
            circle(canvas, cx, cy, core, LIGHT)
            icon(canvas, R.drawable.ic_sphere_close, cx, cy, DARK_ON_LIGHT)
            return
        }
        when (val look = look) {
            SphereLook.Off -> {
                circle(canvas, cx, cy, core, GRAY_FILL, alpha = 217)
                ring(canvas, cx, cy, core, GRAY_STROKE, 2f)
                icon(canvas, R.drawable.ic_sphere_hand, cx, cy, GRAY_ICON)
            }

            SphereLook.Starting -> {
                circle(canvas, cx, cy, core, DARK)
                ring(canvas, cx, cy, core, TURQUOISE, 2f, alpha = 140)
                icon(canvas, R.drawable.ic_sphere_eye, cx, cy, TURQUOISE, alpha = 140)
            }

            is SphereLook.Looking -> {
                if (look.handVisible) pulse(canvas, cx, cy, core, outer)
                circle(canvas, cx, cy, core, DARK)
                ring(canvas, cx, cy, core, TURQUOISE, 3f)
                icon(canvas, R.drawable.ic_sphere_eye, cx, cy, TURQUOISE)
            }

            is SphereLook.Armed -> {
                arcBounds.set(cx - outer + 3 * density, cy - outer + 3 * density, cx + outer - 3 * density, cy + outer - 3 * density)
                stroke.color = TRACK
                stroke.strokeWidth = 5 * density
                stroke.alpha = 255
                canvas.drawOval(arcBounds, stroke)
                stroke.color = TURQUOISE
                canvas.drawArc(arcBounds, -90f, 360f * look.remaining, false, stroke)
                circle(canvas, cx, cy, core - 2 * density, TURQUOISE)
                val seconds = look.secondsLeft
                if (seconds == null) {
                    icon(canvas, R.drawable.ic_sphere_hand, cx, cy, DARK_ON_TURQUOISE)
                } else {
                    text.color = DARK_ON_TURQUOISE
                    text.textSize = core * 0.8f
                    canvas.drawText("$seconds", cx, cy - (text.descent() + text.ascent()) / 2, text)
                }
            }

            SphereLook.Paused -> {
                circle(canvas, cx, cy, core, AMBER)
                icon(canvas, R.drawable.ic_sphere_pause, cx, cy, DARK_ON_AMBER)
            }

            SphereLook.Unsure -> {
                circle(canvas, cx, cy, core, DARK)
                ring(canvas, cx, cy, core, AMBER, 3f)
                icon(canvas, R.drawable.ic_help, cx, cy, AMBER)
            }

            is SphereLook.Gesture -> {
                val res = sphereIconDrawable(look.icon)
                if (look.done) {
                    circle(canvas, cx, cy, outer - 1 * density, HALO)
                    circle(canvas, cx, cy, core, TURQUOISE)
                    icon(canvas, res, cx, cy, DARK_ON_TURQUOISE)
                } else {
                    // Lo vio, pero no actuó: gris con borde ámbar.
                    circle(canvas, cx, cy, core, GRAY_FILL)
                    ring(canvas, cx, cy, core, AMBER, 2f)
                    icon(canvas, res, cx, cy, GRAY_ICON)
                }
            }
        }
    }

    private fun circle(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        color: Int,
        alpha: Int = 255,
    ) {
        fill.color = color
        fill.alpha = alpha
        canvas.drawCircle(cx, cy, radius, fill)
    }

    private fun ring(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        color: Int,
        widthDp: Float,
        alpha: Int = 255,
    ) {
        stroke.color = color
        stroke.alpha = alpha
        stroke.strokeWidth = widthDp * density
        canvas.drawCircle(cx, cy, radius - widthDp * density / 2, stroke)
    }

    /** Anillo que late mientras ve la mano. */
    private fun pulse(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        core: Float,
        outer: Float,
    ) {
        val phase = (SystemClock.uptimeMillis() % PULSE_MS) / PULSE_MS.toFloat()
        val wave = (sin(phase * 2 * PI).toFloat() + 1) / 2
        stroke.color = PULSE
        stroke.alpha = (120 + 135 * wave).toInt()
        stroke.strokeWidth = 3 * density
        canvas.drawCircle(cx, cy, core + (outer - core - 2 * density) * wave + 1 * density, stroke)
    }

    private fun icon(
        canvas: Canvas,
        @DrawableRes res: Int,
        cx: Float,
        cy: Float,
        color: Int,
        alpha: Int = 255,
    ) {
        val drawable = icons[res] ?: return
        val half = (ICON_DP * density / 2).toInt()
        drawable.setTint(color)
        drawable.alpha = alpha
        drawable.setBounds((cx - half).toInt(), (cy - half).toInt(), (cx + half).toInt(), (cy + half).toInt())
        drawable.draw(canvas)
    }

    private fun updateDescription() {
        contentDescription =
            context.getString(
                when (look) {
                    SphereLook.Off -> R.string.sphere_off
                    SphereLook.Starting -> R.string.sphere_starting
                    is SphereLook.Looking -> R.string.sphere_looking
                    is SphereLook.Armed -> R.string.sphere_armed
                    SphereLook.Paused -> R.string.sphere_paused
                    SphereLook.Unsure -> R.string.sphere_unsure
                    is SphereLook.Gesture -> R.string.sphere_gesture
                },
            )
    }

    companion object {
        /** Lo que la ventana suma al círculo de la esfera para el anillo y el latido (56 dp de esfera → 68 dp). */
        const val RING_SPACE_DP = 12
        private const val RING_DP = 6
        private const val ICON_DP = 24
        private const val PULSE_MS = 1_200L

        private const val TURQUOISE = 0xFF3DD9C1.toInt()
        private const val PULSE = 0xFF2A6B62.toInt()
        private const val HALO = 0xFF16332F.toInt()
        private const val TRACK = 0xFF2A2F3A.toInt()
        private const val DARK = 0xFF1A1D24.toInt()
        private const val GRAY_FILL = 0xFF2A2F3A.toInt()
        private const val GRAY_STROKE = 0xFF5A6272.toInt()
        private const val GRAY_ICON = 0xFFC9D0DC.toInt()
        private const val AMBER = 0xFFFFB067.toInt()
        private const val LIGHT = 0xFFF2F4F7.toInt()
        private const val DARK_ON_TURQUOISE = 0xFF0B1F1C.toInt()
        private const val DARK_ON_AMBER = 0xFF2B1A08.toInt()
        private const val DARK_ON_LIGHT = 0xFF14171C.toInt()
    }
}

/** El dibujo de cada icono de gesto, en la esfera y en su cartelito. */
@DrawableRes
fun sphereIconDrawable(icon: SphereIcon): Int =
    when (icon) {
        SphereIcon.ARROW_UP -> R.drawable.ic_sphere_arrow_up
        SphereIcon.ARROW_DOWN -> R.drawable.ic_sphere_arrow_down
        SphereIcon.CAMERA -> R.drawable.ic_sphere_camera
        SphereIcon.TAP -> R.drawable.ic_sphere_tap
        SphereIcon.VOLUME_UP -> R.drawable.ic_sphere_volume_up
        SphereIcon.VOLUME_DOWN -> R.drawable.ic_sphere_volume_down
        SphereIcon.HOME -> R.drawable.ic_sphere_home
        SphereIcon.BACK -> R.drawable.ic_sphere_back
        SphereIcon.ZOOM_IN -> R.drawable.ic_sphere_zoom_in
        SphereIcon.ZOOM_OUT -> R.drawable.ic_sphere_zoom_out
    }
