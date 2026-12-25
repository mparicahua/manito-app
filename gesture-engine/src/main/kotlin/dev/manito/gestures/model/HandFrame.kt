package dev.manito.gestures.model

/** Índices de los 21 puntos de la mano según MediaPipe. */
object HandLandmark {
    const val COUNT = 21
    const val WRIST = 0
    const val THUMB_CMC = 1
    const val THUMB_MCP = 2
    const val THUMB_IP = 3
    const val THUMB_TIP = 4
    const val INDEX_MCP = 5
    const val INDEX_PIP = 6
    const val INDEX_DIP = 7
    const val INDEX_TIP = 8
    const val MIDDLE_MCP = 9
    const val MIDDLE_PIP = 10
    const val MIDDLE_DIP = 11
    const val MIDDLE_TIP = 12
    const val RING_MCP = 13
    const val RING_PIP = 14
    const val RING_DIP = 15
    const val RING_TIP = 16
    const val PINKY_MCP = 17
    const val PINKY_PIP = 18
    const val PINKY_DIP = 19
    const val PINKY_TIP = 20
}

/** Una mano detectada en un fotograma. */
data class Hand(
    /** Los 21 puntos de la mano (ver [HandLandmark]). */
    val landmarks: List<Landmark>,
    val handedness: Handedness,
    /** Confianza de la lateralidad que da MediaPipe (0..1). */
    val handednessScore: Float = 1f,
    val cannedGesture: CannedGesture? = null,
) {
    init {
        require(landmarks.size == HandLandmark.COUNT) {
            "Una mano tiene ${HandLandmark.COUNT} puntos; llegaron ${landmarks.size}"
        }
    }

    operator fun get(index: Int): Landmark = landmarks[index]
}

/**
 * Lo que el motor recibe por cada fotograma analizado. El tiempo viene en [timestampMs] y nunca del reloj
 * del sistema, así el motor es determinista y se prueba sin esperas (design.md §5.4).
 */
data class HandFrame(
    val timestampMs: Long,
    /** Vacía si no hay mano en el cuadro. */
    val hands: List<Hand> = emptyList(),
)
