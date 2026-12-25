package dev.manito.core

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.within
import org.junit.jupiter.api.Test

/** Pegar la esfera al borde y recordar su posición aunque gire la pantalla (RF-2.2, T3.1). */
class SphereGeometryTest {
    private val size = 100

    @Test
    fun `al soltarla en la mitad izquierda se pega a la izquierda`() {
        val position = SphereGeometry.snap(x = 300, y = 900, size = size, screenWidth = 1080, screenHeight = 2000)

        assertThat(position.side).isEqualTo(SphereSide.LEFT)
        assertThat(position.yFraction).isCloseTo(900f / 1900f, within(0.001f))
    }

    @Test
    fun `al soltarla en la mitad derecha se pega a la derecha`() {
        assertThat(SphereGeometry.snap(x = 600, y = 0, size = size, screenWidth = 1080, screenHeight = 2000).side)
            .isEqualTo(SphereSide.RIGHT)
    }

    @Test
    fun `decide por el centro de la esfera, no por su esquina`() {
        // Esquina en 470 (izquierda de 540), pero el centro en 520... sigue a la izquierda; con la esquina en 500 el centro pasa a 550.
        assertThat(SphereGeometry.snap(470, 0, size, 1080, 2000).side).isEqualTo(SphereSide.LEFT)
        assertThat(SphereGeometry.snap(500, 0, size, 1080, 2000).side).isEqualTo(SphereSide.RIGHT)
    }

    @Test
    fun `si la sueltan fuera de la pantalla queda dentro`() {
        assertThat(SphereGeometry.snap(-50, -300, size, 1080, 2000).yFraction).isEqualTo(0f)
        assertThat(SphereGeometry.snap(900, 5_000, size, 1080, 2000).yFraction).isEqualTo(1f)
    }

    @Test
    fun `la posición se dibuja pegada al borde con su margen`() {
        val left = SphereGeometry.place(SpherePosition(SphereSide.LEFT, 0.5f), size, 1080, 2000, margin = 8)
        val right = SphereGeometry.place(SpherePosition(SphereSide.RIGHT, 0.5f), size, 1080, 2000, margin = 8)

        assertThat(left).isEqualTo(SpherePixels(8, 950))
        assertThat(right).isEqualTo(SpherePixels(1080 - 100 - 8, 950))
    }

    @Test
    fun `al girar la pantalla conserva el lado y la altura relativa`() {
        val position = SphereGeometry.snap(x = 1000, y = 1520, size = size, screenWidth = 1080, screenHeight = 2000)

        val landscape = SphereGeometry.place(position, size, screenWidth = 2000, screenHeight = 1080, margin = 0)

        assertThat(landscape.x).isEqualTo(1900)
        assertThat(landscape.y).isEqualTo(784) // 0,8 de los 980 px libres
    }

    @Test
    fun `en una pantalla más baja que la esfera no se sale por arriba`() {
        assertThat(SphereGeometry.snap(0, 40, size, 1080, 80).yFraction).isEqualTo(0f)
        assertThat(SphereGeometry.place(SpherePosition(SphereSide.LEFT, 1f), size, 1080, 80, 0).y).isEqualTo(0)
    }

    @Test
    fun `por defecto aparece a la derecha, un poco arriba del centro`() {
        assertThat(SpherePosition.DEFAULT).isEqualTo(SpherePosition(SphereSide.RIGHT, 0.4f))
    }
}
