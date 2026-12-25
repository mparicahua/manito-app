package dev.manito.gestures

import dev.manito.gestures.features.FeatureExtractor
import dev.manito.gestures.model.Hand
import dev.manito.gestures.model.HandFrame
import dev.manito.gestures.model.Handedness
import dev.manito.gestures.recognizers.ScrollRecognizer

/**
 * Motor de gestos: recibe un [HandFrame] por fotograma y devuelve los [GestureEvent] reconocidos.
 * Es determinista: con la misma secuencia de fotogramas siempre da los mismos eventos (design.md §5.4).
 *
 * Por fotograma: elige la mano según el ajuste "Mano para los gestos" (RF-17), la lleva a la mano canónica
 * derecha, calcula sus características y se las pasa a los reconocedores.
 *
 * En este paso solo reconoce el scroll. La compuerta de activación, la pausa y el árbitro de prioridades
 * (T1.4, T1.6, T1.7) se suman en el siguiente.
 */
class GestureEngine(
    private val config: EngineConfig = EngineConfig(),
) {
    private val extractor = FeatureExtractor(config)
    private val scroll = ScrollRecognizer(config)

    /** Lateralidad fijada mientras hay un gesto en curso (RF-17.6); `null` si no hay ninguno. */
    private var lockedHandedness: Handedness? = null

    internal val scrollState: ScrollRecognizer.State get() = scroll.state

    fun process(frame: HandFrame): List<GestureEvent> {
        val selected = selectHand(frame.hands)
        if (selected == null) {
            // Sin mano: todo vuelve a inactivo (design.md §5.4).
            extractor.reset()
            scroll.reset()
            lockedHandedness = null
            return emptyList()
        }
        val (hand, handedness) = selected
        val features = extractor.extract(HandCanonicalizer.canonicalize(hand, handedness), frame.timestampMs)
        val event = scroll.process(features, frame.timestampMs)
        lockedHandedness = if (scroll.state == ScrollRecognizer.State.IDLE) null else handedness
        return listOfNotNull(event)
    }

    fun processAll(frames: Iterable<HandFrame>): List<GestureEvent> = frames.flatMap { process(it) }

    /** Estado de la compuerta de activación (RF-16). */
    val gateState: ActivationGate.State get() = TODO("T1.8: implementar después de las pruebas")

    /** Cambia la configuración en caliente, sin perder el estado (armado, pausa) ni reiniciar la cámara (RF-10.2). */
    fun updateConfig(config: EngineConfig): Unit = TODO("T1.8: implementar después de las pruebas")

    /** Elige la mano del fotograma y la lateralidad con que se trata. */
    private fun selectHand(hands: List<Hand>): Pair<Hand, Handedness>? {
        if (hands.isEmpty()) return null
        val locked = lockedHandedness
        if (locked != null) {
            // Gesto en curso: se sigue con la mano con que empezó, aunque la etiqueta cambie o baje su confianza.
            val hand =
                hands.firstOrNull { it.handedness == locked && it.handednessScore >= config.handednessMinScore }
                    ?: hands.first()
            return hand to locked
        }
        val hand = hands.firstOrNull { config.handPreference.accepts(it.handedness) } ?: return null
        return hand to hand.handedness
    }

    private fun HandPreference.accepts(handedness: Handedness): Boolean =
        when (this) {
            HandPreference.BOTH -> true
            HandPreference.RIGHT -> handedness == Handedness.RIGHT
            HandPreference.LEFT -> handedness == Handedness.LEFT
        }
}
