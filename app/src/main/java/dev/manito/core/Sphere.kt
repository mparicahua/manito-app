package dev.manito.core

import dev.manito.gestures.Direction
import dev.manito.gestures.EngineDiagnostics
import dev.manito.gestures.GestureEvent
import dev.manito.gestures.GestureOutcome
import dev.manito.gestures.NavTarget
import dev.manito.gestures.ZoomDirection
import dev.manito.gestures.features.Posture
import kotlin.math.ceil
import kotlin.math.roundToInt

/** El icono que la esfera muestra un momento cuando reconoce un gesto. */
enum class SphereIcon {
    ARROW_UP,
    ARROW_DOWN,
    CAMERA,
    TAP,
    VOLUME_UP,
    VOLUME_DOWN,
    HOME,
    BACK,
    ZOOM_IN,
    ZOOM_OUT,
}

/** Lo que dibuja la esfera (RF-2.4, diseño "Estados de la esfera"). */
sealed interface SphereLook {
    /** Visión apagada: gris y semitransparente. */
    data object Off : SphereLook

    /** La cámara se está encendiendo. */
    data object Starting : SphereLook

    /** Visión encendida y desarmada: contorno turquesa; late mientras ve la mano. */
    data class Looking(
        val handVisible: Boolean,
    ) : SphereLook

    /**
     * Armada: turquesa con un anillo que se vacía. [remaining] va de 1 a 0; [secondsLeft] es `null` cuando no hay
     * ventana porque la pose de activación está apagada.
     */
    data class Armed(
        val remaining: Float,
        val secondsLeft: Int?,
        val handVisible: Boolean,
    ) : SphereLook

    /** En pausa: ámbar. */
    data object Paused : SphereLook

    /** No sabe si es puño o pulgar (diseño 11c): contorno ámbar, y no hace nada hasta verlo claro. */
    data object Unsure : SphereLook

    /** Acaba de reconocer un gesto: muestra su icono. [done] es `false` si lo vio pero no actuó (desarmada o en pausa). */
    data class Gesture(
        val icon: SphereIcon,
        val done: Boolean,
    ) : SphereLook
}

/** Calcula [SphereLook] sin nada de Android, para probarlo en la computadora (T3.1). */
object SphereLooks {
    /** Cuánto dura el icono del gesto reconocido. */
    const val GESTURE_FLASH_MS = 1_000L

    /**
     * [nowMs] va en el mismo reloj que los fotogramas (el tiempo desde que se encendió el teléfono). [windowMs] es la
     * ventana de activación, para saber cuánto anillo queda.
     */
    fun of(
        state: ManitoState,
        diagnostics: EngineDiagnostics,
        nowMs: Long,
        windowMs: Long,
    ): SphereLook {
        when (state.vision) {
            VisionState.OFF -> return SphereLook.Off
            VisionState.STARTING -> return SphereLook.Starting
            else -> Unit
        }
        recentGesture(diagnostics, nowMs)?.let { return it }
        if (state.vision == VisionState.PAUSED) return SphereLook.Paused
        if (diagnostics.handVisible && diagnostics.posture == Posture.UNSURE) return SphereLook.Unsure
        if (!state.armed) return SphereLook.Looking(state.handDetected)
        val until = diagnostics.armedUntilMs ?: return SphereLook.Armed(1f, null, state.handDetected)
        val left = (until - nowMs).coerceAtLeast(0)
        return SphereLook.Armed(
            remaining = (left.toFloat() / windowMs).coerceIn(0f, 1f),
            secondsLeft = ceil(left / 1000.0).toInt(),
            handVisible = state.handDetected,
        )
    }

    /**
     * El gesto que el cartelito junto a la esfera nombra ahora (diseño "Visión encendida"), o `null` si no hay que
     * mostrarlo. Solo los gestos que se ejecutaron: uno visto sin armar se queda en el icono gris de la esfera.
     */
    fun badge(look: SphereLook): SphereIcon? = (look as? SphereLook.Gesture)?.takeIf { it.done }?.icon

    private fun recentGesture(
        diagnostics: EngineDiagnostics,
        nowMs: Long,
    ): SphereLook.Gesture? {
        val outcome = diagnostics.lastOutcome ?: return null
        if (nowMs - outcome.timestampMs >= GESTURE_FLASH_MS) return null
        val (event, done) =
            when (outcome) {
                is GestureOutcome.Accepted -> outcome.event to true
                is GestureOutcome.Blocked -> outcome.event to false
                is GestureOutcome.Rejected -> return null
            }
        val icon =
            when (event) {
                is GestureEvent.Scroll -> if (event.direction == Direction.UP) SphereIcon.ARROW_UP else SphereIcon.ARROW_DOWN
                GestureEvent.OkSign -> SphereIcon.CAMERA
                is GestureEvent.CursorClick -> SphereIcon.TAP
                is GestureEvent.Zoom -> if (event.direction == ZoomDirection.IN) SphereIcon.ZOOM_IN else SphereIcon.ZOOM_OUT
                is GestureEvent.Navigate -> if (event.target == NavTarget.HOME) SphereIcon.HOME else SphereIcon.BACK
                is GestureEvent.Volume -> if (event.direction == Direction.UP) SphereIcon.VOLUME_UP else SphereIcon.VOLUME_DOWN
                else -> return null
            }
        return SphereLook.Gesture(icon, done)
    }
}

/** A qué borde de la pantalla está pegada la esfera. */
enum class SphereSide {
    LEFT,
    RIGHT,
}

/**
 * Dónde está la esfera, guardado de forma relativa para que sobreviva a la rotación (RF-2.2): el borde y la altura
 * entre 0 (arriba) y 1 (abajo).
 */
data class SpherePosition(
    val side: SphereSide,
    val yFraction: Float,
) {
    companion object {
        val DEFAULT = SpherePosition(SphereSide.RIGHT, 0.4f)
    }
}

/** La esquina superior izquierda de la esfera en píxeles. */
data class SpherePixels(
    val x: Int,
    val y: Int,
)

/** Pegar la esfera al borde más cercano y volver a ponerla en su lugar (T3.1). */
object SphereGeometry {
    /** La esfera se soltó con su esquina en ([x], [y]): devuelve el borde más cercano a su centro y su altura relativa. */
    fun snap(
        x: Int,
        y: Int,
        size: Int,
        screenWidth: Int,
        screenHeight: Int,
    ): SpherePosition {
        val side = if (x + size / 2 < screenWidth / 2) SphereSide.LEFT else SphereSide.RIGHT
        val free = screenHeight - size
        val fraction = if (free <= 0) 0f else y.coerceIn(0, free).toFloat() / free
        return SpherePosition(side, fraction)
    }

    /** Dónde dibujar la esfera en una pantalla de este tamaño, a [margin] píxeles del borde. */
    fun place(
        position: SpherePosition,
        size: Int,
        screenWidth: Int,
        screenHeight: Int,
        margin: Int,
    ): SpherePixels {
        val x = if (position.side == SphereSide.LEFT) margin else screenWidth - size - margin
        val free = (screenHeight - size).coerceAtLeast(0)
        return SpherePixels(x, (position.yFraction.coerceIn(0f, 1f) * free).roundToInt())
    }
}
