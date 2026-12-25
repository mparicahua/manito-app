package dev.manito.gestures

/** Dirección del movimiento de la mano, desde el punto de vista del usuario. */
enum class Direction {
    UP,
    DOWN,
}

/**
 * Lo que el motor emite (design.md §4). El puntero, la pinza, la navegación, el volumen y el zoom llegan en las
 * Fases 5 y 6.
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

    /** Los gestos quedaron armados con la pose de activación (RF-16.2). */
    data object Armed : GestureEvent

    /** Pasó la ventana de activación sin gestos (RF-16.4). */
    data object Disarmed : GestureEvent

    /** Puño sostenido: alterna entre pausa y activo (RF-5). */
    data object TogglePause : GestureEvent

    /** Gesto OK sostenido: pide una captura de pantalla (RF-18). */
    data object OkSign : GestureEvent
}
