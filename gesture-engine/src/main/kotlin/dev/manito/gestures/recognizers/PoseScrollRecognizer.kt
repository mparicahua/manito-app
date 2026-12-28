package dev.manito.gestures.recognizers

import dev.manito.gestures.Direction
import dev.manito.gestures.EngineConfig
import dev.manito.gestures.GestureEvent
import dev.manito.gestures.GestureId
import dev.manito.gestures.features.HandFeatures
import dev.manito.gestures.features.Posture

/**
 * Scroll con poses quietas (RF-4, cambio del 2026-12-25): el índice arriba sube la página y el símbolo de paz la
 * baja. El primer deslizamiento llega tras [EngineConfig.poseScrollHoldMs] con la pose y después uno cada
 * [EngineConfig.poseScrollRepeatMs] mientras se sostiene. Un cambio breve de postura (MediaPipe duda) se tolera
 * [EngineConfig.postureGraceMs].
 */
class PoseScrollRecognizer(
    var config: EngineConfig = EngineConfig(),
) {
    enum class State {
        IDLE,

        /** Con la pose, esperando el primer paso. */
        HOLDING,

        /** Dando pasos mientras se sostiene la pose. */
        SCROLLING,
    }

    var state: State = State.IDLE
        private set

    private var direction: Direction? = null
    private var nextStepAtMs = 0L
    private var lostSinceMs: Long? = null

    fun process(
        features: HandFeatures?,
        timestampMs: Long,
    ): GestureEvent.Scroll? {
        if (features == null) {
            reset()
            return null
        }
        val wanted = directionOf(features.posture)
        if (wanted == null) {
            if (state == State.IDLE) return null
            val since = lostSinceMs ?: timestampMs.also { lostSinceMs = it }
            if (timestampMs - since > config.postureGraceMs) reset()
            return null
        }
        lostSinceMs = null
        if (wanted != direction || state == State.IDLE) {
            direction = wanted
            state = State.HOLDING
            val waitForZoom = wanted == Direction.UP && GestureId.ZOOM in config.enabledGestures
            nextStepAtMs = timestampMs + if (waitForZoom) config.poseScrollZoomHoldMs else config.poseScrollHoldMs
            return null
        }
        if (timestampMs < nextStepAtMs) return null
        state = State.SCROLLING
        nextStepAtMs = timestampMs + config.poseScrollRepeatMs
        return GestureEvent.Scroll(wanted, STEP_MAGNITUDE, steady = true)
    }

    fun reset() {
        state = State.IDLE
        direction = null
        lostSinceMs = null
    }

    private fun directionOf(posture: Posture): Direction? =
        when (posture) {
            Posture.POINTING_UP -> Direction.UP
            Posture.VICTORY -> Direction.DOWN
            else -> null
        }

    private companion object {
        /** Los pasos con pose no dependen de la velocidad de la mano. */
        const val STEP_MAGNITUDE = 1f
    }
}
