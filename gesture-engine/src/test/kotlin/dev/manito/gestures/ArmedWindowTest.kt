package dev.manito.gestures

import dev.manito.gestures.model.HandFrame
import dev.manito.gestures.model.Handedness
import dev.manito.gestures.testsupport.Pose
import dev.manito.gestures.testsupport.hand
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource

/**
 * Hasta cuándo siguen armados los gestos (RF-16.5, T3.1): la esfera dibuja el anillo que se vacía con este dato.
 * Se mide en el mismo reloj que los fotogramas.
 */
class ArmedWindowTest {
    /** Procesa fotograma por fotograma y devuelve el momento en que el motor emitió [event]. */
    private fun GestureEngine.timeOf(
        event: GestureEvent,
        frames: List<HandFrame>,
    ): Long? {
        var at: Long? = null
        for (frame in frames) {
            if (event in process(frame) && at == null) at = frame.timestampMs
        }
        return at
    }

    @ParameterizedTest
    @EnumSource(Handedness::class)
    fun `desarmada no hay fin de ventana`(handedness: Handedness) {
        val engine = GestureEngine(EngineConfig(scrollMode = ScrollMode.SWIPE))
        engine.timeOf(GestureEvent.Armed, hand(Pose.OPEN_PALM, handedness).at(holdMs = 300).all)

        assertThat(engine.diagnostics.armedUntilMs).isNull()
    }

    @ParameterizedTest
    @EnumSource(Handedness::class)
    fun `al armar la ventana termina 10 s después`(handedness: Handedness) {
        val engine = GestureEngine(EngineConfig(scrollMode = ScrollMode.SWIPE))
        val script = hand(Pose.OPEN_PALM, handedness).at(y = 0.6f, holdMs = 1_100).hold(2_000)

        val armedAt = engine.timeOf(GestureEvent.Armed, script.all)

        assertThat(armedAt).isNotNull()
        assertThat(engine.diagnostics.armedUntilMs).isEqualTo(armedAt!! + 10_000)
    }

    @ParameterizedTest
    @EnumSource(Handedness::class)
    fun `un gesto que pasa alarga la ventana desde ese momento`(handedness: Handedness) {
        val engine = GestureEngine(EngineConfig(scrollMode = ScrollMode.SWIPE))
        val script =
            hand(
                Pose.OPEN_PALM,
                handedness,
            ).at(y = 0.6f, holdMs = 1_100).hold(3_000).moveUp(0.8f, overMs = 250)

        var scrollAt: Long? = null
        for (frame in script.all) {
            if (engine.process(frame).any { it is GestureEvent.Scroll }) scrollAt = frame.timestampMs
        }

        assertThat(scrollAt).isNotNull()
        assertThat(engine.diagnostics.armedUntilMs).isEqualTo(scrollAt!! + 10_000)
    }

    @Test
    fun `en pausa no hay fin de ventana`() {
        val engine = GestureEngine(EngineConfig(scrollMode = ScrollMode.SWIPE))
        val script =
            hand(Pose.OPEN_PALM, Handedness.RIGHT)
                .at(y = 0.6f, holdMs = 1_100)
                .pose(Pose.FIST)
                .hold(1_200)

        engine.timeOf(GestureEvent.TogglePause, script.all)

        assertThat(engine.gateState).isEqualTo(ActivationGate.State.PAUSED)
        assertThat(engine.diagnostics.armedUntilMs).isNull()
    }

    @Test
    fun `sin pose de activación está armada sin fin de ventana`() {
        val engine = GestureEngine(EngineConfig(scrollMode = ScrollMode.SWIPE, requireActivationPose = false))
        engine.timeOf(GestureEvent.Armed, hand(Pose.OPEN_PALM, Handedness.RIGHT).at(holdMs = 300).all)

        assertThat(engine.gateState).isEqualTo(ActivationGate.State.ARMED)
        assertThat(engine.diagnostics.armedUntilMs).isNull()
    }

    @Test
    fun `la ventana configurada cambia el fin`() {
        val engine = GestureEngine(EngineConfig(scrollMode = ScrollMode.SWIPE, activationWindowMs = 5_000))
        val script = hand(Pose.OPEN_PALM, Handedness.RIGHT).at(y = 0.6f, holdMs = 1_100)

        val armedAt = engine.timeOf(GestureEvent.Armed, script.all)

        assertThat(engine.diagnostics.armedUntilMs).isEqualTo(armedAt!! + 5_000)
    }
}
