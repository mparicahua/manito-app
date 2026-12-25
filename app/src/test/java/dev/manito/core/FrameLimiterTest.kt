package dev.manito.core

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class FrameLimiterTest {
    @Test
    fun `a 15 fps deja pasar uno de cada dos fotogramas de una cámara a 30 fps`() {
        val limiter = FrameLimiter(maxFps = 15)
        val passed = (0 until 30).count { limiter.shouldProcess(it * 33L) }

        assertThat(passed).isEqualTo(15)
    }

    @Test
    fun `el primer fotograma siempre pasa`() {
        assertThat(FrameLimiter(maxFps = 15).shouldProcess(123_456L)).isTrue()
    }

    @Test
    fun `si la cámara va más lenta que el límite pasan todos`() {
        val limiter = FrameLimiter(maxFps = 15)

        assertThat((0 until 10).all { limiter.shouldProcess(it * 100L) }).isTrue()
    }
}
