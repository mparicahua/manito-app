package dev.manito.gestures

import dev.manito.gestures.GestureEvent.Scroll
import dev.manito.gestures.features.Posture
import dev.manito.gestures.model.Handedness
import dev.manito.gestures.testsupport.Pose
import dev.manito.gestures.testsupport.feed
import dev.manito.gestures.testsupport.hand
import dev.manito.gestures.testsupport.processAll
import dev.manito.gestures.testsupport.sizes
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.within
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource

/**
 * Lo que el motor cuenta de sí mismo para la pantalla de práctica y el registro: qué ve, si está armado y qué pasó
 * con el último movimiento (aceptado, bloqueado o por qué no contó).
 */
class DiagnosticsTest {
    private val armedConfig = EngineConfig(scrollMode = ScrollMode.SWIPE, requireActivationPose = false)

    @Test
    fun `cuenta si ve la mano, cuál es y en qué postura`() {
        val engine = GestureEngine(armedConfig)
        val script = hand(Pose.OPEN_PALM, Handedness.LEFT).at(holdMs = 200)

        engine.feed(script)

        assertThat(engine.diagnostics.handVisible).isTrue()
        assertThat(engine.diagnostics.handedness).isEqualTo(Handedness.LEFT)
        assertThat(engine.diagnostics.posture).isEqualTo(Posture.OPEN_PALM)
        assertThat(engine.diagnostics.gate).isEqualTo(ActivationGate.State.ARMED)

        engine.feed(script.gone(100))

        assertThat(engine.diagnostics.handVisible).isFalse()
        assertThat(engine.diagnostics.posture).isNull()
    }

    @ParameterizedTest
    @EnumSource(Handedness::class)
    fun `un scroll que pasa queda como aceptado`(handedness: Handedness) {
        val engine = GestureEngine(armedConfig)

        engine.processAll(hand(Pose.OPEN_PALM, handedness).at(y = 0.6f).moveUp(0.8f, overMs = 250))

        val outcome = engine.diagnostics.lastOutcome as GestureOutcome.Accepted
        assertThat((outcome.event as Scroll).direction).isEqualTo(Direction.UP)
    }

    @ParameterizedTest
    @EnumSource(Handedness::class)
    fun `un movimiento horizontal no cuenta y dice que fue muy inclinado`(handedness: Handedness) {
        val engine = GestureEngine(armedConfig)
        val script =
            hand(
                Pose.OPEN_PALM,
                handedness,
            ).at(x = 0.3f, y = 0.6f).moveTo(x = 0.3f + sizes(0.9f), overMs = 250).hold(400)

        assertThat(engine.processAll(script)).isEmpty()

        val rejection = (engine.diagnostics.lastOutcome as GestureOutcome.Rejected).rejection
        assertThat(rejection.reason).isEqualTo(ScrollRejection.Reason.TOO_TILTED)
        assertThat(rejection.angleDegrees).isGreaterThan(80f)
    }

    @ParameterizedTest
    @EnumSource(Handedness::class)
    fun `un movimiento vertical corto no cuenta y dice cuánto faltó`(handedness: Handedness) {
        val engine = GestureEngine(armedConfig)
        val script = hand(Pose.OPEN_PALM, handedness).at(y = 0.6f).moveUp(0.4f, overMs = 132).hold(400)

        assertThat(engine.processAll(script)).isEmpty()

        val rejection = (engine.diagnostics.lastOutcome as GestureOutcome.Rejected).rejection
        assertThat(rejection.reason).isEqualTo(ScrollRejection.Reason.TOO_SHORT)
        assertThat(rejection.distance).isCloseTo(0.4f, within(0.1f))
        assertThat(rejection.angleDegrees).isLessThan(10f)
    }

    @Test
    fun `el temblor de una mano quieta no se informa como movimiento`() {
        val engine = GestureEngine(armedConfig)

        engine.processAll(hand(Pose.OPEN_PALM).at(y = 0.6f, holdMs = 2_000))

        assertThat(engine.diagnostics.lastOutcome).isNull()
    }

    @Test
    fun `un scroll mientras está desarmado queda como bloqueado por estar desarmado`() {
        val engine = GestureEngine(EngineConfig(scrollMode = ScrollMode.SWIPE))

        assertThat(engine.processAll(hand(Pose.OPEN_PALM).at(y = 0.6f).moveUp(0.8f, overMs = 250))).isEmpty()

        val outcome = engine.diagnostics.lastOutcome as GestureOutcome.Blocked
        assertThat(outcome.reason).isEqualTo(GestureOutcome.BlockReason.DISARMED)
        assertThat(outcome.event).isInstanceOf(Scroll::class.java)
    }

    @Test
    fun `un scroll en pausa queda como bloqueado por la pausa`() {
        val engine = GestureEngine(armedConfig)
        val script =
            hand(Pose.FIST)
                .at(y = 0.6f, holdMs = 1_200)
                .pose(Pose.OPEN_PALM)
                .hold(300)
                .moveUp(0.8f, overMs = 250)

        engine.processAll(script)

        assertThat(
            (engine.diagnostics.lastOutcome as GestureOutcome.Blocked).reason,
        ).isEqualTo(GestureOutcome.BlockReason.PAUSED)
    }

    @ParameterizedTest
    @EnumSource(Handedness::class)
    fun `si la postura falla un fotograma a mitad del scroll el scroll sigue`(handedness: Handedness) {
        val script =
            hand(Pose.OPEN_PALM, handedness)
                .at(y = 0.65f)
                .moveUp(0.4f, overMs = 132)
                .pose(Pose.POINTING)
                .canned(null)
                .moveUp(0.15f, overMs = 66)
                .pose(Pose.OPEN_PALM)
                .moveUp(0.3f, overMs = 132)

        val events = GestureEngine(armedConfig).processAll(script)

        assertThat(events).hasSize(1)
        assertThat((events.single() as Scroll).direction).isEqualTo(Direction.UP)
    }

    @ParameterizedTest
    @EnumSource(Handedness::class)
    fun `si la postura se pierde más tiempo el movimiento empieza de nuevo`(handedness: Handedness) {
        val script =
            hand(Pose.OPEN_PALM, handedness)
                .at(y = 0.65f)
                .moveUp(0.4f, overMs = 132)
                .pose(Pose.FIST)
                .hold(500)
                .pose(Pose.OPEN_PALM)
                .moveUp(0.4f, overMs = 132)

        assertThat(GestureEngine(armedConfig).processAll(script)).isEmpty()
    }
}
