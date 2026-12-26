package dev.manito.gestures.recognizers

import dev.manito.gestures.EngineConfig
import dev.manito.gestures.GestureEngine
import dev.manito.gestures.GestureEvent
import dev.manito.gestures.GestureEvent.Zoom
import dev.manito.gestures.GestureId
import dev.manito.gestures.HandPreference
import dev.manito.gestures.ZoomDirection
import dev.manito.gestures.model.Handedness
import dev.manito.gestures.testsupport.Pose
import dev.manito.gestures.testsupport.hand
import dev.manito.gestures.testsupport.processAll
import dev.manito.gestures.testsupport.together
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/**
 * Zoom con las dos manos (RF-8, aprobado por Mharco el 2026-12-25): los dos índices arriba; separarlos acerca y
 * juntarlos aleja, un paso cada vez que la distancia entre las puntas cambia [EngineConfig.zoomStepRatio] veces.
 */
class ZoomTest {
    private val engine = GestureEngine(EngineConfig(requireActivationPose = false))

    private fun zooms(events: List<GestureEvent>) = events.filterIsInstance<Zoom>().map { it.direction }

    private fun right(x: Float) = hand(Pose.POINTING, Handedness.RIGHT).at(x = x, holdMs = 500)

    private fun left(x: Float) = hand(Pose.POINTING, Handedness.LEFT).at(x = x, holdMs = 500)

    @Test
    fun `separar los dos índices acerca`() {
        val r = right(0.62f).moveTo(x = 0.8f, overMs = 600).hold(200)
        val l = left(0.38f).moveTo(x = 0.2f, overMs = 600).hold(200)

        val directions = zooms(engine.processAll(together(r, l)))

        assertThat(directions).isNotEmpty()
        assertThat(directions.distinct()).containsExactly(ZoomDirection.IN)
    }

    @Test
    fun `juntar los dos índices aleja`() {
        val r = right(0.8f).moveTo(x = 0.62f, overMs = 600).hold(200)
        val l = left(0.2f).moveTo(x = 0.38f, overMs = 600).hold(200)

        val directions = zooms(engine.processAll(together(r, l)))

        assertThat(directions).isNotEmpty()
        assertThat(directions.distinct()).containsExactly(ZoomDirection.OUT)
    }

    @Test
    fun `con las dos manos quietas no hay zoom ni scroll`() {
        val events = engine.processAll(together(right(0.65f).hold(1_500), left(0.35f).hold(1_500)))

        assertThat(zooms(events)).isEmpty()
        assertThat(events.filterIsInstance<GestureEvent.Scroll>()).isEmpty()
    }

    @Test
    fun `mover los índices mucho da más pasos que moverlos poco`() {
        val little =
            zooms(
                GestureEngine(EngineConfig(requireActivationPose = false)).processAll(
                    together(right(0.7f).moveTo(x = 0.75f, overMs = 400), left(0.3f).moveTo(x = 0.25f, overMs = 400)),
                ),
            )
        val much =
            zooms(
                engine.processAll(
                    together(right(0.7f).moveTo(x = 0.9f, overMs = 400), left(0.3f).moveTo(x = 0.1f, overMs = 400)),
                ),
            )

        assertThat(much.size).isGreaterThan(little.size)
    }

    @Test
    fun `un solo índice sigue siendo el scroll hacia arriba`() {
        val events = engine.processAll(hand(Pose.POINTING).at(holdMs = 1_400).moveTo(x = 0.7f, overMs = 400))

        assertThat(zooms(events)).isEmpty()
        assertThat(events.filterIsInstance<GestureEvent.Scroll>()).isNotEmpty()
    }

    @Test
    fun `dos manos abiertas no hacen zoom`() {
        val r = hand(Pose.OPEN_PALM, Handedness.RIGHT).at(x = 0.62f, holdMs = 500).moveTo(x = 0.85f, overMs = 500)
        val l = hand(Pose.OPEN_PALM, Handedness.LEFT).at(x = 0.38f, holdMs = 500).moveTo(x = 0.15f, overMs = 500)

        assertThat(zooms(engine.processAll(together(r, l)))).isEmpty()
    }

