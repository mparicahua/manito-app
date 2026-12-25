package dev.manito.core

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** Si un punto cae dentro de un rectángulo de la pantalla, con un margen alrededor (clic sobre la esfera, RF-7). */
class ScreenAreaTest {
    private val sphere = ScreenArea(left = 900f, top = 400f, right = 1000f, bottom = 500f)

    @Test
    fun `un punto adentro está contenido y uno lejos no`() {
        assertThat(sphere.contains(950f, 450f)).isTrue()
        assertThat(sphere.contains(500f, 450f)).isFalse()
        assertThat(sphere.contains(950f, 700f)).isFalse()
    }

    @Test
    fun `el borde cuenta como adentro`() {
        assertThat(sphere.contains(900f, 400f)).isTrue()
        assertThat(sphere.contains(1000f, 500f)).isTrue()
    }

    @Test
    fun `el margen agranda el rectángulo por los cuatro lados`() {
        assertThat(sphere.contains(890f, 450f)).isFalse()
        assertThat(sphere.contains(890f, 450f, margin = 20f)).isTrue()
        assertThat(sphere.contains(950f, 515f, margin = 20f)).isTrue()
        assertThat(sphere.contains(950f, 525f, margin = 20f)).isFalse()
    }
}
