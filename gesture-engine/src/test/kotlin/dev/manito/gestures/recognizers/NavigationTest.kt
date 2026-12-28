package dev.manito.gestures.recognizers

import dev.manito.gestures.EngineConfig
import dev.manito.gestures.GestureEngine
import dev.manito.gestures.GestureEvent
import dev.manito.gestures.GestureEvent.Navigate
import dev.manito.gestures.GestureId
import dev.manito.gestures.NavTarget
import dev.manito.gestures.features.Posture
import dev.manito.gestures.model.CannedGestureType
import dev.manito.gestures.model.Handedness
import dev.manito.gestures.testsupport.Pose
import dev.manito.gestures.testsupport.hand
import dev.manito.gestures.testsupport.processAll
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource

/**
 * Navegación con el pulgar (RF-15, decidido con Mharco el 2026-12-26): pulgar arriba sostenido va a Inicio y pulgar
 * abajo vuelve atrás. Una vez por pose, con un enfriamiento entre dos navegaciones; Recientes todavía no tiene pose.
 */
class NavigationTest {
    private val engine = GestureEngine(EngineConfig(requireActivationPose = false))

    private fun navigations(events: List<GestureEvent>) = events.filterIsInstance<Navigate>().map { it.target }

    @ParameterizedTest
    @EnumSource(Handedness::class)
    fun `pulgar arriba sostenido va a Inicio una sola vez`(handedness: Handedness) {
        val events = engine.processAll(hand(Pose.THUMB_UP, handedness).at(holdMs = 2_000))

        assertThat(navigations(events)).containsExactly(NavTarget.HOME)
        assertThat(engine.diagnostics.posture).isEqualTo(Posture.THUMB_UP)
    }

    @ParameterizedTest
    @EnumSource(Handedness::class)
    fun `pulgar abajo sostenido vuelve atrás`(handedness: Handedness) {
        val events = engine.processAll(hand(Pose.THUMB_DOWN, handedness).at(holdMs = 800))

        assertThat(navigations(events)).containsExactly(NavTarget.BACK)
    }

    @Test
    fun `un pulgar breve no navega`() {
        assertThat(navigations(engine.processAll(hand(Pose.THUMB_UP).at(holdMs = 500)))).isEmpty()
    }

    @Test
    fun `soltar y volver a hacer la pose navega otra vez`() {
        val script =
            hand(Pose.THUMB_DOWN)
                .at(holdMs = 900)
                .pose(Pose.FIST)
                .hold(500)
                .pose(Pose.THUMB_DOWN)
                .hold(900)

        assertThat(navigations(engine.processAll(script))).containsExactly(NavTarget.BACK, NavTarget.BACK)
    }

    @Test
    fun `pasar de pulgar arriba a pulgar abajo espera el enfriamiento`() {
        val script = hand(Pose.THUMB_UP).at(holdMs = 800).pose(Pose.THUMB_DOWN).hold(1_000)

        val events = engine.processAll(script)
        val times = events.withIndex().filter { it.value is Navigate }.map { it.index }

        assertThat(navigations(events)).containsExactly(NavTarget.HOME, NavTarget.BACK)
        assertThat(times).hasSize(2)
    }

    @Test
    fun `el puño pausa y no navega`() {
        val events = engine.processAll(hand(Pose.FIST).at(holdMs = 1_500))

        assertThat(navigations(events)).isEmpty()
        assertThat(events).contains(GestureEvent.TogglePause)
    }

    @Test
    fun `el pulgar arriba no pausa`() {
        val events = engine.processAll(hand(Pose.THUMB_UP).at(holdMs = 1_500))

        assertThat(events).doesNotContain(GestureEvent.TogglePause)
    }

    @Test
    fun `te quiero, OK, paz y tres dedos no navegan`() {
        listOf(Pose.I_LOVE_YOU, Pose.OK, Pose.VICTORY, Pose.THREE, Pose.POINTING, Pose.OPEN_PALM).forEach { pose ->
            val fresh = GestureEngine(EngineConfig(requireActivationPose = false))
            assertThat(navigations(fresh.processAll(hand(pose).at(holdMs = 1_500)))).describedAs(pose.name).isEmpty()
        }
    }

    @Test
    fun `desarmado no navega`() {
        val gated = GestureEngine(EngineConfig())

        assertThat(navigations(gated.processAll(hand(Pose.THUMB_UP).at(holdMs = 1_500)))).isEmpty()
    }

    @Test
    fun `armado con la mano abierta, el pulgar arriba navega`() {
        val gated = GestureEngine(EngineConfig())
        val script = hand(Pose.OPEN_PALM).at(holdMs = 1_200).pose(Pose.THUMB_UP).hold(800)

        val events = gated.processAll(script)

        assertThat(events).contains(GestureEvent.Armed)
        assertThat(navigations(events)).containsExactly(NavTarget.HOME)
    }

    @Test
    fun `con la navegación desactivada no emite nada`() {
        val off =
            GestureEngine(
                EngineConfig(
                    requireActivationPose = false,
                    enabledGestures = setOf(GestureId.SCROLL, GestureId.PAUSE),
                ),
            )

        assertThat(navigations(off.processAll(hand(Pose.THUMB_UP).at(holdMs = 1_500)))).isEmpty()
    }

