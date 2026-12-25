package dev.manito.gestures.recognizers

import dev.manito.gestures.ActivationGate
import dev.manito.gestures.EngineConfig
import dev.manito.gestures.GestureEngine
import dev.manito.gestures.GestureEvent
import dev.manito.gestures.GestureEvent.CursorClick
import dev.manito.gestures.GestureEvent.CursorMoved
import dev.manito.gestures.GestureOutcome
import dev.manito.gestures.model.HandFrame
import dev.manito.gestures.model.HandLandmark
import dev.manito.gestures.model.Handedness
import dev.manito.gestures.testsupport.Pose
import dev.manito.gestures.testsupport.hand
import dev.manito.gestures.testsupport.processAll
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.within
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource
import kotlin.math.sqrt

/**
 * Cursor y clic (RF-7, adelantado el 2026-12-25): la pose "te quiero" muestra el cursor, que sigue la punta del índice;
 * pegar el pulgar al costado de la mano y soltarlo hace clic donde apunta. Con las dos manos (RF-17.4).
 */
class CursorTest {
    private val engine = GestureEngine(EngineConfig(requireActivationPose = false))

    private fun moves(events: List<GestureEvent>) = events.filterIsInstance<CursorMoved>()

    private fun clicks(events: List<GestureEvent>) = events.filterIsInstance<CursorClick>()

    private fun HandFrame.indexTip() = hands.single().landmarks[HandLandmark.INDEX_TIP]

    @ParameterizedTest
    @EnumSource(Handedness::class)
    fun `con la pose te quiero aparece el cursor en la punta del índice`(handedness: Handedness) {
        val script = hand(Pose.I_LOVE_YOU, handedness).at(x = 0.4f, y = 0.6f, holdMs = 1_000)

        val moves = moves(engine.processAll(script))

        assertThat(moves).isNotEmpty()
        val tip = script.all.last().indexTip()
        assertThat(moves.last().x).isCloseTo(tip.x, within(0.01f))
        assertThat(moves.last().y).isCloseTo(tip.y, within(0.01f))
        assertThat(moves.last().pressed).isFalse()
    }

    @ParameterizedTest
    @EnumSource(Handedness::class)
    fun `el cursor sigue a la mano`(handedness: Handedness) {
        val script =
            hand(
                Pose.I_LOVE_YOU,
                handedness,
            ).at(x = 0.3f, y = 0.6f, holdMs = 400).moveTo(x = 0.6f, overMs = 600).hold(800)

        val moves = moves(engine.processAll(script))

        assertThat(moves.last().x).isCloseTo(
            script.all
                .last()
                .indexTip()
                .x,
            within(0.01f),
        )
        assertThat(moves.first().x).isLessThan(moves.last().x)
    }

    @ParameterizedTest
    @EnumSource(Handedness::class)
    fun `pegar el pulgar y soltarlo hace clic donde estaba el cursor al pegarlo`(handedness: Handedness) {
        val script =
            hand(Pose.I_LOVE_YOU, handedness)
                .at(x = 0.4f, y = 0.5f, holdMs = 800)
                .pose(Pose.I_LOVE_YOU_PRESSED)
                .hold(250)
                .pose(Pose.I_LOVE_YOU)
                .hold(300)
        val events = engine.processAll(script)

        val click = clicks(events).single()
        val frozen = moves(events).first { it.pressed }
        assertThat(click.x).isEqualTo(frozen.x)
        assertThat(click.y).isEqualTo(frozen.y)
        val lastFree = moves(events).last { !it.pressed && events.indexOf(it) < events.indexOf(frozen) }
        assertThat(frozen.x).isCloseTo(lastFree.x, within(0.01f))
    }

    @ParameterizedTest
    @EnumSource(Handedness::class)
    fun `con el pulgar pegado el cursor queda quieto aunque la mano se mueva un poco`(handedness: Handedness) {
        val script =
            hand(Pose.I_LOVE_YOU, handedness)
                .at(x = 0.4f, y = 0.5f, holdMs = 800)
                .pose(Pose.I_LOVE_YOU_PRESSED)
                .moveTo(x = 0.43f, y = 0.52f, overMs = 250)
        val pressed = moves(engine.processAll(script)).filter { it.pressed }

        assertThat(pressed).isNotEmpty()
        assertThat(pressed.map { it.x }.distinct()).hasSize(1)
    }

    @ParameterizedTest
    @EnumSource(Handedness::class)
    fun `el pulgar pegado mucho rato no hace clic`(handedness: Handedness) {
        val script =
            hand(Pose.I_LOVE_YOU, handedness)
                .at(holdMs = 800)
                .pose(Pose.I_LOVE_YOU_PRESSED)
                .hold(1_200)
                .pose(Pose.I_LOVE_YOU)
                .hold(300)

        assertThat(clicks(engine.processAll(script))).isEmpty()
    }

