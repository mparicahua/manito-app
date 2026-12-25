package dev.manito.gestures.recognizers

import dev.manito.gestures.EngineConfig
import dev.manito.gestures.GestureEngine
import dev.manito.gestures.GestureEvent
import dev.manito.gestures.GestureEvent.OkSign
import dev.manito.gestures.GestureId
import dev.manito.gestures.GestureOutcome
import dev.manito.gestures.model.Handedness
import dev.manito.gestures.testsupport.Pose
import dev.manito.gestures.testsupport.hand
import dev.manito.gestures.testsupport.processAll
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource

/** Gesto OK sostenido → captura de pantalla (RF-18), con la mano derecha y con la izquierda. */
class OkSignRecognizerTest {
    private val engine = GestureEngine(EngineConfig(requireActivationPose = false))

    @ParameterizedTest
    @EnumSource(Handedness::class)
    fun `el gesto OK sostenido medio segundo pide una captura`(handedness: Handedness) {
        assertThat(engine.processAll(hand(Pose.OK, handedness).at(holdMs = 700))).containsExactly(OkSign)
    }

    @ParameterizedTest
    @EnumSource(Handedness::class)
    fun `un OK muy breve no hace nada`(handedness: Handedness) {
        assertThat(
            engine.processAll(hand(Pose.OK, handedness).at(holdMs = 250).pose(Pose.OPEN_PALM).hold(300)),
        ).isEmpty()
    }

    @ParameterizedTest
    @EnumSource(Handedness::class)
    fun `un OK sostenido 3 s da una sola captura`(handedness: Handedness) {
        assertThat(engine.processAll(hand(Pose.OK, handedness).at(holdMs = 3_000))).containsExactly(OkSign)
    }

    @ParameterizedTest
    @EnumSource(Handedness::class)
    fun `soltar y repetir el OK después del enfriamiento da otra captura`(handedness: Handedness) {
        val script =
            hand(Pose.OK, handedness)
                .at(holdMs = 700)
                .pose(Pose.OPEN_PALM)
                .hold(1_200)
                .pose(Pose.OK)
                .hold(800)

        assertThat(engine.processAll(script)).containsExactly(OkSign, OkSign)
    }

    @ParameterizedTest
    @EnumSource(Handedness::class)
    fun `el OK con MediaPipe diciendo mano abierta igual cuenta`(handedness: Handedness) {
        val script =
            hand(
                Pose.OK,
                handedness,
            ).canned(dev.manito.gestures.model.CannedGestureType.OPEN_PALM, 0.9f).at(holdMs = 700)

        assertThat(engine.processAll(script)).containsExactly(OkSign)
    }

    @ParameterizedTest
    @EnumSource(Handedness::class)
    fun `el OK no pausa ni arma, y el puño no es OK`(handedness: Handedness) {
        assertThat(
            GestureEngine(EngineConfig()).processAll(hand(Pose.OK, handedness).at(holdMs = 2_000)).filterNot {
                it ==
                    OkSign
            },
        ).isEmpty()
        assertThat(
            engine.processAll(hand(Pose.FIST, handedness).at(holdMs = 1_200)),
        ).containsExactly(GestureEvent.TogglePause)
    }

    @ParameterizedTest
    @EnumSource(Handedness::class)
    fun `desarmado el OK queda bloqueado`(handedness: Handedness) {
        val engine = GestureEngine(EngineConfig())

        assertThat(engine.processAll(hand(Pose.OK, handedness).at(holdMs = 700))).isEmpty()
        assertThat((engine.diagnostics.lastOutcome as GestureOutcome.Blocked).event).isEqualTo(OkSign)
    }

    @ParameterizedTest
    @EnumSource(Handedness::class)
    fun `con la captura desactivada el OK no hace nada`(handedness: Handedness) {
        val engine =
            GestureEngine(
                EngineConfig(requireActivationPose = false, enabledGestures = setOf(GestureId.SCROLL, GestureId.PAUSE)),
            )

        assertThat(engine.processAll(hand(Pose.OK, handedness).at(holdMs = 700))).isEmpty()
    }
}
