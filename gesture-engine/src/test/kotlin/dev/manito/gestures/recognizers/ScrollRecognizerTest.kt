package dev.manito.gestures.recognizers

import dev.manito.gestures.Direction
import dev.manito.gestures.EngineConfig
import dev.manito.gestures.GestureEngine
import dev.manito.gestures.GestureEvent.Scroll
import dev.manito.gestures.ScrollMode
import dev.manito.gestures.Sensitivity
import dev.manito.gestures.model.Handedness
import dev.manito.gestures.testsupport.Pose
import dev.manito.gestures.testsupport.hand
import dev.manito.gestures.testsupport.processAll
import dev.manito.gestures.testsupport.sizes
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource

/**
 * Pruebas del scroll arriba/abajo (RF-4, T1.3). Cada una se corre con la mano derecha y con la izquierda
 * y debe dar el mismo resultado (RF-17.4, T1.5).
 */
class ScrollRecognizerTest {
    private val engine = GestureEngine(EngineConfig(scrollMode = ScrollMode.SWIPE, requireActivationPose = false))

    @ParameterizedTest
    @EnumSource(Handedness::class)
    fun `mano abierta que sube 0,7 tamaños de mano en 250 ms produce un scroll hacia arriba`(handedness: Handedness) {
        val events = engine.processAll(hand(Pose.OPEN_PALM, handedness).at(y = 0.6f).moveUp(0.7f, overMs = 250))

        assertThat(events).hasSize(1)
        assertThat((events.single() as Scroll).direction).isEqualTo(Direction.UP)
    }

    @ParameterizedTest
    @EnumSource(Handedness::class)
    fun `mano abierta que baja 0,7 tamaños de mano produce un scroll hacia abajo`(handedness: Handedness) {
        val events = engine.processAll(hand(Pose.OPEN_PALM, handedness).at(y = 0.4f).moveUp(-0.7f, overMs = 250))

        assertThat(events).hasSize(1)
        assertThat((events.single() as Scroll).direction).isEqualTo(Direction.DOWN)
    }

    @ParameterizedTest
    @EnumSource(Handedness::class)
    fun `un movimiento de 0,3 tamaños de mano no hace nada`(handedness: Handedness) {
        val events =
            engine.processAll(
                hand(Pose.OPEN_PALM, handedness).at(y = 0.6f).moveUp(0.3f, overMs = 150).hold(500),
            )

        assertThat(events).isEmpty()
    }

    @ParameterizedTest
    @EnumSource(Handedness::class)
    fun `un movimiento en diagonal a 45 grados no hace nada`(handedness: Handedness) {
        val script =
            hand(Pose.OPEN_PALM, handedness)
                .at(x = 0.4f, y = 0.6f)
                .moveTo(x = 0.4f + sizes(0.8f), y = 0.6f - sizes(0.8f), overMs = 250)
                .hold(500)

        assertThat(engine.processAll(script)).isEmpty()
    }

    @ParameterizedTest
    @EnumSource(Handedness::class)
    fun `un movimiento a 20 grados de la vertical sí es scroll`(handedness: Handedness) {
        val script =
            hand(Pose.OPEN_PALM, handedness)
                .at(x = 0.4f, y = 0.6f)
                .moveTo(x = 0.4f + sizes(0.29f), y = 0.6f - sizes(0.8f), overMs = 250)

        val events = engine.processAll(script)

        assertThat(events).hasSize(1)
        assertThat((events.single() as Scroll).direction).isEqualTo(Direction.UP)
    }

    @ParameterizedTest
    @EnumSource(Handedness::class)
    fun `la mano cerrada que sube no hace nada`(handedness: Handedness) {
        val events = engine.processAll(hand(Pose.FIST, handedness).at(y = 0.6f).moveUp(0.8f, overMs = 250).hold(500))

        assertThat(events).isEmpty()
    }

    @ParameterizedTest
    @EnumSource(Handedness::class)
    fun `dos movimientos seguidos dentro del enfriamiento dan un solo scroll`(handedness: Handedness) {
        val script =
            hand(Pose.OPEN_PALM, handedness)
                .at(y = 0.7f)
                .moveUp(0.7f, overMs = 250)
                .moveUp(0.7f, overMs = 250)
                .hold(500)

        assertThat(engine.processAll(script)).hasSize(1)
    }

    @ParameterizedTest
    @EnumSource(Handedness::class)
    fun `la mano que vuelve a su posición después del scroll no hace un scroll contrario`(handedness: Handedness) {
        val script =
            hand(Pose.OPEN_PALM, handedness)
                .at(y = 0.6f)
                .moveUp(0.7f, overMs = 250)
                .moveUp(-0.7f, overMs = 250)
                .hold(800)

        val events = engine.processAll(script)

        assertThat(events).hasSize(1)
        assertThat((events.single() as Scroll).direction).isEqualTo(Direction.UP)
    }

