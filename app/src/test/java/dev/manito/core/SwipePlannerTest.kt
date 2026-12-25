package dev.manito.core

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.within
import org.junit.jupiter.api.Test

class SwipePlannerTest {
    @Test
    fun `deslizar hacia arriba va de abajo hacia arriba por el centro`() {
        val swipe = SwipePlanner.plan(swipeUp = true, magnitude = 2f, widthPx = 1000, heightPx = 2000)

        assertThat(swipe.startX).isEqualTo(500f)
        assertThat(swipe.endX).isEqualTo(500f)
        assertThat(swipe.startY).isGreaterThan(swipe.endY)
        assertThat(swipe.startY - swipe.endY).isCloseTo(700f, within(0.5f))
        assertThat((swipe.startY + swipe.endY) / 2).isCloseTo(1000f, within(0.5f))
    }

    @Test
    fun `deslizar hacia abajo va de arriba hacia abajo`() {
        val swipe = SwipePlanner.plan(swipeUp = false, magnitude = 2f, widthPx = 1000, heightPx = 2000)

        assertThat(swipe.endY - swipe.startY).isCloseTo(700f, within(0.5f))
    }

    @Test
    fun `una mano más rápida da un deslizamiento más corto en tiempo`() {
        val slow = SwipePlanner.plan(true, magnitude = 1.5f, widthPx = 1000, heightPx = 2000)
        val fast = SwipePlanner.plan(true, magnitude = 6f, widthPx = 1000, heightPx = 2000)

        assertThat(fast.durationMs).isLessThan(slow.durationMs)
    }

    @Test
    fun `la duración queda entre 150 y 250 ms`() {
        listOf(0f, 1f, 3f, 10f, 100f).forEach { magnitude ->
            val swipe = SwipePlanner.plan(true, magnitude, 1000, 2000)
            assertThat(swipe.durationMs).`as`("magnitud $magnitude").isBetween(150L, 250L)
        }
    }

    @Test
    fun `con un área el trazo cae dentro de ella`() {
        val area = ScreenArea(left = 100f, top = 1_200f, right = 700f, bottom = 1_800f)

        val swipe = SwipePlanner.plan(swipeUp = true, magnitude = 2f, widthPx = 1000, heightPx = 2000, area = area)

        assertThat(swipe.startX).isEqualTo(400f)
        assertThat(swipe.endX).isEqualTo(400f)
        assertThat(listOf(swipe.startY, swipe.endY)).allMatch { it in 1_200f..1_800f }
        assertThat(swipe.startY).isGreaterThan(swipe.endY)
        assertThat((swipe.startY + swipe.endY) / 2).isCloseTo(1_500f, within(0.5f))
    }

    @Test
    fun `el deslizamiento de la pose es largo y con impulso, como el dedo, para pasar un video entero`() {
        val swipe = SwipePlanner.plan(swipeUp = true, magnitude = 1f, widthPx = 1000, heightPx = 2000, steady = true)

        assertThat(swipe.startY - swipe.endY).isCloseTo(1100f, within(0.5f))
        assertThat((swipe.startY + swipe.endY) / 2).isCloseTo(1000f, within(0.5f))
        assertThat(swipe.durationMs).isEqualTo(SwipePlanner.STEADY_MS)
        assertThat(swipe.steady).isTrue()
    }

    @Test
    fun `el deslizamiento de la pose dentro de un área ocupa el 70 por ciento de su alto como mucho`() {
        val area = ScreenArea(0f, 1000f, 600f, 1400f)

        val swipe = SwipePlanner.plan(swipeUp = false, magnitude = 1f, widthPx = 1000, heightPx = 2000, area = area, steady = true)

        assertThat(swipe.endY - swipe.startY).isCloseTo(280f, within(0.5f))
        assertThat(swipe.startY).isGreaterThanOrEqualTo(1000f)
        assertThat(swipe.endY).isLessThanOrEqualTo(1400f)
    }
}
