package dev.manito.gestures.recognizers

import dev.manito.gestures.EngineConfig
import dev.manito.gestures.GestureEvent
import dev.manito.gestures.features.HandFeatures
import dev.manito.gestures.features.Posture

/**
 * Reconoce el gesto OK sostenido que pide una captura de pantalla (RF-18). Emite una vez por gesto, aunque se
 * mantenga, y respeta un enfriamiento entre dos capturas.
 */
class OkSignRecognizer(
    var config: EngineConfig = EngineConfig(),
) {
    enum class State {
        IDLE,
        HOLDING,
        FIRED,
    }

    var state: State = State.IDLE
        private set

    private var holdStartMs = 0L
    private var lastFiredMs: Long? = null

    fun process(
        features: HandFeatures?,
        timestampMs: Long,
    ): GestureEvent.OkSign? {
        if (features == null || features.posture != Posture.OK) {
            reset()
            return null
        }
        when (state) {
            State.IDLE -> {
                state = State.HOLDING
                holdStartMs = timestampMs
            }

            State.HOLDING -> {
                val held = timestampMs - holdStartMs >= config.okHoldMs
                val cooled = lastFiredMs?.let { timestampMs - it >= config.okCooldownMs } ?: true
                if (held && cooled) {
                    state = State.FIRED
                    lastFiredMs = timestampMs
                    return GestureEvent.OkSign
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
