package dev.manito.core

/** Punto en píxeles de la pantalla. */
data class ScreenPoint(
    val x: Float,
    val y: Float,
)

/** Punto normalizado (0..1). */
data class NormalizedPoint(
    val x: Float,
    val y: Float,
)

/**
 * Lleva los puntos de la imagen de la cámara a lo que ve el usuario y a la pantalla (design.md §4, §7).
 *
 * - [rotationDegrees] es lo que CameraX informa en `ImageInfo.rotationDegrees`: cuántos grados (sentido horario)
 *   hay que girar la imagen para verla derecha. Solo 0, 90, 180 o 270.
 * - [mirrored] espeja en horizontal, para que la cámara frontal se vea como un espejo: la mano derecha del usuario
 *   queda a la derecha y moverla hacia la derecha aumenta `x`.
 * - [activeZone] es la zona central de la imagen que se estira a toda la pantalla, para llegar a los bordes sin
 *   sacar la mano del cuadro (design.md §5.2, puntero).
 *
 * No usa nada de Android, así se prueba en la JVM.
 */
class CoordinateMapper(
    val rotationDegrees: Int,
    val mirrored: Boolean,
    val activeZone: ClosedFloatingPointRange<Float> = DEFAULT_ACTIVE_ZONE,
) {
    init {
        require(rotationDegrees in VALID_ROTATIONS) { "Rotación no válida: $rotationDegrees (debe ser 0, 90, 180 o 270)" }
        require(activeZone.endInclusive > activeZone.start) { "La zona activa no puede estar vacía" }
    }

    /** De la imagen tal como sale de la cámara a la vista del usuario (derecha y, si corresponde, espejada). */
    fun toUserView(
        x: Float,
        y: Float,
    ): NormalizedPoint {
        val (rx, ry) =
            when (rotationDegrees) {
                90 -> (1f - y) to x
                180 -> (1f - x) to (1f - y)
                270 -> y to (1f - x)
                else -> x to y
            }
        return NormalizedPoint(if (mirrored) 1f - rx else rx, ry)
    }

    /** De la vista del usuario a píxeles de una pantalla de [widthPx] × [heightPx], usando la zona activa. */
    fun toScreen(
        point: NormalizedPoint,
        widthPx: Int,
        heightPx: Int,
    ): ScreenPoint {
        val span = activeZone.endInclusive - activeZone.start
        val nx = ((point.x - activeZone.start) / span).coerceIn(0f, 1f)
        val ny = ((point.y - activeZone.start) / span).coerceIn(0f, 1f)
        return ScreenPoint(nx * widthPx, ny * heightPx)
    }

    companion object {
        val DEFAULT_ACTIVE_ZONE = 0.15f..0.85f
        private val VALID_ROTATIONS = setOf(0, 90, 180, 270)
    }
}
