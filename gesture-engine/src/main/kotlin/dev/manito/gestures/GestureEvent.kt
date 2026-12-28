package dev.manito.gestures

/** Dirección del movimiento de la mano, desde el punto de vista del usuario. */
enum class Direction {
    UP,
    DOWN,
}

/** Sentido del zoom con las dos manos (RF-8). */
enum class ZoomDirection {
    /** Los índices se separan: acercar. */
    IN,

    /** Los índices se juntan: alejar. */
    OUT,
}

/** A dónde lleva un gesto de navegación (RF-15). */
enum class NavTarget {
    /** Pulgar arriba: la pantalla de Inicio de Android. */
    HOME,

    /** Pulgar abajo: Volver. */
    BACK,
}

/**
 * Lo que el motor emite (design.md §4). Recientes y el zoom llegan más adelante.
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
        /**
         * `true` para el scroll con pose quieta (índice arriba, símbolo de paz): un paso suave mientras se sostiene la
         * pose, y [direction] es el sentido de la página (`UP` = ver lo de arriba). `false` para el scroll por
         * movimiento, donde [direction] es el de la mano.
         */
        val steady: Boolean = false,
    ) : GestureEvent

    /** Los gestos quedaron armados con la pose de activación (RF-16.2). */
    data object Armed : GestureEvent

    /** Pasó la ventana de activación sin gestos (RF-16.4). */
    data object Disarmed : GestureEvent

    /** Puño sostenido: alterna entre pausa y activo (RF-5). */
    data object TogglePause : GestureEvent

    /** Gesto OK sostenido: pide una captura de pantalla (RF-18). */
    data object OkSign : GestureEvent

    /**
     * El cursor está en ([x], [y]), coordenadas normalizadas de la vista del usuario (la punta del índice, filtrada),
     * con la pose "te quiero" (RF-7). [pressed] es `true` mientras el pulgar está pegado: el cursor queda quieto.
     */
    data class CursorMoved(
        val x: Float,
        val y: Float,
        val pressed: Boolean = false,
    ) : GestureEvent

    /** Clic en ([x], [y]): el pulgar se pegó al costado de la mano y se soltó, como un gatillo (RF-7). */
    data class CursorClick(
        val x: Float,
        val y: Float,
    ) : GestureEvent

    /** Se dejó la pose "te quiero": el cursor desaparece. */
    data object CursorHidden : GestureEvent

    /** Un paso de zoom (RF-8): los dos índices se separaron ([ZoomDirection.IN]) o se juntaron. */
    data class Zoom(
        val direction: ZoomDirection,
    ) : GestureEvent

    /** Pulgar arriba o abajo sostenido: ir a Inicio o volver atrás (RF-15). */
    data class Navigate(
        val target: NavTarget,
    ) : GestureEvent

    /** Un paso de volumen (RF-8): con tres dedos, la mano subió ([Direction.UP]) o bajó un tramo. */
    data class Volume(
        val direction: Direction,
    ) : GestureEvent
}
