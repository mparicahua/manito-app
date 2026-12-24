package dev.manito.gestures

import dev.manito.gestures.model.Hand
import dev.manito.gestures.model.Handedness

/**
 * Lleva cada mano a una **mano canónica derecha** (design.md §5.0): la mano izquierda se espeja (`x' = 1 − x`)
 * y la derecha queda igual. Así cada reconocedor se escribe y se prueba una sola vez.
 */
object HandCanonicalizer {
    /** Devuelve la mano en forma canónica, tratándola como [treatAs] (por defecto, su propia etiqueta). */
    fun canonicalize(
        hand: Hand,
        treatAs: Handedness = hand.handedness,
    ): Hand = TODO("T1.8: implementar después de las pruebas")
}
