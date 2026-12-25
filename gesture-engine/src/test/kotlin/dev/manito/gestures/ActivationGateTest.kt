package dev.manito.gestures

import dev.manito.gestures.GestureEvent.Armed
import dev.manito.gestures.GestureEvent.Disarmed
import dev.manito.gestures.GestureEvent.Scroll
import dev.manito.gestures.GestureEvent.TogglePause
import dev.manito.gestures.model.Handedness
import dev.manito.gestures.testsupport.Pose
import dev.manito.gestures.testsupport.feed
import dev.manito.gestures.testsupport.hand
import dev.manito.gestures.testsupport.processAll
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource

/** Pruebas de la compuerta de activación (RF-16, T1.6), con la mano derecha y con la izquierda (T1.5). */
class ActivationGateTest {
    private val engine = GestureEngine(EngineConfig(scrollMode = ScrollMode.SWIPE))

    /** Mano abierta quieta 1,1 s: arma los gestos. */
    private fun armed(handedness: Handedness) = hand(Pose.OPEN_PALM, handedness).at(y = 0.6f, holdMs = 1_100)

    private fun kinds(events: List<GestureEvent>) =
        events.map {
            if (it is Scroll) "Scroll(${it.direction})" else it.toString()
        }

    @ParameterizedTest
    @EnumSource(Handedness::class)
    fun `al empezar está desarmada y un scroll perfecto no emite nada`(handedness: Handedness) {
        val events =
            engine.processAll(
                hand(Pose.OPEN_PALM, handedness).at(y = 0.6f, holdMs = 300).moveUp(0.8f, overMs = 250),
            )

        assertThat(events).isEmpty()
        assertThat(engine.gateState).isEqualTo(ActivationGate.State.DISARMED)
    }

    @ParameterizedTest
    @EnumSource(Handedness::class)
    fun `mano abierta quieta 1 s arma los gestos`(handedness: Handedness) {
        assertThat(engine.processAll(armed(handedness))).containsExactly(Armed)
        assertThat(engine.gateState).isEqualTo(ActivationGate.State.ARMED)
    }

    @ParameterizedTest
    @EnumSource(Handedness::class)
    fun `mano abierta que se mueve durante ese segundo no arma`(handedness: Handedness) {
        val script = hand(Pose.OPEN_PALM, handedness).at(y = 0.7f, holdMs = 0).moveUp(1.2f, overMs = 1_200)

        assertThat(engine.processAll(script)).isEmpty()
    }

    @ParameterizedTest
    @EnumSource(Handedness::class)
    fun `mano de canto quieta no arma`(handedness: Handedness) {
        assertThat(engine.processAll(hand(Pose.EDGE, handedness).at(holdMs = 2_000))).isEmpty()
    }

    @ParameterizedTest
    @EnumSource(Handedness::class)
    fun `puño quieto no arma`(handedness: Handedness) {
        assertThat(engine.processAll(hand(Pose.FIST, handedness).at(holdMs = 2_000))).isEmpty()
    }

    @ParameterizedTest
    @EnumSource(Handedness::class)
    fun `armada un scroll pasa y reinicia la ventana`(handedness: Handedness) {
        val script = armed(handedness).hold(8_000).moveUp(0.8f, overMs = 250)
        assertThat(kinds(engine.feed(script))).containsExactly("Armed", "Scroll(UP)")

        // 8 s después del scroll: sin el reinicio ya habrían pasado los 10 s desde que se armó.
        assertThat(engine.feed(script.hold(8_000))).isEmpty()
        assertThat(engine.gateState).isEqualTo(ActivationGate.State.ARMED)

        assertThat(engine.feed(script.hold(2_500))).containsExactly(Disarmed)
    }

    @ParameterizedTest
    @EnumSource(Handedness::class)
    fun `10 s sin gestos la desarman`(handedness: Handedness) {
        val events = engine.processAll(armed(handedness).hold(10_200))

        assertThat(events).containsExactly(Armed, Disarmed)
        assertThat(engine.gateState).isEqualTo(ActivationGate.State.DISARMED)
    }

    @ParameterizedTest
    @EnumSource(Handedness::class)
    fun `con la ventana en 5 s se desarma a los 5 s`(handedness: Handedness) {
        val engine = GestureEngine(EngineConfig(scrollMode = ScrollMode.SWIPE, activationWindowMs = 5_000))
        val script = armed(handedness)

        assertThat(engine.feed(script.hold(4_800))).containsExactly(Armed)
        assertThat(engine.feed(script.hold(400))).containsExactly(Disarmed)
    }

