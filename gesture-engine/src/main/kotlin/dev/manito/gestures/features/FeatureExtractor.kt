package dev.manito.gestures.features

import dev.manito.gestures.EngineConfig
import dev.manito.gestures.model.Hand

/**
 * Calcula las características de una mano por fotograma. Guarda estado solo para suavizar la velocidad;
 * [reset] lo borra cuando se pierde la mano.
 */
class FeatureExtractor(
    private val config: EngineConfig = EngineConfig(),
) {
    fun extract(
        hand: Hand,
        timestampMs: Long,
    ): HandFeatures = TODO("T1.8: implementar después de las pruebas")

    fun reset(): Unit = TODO("T1.8: implementar después de las pruebas")
}
