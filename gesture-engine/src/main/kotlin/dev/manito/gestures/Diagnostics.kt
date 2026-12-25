package dev.manito.gestures

import dev.manito.gestures.features.Posture
import dev.manito.gestures.model.Handedness

/** Por qué un movimiento de la mano abierta no terminó en scroll. */
data class ScrollRejection(
    val reason: Reason,
    /** Desplazamiento vertical del movimiento, en tamaños de mano. */
    val distance: Float,
    /** Ángulo del movimiento respecto de la vertical, en grados (0 = vertical, 90 = horizontal). */
    val angleDegrees: Float,
    val timestampMs: Long,
) {
    enum class Reason {
        /** Muy inclinado u horizontal: más de [EngineConfig.scrollMaxAngleDegrees] respecto de la vertical. */
        TOO_TILTED,

        /** Vertical, pero más corto que [EngineConfig.scrollThreshold]. */
        TOO_SHORT,

        /** Vertical y largo, pero demasiado lento. */
        TOO_SLOW,
    }
}

/** Qué pasó con el último gesto o movimiento. */
sealed interface GestureOutcome {
    val timestampMs: Long

    /** El gesto salió del motor. */
    data class Accepted(
        val event: GestureEvent,
        override val timestampMs: Long,
    ) : GestureOutcome

    /** El gesto se reconoció, pero la compuerta no lo dejó pasar. */
    data class Blocked(
        val event: GestureEvent,
        val reason: BlockReason,
        override val timestampMs: Long,
    ) : GestureOutcome

    /** Un movimiento que no llegó a ser gesto. */
    data class Rejected(
        val rejection: ScrollRejection,
    ) : GestureOutcome {
        override val timestampMs: Long get() = rejection.timestampMs
    }

    enum class BlockReason {
        DISARMED,
        PAUSED,
    }
}

/** Lo que el motor cuenta de sí mismo para la pantalla de práctica y el registro. */
data class EngineDiagnostics(
    val handVisible: Boolean = false,
    val handedness: Handedness? = null,
    val posture: Posture? = null,
    val gate: ActivationGate.State = ActivationGate.State.DISARMED,
    val lastOutcome: GestureOutcome? = null,
    /** Hasta cuándo siguen armados los gestos, en el reloj de los fotogramas; `null` si no hay ventana (RF-16.5). */
    val armedUntilMs: Long? = null,
)
