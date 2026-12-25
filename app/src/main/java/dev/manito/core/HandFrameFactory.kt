package dev.manito.core

import dev.manito.gestures.model.CannedGesture
import dev.manito.gestures.model.CannedGestureType
import dev.manito.gestures.model.Hand
import dev.manito.gestures.model.HandFrame
import dev.manito.gestures.model.HandLandmark
import dev.manito.gestures.model.Handedness
import dev.manito.gestures.model.Landmark

/** Una mano tal como la entrega MediaPipe, sin tipos de MediaPipe (así se prueba en la JVM). */
data class RawHand(
    /** 21 puntos `(x, y, z)` normalizados a la imagen que recibió MediaPipe. */
    val points: List<Triple<Float, Float, Float>>,
    /** `"Left"` o `"Right"`, como lo escribe MediaPipe. */
    val handednessLabel: String,
    val handednessScore: Float,
    /** Nombre del gesto de MediaPipe (`"Open_Palm"`, `"Closed_Fist"`, `"ILoveYou"`, `"None"`…), o `null`. */
    val gestureName: String?,
    val gestureScore: Float,
)

/**
 * Traduce el resultado de MediaPipe a un [HandFrame] del motor (design.md §4): pasa los puntos a la vista del
 * usuario con [mapper] y corrige la lateralidad.
 *
 * MediaPipe supone que la imagen viene espejada (como una selfie). La imagen de la cámara frontal que le pasa
 * Manito no lo está, así que por defecto se intercambian `Left` y `Right` ([swapHandedness]). Esto se comprueba en
 * el celular en la Fase 2 (T2.5).
 */
class HandFrameFactory(
    private val mapper: CoordinateMapper,
    private val swapHandedness: Boolean = true,
) {
    fun create(
        timestampMs: Long,
        hands: List<RawHand>,
    ): HandFrame = HandFrame(timestampMs, hands.mapNotNull(::toHand))

    private fun toHand(raw: RawHand): Hand? {
        if (raw.points.size != HandLandmark.COUNT) return null
        val landmarks =
            raw.points.map { (x, y, z) ->
                val point = mapper.toUserView(x, y)
                Landmark(point.x, point.y, z)
            }
        val reported = if (raw.handednessLabel.equals("Left", ignoreCase = true)) Handedness.LEFT else Handedness.RIGHT
        val handedness =
            when {
                !swapHandedness -> reported
                reported == Handedness.LEFT -> Handedness.RIGHT
                else -> Handedness.LEFT
            }
        val gesture = raw.gestureName?.let(GESTURES::get)?.let { CannedGesture(it, raw.gestureScore) }
        return Hand(landmarks, handedness, raw.handednessScore, gesture)
    }

    private companion object {
        val GESTURES =
            mapOf(
                "None" to CannedGestureType.NONE,
                "Closed_Fist" to CannedGestureType.CLOSED_FIST,
                "Open_Palm" to CannedGestureType.OPEN_PALM,
                "Pointing_Up" to CannedGestureType.POINTING_UP,
                "Thumb_Down" to CannedGestureType.THUMB_DOWN,
                "Thumb_Up" to CannedGestureType.THUMB_UP,
                "Victory" to CannedGestureType.VICTORY,
                "ILoveYou" to CannedGestureType.I_LOVE_YOU,
            )
    }
}
