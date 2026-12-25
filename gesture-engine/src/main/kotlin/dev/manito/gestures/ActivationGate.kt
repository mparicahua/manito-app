package dev.manito.gestures

import dev.manito.gestures.features.HandFeatures

/**
 * Compuerta de activación (RF-16, design.md §5.2): solo deja pasar los gestos cuando están armados con la mano
 * abierta quieta, los desarma cuando pasa la ventana sin gestos y lleva el estado de pausa (RF-5).
 */
class ActivationGate(
    var config: EngineConfig = EngineConfig(),
) {
    enum class State {
        DISARMED,
        ARMED,
        PAUSED,
    }

    val state: State get() = TODO("T1.8: implementar después de las pruebas")

    /**
     * Procesa un fotograma: [features] de la mano (o `null` si no hay) y el [gesture] que eligió el árbitro.
     * Devuelve lo que sale del motor: `Armed`, `Disarmed` y los gestos que pasan.
     */
    fun process(
        features: HandFeatures?,
        timestampMs: Long,
        gesture: GestureEvent?,
    ): List<GestureEvent> = TODO("T1.8: implementar después de las pruebas")
}
