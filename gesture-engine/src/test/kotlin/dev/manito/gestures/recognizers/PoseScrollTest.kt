package dev.manito.gestures.recognizers

import dev.manito.gestures.ActivationGate
import dev.manito.gestures.Direction
import dev.manito.gestures.EngineConfig
import dev.manito.gestures.GestureEngine
import dev.manito.gestures.GestureEvent
import dev.manito.gestures.GestureEvent.Scroll
import dev.manito.gestures.GestureOutcome
import dev.manito.gestures.model.Handedness
import dev.manito.gestures.testsupport.Pose
import dev.manito.gestures.testsupport.hand
import dev.manito.gestures.testsupport.processAll
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource

/**
 * Scroll con poses quietas (pedido tras la prueba en la tablet del 2026-12-25): índice arriba sube la página, el
 * símbolo de paz la baja, y mientras se sostiene la pose sigue dando pasos. Con las dos manos (RF-17.4).
 */
class PoseScrollTest {
    private val engine = GestureEngine(EngineConfig(requireActivationPose = false))

    private fun scrolls(events: List<GestureEvent>) = events.filterIsInstance<Scroll>()

    @ParameterizedTest
    @EnumSource(Handedness::class)
    fun `el índice arriba sostenido sube la página y sigue mientras se sostiene`(handedness: Handedness) {
        val events = engine.processAll(hand(Pose.POINTING, handedness).at(holdMs = 2_700))

        // A los 0,5 s, 1,6 s y 2,6 s (fotogramas de 66 ms; el primero espera medio segundo por si viene el zoom): un
        // deslizamiento largo por segundo, para que una app de videos pase uno a la vez.
        val scrolls = scrolls(events)
        assertThat(scrolls).hasSize(3)
        assertThat(scrolls).allSatisfy {
            assertThat(it.direction).isEqualTo(Direction.UP)
            assertThat(it.steady).isTrue()
        }
    }

    @ParameterizedTest
    @EnumSource(Handedness::class)
    fun `el símbolo de paz sostenido baja la página`(handedness: Handedness) {
        val scrolls = scrolls(engine.processAll(hand(Pose.VICTORY, handedness).at(holdMs = 1_400)))

        assertThat(scrolls).isNotEmpty()
        assertThat(scrolls.map { it.direction }.distinct()).containsExactly(Direction.DOWN)
    }

    @ParameterizedTest
    @EnumSource(Handedness::class)
    fun `el primer paso llega pronto pero no con un parpadeo de la pose`(handedness: Handedness) {
        assertThat(scrolls(engine.processAll(hand(Pose.POINTING, handedness).at(holdMs = 130)))).isEmpty()
        assertThat(
            scrolls(
                GestureEngine(
                    EngineConfig(requireActivationPose = false),
                ).processAll(hand(Pose.POINTING, handedness).at(holdMs = 600)),
            ),
        ).hasSize(1)
    }

    @ParameterizedTest
    @EnumSource(Handedness::class)
    fun `pasar del índice a la paz cambia el sentido`(handedness: Handedness) {
        val script = hand(Pose.POINTING, handedness).at(holdMs = 700).pose(Pose.VICTORY).hold(700)

        val directions = scrolls(engine.processAll(script)).map { it.direction }

        assertThat(directions.first()).isEqualTo(Direction.UP)
        assertThat(directions.last()).isEqualTo(Direction.DOWN)
        assertThat(directions.dropWhile { it == Direction.UP }).allMatch { it == Direction.DOWN }
    }

    @ParameterizedTest
    @EnumSource(Handedness::class)
    fun `al soltar la pose deja de desplazar`(handedness: Handedness) {
        val script = hand(Pose.POINTING, handedness).at(holdMs = 700)
        val during = scrolls(engine.processAll(script.drain())).size

        val after = scrolls(engine.processAll(script.pose(Pose.FIST).hold(600).drain()))

        assertThat(during).isGreaterThan(0)
        assertThat(after).isEmpty()
    }

    @ParameterizedTest
    @EnumSource(Handedness::class)
    fun `si MediaPipe no da el gesto la pose se deduce de los dedos`(handedness: Handedness) {
        val up = scrolls(engine.processAll(hand(Pose.POINTING, handedness).canned(null).at(holdMs = 700)))
        val down =
            scrolls(
                GestureEngine(EngineConfig(requireActivationPose = false))
                    .processAll(hand(Pose.VICTORY, handedness).canned(null).at(holdMs = 700)),
            )

        assertThat(up.map { it.direction }.distinct()).containsExactly(Direction.UP)
        assertThat(down.map { it.direction }.distinct()).containsExactly(Direction.DOWN)
    }

    @ParameterizedTest
    @EnumSource(Handedness::class)
    fun `un fotograma con otra postura no corta la serie`(handedness: Handedness) {
        val script =
            hand(Pose.POINTING, handedness)
                .at(holdMs = 500)
                .canned(null)
                .pose(Pose.OPEN_PALM)
                .hold(66)
                .pose(Pose.POINTING)
                .hold(1_200)

        val times = scrolls(engine.processAll(script))

        assertThat(times).hasSizeGreaterThanOrEqualTo(2)
    }

    @ParameterizedTest
    @EnumSource(Handedness::class)
    fun `la mano abierta que sube ya no hace scroll con el modo de poses`(handedness: Handedness) {
        val script = hand(Pose.OPEN_PALM, handedness).at(y = 0.7f).moveUp(0.9f, overMs = 300).hold(400)

        assertThat(scrolls(engine.processAll(script))).isEmpty()
    }

    @ParameterizedTest
    @EnumSource(Handedness::class)
    fun `el gesto OK sigue tomando la captura y no desplaza`(handedness: Handedness) {
        val events = engine.processAll(hand(Pose.OK, handedness).at(holdMs = 800))

        assertThat(events).contains(GestureEvent.OkSign)
        assertThat(scrolls(events)).isEmpty()
    }

    @Test
    fun `desarmada la pose no desplaza y queda como bloqueada`() {
        val engine = GestureEngine(EngineConfig())

        val events = engine.processAll(hand(Pose.POINTING, Handedness.RIGHT).at(holdMs = 700))

        assertThat(scrolls(events)).isEmpty()
        val outcome = engine.diagnostics.lastOutcome as GestureOutcome.Blocked
        assertThat((outcome.event as Scroll).direction).isEqualTo(Direction.UP)
    }

    @Test
    fun `armada y sosteniendo la pose no se desarma aunque pasen los 10 s`() {
        val engine = GestureEngine(EngineConfig())
        val script = hand(Pose.OPEN_PALM, Handedness.RIGHT).at(holdMs = 1_100).pose(Pose.POINTING).hold(12_000)

        val events = engine.processAll(script)

        assertThat(events).doesNotContain(GestureEvent.Disarmed)
        assertThat(engine.gateState).isEqualTo(ActivationGate.State.ARMED)
        assertThat(scrolls(events).size).isGreaterThanOrEqualTo(11)
    }

    @Test
    fun `entre un paso y el siguiente pasa el intervalo configurado, no más`() {
        val engine = GestureEngine(EngineConfig(requireActivationPose = false))
        val frames = hand(Pose.POINTING, Handedness.RIGHT).at(holdMs = 5_000).all
        val times = frames.filter { frame -> engine.process(frame).any { it is Scroll } }.map { it.timestampMs }

        val gaps = times.zipWithNext { a, b -> b - a }
        assertThat(gaps).isNotEmpty().allMatch { it in 1_000L..1_070L }
    }
}
