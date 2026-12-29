package dev.manito.core

import dev.manito.gestures.calibration.CalibrationResult
import dev.manito.gestures.features.Posture

/** Lo que muestra la pantalla de calibración mientras graba una pose (diseño 16). */
data class CalibrationView(
    val posture: Posture,
    /** De 0 a 1: cuánto de los dos segundos pasó. */
    val progress: Float = 0f,
    val handVisible: Boolean = false,
    /** `null` mientras graba; al terminar, cómo salió. */
    val result: CalibrationResult? = null,
)
