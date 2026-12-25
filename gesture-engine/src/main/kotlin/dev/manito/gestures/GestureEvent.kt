package dev.manito.gestures

/** Dirección del movimiento de la mano, desde el punto de vista del usuario. */
enum class Direction {
    UP,
    DOWN,
}

/**
 * Lo que el motor emite. Por ahora solo el scroll; la pausa, la pose de activación y el resto de gestos
 * llegan en los siguientes pasos de la Fase 1 y en la Fase 5 (design.md §4).
 */
sealed interface GestureEvent {
    /**
     * La mano abierta se movió hacia [direction]. [magnitude] es la velocidad vertical del movimiento en
     * tamaños de mano por segundo: más rápido, más distancia. Qué sentido toma el contenido (scroll natural
     * o invertido, RF-4.2) lo decide la app.
     */
    data class Scroll(
        val direction: Direction,
        val magnitude: Float,
    ) : GestureEvent
}
