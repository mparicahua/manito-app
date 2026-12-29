package dev.manito.gestures.features

import dev.manito.gestures.EngineConfig
import dev.manito.gestures.calibration.HandShape
import dev.manito.gestures.model.CannedGestureType
import dev.manito.gestures.model.Hand
import dev.manito.gestures.model.HandLandmark
import dev.manito.gestures.model.Landmark
import kotlin.math.hypot

/**
 * Calcula las características de una mano por fotograma (design.md §5.1). Guarda estado solo para suavizar
 * la velocidad; [reset] lo borra cuando se pierde la mano.
 */
class FeatureExtractor(
    var config: EngineConfig = EngineConfig(),
) {
    private var lastCenter: Point? = null
    private var lastTimestampMs = 0L
    private var velocity = Velocity.ZERO

    fun extract(
        hand: Hand,
        timestampMs: Long,
    ): HandFeatures {
        val handSize = distance(hand[HandLandmark.WRIST], hand[HandLandmark.MIDDLE_MCP]).coerceAtLeast(MIN_HAND_SIZE)
        val center = palmCenter(hand)
        val extended = extendedFingers(hand)
        val pinch = distance(hand[HandLandmark.THUMB_TIP], hand[HandLandmark.INDEX_TIP]) / handSize
        updateVelocity(center, handSize, timestampMs)
        return HandFeatures(
            handSize = handSize,
            palmCenter = center,
            extendedFingers = extended,
            pinchAperture = pinch,
            palmWidth = distance(hand[HandLandmark.INDEX_MCP], hand[HandLandmark.PINKY_MCP]) / handSize,
            thumbGap = distance(hand[HandLandmark.THUMB_TIP], hand[HandLandmark.INDEX_MCP]) / handSize,
            posture = posture(hand, extended, pinch),
            velocity = velocity,
        )
    }

    fun reset() {
        lastCenter = null
        velocity = Velocity.ZERO
    }

    private fun updateVelocity(
        center: Point,
        handSize: Float,
        timestampMs: Long,
    ) {
        val previous = lastCenter
        val dtMs = timestampMs - lastTimestampMs
        if (previous == null) {
            velocity = Velocity.ZERO
        } else if (dtMs > 0) {
            val seconds = dtMs / 1000f
            val rawVx = (center.x - previous.x) / seconds / handSize
            val rawVy = (center.y - previous.y) / seconds / handSize
            val a = config.smoothingAlpha
            velocity = Velocity(a * rawVx + (1 - a) * velocity.vx, a * rawVy + (1 - a) * velocity.vy)
        } else {
            // Misma marca de tiempo: no hay información nueva de movimiento.
            return
        }
        lastCenter = center
        lastTimestampMs = timestampMs
    }

    private fun posture(
        hand: Hand,
        extended: Set<Finger>,
        pinch: Float,
    ): Posture {
        // Primero la calibración personal (diseño 16): si la mano se parece claramente a una pose grabada por el
        // usuario, manda esa. Si no, decide la versión de fábrica de abajo.
        if (!config.calibration.isEmpty) config.calibration.classify(HandShape.of(hand))?.let { return it }
        // MediaPipe no tiene un gesto OK entrenado (suele decir mano abierta o nada): se mira primero en los puntos.
        if (pinch <= config.okMaxAperture && extended.containsAll(OK_FINGERS)) return Posture.OK
        val canned = hand.cannedGesture
        val longFingers = extended - Finger.THUMB
        // MediaPipe tampoco tiene tres dedos: suele decir paz. Se mira en los puntos, salvo una mano abierta con el
        // pulgar fuera que MediaPipe da por segura (el meñique puede leerse doblado y no hay que romper el armado).
        val trustedOpenPalm =
            canned?.type == CannedGestureType.OPEN_PALM &&
                canned.score >= config.minGestureScore &&
                Finger.THUMB in extended
        if (longFingers == THREE_FINGERS && !trustedOpenPalm) return Posture.THREE_FINGERS
        // Pulgar arriba o abajo por los puntos: MediaPipe falla si el pulgar no está justo vertical o si cree que es
        // un puño. Solo con el pulgar largo y casi vertical, para no confundirlo con un puño de pulgar algo suelto.
        if (longFingers.isEmpty() && Finger.THUMB in extended) thumbDirection(hand)?.let { return it }
        if (canned != null && canned.type != CannedGestureType.NONE && canned.score >= config.minGestureScore) {
            // MediaPipe a veces dice pulgar arriba o abajo con un puño de pulgar algo suelto: si el pulgar no sobresale
            // de la mano, es un puño (la pausa), no Inicio ni Volver.
            val cannedThumb = canned.type == CannedGestureType.THUMB_UP || canned.type == CannedGestureType.THUMB_DOWN
            if (!cannedThumb || longFingers.isNotEmpty()) return canned.type.toPosture()
            when (thumbReach(hand, up = canned.type == CannedGestureType.THUMB_UP)) {
                ThumbReach.OUT -> return canned.type.toPosture()
                ThumbReach.HALF -> return Posture.UNSURE
                ThumbReach.TUCKED -> Unit
            }
        }
        return when {
            extended.size >= OPEN_PALM_MIN_FINGERS -> Posture.OPEN_PALM
            longFingers.isEmpty() -> Posture.CLOSED_FIST
            longFingers == POINTING_FINGERS -> Posture.POINTING_UP
            longFingers == VICTORY_FINGERS -> Posture.VICTORY
            longFingers == I_LOVE_YOU_FINGERS -> Posture.I_LOVE_YOU
            else -> Posture.UNKNOWN
        }
    }

    /** Pulgar arriba o abajo según hacia dónde apunta (base → punta), o `null` si no es claro. */
    private fun thumbDirection(hand: Hand): Posture? {
        val base = hand[HandLandmark.THUMB_MCP]
        val tip = hand[HandLandmark.THUMB_TIP]
        val size = distance(hand[HandLandmark.WRIST], hand[HandLandmark.MIDDLE_MCP]).coerceAtLeast(MIN_HAND_SIZE)
        val dx = tip.x - base.x
        val dy = tip.y - base.y
        val length = hypot(dx, dy) / size
        if (length < config.thumbMinLength) return null
        val fromVertical = Math.toDegrees(kotlin.math.atan2(kotlin.math.abs(dx), kotlin.math.abs(dy)).toDouble())
        if (fromVertical > config.thumbMaxAngleDegrees) return null
        // En la imagen la `y` crece hacia abajo.
        val up = dy < 0
        return when (thumbReach(hand, up)) {
            ThumbReach.OUT -> if (up) Posture.THUMB_UP else Posture.THUMB_DOWN
            ThumbReach.HALF -> Posture.UNSURE
            ThumbReach.TUCKED -> null
        }
    }

    /** Cuánto asoma la punta del pulgar fuera del resto de la mano. */
    private enum class ThumbReach {
        /** Recogida a la altura de los nudillos o por dentro: puño. */
        TUCKED,

        /** Asoma, pero menos de [EngineConfig.thumbClearance]: no está claro. */
        HALF,

        /** Sobresale lo bastante: pulgar arriba o abajo. */
        OUT,
    }

    /**
     * Cuánto sobresale la punta del pulgar de todo el resto de la mano hacia arriba ([up]) o hacia abajo, en tamaños de
     * mano (diseño 11c): en un puño queda apoyada a la altura de los nudillos.
     */
    private fun thumbReach(
        hand: Hand,
        up: Boolean,
    ): ThumbReach {
        val size = distance(hand[HandLandmark.WRIST], hand[HandLandmark.MIDDLE_MCP]).coerceAtLeast(MIN_HAND_SIZE)
        val tip = hand[HandLandmark.THUMB_TIP].y
        val others = NON_THUMB_POINTS.map { hand[it].y }
        val out = (if (up) others.min() - tip else tip - others.max()) / size
        return when {
            out >= config.thumbClearance -> ThumbReach.OUT
            out > config.thumbFistMax -> ThumbReach.HALF
            else -> ThumbReach.TUCKED
        }
    }

    private companion object {
        const val MIN_HAND_SIZE = 1e-4f
        const val OPEN_PALM_MIN_FINGERS = 4
        val OK_FINGERS = setOf(Finger.MIDDLE, Finger.RING, Finger.PINKY)
        val POINTING_FINGERS = setOf(Finger.INDEX)
        val VICTORY_FINGERS = setOf(Finger.INDEX, Finger.MIDDLE)
        val I_LOVE_YOU_FINGERS = setOf(Finger.INDEX, Finger.PINKY)
        val THREE_FINGERS = setOf(Finger.INDEX, Finger.MIDDLE, Finger.RING)

        /** La muñeca y los cuatro dedos largos: todo menos el pulgar. */
        val NON_THUMB_POINTS =
            intArrayOf(HandLandmark.WRIST) + (HandLandmark.INDEX_MCP..HandLandmark.PINKY_TIP).toList()

        val PALM_POINTS =
            intArrayOf(
                HandLandmark.WRIST,
                HandLandmark.INDEX_MCP,
                HandLandmark.MIDDLE_MCP,
                HandLandmark.RING_MCP,
                HandLandmark.PINKY_MCP,
            )

        /** Por dedo: la punta y la articulación con la que se compara su distancia a la muñeca. */
        val FINGER_JOINTS =
            mapOf(
                Finger.THUMB to (HandLandmark.THUMB_TIP to HandLandmark.THUMB_IP),
                Finger.INDEX to (HandLandmark.INDEX_TIP to HandLandmark.INDEX_PIP),
                Finger.MIDDLE to (HandLandmark.MIDDLE_TIP to HandLandmark.MIDDLE_PIP),
                Finger.RING to (HandLandmark.RING_TIP to HandLandmark.RING_PIP),
                Finger.PINKY to (HandLandmark.PINKY_TIP to HandLandmark.PINKY_PIP),
            )

        fun distance(
            a: Landmark,
            b: Landmark,
        ): Float = hypot(a.x - b.x, a.y - b.y)

        fun palmCenter(hand: Hand): Point =
            Point(
                x = PALM_POINTS.map { hand[it].x }.average().toFloat(),
                y = PALM_POINTS.map { hand[it].y }.average().toFloat(),
            )

        /** Un dedo está extendido si su punta está más lejos de la muñeca que su articulación media. */
        fun extendedFingers(hand: Hand): Set<Finger> {
            val wrist = hand[HandLandmark.WRIST]
            return FINGER_JOINTS
                .filter { (_, joints) -> distance(wrist, hand[joints.first]) > distance(wrist, hand[joints.second]) }
                .keys
        }

        fun CannedGestureType.toPosture(): Posture =
            when (this) {
                CannedGestureType.OPEN_PALM -> Posture.OPEN_PALM
                CannedGestureType.CLOSED_FIST -> Posture.CLOSED_FIST
                CannedGestureType.POINTING_UP -> Posture.POINTING_UP
                CannedGestureType.THUMB_UP -> Posture.THUMB_UP
                CannedGestureType.THUMB_DOWN -> Posture.THUMB_DOWN
                CannedGestureType.VICTORY -> Posture.VICTORY
                CannedGestureType.I_LOVE_YOU -> Posture.I_LOVE_YOU
                CannedGestureType.NONE -> Posture.UNKNOWN
            }
    }
}
