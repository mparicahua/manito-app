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
    /** De la imagen tal como sale de la cámara a la vista del usuario (derecha y, si corresponde, espejada). */
    fun toUserView(
        x: Float,
        y: Float,
    ): NormalizedPoint = TODO("T2.1: implementar después de las pruebas")

    /** De la vista del usuario a píxeles de una pantalla de [widthPx] × [heightPx], usando la zona activa. */
    fun toScreen(
        point: NormalizedPoint,
        widthPx: Int,
        heightPx: Int,
    ): ScreenPoint = TODO("T2.1: implementar después de las pruebas")

    companion object {
        val DEFAULT_ACTIVE_ZONE = 0.15f..0.85f
    }
}
