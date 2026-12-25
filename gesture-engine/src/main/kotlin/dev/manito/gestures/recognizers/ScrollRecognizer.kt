package dev.manito.gestures.recognizers

import dev.manito.gestures.Direction
import dev.manito.gestures.EngineConfig
import dev.manito.gestures.GestureEvent
import dev.manito.gestures.features.HandFeatures
import dev.manito.gestures.features.Point
import dev.manito.gestures.features.Posture
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.tan

/**
 * Reconoce el scroll vertical con la mano abierta (RF-4, design.md §5.2).
 *
 * - La mano abierta tiene que confirmarse durante [EngineConfig.confirmFrames] fotogramas.
 * - El desplazamiento se mide desde un punto de inicio que se mueve con la mano mientras va lenta: así un
 *   movimiento lento que se acumula no termina en scroll, solo un movimiento decidido.
 * - Dispara cuando el desplazamiento vertical supera [EngineConfig.scrollThreshold], la velocidad vertical
 *   supera [EngineConfig.scrollMinVelocity] y el ángulo está dentro de [EngineConfig.scrollMaxAngleDegrees].
 * - Después espera el enfriamiento **y** que la mano vuelva a la zona neutra alrededor del punto de inicio,
 *   para que la mano que regresa no haga un scroll contrario.
 */
class ScrollRecognizer(
    private val config: EngineConfig = EngineConfig(),
) {
    enum class State {
        /** Sin mano abierta. */
        IDLE,

        /** Mano abierta en los primeros fotogramas, todavía sin confirmar. */
        CANDIDATE,

        /** Mano abierta confirmada: se mide el desplazamiento desde el punto de inicio. */
        TRACKING,

        /** Ya emitió un scroll: espera el enfriamiento y que la mano vuelva a la zona neutra. */
        COOLDOWN,
    }

    var state: State = State.IDLE
        private set

    private var confirmedFrames = 0
    private var anchor = Point(0f, 0f)
    private var emittedAtMs = 0L
    private val maxSlope = tan(Math.toRadians(config.scrollMaxAngleDegrees.toDouble())).toFloat()

    /** Procesa un fotograma; [features] es `null` si no hay mano. Devuelve el scroll si se completó. */
    fun process(
        features: HandFeatures?,
        timestampMs: Long,
    ): GestureEvent.Scroll? {
        if (features == null || features.posture != Posture.OPEN_PALM) {
            reset()
            return null
        }
        return when (state) {
            State.IDLE, State.CANDIDATE -> {
                confirm(features)
                null
            }

            State.TRACKING -> {
                track(features, timestampMs)
            }

            State.COOLDOWN -> {
                cool(features, timestampMs)
                null
            }
        }
    }

    fun reset() {
        state = State.IDLE
        confirmedFrames = 0
    }

    private fun confirm(features: HandFeatures) {
        confirmedFrames++
        state = State.CANDIDATE
        if (confirmedFrames >= config.confirmFrames) {
            startTracking(features)
        }
    }

    private fun startTracking(features: HandFeatures) {
        state = State.TRACKING
        anchor = features.palmCenter
    }

    private fun track(
        features: HandFeatures,
        timestampMs: Long,
    ): GestureEvent.Scroll? {
        val vy = features.velocity.vy
        if (abs(vy) < config.scrollMinVelocity) {
            // Mano quieta o lenta: el punto de inicio la acompaña.
            anchor = features.palmCenter
            return null
        }
        val dx = (features.palmCenter.x - anchor.x) / features.handSize
        val dy = (features.palmCenter.y - anchor.y) / features.handSize
        val farEnough = abs(dy) >= config.scrollThreshold
        val vertical = abs(dx) <= abs(dy) * maxSlope
        val sameDirection = (dy < 0) == (vy < 0)
        if (!farEnough || !vertical || !sameDirection) return null

        state = State.COOLDOWN
        emittedAtMs = timestampMs
        return GestureEvent.Scroll(
            direction = if (dy < 0) Direction.UP else Direction.DOWN,
            magnitude = abs(vy),
        )
    }

    private fun cool(
        features: HandFeatures,
        timestampMs: Long,
    ) {
        val cooled = timestampMs - emittedAtMs >= config.scrollCooldownMs
        val center = features.palmCenter
        val distance = hypot(center.x - anchor.x, center.y - anchor.y) / features.handSize
        if (cooled && distance <= config.scrollNeutralZone) {
            // La postura sigue confirmada: se vuelve a seguir desde aquí sin esperar otros fotogramas.
            startTracking(features)
        }
    }
}
