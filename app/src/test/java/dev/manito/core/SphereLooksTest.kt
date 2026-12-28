package dev.manito.core

import dev.manito.gestures.ActivationGate
import dev.manito.gestures.Direction
import dev.manito.gestures.EngineDiagnostics
import dev.manito.gestures.GestureEvent
import dev.manito.gestures.GestureOutcome
import dev.manito.gestures.NavTarget
import dev.manito.gestures.ZoomDirection
import dev.manito.gestures.ScrollRejection
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** Qué muestra la esfera según el estado (RF-2.4, RF-16.5, T3.1). */
class SphereLooksTest {
    private val window = 10_000L
    private val on = ManitoState(vision = VisionState.ACTIVE)

    private fun look(
        state: ManitoState,
        diagnostics: EngineDiagnostics = EngineDiagnostics(),
        now: Long = 50_000,
    ) = SphereLooks.of(state, diagnostics, now, window)

    @Test
    fun `con la visión apagada está gris`() {
        assertThat(look(ManitoState())).isEqualTo(SphereLook.Off)
    }

    @Test
    fun `mientras enciende la cámara lo dice`() {
        assertThat(look(ManitoState(vision = VisionState.STARTING))).isEqualTo(SphereLook.Starting)
    }

    @Test
    fun `encendida y desarmada está mirando y late si ve la mano`() {
        assertThat(look(on)).isEqualTo(SphereLook.Looking(handVisible = false))
        assertThat(look(on.copy(handDetected = true))).isEqualTo(SphereLook.Looking(handVisible = true))
    }

    @Test
    fun `armada muestra el tiempo que queda`() {
        val diagnostics = EngineDiagnostics(gate = ActivationGate.State.ARMED, armedUntilMs = 54_000)

        val look = look(on.copy(armed = true, handDetected = true), diagnostics, now = 50_000) as SphereLook.Armed

        assertThat(look.remaining).isEqualTo(0.4f)
        assertThat(look.secondsLeft).isEqualTo(4)
        assertThat(look.handVisible).isTrue()
    }

    @Test
    fun `los segundos que quedan se redondean hacia arriba y nunca bajan de cero`() {
        val armed = on.copy(armed = true)

        val almost = look(armed, EngineDiagnostics(armedUntilMs = 50_200), now = 50_000) as SphereLook.Armed
        val past = look(armed, EngineDiagnostics(armedUntilMs = 49_000), now = 50_000) as SphereLook.Armed

        assertThat(almost.secondsLeft).isEqualTo(1)
        assertThat(past.secondsLeft).isEqualTo(0)
        assertThat(past.remaining).isEqualTo(0f)
    }

    @Test
    fun `armada sin ventana porque no pide pose el anillo está lleno y sin segundos`() {
        val look = look(on.copy(armed = true), EngineDiagnostics(armedUntilMs = null)) as SphereLook.Armed

        assertThat(look.remaining).isEqualTo(1f)
        assertThat(look.secondsLeft).isNull()
    }

    @Test
    fun `en pausa está ámbar`() {
        assertThat(look(ManitoState(vision = VisionState.PAUSED))).isEqualTo(SphereLook.Paused)
    }

    @Test
    fun `un scroll que pasó muestra su flecha un momento y después vuelve al estado`() {
        val diagnostics =
            EngineDiagnostics(lastOutcome = GestureOutcome.Accepted(GestureEvent.Scroll(Direction.UP, 2f), 49_500))
        val armed = on.copy(armed = true)

        assertThat(look(armed, diagnostics, now = 50_000)).isEqualTo(SphereLook.Gesture(SphereIcon.ARROW_UP, done = true))
        assertThat(look(armed, diagnostics, now = 49_500 + SphereLooks.GESTURE_FLASH_MS)).isInstanceOf(SphereLook.Armed::class.java)
    }

    @Test
    fun `scroll hacia abajo y gesto OK tienen su icono`() {
        val down = EngineDiagnostics(lastOutcome = GestureOutcome.Accepted(GestureEvent.Scroll(Direction.DOWN, 2f), 49_900))
        val ok = EngineDiagnostics(lastOutcome = GestureOutcome.Accepted(GestureEvent.OkSign, 49_900))

        assertThat(look(on.copy(armed = true), down)).isEqualTo(SphereLook.Gesture(SphereIcon.ARROW_DOWN, done = true))
        assertThat(look(on.copy(armed = true), ok)).isEqualTo(SphereLook.Gesture(SphereIcon.CAMERA, done = true))
    }

    @Test
    fun `un gesto que vio pero no hizo porque estaba desarmada se muestra como no hecho`() {
        val blocked =
            EngineDiagnostics(
                lastOutcome =
                    GestureOutcome.Blocked(
                        GestureEvent.Scroll(Direction.UP, 2f),
                        GestureOutcome.BlockReason.DISARMED,
                        49_800,
                    ),
            )

        assertThat(look(on, blocked)).isEqualTo(SphereLook.Gesture(SphereIcon.ARROW_UP, done = false))
    }

