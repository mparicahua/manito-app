package dev.manito.core

import dev.manito.gestures.EngineDiagnostics

enum class SphereIcon { ARROW_UP, ARROW_DOWN, CAMERA }

sealed interface SphereLook {
    data object Off : SphereLook

    data object Starting : SphereLook

    data class Looking(val handVisible: Boolean) : SphereLook

    data class Armed(val remaining: Float, val secondsLeft: Int?, val handVisible: Boolean) : SphereLook

    data object Paused : SphereLook

    data class Gesture(val icon: SphereIcon, val done: Boolean) : SphereLook
}

object SphereLooks {
    const val GESTURE_FLASH_MS = 1_000L

    fun of(state: ManitoState, diagnostics: EngineDiagnostics, nowMs: Long, windowMs: Long): SphereLook = SphereLook.Off
}

enum class SphereSide { LEFT, RIGHT }

data class SpherePosition(val side: SphereSide, val yFraction: Float) {
    companion object {
        val DEFAULT = SpherePosition(SphereSide.LEFT, 0f)
    }
}

data class SpherePixels(val x: Int, val y: Int)

object SphereGeometry {
    fun snap(x: Int, y: Int, size: Int, screenWidth: Int, screenHeight: Int) = SpherePosition.DEFAULT

    fun place(position: SpherePosition, size: Int, screenWidth: Int, screenHeight: Int, margin: Int) = SpherePixels(0, 0)
}
