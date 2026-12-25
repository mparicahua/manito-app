package dev.manito.core

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.assertj.core.api.Assertions.within
import org.junit.jupiter.api.Test

/** Pruebas de CoordinateMapper (T2.1): espejo de la cámara frontal, rotaciones y zona activa. */
class CoordinateMapperTest {
    private fun assertPoint(
        actual: NormalizedPoint,
        x: Float,
        y: Float,
    ) {
        assertThat(actual.x).isCloseTo(x, within(1e-6f))
        assertThat(actual.y).isCloseTo(y, within(1e-6f))
    }

    @Test
    fun `sin rotación ni espejo el punto queda igual`() {
        assertPoint(CoordinateMapper(0, mirrored = false).toUserView(0.2f, 0.7f), 0.2f, 0.7f)
    }

    @Test
    fun `el espejo de la cámara frontal invierte x`() {
        assertPoint(CoordinateMapper(0, mirrored = true).toUserView(0.2f, 0.7f), 0.8f, 0.7f)
    }

    @Test
    fun `rotación de 90 grados`() {
        // Girar la imagen 90° en sentido horario: la esquina de arriba a la izquierda pasa arriba a la derecha.
        assertPoint(CoordinateMapper(90, mirrored = false).toUserView(0f, 0f), 1f, 0f)
        assertPoint(CoordinateMapper(90, mirrored = false).toUserView(0.2f, 0.7f), 0.3f, 0.2f)
    }

    @Test
    fun `rotación de 180 grados`() {
        assertPoint(CoordinateMapper(180, mirrored = false).toUserView(0.2f, 0.7f), 0.8f, 0.3f)
    }

    @Test
    fun `rotación de 270 grados`() {
        assertPoint(CoordinateMapper(270, mirrored = false).toUserView(0f, 0f), 0f, 1f)
        assertPoint(CoordinateMapper(270, mirrored = false).toUserView(0.2f, 0.7f), 0.7f, 0.8f)
    }

    @Test
    fun `primero se gira y después se espeja`() {
        assertPoint(CoordinateMapper(90, mirrored = true).toUserView(0.2f, 0.7f), 0.7f, 0.2f)
    }

    @Test
    fun `con rotación de 270 grados la x de la imagen pasa a ser la altura en la vista del usuario`() {
        // Así llegan las imágenes de la cámara frontal en muchos teléfonos en vertical: la mano que sube en la vista
        // del usuario (y menor) es la que avanza en x en la imagen de la cámara.
        val mapper = CoordinateMapper(270, mirrored = true)

        assertThat(mapper.toUserView(0.6f, 0.5f).y).isLessThan(mapper.toUserView(0.4f, 0.5f).y)
    }

    @Test
    fun `una rotación que no es múltiplo de 90 se rechaza`() {
        assertThatThrownBy { CoordinateMapper(45, mirrored = false) }.isInstanceOf(IllegalArgumentException::class.java)
    }

    @Test
    fun `el centro de la zona activa cae en el centro de la pantalla`() {
        val point = CoordinateMapper(0, mirrored = false).toScreen(NormalizedPoint(0.5f, 0.5f), 1080, 2400)

        assertThat(point.x).isCloseTo(540f, within(0.01f))
        assertThat(point.y).isCloseTo(1200f, within(0.01f))
    }

    @Test
    fun `los bordes de la zona activa llegan a los bordes de la pantalla`() {
        val mapper = CoordinateMapper(0, mirrored = false)

        val topLeft = mapper.toScreen(NormalizedPoint(0.15f, 0.15f), 1080, 2400)
        val bottomRight = mapper.toScreen(NormalizedPoint(0.85f, 0.85f), 1080, 2400)

        assertThat(topLeft.x).isCloseTo(0f, within(0.01f))
        assertThat(topLeft.y).isCloseTo(0f, within(0.01f))
        assertThat(bottomRight.x).isCloseTo(1080f, within(0.01f))
        assertThat(bottomRight.y).isCloseTo(2400f, within(0.01f))
    }

    @Test
    fun `fuera de la zona activa el punto se queda en el borde`() {
        val point = CoordinateMapper(0, mirrored = false).toScreen(NormalizedPoint(0.02f, 0.97f), 1000, 2000)

        assertThat(point.x).isEqualTo(0f)
        assertThat(point.y).isEqualTo(2000f)
    }
}
