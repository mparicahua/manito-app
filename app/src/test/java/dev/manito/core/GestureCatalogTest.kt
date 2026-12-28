package dev.manito.core

import dev.manito.gestures.GestureId
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** El catálogo de la pantalla Gestos (RF-9): cada gesto del motor aparece una vez, con su categoría. */
class GestureCatalogTest {
    @Test
    fun `cada gesto del motor tiene una fila y solo una`() {
        assertThat(GestureCatalog.entries.map { it.id }).containsExactlyInAnyOrder(*GestureId.entries.toTypedArray())
    }

    @Test
    fun `filtrar por categoría deja solo esa categoría, y Todos deja todo`() {
        assertThat(GestureCatalog.filter(null)).hasSize(GestureId.entries.size)
        assertThat(GestureCatalog.filter(GestureCategory.TOUCH).map { it.id })
            .containsExactlyInAnyOrder(GestureId.CURSOR, GestureId.ZOOM)
    }

    @Test
    fun `cuenta cuántos gestos están activos`() {
        val settings = ManitoSettings(disabled = setOf(GestureId.ZOOM, GestureId.VOLUME))

        assertThat(GestureCatalog.activeCount(settings)).isEqualTo(GestureId.entries.size - 2)
    }

    @Test
    fun `activar y desactivar un gesto cambia solo ese`() {
        val off = GestureCatalog.toggle(ManitoSettings(), GestureId.PAUSE)
        val on = GestureCatalog.toggle(off, GestureId.PAUSE)

        assertThat(off.disabled).containsExactly(GestureId.PAUSE)
        assertThat(on.disabled).isEmpty()
    }
}
