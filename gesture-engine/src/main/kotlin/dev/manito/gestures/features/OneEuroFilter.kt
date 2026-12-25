package dev.manito.gestures.features

import kotlin.math.PI
import kotlin.math.abs

/**
 * Filtro One Euro (Casiez, Roussel y Vogel, 2012) para el cursor (design.md §5.2, puntero): con la mano quieta corta
 * mucho (quita el temblor) y al moverse rápido corta menos (casi sin retraso).
 */
class OneEuroFilter(
    private val minCutoff: Float,
    private val beta: Float,
    private val derivativeCutoff: Float = 1f,
) {
    private var last: Float? = null
    private var lastDerivative = 0f
    private var lastTimestampMs = 0L

    fun filter(
        value: Float,
        timestampMs: Long,
    ): Float {
        val previous = last
        val dtMs = timestampMs - lastTimestampMs
        if (previous == null || dtMs <= 0) {
            if (previous == null) {
                last = value
                lastTimestampMs = timestampMs
            }
            return previous ?: value
        }
        val seconds = dtMs / 1000f
        val derivative = lowPass(lastDerivative, (value - previous) / seconds, alpha(derivativeCutoff, seconds))
        val cutoff = minCutoff + beta * abs(derivative)
        val filtered = lowPass(previous, value, alpha(cutoff, seconds))
        last = filtered
        lastDerivative = derivative
        lastTimestampMs = timestampMs
        return filtered
    }

    fun reset() {
        last = null
        lastDerivative = 0f
    }

    private fun lowPass(
        previous: Float,
        value: Float,
        alpha: Float,
    ) = previous + alpha * (value - previous)

    private fun alpha(
        cutoff: Float,
        seconds: Float,
    ): Float {
        val tau = 1f / (2f * PI.toFloat() * cutoff)
        return 1f / (1f + tau / seconds)
    }
}
