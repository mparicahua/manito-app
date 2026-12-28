package dev.manito.core

import dev.manito.gestures.Direction
import dev.manito.gestures.GestureEvent
import dev.manito.gestures.GestureOutcome
import dev.manito.gestures.NavTarget
import dev.manito.gestures.ZoomDirection
import dev.manito.gestures.ScrollRejection
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class OutcomeTextTest {
    private fun rejected(
        reason: ScrollRejection.Reason,
        distance: Float = 0.4f,
        angle: Float = 5f,
    ) = GestureOutcome.Rejected(ScrollRejection(reason, distance, angle, 0))

    @Test
    fun `un scroll aceptado dice sí y la dirección`() {
        val text = OutcomeText.describe(GestureOutcome.Accepted(GestureEvent.Scroll(Direction.UP, 2f), 0))

        assertThat(text).startsWith("Sí").contains("arriba")
    }

    @Test
    fun `en práctica aclara que se desliza el texto de prueba`() {
        val text = OutcomeText.describe(GestureOutcome.Accepted(GestureEvent.Scroll(Direction.DOWN, 2f), 0), practice = true)

        assertThat(text).startsWith("Sí").contains("abajo").contains("texto de prueba")
    }

    @Test
    fun `el gesto OK dice sí y que pide una captura`() {
        assertThat(OutcomeText.describe(GestureOutcome.Accepted(GestureEvent.OkSign, 0))).startsWith("Sí").contains("captura")
    }

    @Test
    fun `el resultado de la captura`() {
        assertThat(OutcomeText.screenshot(true)).contains("tomó")
        assertThat(OutcomeText.screenshot(false)).contains("no tomó")
    }

    @Test
    fun `un movimiento inclinado dice no y el ángulo`() {
        val text = OutcomeText.describe(rejected(ScrollRejection.Reason.TOO_TILTED, angle = 72.4f))

        assertThat(text).startsWith("No").contains("72°").contains("inclinado")
    }

    @Test
    fun `un movimiento corto dice no y cuánto fue`() {
        val text = OutcomeText.describe(rejected(ScrollRejection.Reason.TOO_SHORT, distance = 0.42f))

        assertThat(text).startsWith("No").contains("corto").contains("0,4")
    }

    @Test
    fun `un movimiento lento dice no`() {
        assertThat(OutcomeText.describe(rejected(ScrollRejection.Reason.TOO_SLOW))).startsWith("No").contains("lento")
    }

    @Test
    fun `bloqueado por estar desarmado explica cómo armar`() {
        val text =
            OutcomeText.describe(
                GestureOutcome.Blocked(GestureEvent.Scroll(Direction.UP, 2f), GestureOutcome.BlockReason.DISARMED, 0),
            )

        assertThat(text).contains("desarmado").contains("mano abierta")
    }

    @Test
    fun `bloqueado por la pausa explica cómo seguir`() {
        val text =
            OutcomeText.describe(
                GestureOutcome.Blocked(GestureEvent.Scroll(Direction.UP, 2f), GestureOutcome.BlockReason.PAUSED, 0),
            )

        assertThat(text).contains("pausa").contains("puño")
    }

    @Test
    fun `armar, desarmar y pausar tienen su frase`() {
        assertThat(OutcomeText.describe(GestureOutcome.Accepted(GestureEvent.Armed, 0))).contains("armados")
        assertThat(OutcomeText.describe(GestureOutcome.Accepted(GestureEvent.Disarmed, 0))).contains("desarmados")
        assertThat(OutcomeText.describe(GestureOutcome.Accepted(GestureEvent.TogglePause, 0))).contains("puño")
    }

    @Test
    fun `el resultado del deslizamiento en la pantalla`() {
        assertThat(OutcomeText.dispatched(true)).contains("enviado")
        assertThat(OutcomeText.dispatched(false)).contains("no hizo")
    }

    @Test
    fun `el clic dice sí y donde apunta el cursor`() {
        assertThat(OutcomeText.describe(GestureOutcome.Accepted(GestureEvent.CursorClick(0.4f, 0.5f), 0))).startsWith("Sí: clic")
    }

    @Test
    fun `un clic bloqueado nombra el clic`() {
        val text =
            OutcomeText.describe(
                GestureOutcome.Blocked(GestureEvent.CursorClick(0.4f, 0.5f), GestureOutcome.BlockReason.DISARMED, 0),
            )

        assertThat(text).contains("clic").contains("desarmados")
    }

    @Test
    fun `el volumen dice sí y si sube o baja`() {
        assertThat(OutcomeText.describe(GestureOutcome.Accepted(GestureEvent.Volume(Direction.UP), 0)))
            .startsWith("Sí")
            .contains("sube el volumen")
        assertThat(OutcomeText.describe(GestureOutcome.Accepted(GestureEvent.Volume(Direction.DOWN), 0))).contains("baja el volumen")
    }

    @Test
    fun `un clic sobre la esfera no toca y lo explica`() {
        assertThat(OutcomeText.tap(TapResult.ON_SPHERE)).contains("esfera")
    }

    @Test
    fun `el pulgar dice a dónde va, y en práctica que no sale de la pantalla`() {
        assertThat(OutcomeText.describe(GestureOutcome.Accepted(GestureEvent.Navigate(NavTarget.HOME), 0)))
            .startsWith("Sí")
            .contains("Inicio")
        assertThat(OutcomeText.describe(GestureOutcome.Accepted(GestureEvent.Navigate(NavTarget.BACK), 0))).contains("Volver")
        assertThat(OutcomeText.describe(GestureOutcome.Accepted(GestureEvent.Navigate(NavTarget.HOME), 0), practice = true))
            .contains("práctica")
    }

    @Test
    fun `el zoom dice si acerca o aleja, y en práctica que no hace zoom`() {
        assertThat(OutcomeText.describe(GestureOutcome.Accepted(GestureEvent.Zoom(ZoomDirection.IN), 0))).startsWith("Sí").contains("acerco")
        assertThat(OutcomeText.describe(GestureOutcome.Accepted(GestureEvent.Zoom(ZoomDirection.OUT), 0))).contains("alejo")
        assertThat(OutcomeText.describe(GestureOutcome.Accepted(GestureEvent.Zoom(ZoomDirection.IN), 0), practice = true))
            .contains("práctica")
    }
}