    @Test
    fun `al perder la mano se reinicia la cuenta`() {
        val script = hand(Pose.THUMB_UP).at(holdMs = 300).gone(200).at(holdMs = 300)

        assertThat(navigations(engine.processAll(script))).isEmpty()
    }

    @Test
    fun `pulgar abajo vuelve atrás aunque MediaPipe no lo reconozca`() {
        val events = engine.processAll(hand(Pose.THUMB_DOWN).canned(null).at(holdMs = 800))

        assertThat(navigations(events)).containsExactly(NavTarget.BACK)
    }

    @Test
    fun `pulgar arriba va a Inicio aunque MediaPipe no lo reconozca`() {
        val events = engine.processAll(hand(Pose.THUMB_UP).canned(null).at(holdMs = 800))

        assertThat(navigations(events)).containsExactly(NavTarget.HOME)
    }

    @Test
    fun `pulgar abajo algo inclinado también vuelve atrás`() {
        val events = engine.processAll(hand(Pose.THUMB_DOWN_TILTED).canned(null).at(holdMs = 800))

        assertThat(navigations(events)).containsExactly(NavTarget.BACK)
    }

    @Test
    fun `pulgar abajo vuelve atrás aunque MediaPipe crea que es un puño`() {
        val events = engine.processAll(hand(Pose.THUMB_DOWN).canned(CannedGestureType.CLOSED_FIST).at(holdMs = 800))

        assertThat(navigations(events)).containsExactly(NavTarget.BACK)
    }

    @Test
    fun `el pulgar de lado no navega si MediaPipe no lo dice`() {
        val events = engine.processAll(hand(Pose.THUMB_SIDE).canned(null).at(holdMs = 1_200))

        assertThat(navigations(events)).isEmpty()
    }

    @Test
    fun `un puño sin gesto de MediaPipe no navega`() {
        val events = engine.processAll(hand(Pose.FIST).canned(null).at(holdMs = 1_500))

        assertThat(navigations(events)).isEmpty()
        assertThat(events).contains(GestureEvent.TogglePause)
    }

    @Test
    fun `un puño con el pulgar suelto pausa y no va a Inicio`() {
        val events = engine.processAll(hand(Pose.FIST_LOOSE_THUMB).canned(null).at(holdMs = 1_500))

        assertThat(navigations(events)).isEmpty()
        assertThat(events).contains(GestureEvent.TogglePause)
    }

    @Test
    fun `un puño que MediaPipe lee como pulgar arriba pausa y no va a Inicio`() {
        val events =
            engine.processAll(
                hand(Pose.FIST_LOOSE_THUMB).canned(CannedGestureType.THUMB_UP).at(holdMs = 1_500),
            )

        assertThat(navigations(events)).isEmpty()
        assertThat(events).contains(GestureEvent.TogglePause)
    }

    @Test
    fun `un puño que MediaPipe lee como pulgar abajo pausa y no vuelve atrás`() {
        val events = engine.processAll(hand(Pose.FIST).canned(CannedGestureType.THUMB_DOWN).at(holdMs = 1_500))

        assertThat(navigations(events)).isEmpty()
        assertThat(events).contains(GestureEvent.TogglePause)
    }

    @Test
    fun `cerrar el puño pasando un momento por el pulgar arriba no navega`() {
        // Al cerrar la mano el pulgar puede quedar arriba medio segundo antes de recogerse.
        val script = hand(Pose.THUMB_UP).at(holdMs = 500).pose(Pose.FIST).hold(1_500)

        val events = engine.processAll(script)

        assertThat(navigations(events)).isEmpty()
        assertThat(events).contains(GestureEvent.TogglePause)
    }

    @Test
    fun `con el pulgar a medio sacar no pausa ni navega`() {
        val events = engine.processAll(hand(Pose.THUMB_HALF).at(holdMs = 1_500))

        assertThat(navigations(events)).isEmpty()
        assertThat(events).doesNotContain(GestureEvent.TogglePause)
        assertThat(engine.diagnostics.posture).isEqualTo(Posture.UNSURE)
    }

    @Test
    fun `con el pulgar a medio sacar no navega aunque MediaPipe diga pulgar arriba`() {
        val events = engine.processAll(hand(Pose.THUMB_HALF).canned(CannedGestureType.THUMB_UP).at(holdMs = 1_500))

        assertThat(navigations(events)).isEmpty()
        assertThat(engine.diagnostics.posture).isEqualTo(Posture.UNSURE)
    }

    @Test
    fun `justo después de ir a Inicio, cerrar el puño no pausa enseguida`() {
        // Inicio a los 600 ms; el puño empieza a los 700 ms y no cuenta hasta 1 s después de navegar.
        val short = hand(Pose.THUMB_UP).at(holdMs = 700).pose(Pose.FIST).hold(1_300)
        assertThat(engine.processAll(short)).doesNotContain(GestureEvent.TogglePause)

        val fresh = GestureEngine(EngineConfig(requireActivationPose = false))
        val long = hand(Pose.THUMB_UP).at(holdMs = 700).pose(Pose.FIST).hold(2_200)
        val events = fresh.processAll(long)
        assertThat(navigations(events)).containsExactly(NavTarget.HOME)
        assertThat(events).contains(GestureEvent.TogglePause)
    }
}
