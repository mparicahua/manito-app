package dev.manito.gestures.recording

import dev.manito.gestures.model.HandFrame
import kotlinx.serialization.Serializable

/**
 * Una grabación de puntos de la mano (RF-12): la escribe el grabador de la app en la compilación de depuración y
 * la leen las pruebas del motor desde `src/test/resources/fixtures/`. Nunca guarda imágenes, solo puntos.
 *
 * Formato JSON, versión 1:
 * ```json
 * {
 *   "version": 1,
 *   "label": "scroll_arriba",
 *   "frames": [
 *     { "t": 0, "hands": [
 *       { "handedness": "RIGHT", "score": 0.97, "gesture": "OPEN_PALM", "gestureScore": 0.91,
 *         "landmarks": [[0.51, 0.62, 0.0], ... 21 puntos ...] }
 *     ] },
 *     { "t": 66, "hands": [] }
 *   ]
 * }
 * ```
 * `t` son milisegundos desde el primer fotograma; `x` e `y` van normalizados 0..1 como en [HandFrame].
 */
@Serializable
data class Recording(
    val version: Int = CURRENT_VERSION,
    val label: String,
    val frames: List<RecordedFrame>,
) {
    companion object {
        const val CURRENT_VERSION = 1
    }
}

@Serializable
data class RecordedFrame(
    val t: Long,
    val hands: List<RecordedHand> = emptyList(),
)

@Serializable
data class RecordedHand(
    /** `LEFT` o `RIGHT`. */
    val handedness: String,
    val score: Float = 1f,
    /** Nombre de un `CannedGestureType`, o `null` si MediaPipe no dio gesto. */
    val gesture: String? = null,
    val gestureScore: Float = 0f,
    /** 21 puntos, cada uno `[x, y, z]`. */
    val landmarks: List<List<Float>>,
)