    @ParameterizedTest
    @EnumSource(Handedness::class)
    fun `al dejar la pose el cursor desaparece una sola vez`(handedness: Handedness) {
        val script = hand(Pose.I_LOVE_YOU, handedness).at(holdMs = 800).pose(Pose.FIST).hold(1_000)

        val events = engine.processAll(script)

        assertThat(events.count { it == GestureEvent.CursorHidden }).isEqualTo(1)
        assertThat(
            events.last { it is CursorMoved || it == GestureEvent.CursorHidden },
        ).isEqualTo(GestureEvent.CursorHidden)
    }

    @ParameterizedTest
    @EnumSource(Handedness::class)
    fun `si la mano sale del cuadro el cursor desaparece`(handedness: Handedness) {
        val script = hand(Pose.I_LOVE_YOU, handedness).at(holdMs = 800).gone(500)

        assertThat(engine.processAll(script)).contains(GestureEvent.CursorHidden)
    }

    @ParameterizedTest
    @EnumSource(Handedness::class)
    fun `sin el gesto de MediaPipe la pose se deduce de los dedos`(handedness: Handedness) {
        val script = hand(Pose.I_LOVE_YOU, handedness).canned(null).at(holdMs = 800)

        assertThat(moves(engine.processAll(script))).isNotEmpty()
    }

    @ParameterizedTest
    @EnumSource(Handedness::class)
    fun `el índice solo, la paz y el OK no muestran el cursor`(handedness: Handedness) {
        for (pose in listOf(Pose.POINTING, Pose.VICTORY, Pose.OK, Pose.OPEN_PALM)) {
            val events =
                GestureEngine(
                    EngineConfig(requireActivationPose = false),
                ).processAll(hand(pose, handedness).at(holdMs = 1_000))
            assertThat(moves(events)).describedAs(pose.name).isEmpty()
        }
    }

    @Test
    fun `el temblor pequeño de la mano casi no mueve el cursor`() {
        val script = hand(Pose.I_LOVE_YOU, Handedness.RIGHT).at(x = 0.5f, y = 0.5f, holdMs = 600)
        repeat(30) { i -> script.moveTo(x = 0.5f + if (i % 2 == 0) 0.004f else -0.004f, overMs = 66) }
        val events = engine.processAll(script)

        val tail = moves(events).takeLast(20).map { it.x }
        val mean = tail.average()
        val spread = sqrt(tail.map { (it - mean) * (it - mean) }.average())
        assertThat(spread).isLessThan(0.002)
    }

    @Test
    fun `desarmada el cursor no aparece y el clic queda como bloqueado`() {
        val engine = GestureEngine(EngineConfig())
        val script =
            hand(Pose.I_LOVE_YOU, Handedness.RIGHT)
                .at(holdMs = 800)
                .pose(Pose.I_LOVE_YOU_PRESSED)
                .hold(250)
                .pose(Pose.I_LOVE_YOU)
                .hold(300)

        val events = engine.processAll(script)

        assertThat(moves(events)).isEmpty()
        assertThat(clicks(events)).isEmpty()
        assertThat(
            (engine.diagnostics.lastOutcome as GestureOutcome.Blocked).event,
        ).isInstanceOf(CursorClick::class.java)
    }

    @Test
    fun `mover el cursor no llena el diagnóstico, pero el clic sí queda`() {
        val script =
            hand(Pose.I_LOVE_YOU, Handedness.RIGHT)
                .at(holdMs = 800)
                .pose(Pose.I_LOVE_YOU_PRESSED)
                .hold(250)
                .pose(Pose.I_LOVE_YOU)
                .hold(300)

        engine.processAll(script.all.take(10))
        assertThat(engine.diagnostics.lastOutcome).isNull()

        engine.processAll(script.all.drop(10))
        assertThat(
            (engine.diagnostics.lastOutcome as GestureOutcome.Accepted).event,
        ).isInstanceOf(CursorClick::class.java)
    }

    @Test
    fun `armada, mover el cursor la mantiene armada más de 10 s`() {
        val engine = GestureEngine(EngineConfig())
        val script = hand(Pose.OPEN_PALM, Handedness.RIGHT).at(holdMs = 1_100).pose(Pose.I_LOVE_YOU).hold(12_000)

        val events = engine.processAll(script)

        assertThat(events).doesNotContain(GestureEvent.Disarmed)
        assertThat(engine.gateState).isEqualTo(ActivationGate.State.ARMED)
    }
}
