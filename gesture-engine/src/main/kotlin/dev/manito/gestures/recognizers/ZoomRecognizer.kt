package dev.manito.gestures.recognizers

import dev.manito.gestures.EngineConfig
import dev.manito.gestures.GestureEvent
import dev.manito.gestures.ZoomDirection
import dev.manito.gestures.features.Posture
import dev.manito.gestures.model.Hand
import dev.manito.gestures.model.HandLandmark
import kotlin.math.hypot

/**
 * Zoom con las dos manos (RF-8, aprobado el 2026-12-25): con los dos índices arriba, tras [EngineConfig.zoomHoldMs]
 * toma la distancia entre las puntas como punto de partida; cada vez que crece [EngineConfig.zoomStepRatio] veces emite
 * un paso para acercar, y cada vez que se achica lo mismo, uno para alejar. Usa las dos manos aunque el ajuste de mano
 * diga solo una, porque el gesto las necesita. Un cambio breve de postura se tolera [EngineConfig.postureGraceMs].
 */
class ZoomRecognizer(
    var config: EngineConfig = EngineConfig(),
) {
    enum class State {
        IDLE,

        /** Con los dos índices arriba, esperando para tomar la distancia de partida. */
        HOLDING,

        /** Siguiendo la distancia entre los índices. */
        TRACKING,
    }

    var state: State = State.IDLE
        private set

    private var holdUntilMs = 0L
    private var anchor = 0f
    private var lostSinceMs: Long? = null

    /**
     * [hands] son las manos del fotograma y [postures] la postura de cada una, en el mismo orden. Devuelve un paso de
     * zoom o `null`.
     */
    fun process(
        hands: List<Hand>,
        postures: List<Posture>,
        timestampMs: Long,
    ): GestureEvent.Zoom? {
        val pointing = hands.indices.filter { postures.getOrNull(it) == Posture.POINTING_UP }
        if (pointing.size < 2) {
            if (state == State.IDLE) return null
            if (hands.isEmpty()) {
                reset()
                return null
            }
            val since = lostSinceMs ?: timestampMs.also { lostSinceMs = it }
            if (timestampMs - since > config.postureGraceMs) reset()
            return null
        }
        lostSinceMs = null
        val distance = distance(hands[pointing[0]], hands[pointing[1]])
        return when (state) {
            State.IDLE -> {
                state = State.HOLDING
                holdUntilMs = timestampMs + config.zoomHoldMs
                null
            }

            State.HOLDING -> {
                if (timestampMs >= holdUntilMs) {
                    state = State.TRACKING
                    anchor = distance
                }
                null
            }

            State.TRACKING -> {
                step(distance)
            }
        }
    }

    private fun step(distance: Float): GestureEvent.Zoom? {
        val ratio = config.zoomStepRatio
        return when {
            distance >= anchor * ratio -> {
                anchor *= ratio
                GestureEvent.Zoom(ZoomDirection.IN)
            }

            distance <= anchor / ratio -> {
                anchor /= ratio
                GestureEvent.Zoom(ZoomDirection.OUT)
            }

            else -> {
                null
            }
        }
    }

    fun reset() {
        state = State.IDLE
        lostSinceMs = null
    }

    private companion object {
        const val MIN_HAND_SIZE = 1e-4f

        /** Distancia entre las puntas de los índices, en tamaños de mano (el promedio de las dos). */
        fun distance(
            a: Hand,
            b: Hand,
        ): Float {
            val tipA = a.landmarks[HandLandmark.INDEX_TIP]
            val tipB = b.landmarks[HandLandmark.INDEX_TIP]
            val size = (handSize(a) + handSize(b)) / 2
            return hypot(tipA.x - tipB.x, tipA.y - tipB.y) / size.coerceAtLeast(MIN_HAND_SIZE)
        }

        fun handSize(hand: Hand): Float {
            val wrist = hand.landmarks[HandLandmark.WRIST]
            val middle = hand.landmarks[HandLandmark.MIDDLE_MCP]
            return hypot(wrist.x - middle.x, wrist.y - middle.y)
        }
    }
}
