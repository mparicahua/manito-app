package dev.manito.core

/** Un deslizamiento de un dedo, en píxeles. */
data class Swipe(
    val startX: Float,
    val startY: Float,
    val endX: Float,
    val endY: Float,
    val durationMs: Long,
)

/**
 * Calcula el trazo que inyecta el servicio de accesibilidad para un scroll (design.md §7): vertical, de ~35 % del
 * alto de la pantalla, centrado, con duración entre 150 y 250 ms (más rápida la mano, más corto y con más inercia).
 */
object SwipePlanner {
    const val LENGTH_FRACTION = 0.35f
    const val SLOW_MS = 250L
    const val FAST_MS = 150L

    fun plan(
        swipeUp: Boolean,
        magnitude: Float,
        widthPx: Int,
        heightPx: Int,
    ): Swipe = TODO("T2.6: implementar después de las pruebas")
}
