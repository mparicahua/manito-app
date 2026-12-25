package dev.manito.gestures.recognizers

import dev.manito.gestures.EngineConfig
import dev.manito.gestures.GestureEngine
import dev.manito.gestures.GestureEvent.TogglePause
import dev.manito.gestures.model.Handedness
import dev.manito.gestures.testsupport.Pose
import dev.manito.gestures.testsupport.hand
import dev.manito.gestures.testsupport.processAll
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource

/** Pruebas del puño que pausa y reanuda (RF-5, T1.4), con la mano derecha y con la izquierda (T1.5). */
class FistHoldRecognizerTest {
    private val engine = GestureEngine(EngineConfig(requireActivationPose = false))

    @ParameterizedTest
    @EnumSource(Handedness::class)
    fun `puño sostenido 1 s alterna la pausa`(handedness: Handedness) {
        assertThat(engine.processAll(hand(Pose.FIST, handedness).at(holdMs = 1_100))).containsExactly(TogglePause)
    }

    @ParameterizedTest
    @EnumSource(Handedness::class)
    fun `puño de medio segundo no hace nada`(handedness: Handedness) {
        assertThat(
            engine.processAll(hand(Pose.FIST, handedness).at(holdMs = 500).pose(Pose.OPEN_PALM).hold(500)),
        ).isEmpty()
    }

    @ParameterizedTest
    @EnumSource(Handedness::class)
    fun `puño sostenido 3 s da un solo evento`(handedness: Handedness) {
        assertThat(engine.processAll(hand(Pose.FIST, handedness).at(holdMs = 3_000))).containsExactly(TogglePause)
    }

    @ParameterizedTest
    @EnumSource(Handedness::class)
    fun `soltar y volver a cerrar el puño alterna otra vez`(handedness: Handedness) {
        val script =
            hand(Pose.FIST, handedness)
                .at(holdMs = 1_200)
                .pose(Pose.OPEN_PALM)
                .hold(500)
                .pose(Pose.FIST)
                .hold(1_200)

        assertThat(engine.processAll(script)).containsExactly(TogglePause, TogglePause)
    }

    @ParameterizedTest
    @EnumSource(Handedness::class)
    fun `un segundo puño dentro del enfriamiento no alterna`(handedness: Handedness) {
        val script =
            hand(Pose.FIST, handedness)
                .at(holdMs = 1_000)
                .pose(Pose.OPEN_PALM)
                .hold(100)
                .pose(Pose.FIST)
                .hold(300)

        assertThat(engine.processAll(script)).containsExactly(TogglePause)
    }

    @ParameterizedTest
    @EnumSource(Handedness::class)
    fun `si la mano se va el conteo del puño vuelve a empezar`(handedness: Handedness) {
        val script =
            hand(Pose.FIST, handedness)
                .at(holdMs = 600)
                .gone(200)
                .at(holdMs = 600)

        assertThat(engine.processAll(script)).isEmpty()
    }
}
