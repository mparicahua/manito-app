package dev.manito.gestures.recognizers

import dev.manito.gestures.Direction
import dev.manito.gestures.EngineConfig
import dev.manito.gestures.GestureEvent
import dev.manito.gestures.features.HandFeatures
import dev.manito.gestures.features.Posture

/**
 * Volumen con tres dedos (RF-8, pedido del 2026-12-25): con índice, medio y anular arriba, cada vez que la mano sube
 * [EngineConfig.volumeStep] tamaños de mano emite un paso hacia arriba, y al bajar, uno hacia abajo. El punto de
 * partida se toma tras [EngineConfig.volumeHoldMs] con la pose, así el movimiento de llegada no cuenta. Un cambio breve
 * de postura se tolera [EngineConfig.postureGraceMs].
 */
class VolumeRecognizer(
    var config: EngineConfig = EngineConfig(),
) {
    enum class State {
        IDLE,

        /** Con la pose, esperando para tomar el punto de partida. */
        HOLDING,

        /** Siguiendo la altura de la mano. */
        ADJUSTING,
    }

    var state: State = State.IDLE
        private set

    private var holdUntilMs = 0L
    private var anchorY = 0f
    private var lostSinceMs: Long? = null

    fun process(
        features: HandFeatures?,
        timestampMs: Long,
    ): GestureEvent.Volume? {
        if (features == null) {
            reset()
            return null
        }
        if (features.posture != Posture.THREE_FINGERS) {
            if (state == State.IDLE) return null
            val since = lostSinceMs ?: timestampMs.also { lostSinceMs = it }
            if (timestampMs - since > config.postureGraceMs) reset()
            return null
        }
        lostSinceMs = null
        return when (state) {
            State.IDLE -> {
                state = State.HOLDING
                holdUntilMs = timestampMs + config.volumeHoldMs
                null
            }

            State.HOLDING -> {
                if (timestampMs >= holdUntilMs) {
                    state = State.ADJUSTING
                    anchorY = features.palmCenter.y
                }
                null
            }

            State.ADJUSTING -> {
                step(features)
            }
        }
    }

    /** Un paso por fotograma como mucho; el punto de partida avanza un tramo con cada paso. */
    private fun step(features: HandFeatures): GestureEvent.Volume? {
        val stepY = config.volumeStep * features.handSize
        // En la imagen la `y` crece hacia abajo: la mano sube cuando su `y` baja.
        val rise = anchorY - features.palmCenter.y
        return when {
            rise >= stepY - EPSILON -> {
                anchorY -= stepY
                GestureEvent.Volume(Direction.UP)
            }

            -rise >= stepY - EPSILON -> {
                anchorY += stepY
                GestureEvent.Volume(Direction.DOWN)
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
        /** Tolerancia de redondeo: subir justo un tramo cuenta como un paso. */
        const val EPSILON = 1e-4f
    }
}
