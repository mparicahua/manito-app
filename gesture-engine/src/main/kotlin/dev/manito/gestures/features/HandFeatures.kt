package dev.manito.gestures.features

/** Punto en coordenadas normalizadas de la imagen. */
data class Point(
    val x: Float,
    val y: Float,
)

/** Velocidad en tamaños de mano por segundo; `vy` negativa = la mano sube. */
data class Velocity(
    val vx: Float,
    val vy: Float,
) {
    companion object {
        val ZERO = Velocity(0f, 0f)
    }
}

enum class Finger {
    THUMB,
    INDEX,
    MIDDLE,
    RING,
    PINKY,
}

/** Postura de la mano: la de MediaPipe si su puntaje alcanza, o la deducida de los dedos extendidos. */
enum class Posture {
    OPEN_PALM,
    CLOSED_FIST,
    POINTING_UP,
    THUMB_UP,
    THUMB_DOWN,
    VICTORY,
    I_LOVE_YOU,

    /** Pulgar e índice juntos y los otros tres dedos extendidos (RF-18); se reconoce por los puntos. */
    OK,

    /** Índice, medio y anular extendidos; meñique recogido (RF-8). Controla el volumen; se reconoce por los puntos. */
    THREE_FINGERS,

    /**
     * Entre puño y pulgar arriba o abajo: el pulgar asoma un poco, pero no lo bastante (diseño 11c). Manito no hace
     * nada hasta verlo claro.
     */
    UNSURE,
    UNKNOWN,
}

/** Características de una mano en un fotograma (design.md §5.1). */
data class HandFeatures(
    /** Distancia muñeca → base del dedo medio (puntos 0 y 9), en coordenadas normalizadas. */
    val handSize: Float,
    /** Promedio de los puntos 0, 5, 9, 13 y 17. */
    val palmCenter: Point,
    val extendedFingers: Set<Finger>,
    /** Distancia punta del pulgar ↔ punta del índice, en tamaños de mano. */
    val pinchAperture: Float,
    /** Distancia entre las bases del índice y del meñique (puntos 5 y 17), en tamaños de mano. */
    val palmWidth: Float,
    /** Distancia punta del pulgar ↔ base del índice (puntos 4 y 5), en tamaños de mano: pequeña = pulgar pegado. */
    val thumbGap: Float = 1f,
    val posture: Posture,
    /** Velocidad suavizada del centro de la palma. */
    val velocity: Velocity,
)
