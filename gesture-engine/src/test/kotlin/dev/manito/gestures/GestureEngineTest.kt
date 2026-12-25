package dev.manito.gestures

import dev.manito.gestures.GestureEvent.Armed
import dev.manito.gestures.GestureEvent.Scroll
import dev.manito.gestures.GestureEvent.TogglePause
import dev.manito.gestures.testsupport.Pose
import dev.manito.gestures.testsupport.feed
import dev.manito.gestures.testsupport.hand
import dev.manito.gestures.testsupport.processAll
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** Pruebas del árbitro y de la configuración del motor (T1.7). */
class GestureEngineTest {
    @Test
    fun `entre pausa y scroll en el mismo fotograma gana la pausa`() {
        val scroll = Scroll(Direction.UP, 2f)

        assertThat(GestureArbiter.choose(listOf(scroll, TogglePause))).isEqualTo(TogglePause)
        assertThat(GestureArbiter.choose(listOf(TogglePause, scroll))).isEqualTo(TogglePause)
    }

    @Test
    fun `con un solo candidato gana ese y sin candidatos no hay gesto`() {
        val scroll = Scroll(Direction.DOWN, 1f)

        assertThat(GestureArbiter.choose(listOf(scroll))).isEqualTo(scroll)
        assertThat(GestureArbiter.choose(emptyList())).isNull()
    }

    @Test
    fun `con el scroll desactivado la mano abierta no hace scroll`() {
        val engine =
            GestureEngine(
                EngineConfig(
                    scrollMode = ScrollMode.SWIPE,
                    requireActivationPose = false,
                    enabledGestures = setOf(GestureId.PAUSE),
                ),
            )

        assertThat(engine.processAll(hand(Pose.OPEN_PALM).at(y = 0.6f).moveUp(0.8f, overMs = 250))).isEmpty()
    }

    @Test
    fun `con la pausa desactivada el puño no pausa`() {
        val engine =
            GestureEngine(
                EngineConfig(
                    scrollMode = ScrollMode.SWIPE,
                    requireActivationPose = false,
                    enabledGestures = setOf(GestureId.SCROLL),
                ),
            )

        assertThat(engine.processAll(hand(Pose.FIST).at(holdMs = 1_500))).isEmpty()
    }

    @Test
    fun `en pausa solo pasa el puño que reanuda`() {
        val engine = GestureEngine(EngineConfig(scrollMode = ScrollMode.SWIPE, requireActivationPose = false))
        val script =
            hand(Pose.FIST)
                .at(y = 0.6f, holdMs = 1_100)
                .pose(Pose.OPEN_PALM)
                .hold(300)
                .moveUp(0.8f, overMs = 250)
                .hold(500)
                .pose(Pose.FIST)
                .hold(1_200)

        assertThat(engine.processAll(script)).containsExactly(TogglePause, TogglePause)
    }

    @Test
    fun `cambiar la configuración en caliente aplica el umbral nuevo sin perder el armado`() {
        val engine = GestureEngine(EngineConfig(scrollMode = ScrollMode.SWIPE))
        val script = hand(Pose.OPEN_PALM).at(y = 0.6f, holdMs = 1_100)
        assertThat(engine.feed(script)).containsExactly(Armed)

        engine.updateConfig(EngineConfig.forSensitivity(Sensitivity.HIGH).copy(scrollMode = ScrollMode.SWIPE))

        val events = engine.feed(script.moveUp(0.5f, overMs = 200))
        assertThat(events).hasSize(1)
        assertThat((events.single() as Scroll).direction).isEqualTo(Direction.UP)
        assertThat(engine.gateState).isEqualTo(ActivationGate.State.ARMED)
    }

    @Test
    fun `apagar la pose de activación en caliente deja los gestos armados`() {
        val engine = GestureEngine(EngineConfig(scrollMode = ScrollMode.SWIPE))
        val script = hand(Pose.OPEN_PALM).at(y = 0.6f, holdMs = 300)
        assertThat(engine.feed(script)).isEmpty()

        engine.updateConfig(EngineConfig(scrollMode = ScrollMode.SWIPE, requireActivationPose = false))

        assertThat(engine.feed(script.moveUp(0.8f, overMs = 250))).hasSize(1)
    }

    @Test
    fun `con la misma secuencia de fotogramas siempre da los mismos eventos`() {
        val frames =
            hand(Pose.OPEN_PALM)
                .at(y = 0.6f, holdMs = 1_100)
                .moveUp(0.8f, overMs = 250)
                .hold(500)
                .pose(Pose.FIST)
                .hold(1_200)
                .all

        val config = EngineConfig(scrollMode = ScrollMode.SWIPE)
        assertThat(GestureEngine(config).processAll(frames)).isEqualTo(GestureEngine(config).processAll(frames))
        assertThat(GestureEngine(config).processAll(frames)).hasSize(3)
    }
}
