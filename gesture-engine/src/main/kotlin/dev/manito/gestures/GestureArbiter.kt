package dev.manito.gestures

/**
 * Árbitro de prioridades (design.md §5.2): si en un mismo fotograma hay más de un gesto candidato, gana el de
 * mayor prioridad. Orden: Pausa > Pinza/Clic > Puntero > Deslizamiento > Inicio > Volumen. Hoy solo existen la
 * pausa y el deslizamiento; los demás se suman aquí en la Fase 5.
 */
object GestureArbiter {
    fun choose(candidates: List<GestureEvent>): GestureEvent? = candidates.minByOrNull(::priority)

    private fun priority(event: GestureEvent): Int =
        when (event) {
            GestureEvent.TogglePause -> 0
            GestureEvent.OkSign -> 1
            is GestureEvent.CursorClick -> 2
            GestureEvent.CursorHidden -> 2
            is GestureEvent.CursorMoved -> 3
            is GestureEvent.Scroll -> 4
            is GestureEvent.Volume -> 5
            GestureEvent.Armed, GestureEvent.Disarmed -> Int.MAX_VALUE
        }
}
