package dev.manito.gestures

/** Sensibilidad que elige el usuario en Ajustes (RF-10). */
enum class Sensitivity {
    LOW,
    MEDIUM,
    HIGH,
}

/** Qué mano usa el usuario para los gestos (RF-17). */
enum class HandPreference {
    RIGHT,
    LEFT,
    BOTH,
}

/**
 * Parámetros del motor (design.md §5.3). Las distancias van en **tamaños de mano** (muñeca → base del dedo
 * medio) y las velocidades en tamaños de mano por segundo, para no depender de la distancia a la cámara.
 */
data class EngineConfig(
    /** Fotogramas seguidos con la postura correcta antes de empezar a seguir un gesto. */
    val confirmFrames: Int = 3,
    /** Puntaje mínimo para creer el gesto que da MediaPipe; si no, la postura se deduce de los dedos. */
    val minGestureScore: Float = 0.6f,
    /** Factor de la media móvil exponencial de la velocidad (design.md §5.1). */
    val smoothingAlpha: Float = 0.5f,
    /** Desplazamiento vertical que dispara un scroll (RF-4.1). */
    val scrollThreshold: Float = 0.6f,
    /** Velocidad vertical mínima para que el movimiento cuente como scroll. */
    val scrollMinVelocity: Float = 1.0f,
    /** Ángulo máximo respecto de la vertical (RF-4.4). */
    val scrollMaxAngleDegrees: Float = 30f,
    /** Tiempo mínimo entre dos scrolls (RF-4.3). */
    val scrollCooldownMs: Long = 400,
    /** Radio de la zona neutra alrededor del punto de inicio, a la que hay que volver para otro scroll. */
    val scrollNeutralZone: Float = scrollThreshold / 2,
    /** Mano para los gestos (RF-17.1). */
    val handPreference: HandPreference = HandPreference.BOTH,
    /** Bajo esta confianza de lateralidad se conserva la mano con que empezó el gesto (RF-17.6). */
    val handednessMinScore: Float = 0.6f,
) {
    companion object {
        /** Valores de partida por sensibilidad (design.md §5.3); se ajustan con grabaciones reales. */
        fun forSensitivity(
            sensitivity: Sensitivity,
            handPreference: HandPreference = HandPreference.BOTH,
        ): EngineConfig =
            when (sensitivity) {
                Sensitivity.LOW -> {
                    EngineConfig(
                        confirmFrames = 5,
                        minGestureScore = 0.7f,
                        scrollThreshold = 0.8f,
                        scrollCooldownMs = 500,
                        handPreference = handPreference,
                    )
                }

                Sensitivity.MEDIUM -> {
                    EngineConfig(handPreference = handPreference)
                }

                Sensitivity.HIGH -> {
                    EngineConfig(
                        confirmFrames = 2,
                        minGestureScore = 0.5f,
                        scrollThreshold = 0.45f,
                        scrollCooldownMs = 300,
                        handPreference = handPreference,
                    )
                }
            }
    }
}
