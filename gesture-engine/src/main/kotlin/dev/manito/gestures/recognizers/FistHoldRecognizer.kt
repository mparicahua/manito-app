package dev.manito.gestures.recognizers

import dev.manito.gestures.EngineConfig
import dev.manito.gestures.GestureEvent
import dev.manito.gestures.features.HandFeatures
import dev.manito.gestures.features.Posture

/**
 * Reconoce el puño sostenido que pausa o reanuda (RF-5, design.md §5.2). Emite una sola vez por puño, aunque se
 * mantenga cerrado, y respeta un enfriamiento entre dos emisiones para no alternar seguido.
 */
class FistHoldRecognizer(
    var config: EngineConfig = EngineConfig(),
) {
    enum class State {
        /** Sin puño. */
        IDLE,

        /** Puño cerrado, contando el tiempo. */
        HOLDING,

        /** Ya emitió con este puño: espera a que se abra la mano. */
        FIRED,
    }

    var state: State = State.IDLE
        private set

    private var holdStartMs = 0L
    private var lastFiredMs: Long? = null

    fun process(
        features: HandFeatures?,
        timestampMs: Long,
    ): GestureEvent.TogglePause? {
        if (features == null || features.posture != Posture.CLOSED_FIST) {
            reset()
            return null
        }
        when (state) {
            State.IDLE -> {
                state = State.HOLDING
                holdStartMs = timestampMs
            }

            State.HOLDING -> {
                val held = timestampMs - holdStartMs >= config.pauseHoldMs
                val cooled = lastFiredMs?.let { timestampMs - it >= config.pauseCooldownMs } ?: true
                if (held && cooled) {
                    state = State.FIRED
                    lastFiredMs = timestampMs
                    return GestureEvent.TogglePause
                }
            }

            State.FIRED -> {
                Unit
            }
        }
        return null
    }

    /** Vuelve a inactivo; el enfriamiento se conserva. */
    fun reset() {
        state = State.IDLE
    }
}
