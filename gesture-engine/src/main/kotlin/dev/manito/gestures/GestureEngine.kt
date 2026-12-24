package dev.manito.gestures

import dev.manito.gestures.model.HandFrame
import dev.manito.gestures.recognizers.ScrollRecognizer

/**
 * Motor de gestos: recibe un [HandFrame] por fotograma y devuelve los [GestureEvent] reconocidos.
 * Es determinista: con la misma secuencia de fotogramas siempre da los mismos eventos (design.md §5.4).
 *
 * En este paso solo reconoce el scroll. La compuerta de activación, la pausa y el árbitro de prioridades
 * (T1.4, T1.6, T1.7) se suman en el siguiente.
 */
class GestureEngine(
    private val config: EngineConfig = EngineConfig(),
) {
    internal val scrollState: ScrollRecognizer.State get() = TODO("T1.8: implementar después de las pruebas")

    fun process(frame: HandFrame): List<GestureEvent> = TODO("T1.8: implementar después de las pruebas")

    fun processAll(frames: Iterable<HandFrame>): List<GestureEvent> = frames.flatMap { process(it) }
}
