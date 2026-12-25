package dev.manito.gestures.recognizers

import dev.manito.gestures.EngineConfig
import dev.manito.gestures.GestureEvent
import dev.manito.gestures.features.HandFeatures

/** Reconoce el gesto OK sostenido que pide una captura de pantalla (RF-18). */
class OkSignRecognizer(
    var config: EngineConfig = EngineConfig(),
) {
    enum class State {
        IDLE,
        HOLDING,
        FIRED,
    }

    val state: State get() = TODO("RF-18: implementar después de las pruebas")

    fun process(
        features: HandFeatures?,
        timestampMs: Long,
    ): GestureEvent.OkSign? = TODO("RF-18: implementar después de las pruebas")

    fun reset(): Unit = TODO("RF-18: implementar después de las pruebas")
}
