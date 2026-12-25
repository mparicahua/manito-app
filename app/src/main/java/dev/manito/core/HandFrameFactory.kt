package dev.manito.core

import dev.manito.gestures.model.HandFrame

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
    ): HandFrame = TODO("T2.5: implementar después de las pruebas")
}
