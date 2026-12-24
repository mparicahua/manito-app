package dev.manito.gestures.model

/**
 * Un punto de la mano. `x` e `y` están normalizados al tamaño de la imagen (0..1, `y` crece hacia abajo);
 * `z` es la profundidad relativa a la muñeca, como la entrega MediaPipe.
 */
data class Landmark(
    val x: Float,
    val y: Float,
    val z: Float = 0f,
)
