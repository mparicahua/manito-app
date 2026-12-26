package dev.manito.gestures.recognizers

import dev.manito.gestures.EngineConfig
import dev.manito.gestures.GestureEvent
import dev.manito.gestures.NavTarget
import dev.manito.gestures.features.HandFeatures
import dev.manito.gestures.features.Posture

/**
 * Navegación con el pulgar (RF-15, decidido el 2026-12-26): pulgar arriba sostenido [EngineConfig.navHoldMs] va a
 * Inicio y pulgar abajo vuelve atrás. Emite una vez por pose y respeta [EngineConfig.navCooldownMs] entre dos
 * navegaciones. Las posturas vienen de MediaPipe, que las tiene entrenadas: deducirlas de los puntos confundiría un
 * puño con el pulgar algo suelto con un pulgar arriba.
 */
class NavigationRecognizer(
    var config: EngineConfig = EngineConfig(),
) {
    enum class State {
        IDLE,

        /** Con el pulgar arriba o abajo, contando el tiempo. */
        HOLDING,

        /** Ya navegó con esta pose: espera a que cambie. */
        FIRED,
    }

    var state: State = State.IDLE
        private set

    private var target: NavTarget? = null
    private var holdStartMs = 0L
    private var lastFiredMs: Long? = null

    fun process(
        features: HandFeatures?,
        timestampMs: Long,
    ): GestureEvent.Navigate? {
        val wanted = features?.let { targetOf(it.posture) }
        if (wanted == null) {
            reset()
            return null
        }
        if (wanted != target) {
            target = wanted
            state = State.HOLDING
            holdStartMs = timestampMs
            return null
        }
        if (state != State.HOLDING) return null
        val held = timestampMs - holdStartMs >= config.navHoldMs
        val cooled = lastFiredMs?.let { timestampMs - it >= config.navCooldownMs } ?: true
        if (!held || !cooled) return null
        state = State.FIRED
        lastFiredMs = timestampMs
        return GestureEvent.Navigate(wanted)
    }

    /** Vuelve a inactivo; el enfriamiento se conserva. */
    fun reset() {
        state = State.IDLE
        target = null
    }

    private fun targetOf(posture: Posture): NavTarget? =
        when (posture) {
            Posture.THUMB_UP -> NavTarget.HOME
            Posture.THUMB_DOWN -> NavTarget.BACK
            else -> null
        }
}