    @Test
    fun `desarmado no hace zoom`() {
        val gated = GestureEngine(EngineConfig())
        val r = right(0.62f).moveTo(x = 0.85f, overMs = 600)
        val l = left(0.38f).moveTo(x = 0.15f, overMs = 600)

        assertThat(zooms(gated.processAll(together(r, l)))).isEmpty()
    }

    @Test
    fun `con el zoom desactivado no emite nada`() {
        val off =
            GestureEngine(
                EngineConfig(requireActivationPose = false, enabledGestures = setOf(GestureId.SCROLL, GestureId.PAUSE)),
            )
        val r = right(0.62f).moveTo(x = 0.85f, overMs = 600)
        val l = left(0.38f).moveTo(x = 0.15f, overMs = 600)

        assertThat(zooms(off.processAll(together(r, l)))).isEmpty()
    }

    @Test
    fun `el zoom usa las dos manos aunque el ajuste diga solo la derecha`() {
        val onlyRight =
            GestureEngine(EngineConfig(requireActivationPose = false, handPreference = HandPreference.RIGHT))
        val r = right(0.62f).moveTo(x = 0.85f, overMs = 600)
        val l = left(0.38f).moveTo(x = 0.15f, overMs = 600)

        assertThat(zooms(onlyRight.processAll(together(r, l)))).isNotEmpty()
    }

    @Test
    fun `el movimiento antes de confirmar las dos poses no cuenta`() {
        val r =
            hand(
                Pose.POINTING,
                Handedness.RIGHT,
            ).at(x = 0.62f, holdMs = 0).moveTo(x = 0.85f, overMs = 200).hold(600)
        val l = hand(Pose.POINTING, Handedness.LEFT).at(x = 0.38f, holdMs = 0).moveTo(x = 0.15f, overMs = 200).hold(600)

        assertThat(zooms(engine.processAll(together(r, l)))).isEmpty()
    }

    @Test
    fun `subir un índice y después el otro hace zoom sin scroll`() {
        // La mano derecha llega primero; la izquierda aparece 400 ms después, ya con el índice arriba.
        val r = hand(Pose.POINTING, Handedness.RIGHT).at(x = 0.7f, holdMs = 1_000).moveTo(x = 0.9f, overMs = 500)
        val l = hand(Pose.POINTING, Handedness.LEFT).gone(400).at(x = 0.3f, holdMs = 600).moveTo(x = 0.1f, overMs = 500)

        val events = engine.processAll(together(r, l))

        assertThat(events.filterIsInstance<GestureEvent.Scroll>()).isEmpty()
        assertThat(zooms(events)).isNotEmpty()
    }

    @Test
    fun `con la otra mano a la vista el índice no hace scroll`() {
        val r = hand(Pose.POINTING, Handedness.RIGHT).at(x = 0.7f, holdMs = 1_500)
        val l = hand(Pose.FIST, Handedness.LEFT).at(x = 0.3f, holdMs = 1_500)

        assertThat(engine.processAll(together(r, l)).filterIsInstance<GestureEvent.Scroll>()).isEmpty()
    }

    @Test
    fun `con el zoom activo el primer scroll con el índice espera un poco más, la paz no`() {
        val pointing = engine.processAll(hand(Pose.POINTING).at(holdMs = 400))
        val victory =
            GestureEngine(
                EngineConfig(requireActivationPose = false),
            ).processAll(hand(Pose.VICTORY).at(holdMs = 400))
        val noZoom =
            GestureEngine(
                EngineConfig(requireActivationPose = false, enabledGestures = setOf(GestureId.SCROLL)),
            ).processAll(hand(Pose.POINTING).at(holdMs = 400))

        assertThat(pointing.filterIsInstance<GestureEvent.Scroll>()).isEmpty()
        assertThat(victory.filterIsInstance<GestureEvent.Scroll>()).hasSize(1)
        assertThat(noZoom.filterIsInstance<GestureEvent.Scroll>()).hasSize(1)
    }
}
