package dev.manito.gestures.calibration

import dev.manito.gestures.features.Posture
import dev.manito.gestures.model.Hand
import kotlin.math.ceil

/** Cómo terminó una grabación de calibración (diseño 16). */
sealed interface CalibrationResult {
    /** Se guarda [prototype] como la versión personal de la pose. */
    data class Saved(
        val prototype: PosePrototype,
    ) : CalibrationResult

    /** Se vio la mano muy pocas veces: hay que volver a intentarlo con la mano a la vista. */
    data object TooFew : CalibrationResult

    /** La forma cambió demasiado mientras se grababa: hay que sostener la pose. */
    data object TooShaky : CalibrationResult

    /** Se parece demasiado a otra pose ya calibrada ([other]): no se guarda para no confundirlas. */
    data class TooClose(
        val other: Posture,
    ) : CalibrationResult
}

/**
 * Graba la forma de la mano durante [durationMs] mientras el usuario sostiene [target] (diseño 16) y calcula su
 * versión personal. Los fotogramas sin mano no cuentan, pero el tiempo sigue.
 */
class CalibrationRecorder(
    val target: Posture,
    private val durationMs: Long = DURATION_MS,
) {
    private val shapes = mutableListOf<FloatArray>()
    private var startMs: Long? = null
    private var lastMs = 0L

    /** Suma un fotograma; [hand] ya llevada a derecha, o `null` si no se vio la mano. */
    fun add(
        hand: Hand?,
        timestampMs: Long,
    ) {
        if (startMs == null) startMs = timestampMs
        lastMs = timestampMs
        if (hand != null && !isDone) shapes += HandShape.of(hand)
    }

    /** De 0 a 1: cuánto del tiempo de grabación pasó. */
    val progress: Float
        get() = startMs?.let { ((lastMs - it).toFloat() / durationMs).coerceIn(0f, 1f) } ?: 0f

    val isDone: Boolean get() = progress >= 1f

    /** El resultado comparado con lo que ya está calibrado en [existing]. */
    fun result(existing: Calibration = Calibration.EMPTY): CalibrationResult {
        if (shapes.size < MIN_SAMPLES) return CalibrationResult.TooFew
        val center = List(HandShape.SIZE) { i -> shapes.map { it[i] }.sorted()[shapes.size / 2] }
        val distances = shapes.map { HandShape.distance(it, center) }.sorted()
        val spread = distances[(ceil(distances.size * SPREAD_QUANTILE).toInt() - 1).coerceIn(0, distances.lastIndex)]
        if (spread > MAX_SPREAD) return CalibrationResult.TooShaky
        val radius = (spread * RADIUS_FACTOR).coerceIn(MIN_RADIUS, MAX_RADIUS)
        val clash =
            existing.poses
                .filterKeys { it != target }
                .entries
                .firstOrNull { (_, other) -> distance(center, other.center) < radius + other.radius }
        if (clash != null) return CalibrationResult.TooClose(clash.key)
        return CalibrationResult.Saved(PosePrototype(center, radius))
    }

    private fun distance(
        a: List<Float>,
        b: List<Float>,
    ): Float = HandShape.distance(a.toFloatArray(), b)

    companion object {
        /** Dos segundos: a 15 fotogramas por segundo son unas 30 formas. */
        const val DURATION_MS = 2_000L
        const val MIN_SAMPLES = 12

        /** Se mira la forma que queda al 90 % más lejos del centro, para que un fotograma raro no cuente. */
        const val SPREAD_QUANTILE = 0.9f
        const val MAX_SPREAD = 0.35f
        const val RADIUS_FACTOR = 2f

        /** El radio mínimo y máximo de una pose personal: lo bastante chico para no tragarse la pose vecina. */
        const val MIN_RADIUS = 0.12f
        const val MAX_RADIUS = 0.3f
    }
}
