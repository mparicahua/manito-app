package dev.manito.gestures

/**
 * Árbitro de prioridades (design.md §5.2): si en un mismo fotograma hay más de un gesto candidato, gana el de
 * mayor prioridad. Orden: Pausa > Pinza/Clic > Puntero > Deslizamiento > Inicio > Volumen.
 */
object GestureArbiter {
    fun choose(candidates: List<GestureEvent>): GestureEvent? = TODO("T1.8: implementar después de las pruebas")
}
