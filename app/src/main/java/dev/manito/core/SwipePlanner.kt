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
        area: ScreenArea? = null,
    ): Swipe {
        if (area != null) TODO("práctica: implementar después de las pruebas")
        val x = widthPx / 2f
        val half = heightPx * LENGTH_FRACTION / 2f
        val center = heightPx / 2f
        val (startY, endY) = if (swipeUp) (center + half) to (center - half) else (center - half) to (center + half)
        // Mano lenta (1,5 tamaños/s o menos) → 250 ms; mano rápida (5 o más) → 150 ms.
        val speed = ((magnitude - SLOW_HAND) / (FAST_HAND - SLOW_HAND)).coerceIn(0f, 1f)
        val duration = SLOW_MS - ((SLOW_MS - FAST_MS) * speed).toLong()
        return Swipe(x, startY, x, endY, duration)
    }

    private const val SLOW_HAND = 1.5f
    private const val FAST_HAND = 5f
}
