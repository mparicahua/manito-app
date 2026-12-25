package dev.manito.core

/** Un deslizamiento de un dedo, en píxeles. */
data class Swipe(
    val startX: Float,
    val startY: Float,
    val endX: Float,
    val endY: Float,
    val durationMs: Long,
    /** Paso suave de la pose: al final el dedo se queda quieto un momento, para que la página no siga sola. */
    val steady: Boolean = false,
)

/**
 * Calcula el trazo que inyecta el servicio de accesibilidad para un scroll (design.md §7): vertical, de ~35 % del
 * alto de la pantalla, centrado, con duración entre 150 y 250 ms (más rápida la mano, más corto y con más inercia).
 */
object SwipePlanner {
    const val LENGTH_FRACTION = 0.35f
    const val SLOW_MS = 250L
    const val FAST_MS = 150L
    const val STEADY_MS = 280L

    fun plan(
        swipeUp: Boolean,
        magnitude: Float,
        widthPx: Int,
        heightPx: Int,
        area: ScreenArea? = null,
        steady: Boolean = false,
    ): Swipe {
        val x = area?.let { (it.left + it.right) / 2f } ?: (widthPx / 2f)
        val fullLength = heightPx * LENGTH_FRACTION
        val length = area?.let { minOf(fullLength, (it.bottom - it.top) * AREA_FRACTION) } ?: fullLength
        val half = length / 2f
        val center = area?.let { (it.top + it.bottom) / 2f } ?: (heightPx / 2f)
        val (startY, endY) = if (swipeUp) (center + half) to (center - half) else (center - half) to (center + half)
        // Mano lenta (1,5 tamaños/s o menos) → 250 ms; mano rápida (5 o más) → 150 ms.
        val speed = ((magnitude - SLOW_HAND) / (FAST_HAND - SLOW_HAND)).coerceIn(0f, 1f)
        val duration = SLOW_MS - ((SLOW_MS - FAST_MS) * speed).toLong()
        return Swipe(x, startY, x, endY, duration)
    }

    /** Dentro de un área, el trazo ocupa como mucho el 70 % de su alto, para no salirse. */
    private const val AREA_FRACTION = 0.7f
    private const val SLOW_HAND = 1.5f
    private const val FAST_HAND = 5f
}