    @ParameterizedTest
    @EnumSource(Handedness::class)
    fun `la mano que se queda arriba más que el enfriamiento y luego vuelve tampoco hace un scroll contrario`(
        handedness: Handedness,
    ) {
        val script =
            hand(Pose.OPEN_PALM, handedness)
                .at(y = 0.6f)
                .moveUp(0.7f, overMs = 250)
                .hold(800)
                .moveUp(-0.7f, overMs = 250)
                .hold(300)

        val events = engine.processAll(script)

        assertThat(events.map { (it as Scroll).direction }).containsExactly(Direction.UP)
    }

    @ParameterizedTest
    @EnumSource(Handedness::class)
    fun `la mano que se va a mitad del gesto no hace nada y el reconocedor vuelve a inactivo`(handedness: Handedness) {
        val script =
            hand(Pose.OPEN_PALM, handedness)
                .at(y = 0.6f)
                .moveUp(0.4f, overMs = 130)
                .gone(300)

        val events = engine.processAll(script)

        assertThat(events).isEmpty()
        assertThat(engine.scrollState).isEqualTo(ScrollRecognizer.State.IDLE)
    }

    @ParameterizedTest
    @EnumSource(Handedness::class)
    fun `la mano que se va y vuelve más arriba no hace scroll`(handedness: Handedness) {
        val script =
            hand(Pose.OPEN_PALM, handedness)
                .at(y = 0.6f)
                .moveUp(0.4f, overMs = 130)
                .gone(300)
                .at(y = 0.6f - sizes(0.8f), holdMs = 500)

        assertThat(engine.processAll(script)).isEmpty()
    }

    @ParameterizedTest
    @EnumSource(Handedness::class)
    fun `tras volver a la zona neutra y pasar el enfriamiento se puede hacer otro scroll`(handedness: Handedness) {
        val script =
            hand(Pose.OPEN_PALM, handedness)
                .at(y = 0.6f)
                .moveUp(0.7f, overMs = 250)
                .moveUp(-0.7f, overMs = 400)
                .hold(300)
                .moveUp(0.7f, overMs = 250)

        val events = engine.processAll(script)

        assertThat(events.map { (it as Scroll).direction }).containsExactly(Direction.UP, Direction.UP)
    }

    @ParameterizedTest
    @EnumSource(Handedness::class)
    fun `un movimiento lento que se acumula no hace scroll`(handedness: Handedness) {
        val events =
            engine.processAll(
                hand(Pose.OPEN_PALM, handedness).at(y = 0.7f).moveUp(1.2f, overMs = 3000).hold(300),
            )

        assertThat(events).isEmpty()
    }

    @ParameterizedTest
    @EnumSource(Handedness::class)
    fun `la mano que aparece ya moviéndose no hace scroll antes de confirmar la postura`(handedness: Handedness) {
        val events =
            engine.processAll(
                hand(Pose.OPEN_PALM, handedness).at(y = 0.6f, holdMs = 0).moveUp(0.7f, overMs = 250),
            )

        assertThat(events).isEmpty()
    }

    @ParameterizedTest
    @EnumSource(Handedness::class)
    fun `un movimiento más rápido da un scroll de más magnitud`(handedness: Handedness) {
        val slow =
            GestureEngine(
                EngineConfig(scrollMode = ScrollMode.SWIPE, requireActivationPose = false),
            ).processAll(hand(Pose.OPEN_PALM, handedness).at(y = 0.6f).moveUp(0.8f, overMs = 400))
        val fast =
            GestureEngine(
                EngineConfig(scrollMode = ScrollMode.SWIPE, requireActivationPose = false),
            ).processAll(hand(Pose.OPEN_PALM, handedness).at(y = 0.6f).moveUp(0.8f, overMs = 130))

        assertThat((fast.single() as Scroll).magnitude).isGreaterThan((slow.single() as Scroll).magnitude)
    }

    @ParameterizedTest
    @EnumSource(Handedness::class)
    fun `con sensibilidad alta basta medio tamaño de mano y con la media no`(handedness: Handedness) {
        val script = hand(Pose.OPEN_PALM, handedness).at(y = 0.6f).moveUp(0.5f, overMs = 200)

        assertThat(
            GestureEngine(
                EngineConfig
                    .forSensitivity(
                        Sensitivity.HIGH,
                    ).copy(scrollMode = ScrollMode.SWIPE)
                    .copy(requireActivationPose = false),
            ).processAll(script),
        ).hasSize(1)
        assertThat(
            GestureEngine(
                EngineConfig
                    .forSensitivity(
                        Sensitivity.MEDIUM,
                    ).copy(scrollMode = ScrollMode.SWIPE)
                    .copy(requireActivationPose = false),
            ).processAll(script),
        ).isEmpty()
    }

    @ParameterizedTest
    @EnumSource(Handedness::class)
    fun `con sensibilidad baja 0,7 tamaños de mano no alcanzan`(handedness: Handedness) {
        val script = hand(Pose.OPEN_PALM, handedness).at(y = 0.6f).moveUp(0.7f, overMs = 250)

        assertThat(
            GestureEngine(
                EngineConfig
                    .forSensitivity(
                        Sensitivity.LOW,
                    ).copy(scrollMode = ScrollMode.SWIPE)
                    .copy(requireActivationPose = false),
            ).processAll(script),
        ).isEmpty()
    }
}
