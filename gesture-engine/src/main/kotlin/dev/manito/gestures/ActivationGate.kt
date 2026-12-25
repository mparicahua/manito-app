package dev.manito.gestures

import dev.manito.gestures.features.HandFeatures
import dev.manito.gestures.features.Posture
import kotlin.math.hypot

/**
 * Compuerta de activación (RF-16, design.md §5.2): solo deja pasar los gestos cuando están armados con la mano
 * abierta quieta, los desarma cuando pasa la ventana sin gestos y lleva el estado de pausa (RF-5).
 *
 * "Mano abierta quieta" es: postura de mano abierta, velocidad del centro de la palma bajo
 * [EngineConfig.armStillnessMax] y la palma de frente (ancho de palma ≥ [EngineConfig.palmFacingMinWidth]),
 * todo durante [EngineConfig.armHoldMs].
 */
class ActivationGate(
    config: EngineConfig = EngineConfig(),
) {
    enum class State {
        DISARMED,
        ARMED,
        PAUSED,
    }

    var config: EngineConfig = config
        set(value) {
            field = value
            if (!value.requireActivationPose && state == State.DISARMED) state = State.ARMED
        }

    var state: State = if (config.requireActivationPose) State.DISARMED else State.ARMED
        private set

    private var stillSinceMs: Long? = null
    private var lastActivityMs = 0L

    /**
     * Hasta cuándo siguen armados los gestos si no llega otro, en el reloj de los fotogramas. `null` si no está
     * armada o si no hay ventana porque la pose de activación está apagada (RF-16.5).
     */
    val armedUntilMs: Long?
        get() =
            if (state == State.ARMED &&
                config.requireActivationPose
            ) {
                lastActivityMs + config.activationWindowMs
            } else {
                null
            }

    /**
     * Procesa un fotograma: [features] de la mano (o `null` si no hay) y el [gesture] que eligió el árbitro.
     * Devuelve lo que sale del motor: `Armed`, `Disarmed` y los gestos que pasan.
     */
    fun process(
        features: HandFeatures?,
        timestampMs: Long,
        gesture: GestureEvent?,
    ): List<GestureEvent> =
        when (state) {
            State.DISARMED -> {
                listOfNotNull(tryToArm(features, timestampMs))
            }

            State.ARMED -> {
                whileArmed(gesture, timestampMs)
            }

            State.PAUSED -> {
                if (gesture == GestureEvent.TogglePause) {
                    state = State.ARMED
                    lastActivityMs = timestampMs
                    listOf(gesture)
                } else {
                    emptyList()
                }
            }
        }

    private fun tryToArm(
        features: HandFeatures?,
        timestampMs: Long,
    ): GestureEvent? {
        if (features == null || !isOpenAndStill(features)) {
            stillSinceMs = null
            return null
        }
        val since = stillSinceMs ?: timestampMs.also { stillSinceMs = it }
        if (timestampMs - since < config.armHoldMs) return null
        stillSinceMs = null
        state = State.ARMED
        lastActivityMs = timestampMs
        return GestureEvent.Armed
    }

    private fun whileArmed(
        gesture: GestureEvent?,
        timestampMs: Long,
    ): List<GestureEvent> {
        if (gesture != null) {
            lastActivityMs = timestampMs
            if (gesture == GestureEvent.TogglePause) state = State.PAUSED
            return listOf(gesture)
        }
        if (config.requireActivationPose && timestampMs - lastActivityMs >= config.activationWindowMs) {
            state = State.DISARMED
            return listOf(GestureEvent.Disarmed)
        }
        return emptyList()
    }

    private fun isOpenAndStill(features: HandFeatures): Boolean =
        features.posture == Posture.OPEN_PALM &&
            hypot(features.velocity.vx, features.velocity.vy) < config.armStillnessMax &&
            features.palmWidth >= config.palmFacingMinWidth
}
