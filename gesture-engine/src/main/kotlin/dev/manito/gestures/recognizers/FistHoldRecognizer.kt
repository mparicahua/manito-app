package dev.manito.gestures.recognizers

import dev.manito.gestures.EngineConfig
import dev.manito.gestures.GestureEvent
import dev.manito.gestures.features.HandFeatures

/** Reconoce el puño sostenido que pausa o reanuda (RF-5, design.md §5.2). */
class FistHoldRecognizer(
    var config: EngineConfig = EngineConfig(),
) {
    enum class State {
        IDLE,
        HOLDING,
        FIRED,
    }

    val state: State get() = TODO("T1.8: implementar después de las pruebas")

    fun process(
        features: HandFeatures?,
        timestampMs: Long,
    ): GestureEvent.TogglePause? = TODO("T1.8: implementar después de las pruebas")

    fun reset(): Unit = TODO("T1.8: implementar después de las pruebas")
}
