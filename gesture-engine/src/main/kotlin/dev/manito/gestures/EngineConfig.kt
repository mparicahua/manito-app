package dev.manito.gestures

import dev.manito.gestures.calibration.Calibration

/** Sensibilidad que elige el usuario en Ajustes (RF-10). */
enum class Sensitivity {
    LOW,
    MEDIUM,
    HIGH,
}

/** Gestos que el usuario puede activar o desactivar (RF-9). */
enum class GestureId {
    SCROLL,
    CURSOR,
    PAUSE,
    SCREENSHOT,
    VOLUME,
    NAVIGATION,
    ZOOM,
}

/** Cómo se hace el scroll (RF-4). */
enum class ScrollMode {
    /** Pose quieta: índice arriba sube, símbolo de paz baja, y sigue mientras se sostiene (desde 2026-12-25). */
    POSE,

    /** Mover la mano abierta hacia arriba o hacia abajo (el scroll original). */
    SWIPE,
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
    /** Cómo se hace el scroll (RF-4): con pose quieta (por defecto) o moviendo la mano abierta. */
    val scrollMode: ScrollMode = ScrollMode.POSE,
    /** Tiempo con la pose de scroll antes del primer paso. */
    val poseScrollHoldMs: Long = 300,
    /**
     * Cada cuánto hace otro deslizamiento mientras se sostiene la pose. Un segundo deja ver el resultado y, en una app
     * de videos, pasa uno a la vez.
     */
    val poseScrollRepeatMs: Long = 1_000,
    /** Desplazamiento vertical que dispara un scroll (RF-4.1). */
    val scrollThreshold: Float = 0.6f,
    /** Velocidad vertical que el movimiento tiene que alcanzar en algún momento para contar como scroll. */
    val scrollMinVelocity: Float = 1.0f,
    /**
     * Bajo esta velocidad la mano está "en reposo": el punto de partida del scroll la acompaña. El desplazamiento se
     * mide desde donde la mano estaba quieta, así no se pierde el arranque lento de un movimiento real.
     */
    val scrollRestVelocity: Float = 0.5f,
    /** Ángulo máximo respecto de la vertical (RF-4.4). */
    val scrollMaxAngleDegrees: Float = 35f,
    /** Tiempo mínimo entre dos scrolls (RF-4.3). */
    val scrollCooldownMs: Long = 400,
    /** Radio de la zona neutra alrededor del punto de inicio, a la que hay que volver para otro scroll. */
    val scrollNeutralZone: Float = scrollThreshold / 2,
    /** Si la mano se queda quieta este tiempo fuera de la zona neutra, ese lugar pasa a ser el nuevo punto de partida. */
    val scrollRestartRestMs: Long = 1_500,
    /** Tiempo que el scroll tolera que MediaPipe pierda la postura de mano abierta a mitad del movimiento. */
    val postureGraceMs: Long = 300,
    /** Movimientos más cortos que esto (en tamaños de mano) son temblor y no se informan como rechazados. */
    val movementNoiseFloor: Float = 0.25f,
    /** Mano para los gestos (RF-17.1). */
    val handPreference: HandPreference = HandPreference.BOTH,
    /** Bajo esta confianza de lateralidad se conserva la mano con que empezó el gesto (RF-17.6). */
    val handednessMinScore: Float = 0.6f,
    /** Gestos activados; los demás no emiten nada (RF-9). */
    val enabledGestures: Set<GestureId> =
        setOf(
            GestureId.SCROLL,
            GestureId.CURSOR,
            GestureId.PAUSE,
            GestureId.SCREENSHOT,
            GestureId.VOLUME,
            GestureId.NAVIGATION,
            GestureId.ZOOM,
        ),
    /** Distancia punta del pulgar ↔ base del índice (tamaños de mano) bajo la que el pulgar cuenta como pegado (gatillo). */
    val thumbPressMax: Float = 0.4f,
    /** Distancia sobre la que el pulgar vuelve a contar como suelto (histéresis). */
    val thumbReleaseMin: Float = 0.55f,
    /** Tiempo máximo con el pulgar pegado para que soltarlo sea un clic. */
    val clickMaxMs: Long = 800,
    /** Filtro One Euro del cursor: corte mínimo en Hz (más bajo, menos temblor y más retraso). */
    val cursorMinCutoff: Float = 1.0f,
    /** Filtro One Euro del cursor: cuánto sube el corte con la velocidad (más alto, menos retraso al moverse rápido). */
    val cursorBeta: Float = 5.0f,
    /** Tiempo con los dos índices arriba antes de tomar la distancia de partida del zoom (RF-8). */
    val zoomHoldMs: Long = 300,
    /** Cuántas veces tiene que crecer (o achicarse) la distancia entre los índices para un paso de zoom. */
    val zoomStepRatio: Float = 1.25f,
    /** Largo mínimo del pulgar (base → punta, en tamaños de mano) para reconocer pulgar arriba o abajo por los puntos. */
    val thumbMinLength: Float = 0.45f,
    /** Ángulo máximo del pulgar respecto de la vertical para contar como pulgar arriba o abajo. */
    val thumbMaxAngleDegrees: Float = 40f,
    /**
     * Cuánto tiene que sobresalir la punta del pulgar (tamaños de mano) por encima de los nudillos y de todo el resto de
     * la mano (o por debajo, en pulgar abajo) para ser pulgar arriba o abajo: más o menos medio dedo (diseño 11c,
     * aprobado por Mharco el 2026-12-28). En un puño el pulgar queda apoyado a la altura de los nudillos.
     */
    val thumbClearance: Float = 0.2f,
    /**
     * Hasta dónde puede asomar la punta del pulgar sobre los nudillos y seguir siendo puño. Entre esto y
     * [thumbClearance] Manito no está seguro: no pausa ni navega, y la esfera se pone ámbar.
     */
    val thumbFistMax: Float = 0f,
    /**
     * Con el zoom activo, el primer paso del índice arriba espera esto en vez de [poseScrollHoldMs]: da tiempo a que
     * aparezca la otra mano si el usuario va a hacer zoom.
     */
    val poseScrollZoomHoldMs: Long = 500,
    /** Tiempo con el pulgar arriba o abajo para navegar (RF-15). Era 500 ms; 600 ms desde el diseño 11c. */
    val navHoldMs: Long = 600,
    /** Tiempo mínimo entre dos navegaciones (design.md §5.2). */
    val navCooldownMs: Long = 1_000,
    /**
     * Después de pausar no navega, y después de navegar no pausa, durante este tiempo (diseño 11c): al pasar del puño
     * al pulgar, o al revés, no se dispara el otro gesto por el camino.
     */
    val pauseNavGapMs: Long = 1_000,
    /** Tiempo con los tres dedos antes de tomar el punto de partida del volumen (RF-8). */
    val volumeHoldMs: Long = 300,
    /** Cuánto subir o bajar la mano (tamaños de mano) por cada paso de volumen. */
    val volumeStep: Float = 0.3f,
    /** Tiempo con el gesto OK para pedir una captura (RF-18). */
    val okHoldMs: Long = 500,
    /** Tiempo mínimo entre dos capturas. */
    val okCooldownMs: Long = 1_500,
    /** Apertura de pinza máxima (tamaños de mano) para contar el pulgar y el índice como juntos en el gesto OK. */
    val okMaxAperture: Float = 0.3f,
    /** Tiempo con el puño cerrado para pausar o reanudar (RF-5). */
    val pauseHoldMs: Long = 1_000,
    /** Tiempo mínimo entre dos pausas o reanudaciones (design.md §5.2). */
    val pauseCooldownMs: Long = 1_500,
    /** "Pedir pose de activación" (RF-16.1); apagada = siempre armado (RF-16.8). */
    val requireActivationPose: Boolean = true,
    /** Tiempo con la mano abierta quieta para armar los gestos (RF-16.2). */
    val armHoldMs: Long = 1_000,
    /** Velocidad máxima del centro de la palma para contar como "quieta". */
    val armStillnessMax: Float = 0.5f,
    /** Ancho mínimo de la palma (bases del índice y del meñique) para contar como "de frente", no de canto. */
    val palmFacingMinWidth: Float = 0.5f,
    /** Ventana de activación: tiempo armado sin gestos antes de desarmar (RF-16.4). */
    val activationWindowMs: Long = 10_000,
    /** Las poses que el usuario grabó con su mano (diseño 16); van encima de las de fábrica. */
    val calibration: Calibration = Calibration.EMPTY,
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
                        armHoldMs = 1_200,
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
                        armHoldMs = 700,
                        handPreference = handPreference,
                    )
                }
            }
    }
}
