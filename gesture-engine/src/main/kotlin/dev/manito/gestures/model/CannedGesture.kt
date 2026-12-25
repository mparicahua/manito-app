package dev.manito.gestures.model

/** Gestos ya entrenados del `GestureRecognizer` de MediaPipe. */
enum class CannedGestureType {
    NONE,
    CLOSED_FIST,
    OPEN_PALM,
    POINTING_UP,
    THUMB_DOWN,
    THUMB_UP,
    VICTORY,
    I_LOVE_YOU,
}

/** Gesto de MediaPipe con su puntaje (0..1). */
data class CannedGesture(
    val type: CannedGestureType,
    val score: Float,
)
