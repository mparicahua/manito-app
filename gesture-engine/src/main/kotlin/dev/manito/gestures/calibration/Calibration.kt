package dev.manito.gestures.calibration

import dev.manito.gestures.features.Posture
import dev.manito.gestures.model.Hand
import dev.manito.gestures.model.HandLandmark
import dev.manito.gestures.model.Landmark
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.math.hypot
import kotlin.math.sqrt

/**
 * La forma de una mano en números que no dependen de dónde está ni de su tamaño (diseño 16): cuánto se estira cada
 * dedo, cuánto asoma el pulgar por arriba y por abajo del resto de la mano, y lo abiertos que están el pulgar con el
 * índice y el índice con el medio. Se calcula sobre la mano ya llevada a derecha.
 */
object HandShape {
    const val SIZE = 9

    fun of(hand: Hand): FloatArray {
        val wrist = hand[HandLandmark.WRIST]
        val size = distance(wrist, hand[HandLandmark.MIDDLE_MCP]).coerceAtLeast(MIN_SIZE)

        fun stretch(
            tip: Int,
            joint: Int,
        ) = distance(wrist, hand[tip]) / distance(wrist, hand[joint]).coerceAtLeast(MIN_SIZE)
        val thumbTip = hand[HandLandmark.THUMB_TIP].y
        val others = NON_THUMB.map { hand[it].y }
        return floatArrayOf(
            stretch(HandLandmark.THUMB_TIP, HandLandmark.THUMB_IP),
            stretch(HandLandmark.INDEX_TIP, HandLandmark.INDEX_PIP),
            stretch(HandLandmark.MIDDLE_TIP, HandLandmark.MIDDLE_PIP),
            stretch(HandLandmark.RING_TIP, HandLandmark.RING_PIP),
            stretch(HandLandmark.PINKY_TIP, HandLandmark.PINKY_PIP),
            (others.min() - thumbTip) / size,
            (thumbTip - others.max()) / size,
            distance(hand[HandLandmark.THUMB_TIP], hand[HandLandmark.INDEX_TIP]) / size,
            distance(hand[HandLandmark.INDEX_TIP], hand[HandLandmark.MIDDLE_TIP]) / size,
        )
    }

    fun distance(
        a: FloatArray,
        b: List<Float>,
    ): Float = sqrt(a.indices.sumOf { ((a[it] - b[it]) * (a[it] - b[it])).toDouble() }).toFloat()

    private fun distance(
        a: Landmark,
        b: Landmark,
    ): Float = hypot(a.x - b.x, a.y - b.y)

    private const val MIN_SIZE = 1e-4f
    private val NON_THUMB = listOf(HandLandmark.WRIST) + (HandLandmark.INDEX_MCP..HandLandmark.PINKY_TIP)
}

/** La versión personal de una pose: el centro de las formas grabadas y hasta qué distancia se acepta. */
@Serializable
data class PosePrototype(
    val center: List<Float>,
    val radius: Float,
)

/**
 * Calibración personal (diseño 16): para cada pose grabada, su forma. Va encima de la versión de fábrica: cuando una
 * mano se parece lo bastante a una pose grabada, manda esa; si no, decide la de fábrica.
 */
@Serializable
data class Calibration(
    val poses: Map<Posture, PosePrototype> = emptyMap(),
) {
    val isEmpty: Boolean get() = poses.isEmpty()

    /** La pose personal que corresponde a [shape], o `null` si no se parece claramente a ninguna. */
    fun classify(shape: FloatArray): Posture? {
        if (poses.isEmpty()) return null
        val ranked =
            poses
                .map { (posture, prototype) ->
                    Triple(posture, prototype, HandShape.distance(shape, prototype.center))
                }.sortedBy { it.third }
        val (posture, prototype, best) = ranked.first()
        if (best > prototype.radius) return null
        // Si otra pose grabada está casi igual de cerca, no se sabe cuál es: decide la de fábrica.
        val second = ranked.getOrNull(1)?.third
        return posture.takeIf { second == null || best < second * CLEAR_MARGIN }
    }

    fun with(
        posture: Posture,
        prototype: PosePrototype,
    ): Calibration = copy(poses = poses + (posture to prototype))

    fun without(posture: Posture): Calibration = copy(poses = poses - posture)

    fun encode(): String = json.encodeToString(serializer(), this)

    companion object {
        val EMPTY = Calibration()

        /** Las poses que se pueden calibrar; el UNSURE y el UNKNOWN no son poses. */
        val CALIBRATABLE: List<Posture> =
            listOf(
                Posture.OPEN_PALM,
                Posture.CLOSED_FIST,
                Posture.THUMB_UP,
                Posture.THUMB_DOWN,
                Posture.OK,
                Posture.POINTING_UP,
                Posture.VICTORY,
                Posture.THREE_FINGERS,
                Posture.I_LOVE_YOU,
            )

        /** La pose más cercana tiene que estar a menos de esta parte de la distancia a la segunda. */
        const val CLEAR_MARGIN = 0.7f

        private val json = Json { ignoreUnknownKeys = true }

        /** Lee lo guardado; algo roto o de una versión vieja se lee como sin calibrar. */
        fun decode(text: String?): Calibration =
            text
                ?.takeIf { it.isNotBlank() }
                ?.let { runCatching { json.decodeFromString(serializer(), it) }.getOrNull() }
                ?.let { read ->
                    Calibration(
                        read.poses.filter { (posture, p) ->
                            posture in CALIBRATABLE &&
                                p.center.size == HandShape.SIZE
                        },
                    )
                }
                ?: EMPTY
    }
}
