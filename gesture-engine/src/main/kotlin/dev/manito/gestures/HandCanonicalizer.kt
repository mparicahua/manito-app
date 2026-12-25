package dev.manito.gestures

import dev.manito.gestures.model.Hand
import dev.manito.gestures.model.Handedness

/**
 * Lleva cada mano a una **mano canónica derecha** (design.md §5.0): la mano izquierda se espeja (`x' = 1 − x`)
 * y la derecha queda igual. Así cada reconocedor se escribe y se prueba una sola vez, y los gestos simétricos
 * dan el mismo resultado con las dos manos (RF-17.4).
 */
object HandCanonicalizer {
    /**
     * Devuelve la mano en forma canónica, tratándola como [treatAs] (por defecto, su propia etiqueta). El motor
     * pasa otra lateralidad cuando la fija a mitad de un gesto (RF-17.6).
     */
    fun canonicalize(
        hand: Hand,
        treatAs: Handedness = hand.handedness,
    ): Hand =
        when (treatAs) {
            Handedness.RIGHT -> {
                hand.copy(handedness = Handedness.RIGHT)
            }

            Handedness.LEFT -> {
                hand.copy(
                    landmarks = hand.landmarks.map { it.copy(x = 1f - it.x) },
                    handedness = Handedness.RIGHT,
                )
            }
        }
}
