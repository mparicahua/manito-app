package dev.manito.gestures.recognizers

import dev.manito.gestures.EngineConfig
import dev.manito.gestures.GestureEvent
import dev.manito.gestures.features.HandFeatures

/** Reconoce el scroll vertical con la mano abierta (RF-4, design.md §5.2). */
class ScrollRecognizer(
    private val config: EngineConfig = EngineConfig(),
) {
    enum class State {
        /** Sin mano abierta. */
        IDLE,

        /** Mano abierta en los primeros fotogramas, todavía sin confirmar. */
        CANDIDATE,

        /** Mano abierta confirmada: se mide el desplazamiento desde el punto de inicio. */
        TRACKING,

        /** Ya emitió un scroll: espera el enfriamiento y que la mano vuelva a la zona neutra. */
        COOLDOWN,
    }

    val state: State get() = TODO("T1.8: implementar después de las pruebas")

    /** Procesa un fotograma; [features] es `null` si no hay mano. Devuelve el scroll si se completó. */
    fun process(
        features: HandFeatures?,
        timestampMs: Long,
    ): GestureEvent.Scroll? = TODO("T1.8: implementar después de las pruebas")

    fun reset(): Unit = TODO("T1.8: implementar después de las pruebas")
}
