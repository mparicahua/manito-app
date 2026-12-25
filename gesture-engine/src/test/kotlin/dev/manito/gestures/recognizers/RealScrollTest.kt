package dev.manito.gestures.recognizers

import dev.manito.gestures.Direction
import dev.manito.gestures.EngineConfig
import dev.manito.gestures.GestureEngine
import dev.manito.gestures.GestureEvent
import dev.manito.gestures.GestureEvent.Scroll
import dev.manito.gestures.ScrollMode
import dev.manito.gestures.model.Handedness
import dev.manito.gestures.testsupport.Pose
import dev.manito.gestures.testsupport.hand
import dev.manito.gestures.testsupport.processAll
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource

/**
 * Scroll con movimientos como los de una mano real (prueba en la tablet del 2026-12-24: "los gestos no los entiende
 * a veces"): la mano arranca despacio y frena al final, se inclina un poco, MediaPipe duda de la postura a mitad del
 * movimiento y la mano no siempre vuelve justo al punto de partida. Con las dos manos (RF-17.4).
 */
class RealScrollTest {
    private val engine = GestureEngine(EngineConfig(scrollMode = ScrollMode.SWIPE, requireActivationPose = false))

    private fun directions(events: List<GestureEvent>) = events.map { (it as Scroll).direction }

    @ParameterizedTest
    @EnumSource(Handedness::class)
    fun `un movimiento que acelera y frena de 0,8 tamaños de mano en 700 ms es scroll`(handedness: Handedness) {
        val script = hand(Pose.OPEN_PALM, handedness).at(y = 0.7f).swipeUp(0.8f, overMs = 700).hold(400)

        assertThat(directions(engine.processAll(script))).containsExactly(Direction.UP)
    }

    @ParameterizedTest
    @EnumSource(Handedness::class)
    fun `un movimiento hacia abajo que acelera y frena de 0,7 tamaños de mano en 500 ms es scroll`(
        handedness: Handedness,
    ) {
        val script = hand(Pose.OPEN_PALM, handedness).at(y = 0.4f).swipeUp(-0.7f, overMs = 500).hold(400)

        assertThat(directions(engine.processAll(script))).containsExactly(Direction.DOWN)
    }

    @ParameterizedTest
    @EnumSource(Handedness::class)
    fun `un movimiento largo y tranquilo de 1 tamaño de mano en 1,5 s también es scroll`(handedness: Handedness) {
        val script = hand(Pose.OPEN_PALM, handedness).at(y = 0.7f).swipeUp(1.0f, overMs = 1_500).hold(400)

        assertThat(directions(engine.processAll(script))).containsExactly(Direction.UP)
    }

    @ParameterizedTest
    @EnumSource(Handedness::class)
    fun `un movimiento inclinado 33 grados sí es scroll`(handedness: Handedness) {
        val script = hand(Pose.OPEN_PALM, handedness).at(y = 0.7f).swipeUp(0.9f, overMs = 400, degrees = 33f).hold(400)

        assertThat(directions(engine.processAll(script))).containsExactly(Direction.UP)
    }

    @ParameterizedTest
    @EnumSource(Handedness::class)
    fun `uno inclinado 45 grados sigue sin ser scroll`(handedness: Handedness) {
        val script = hand(Pose.OPEN_PALM, handedness).at(y = 0.7f).swipeUp(0.9f, overMs = 400, degrees = 45f).hold(400)

        assertThat(engine.processAll(script)).isEmpty()
    }

    @ParameterizedTest
    @EnumSource(Handedness::class)
    fun `si MediaPipe no sabe qué postura es a mitad del movimiento el scroll sigue`(handedness: Handedness) {
        val script =
            hand(Pose.OPEN_PALM, handedness)
                .at(y = 0.7f)
                .moveUp(0.25f, overMs = 130)
                .pose(Pose.MIXED)
                .moveUp(0.25f, overMs = 200)
                .moveUp(0.25f, overMs = 200)
                .pose(Pose.OPEN_PALM)
                .moveUp(0.15f, overMs = 70)
                .hold(300)

        assertThat(directions(engine.processAll(script))).containsExactly(Direction.UP)
    }

    @ParameterizedTest
    @EnumSource(Handedness::class)
    fun `la mano que vuelve y se pasa de su punto de partida no hace un scroll contrario`(handedness: Handedness) {
        val script =
            hand(Pose.OPEN_PALM, handedness)
                .at(y = 0.6f)
                .moveUp(0.7f, overMs = 250)
                .hold(300)
                .moveUp(-1.6f, overMs = 400)
                .hold(600)

        assertThat(directions(engine.processAll(script))).containsExactly(Direction.UP)
    }

    @ParameterizedTest
    @EnumSource(Handedness::class)
    fun `la mano que se queda quieta lejos de su punto de partida 1,5 s puede volver a hacer scroll`(
        handedness: Handedness,
    ) {
        val script =
            hand(Pose.OPEN_PALM, handedness)
                .at(y = 0.6f)
                .moveUp(0.8f, overMs = 250)
                .moveUp(-0.3f, overMs = 900)
                .hold(1_600)
                .moveUp(0.7f, overMs = 250)
                .hold(300)

        assertThat(directions(engine.processAll(script))).containsExactly(Direction.UP, Direction.UP)
    }
}