    @Test
    fun `en pausa un gesto bloqueado también se ve como no hecho`() {
        val blocked =
            EngineDiagnostics(
                lastOutcome = GestureOutcome.Blocked(GestureEvent.OkSign, GestureOutcome.BlockReason.PAUSED, 49_800),
            )

        assertThat(look(ManitoState(vision = VisionState.PAUSED), blocked))
            .isEqualTo(SphereLook.Gesture(SphereIcon.CAMERA, done = false))
    }

    @Test
    fun `un movimiento que no contó no cambia la esfera`() {
        val rejected =
            EngineDiagnostics(
                lastOutcome = GestureOutcome.Rejected(ScrollRejection(ScrollRejection.Reason.TOO_SHORT, 0.3f, 5f, 49_900)),
            )

        assertThat(look(on, rejected)).isEqualTo(SphereLook.Looking(handVisible = false))
    }

    @Test
    fun `armar y pausar no son destellos de gesto`() {
        val armedNow = EngineDiagnostics(lastOutcome = GestureOutcome.Accepted(GestureEvent.Armed, 49_900))

        assertThat(look(on.copy(armed = true), armedNow)).isInstanceOf(SphereLook.Armed::class.java)
    }

    @Test
    fun `con la visión apagada no muestra el último gesto`() {
        val recent = EngineDiagnostics(lastOutcome = GestureOutcome.Accepted(GestureEvent.OkSign, 49_900))

        assertThat(look(ManitoState(), recent)).isEqualTo(SphereLook.Off)
    }

    @Test
    fun `un clic muestra el icono del toque`() {
        val click = EngineDiagnostics(lastOutcome = GestureOutcome.Accepted(GestureEvent.CursorClick(0.4f, 0.5f), 49_900))

        assertThat(look(on.copy(armed = true), click)).isEqualTo(SphereLook.Gesture(SphereIcon.TAP, done = true))
    }

    @Test
    fun `el volumen muestra su icono hacia arriba o hacia abajo`() {
        val up = EngineDiagnostics(lastOutcome = GestureOutcome.Accepted(GestureEvent.Volume(Direction.UP), 49_900))
        val down = EngineDiagnostics(lastOutcome = GestureOutcome.Accepted(GestureEvent.Volume(Direction.DOWN), 49_900))

        assertThat(look(on.copy(armed = true), up)).isEqualTo(SphereLook.Gesture(SphereIcon.VOLUME_UP, done = true))
        assertThat(look(on.copy(armed = true), down)).isEqualTo(SphereLook.Gesture(SphereIcon.VOLUME_DOWN, done = true))
    }

    @Test
    fun `Inicio y Volver tienen su icono`() {
        val home = EngineDiagnostics(lastOutcome = GestureOutcome.Accepted(GestureEvent.Navigate(NavTarget.HOME), 49_900))
        val back = EngineDiagnostics(lastOutcome = GestureOutcome.Accepted(GestureEvent.Navigate(NavTarget.BACK), 49_900))

        assertThat(look(on.copy(armed = true), home)).isEqualTo(SphereLook.Gesture(SphereIcon.HOME, done = true))
        assertThat(look(on.copy(armed = true), back)).isEqualTo(SphereLook.Gesture(SphereIcon.BACK, done = true))
    }

    @Test
    fun `el zoom muestra su icono para acercar o alejar`() {
        val zin = EngineDiagnostics(lastOutcome = GestureOutcome.Accepted(GestureEvent.Zoom(ZoomDirection.IN), 49_900))
        val zout = EngineDiagnostics(lastOutcome = GestureOutcome.Accepted(GestureEvent.Zoom(ZoomDirection.OUT), 49_900))

        assertThat(look(on.copy(armed = true), zin)).isEqualTo(SphereLook.Gesture(SphereIcon.ZOOM_IN, done = true))
        assertThat(look(on.copy(armed = true), zout)).isEqualTo(SphereLook.Gesture(SphereIcon.ZOOM_OUT, done = true))
    }

    @Test
    fun `el cartelito nombra solo el gesto que se hizo`() {
        assertThat(SphereLooks.badge(SphereLook.Gesture(SphereIcon.HOME, done = true))).isEqualTo(SphereIcon.HOME)
        assertThat(SphereLooks.badge(SphereLook.Gesture(SphereIcon.HOME, done = false))).isNull()
        assertThat(SphereLooks.badge(SphereLook.Armed(0.5f, 5, handVisible = true))).isNull()
        assertThat(SphereLooks.badge(SphereLook.Off)).isNull()
    }

    @Test
    fun `si no sabe si es puño o pulgar se pone ámbar`() {
        val diagnostics = EngineDiagnostics(handVisible = true, posture = dev.manito.gestures.features.Posture.UNSURE)

        assertThat(look(on.copy(armed = true, handDetected = true), diagnostics)).isEqualTo(SphereLook.Unsure)
    }
}