    @ParameterizedTest
    @EnumSource(Handedness::class)
    fun `después de desarmar un scroll ya no pasa`(handedness: Handedness) {
        val events = engine.processAll(armed(handedness).hold(10_200).moveUp(0.8f, overMs = 250))

        assertThat(events).containsExactly(Armed, Disarmed)
    }

    @ParameterizedTest
    @EnumSource(Handedness::class)
    fun `la mano sale del cuadro 3 s y vuelve y sigue armada`(handedness: Handedness) {
        val script =
            armed(handedness)
                .gone(3_000)
                .at(y = 0.6f, holdMs = 300)
                .moveUp(0.8f, overMs = 250)

        assertThat(kinds(engine.processAll(script))).containsExactly("Armed", "Scroll(UP)")
    }

    @ParameterizedTest
    @EnumSource(Handedness::class)
    fun `sin mano también se desarma al pasar la ventana`(handedness: Handedness) {
        assertThat(engine.processAll(armed(handedness).gone(10_200))).containsExactly(Armed, Disarmed)
    }

    @ParameterizedTest
    @EnumSource(Handedness::class)
    fun `puño 1 s estando armada pausa y otro puño vuelve a armada con la ventana completa`(handedness: Handedness) {
        val script =
            armed(handedness)
                .pose(Pose.FIST)
                .hold(1_200)
                .pose(Pose.OPEN_PALM)
                .hold(600)
                .pose(Pose.FIST)
                .hold(1_200)
                .pose(Pose.OPEN_PALM)
                .hold(9_000)
                .moveUp(0.8f, overMs = 250)

        assertThat(
            kinds(engine.processAll(script)),
        ).containsExactly("Armed", "TogglePause", "TogglePause", "Scroll(UP)")
        assertThat(engine.gateState).isEqualTo(ActivationGate.State.ARMED)
    }

    @ParameterizedTest
    @EnumSource(Handedness::class)
    fun `en pausa no pasa ningún scroll ni se desarma`(handedness: Handedness) {
        val script =
            armed(handedness)
                .pose(Pose.FIST)
                .hold(1_200)
                .pose(Pose.OPEN_PALM)
                .hold(300)
                .moveUp(0.8f, overMs = 250)
                .hold(12_000)

        assertThat(engine.processAll(script)).containsExactly(Armed, TogglePause)
        assertThat(engine.gateState).isEqualTo(ActivationGate.State.PAUSED)
    }

    @ParameterizedTest
    @EnumSource(Handedness::class)
    fun `desarmada el puño no pausa`(handedness: Handedness) {
        assertThat(engine.processAll(hand(Pose.FIST, handedness).at(holdMs = 1_500))).isEmpty()
        assertThat(engine.gateState).isEqualTo(ActivationGate.State.DISARMED)
    }

    @ParameterizedTest
    @EnumSource(Handedness::class)
    fun `con la opción desactivada siempre está armada`(handedness: Handedness) {
        val engine = GestureEngine(EngineConfig(scrollMode = ScrollMode.SWIPE, requireActivationPose = false))
        val script =
            hand(Pose.OPEN_PALM, handedness)
                .at(y = 0.6f)
                .moveUp(0.8f, overMs = 250)
                .hold(30_000)

        assertThat(kinds(engine.processAll(script))).containsExactly("Scroll(UP)")
        assertThat(engine.gateState).isEqualTo(ActivationGate.State.ARMED)
    }

    @Test
    fun `con el ajuste Derecha una mano izquierda no arma`() {
        val config = EngineConfig(scrollMode = ScrollMode.SWIPE, handPreference = HandPreference.RIGHT)

        assertThat(GestureEngine(config).processAll(armed(Handedness.LEFT))).isEmpty()
        assertThat(GestureEngine(config).processAll(armed(Handedness.RIGHT))).containsExactly(Armed)
    }

    @Test
    fun `con el ajuste Izquierda una mano derecha no arma`() {
        val config = EngineConfig(scrollMode = ScrollMode.SWIPE, handPreference = HandPreference.LEFT)

        assertThat(GestureEngine(config).processAll(armed(Handedness.RIGHT))).isEmpty()
        assertThat(GestureEngine(config).processAll(armed(Handedness.LEFT))).containsExactly(Armed)
    }
}
