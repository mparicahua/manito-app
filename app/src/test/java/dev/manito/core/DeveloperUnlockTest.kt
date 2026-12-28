package dev.manito.core

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** El modo desarrollador se activa con siete toques seguidos en la versión de Ajustes. */
class DeveloperUnlockTest {
    @Test
    fun `siete toques seguidos lo activan`() {
        val unlock = DeveloperUnlock()
        val results = (1..7).map { unlock.tap(it * 300L) }

        assertThat(results.dropLast(1)).allMatch { it is DeveloperUnlock.Result.Counting }
        assertThat(results.last()).isEqualTo(DeveloperUnlock.Result.Unlocked)
    }

    @Test
    fun `cuenta los toques que faltan`() {
        val unlock = DeveloperUnlock()

        assertThat(unlock.tap(0)).isEqualTo(DeveloperUnlock.Result.Counting(6))
        assertThat(unlock.tap(500)).isEqualTo(DeveloperUnlock.Result.Counting(5))
    }

    @Test
    fun `una pausa larga vuelve a empezar la cuenta`() {
        val unlock = DeveloperUnlock()
        repeat(5) { unlock.tap(it * 300L) }

        assertThat(unlock.tap(10_000)).isEqualTo(DeveloperUnlock.Result.Counting(6))
    }

    @Test
    fun `después de activarlo la cuenta empieza de cero`() {
        val unlock = DeveloperUnlock()
        repeat(7) { unlock.tap(it * 300L) }

        assertThat(unlock.tap(2_200)).isEqualTo(DeveloperUnlock.Result.Counting(6))
    }
}
