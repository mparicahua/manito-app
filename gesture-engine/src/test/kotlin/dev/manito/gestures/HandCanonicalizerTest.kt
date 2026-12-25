package dev.manito.gestures

import dev.manito.gestures.GestureEvent.Scroll
import dev.manito.gestures.model.Handedness
import dev.manito.gestures.testsupport.Pose
import dev.manito.gestures.testsupport.hand
import dev.manito.gestures.testsupport.processAll
import dev.manito.gestures.testsupport.together
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.within
import org.junit.jupiter.api.Test

/** Mano canónica, filtro por mano y lateralidad fija durante el gesto (RF-17, T1.5). */
class HandCanonicalizerTest {
    @Test
    fun `una mano izquierda se espeja y queda igual a la derecha en el lado opuesto`() {
        val left =
            hand(Pose.OPEN_PALM, Handedness.LEFT)
                .at(x = 0.3f, y = 0.6f, holdMs = 0)
                .all
                .single()
                .hands
                .single()
        val right =
            hand(
                Pose.OPEN_PALM,
                Handedness.RIGHT,
            ).at(x = 0.7f, y = 0.6f, holdMs = 0).all.single().hands.single()

        val canonical = HandCanonicalizer.canonicalize(left)

        canonical.landmarks.zip(left.landmarks).forEach { (c, original) ->
            assertThat(c.x).isCloseTo(1f - original.x, within(1e-6f))
            assertThat(c.y).isEqualTo(original.y)
        }
        canonical.landmarks.zip(right.landmarks).forEach { (c, r) ->
            assertThat(c.x).isCloseTo(r.x, within(1e-5f))
            assertThat(c.y).isCloseTo(r.y, within(1e-5f))
        }
        assertThat(canonical.handedness).isEqualTo(Handedness.RIGHT)
    }

    @Test
    fun `una mano derecha queda igual`() {
        val right =
            hand(Pose.OPEN_PALM, Handedness.RIGHT)
                .at(x = 0.3f, holdMs = 0)
                .all
                .single()
                .hands
                .single()

        assertThat(HandCanonicalizer.canonicalize(right)).isEqualTo(right)
    }

    @Test
    fun `se puede tratar una mano como la otra sin importar su etiqueta`() {
        val right =
            hand(Pose.OPEN_PALM, Handedness.RIGHT)
                .at(x = 0.3f, holdMs = 0)
                .all
                .single()
                .hands
                .single()

        val canonical = HandCanonicalizer.canonicalize(right, treatAs = Handedness.LEFT)

        assertThat(canonical.landmarks.first().x).isCloseTo(1f - right.landmarks.first().x, within(1e-6f))
    }

    @Test
    fun `con el ajuste Derecha una mano izquierda no hace scroll`() {
        val engine =
            GestureEngine(
                EngineConfig(
                    scrollMode = ScrollMode.SWIPE,
                    requireActivationPose = false,
                    handPreference = HandPreference.RIGHT,
                ),
            )

        assertThat(
            engine.processAll(hand(Pose.OPEN_PALM, Handedness.LEFT).at(y = 0.6f).moveUp(0.8f, overMs = 250)),
        ).isEmpty()
        assertThat(
            engine.processAll(hand(Pose.OPEN_PALM, Handedness.RIGHT).at(y = 0.6f).moveUp(0.8f, overMs = 250)),
        ).hasSize(1)
    }

    @Test
    fun `con el ajuste Izquierda una mano derecha no hace scroll`() {
        val engine =
            GestureEngine(
                EngineConfig(
                    scrollMode = ScrollMode.SWIPE,
                    requireActivationPose = false,
                    handPreference = HandPreference.LEFT,
                ),
            )

        assertThat(
            engine.processAll(hand(Pose.OPEN_PALM, Handedness.RIGHT).at(y = 0.6f).moveUp(0.8f, overMs = 250)),
        ).isEmpty()
        assertThat(
            engine.processAll(hand(Pose.OPEN_PALM, Handedness.LEFT).at(y = 0.6f).moveUp(0.8f, overMs = 250)),
        ).hasSize(1)
    }

    @Test
    fun `con el ajuste Izquierda y las dos manos en el cuadro manda la izquierda`() {
        val engine =
            GestureEngine(
                EngineConfig(
                    scrollMode = ScrollMode.SWIPE,
                    requireActivationPose = false,
                    handPreference = HandPreference.LEFT,
                ),
            )
        val rightStill = hand(Pose.OPEN_PALM, Handedness.RIGHT).at(x = 0.3f, y = 0.6f).hold(264)
        val leftScrolls = hand(Pose.OPEN_PALM, Handedness.LEFT).at(x = 0.7f, y = 0.6f).moveUp(0.8f, overMs = 264)

        val events = engine.processAll(together(rightStill, leftScrolls))

        assertThat(events).hasSize(1)
        assertThat((events.single() as Scroll).direction).isEqualTo(Direction.UP)
    }

    @Test
    fun `si la etiqueta cambia a mitad del scroll el gesto sigue con la mano con que empezó`() {
        val script =
            hand(Pose.OPEN_PALM, Handedness.RIGHT)
                .at(x = 0.3f, y = 0.6f)
                .moveUp(0.35f, overMs = 132)
                .reportAs(Handedness.LEFT, score = 0.9f)
                .moveUp(0.45f, overMs = 132)

        val events =
            GestureEngine(
                EngineConfig(scrollMode = ScrollMode.SWIPE, requireActivationPose = false),
            ).processAll(script)

        assertThat(events).hasSize(1)
        assertThat((events.single() as Scroll).direction).isEqualTo(Direction.UP)
    }

    @Test
    fun `si la confianza de lateralidad baja a mitad del scroll el gesto sigue con la mano con que empezó`() {
        val script =
            hand(Pose.OPEN_PALM, Handedness.LEFT)
                .at(x = 0.3f, y = 0.6f)
                .moveUp(0.35f, overMs = 132)
                .reportAs(Handedness.RIGHT, score = 0.4f)
                .moveUp(0.45f, overMs = 132)

        assertThat(
            GestureEngine(
                EngineConfig(scrollMode = ScrollMode.SWIPE, requireActivationPose = false),
            ).processAll(script),
        ).hasSize(1)
    }

    @Test
    fun `con el ajuste Derecha un scroll que empezó con la derecha sigue aunque la etiqueta cambie`() {
        val script =
            hand(Pose.OPEN_PALM, Handedness.RIGHT)
                .at(x = 0.3f, y = 0.6f)
                .moveUp(0.35f, overMs = 132)
                .reportAs(Handedness.LEFT, score = 0.9f)
                .moveUp(0.45f, overMs = 132)

        val engine =
            GestureEngine(
                EngineConfig(
                    scrollMode = ScrollMode.SWIPE,
                    requireActivationPose = false,
                    handPreference = HandPreference.RIGHT,
                ),
            )

        assertThat(engine.processAll(script)).hasSize(1)
    }

    @Test
    fun `fuera de un gesto la etiqueta nueva sí cuenta`() {
        val engine =
            GestureEngine(
                EngineConfig(
                    scrollMode = ScrollMode.SWIPE,
                    requireActivationPose = false,
                    handPreference = HandPreference.RIGHT,
                ),
            )
        val script =
            hand(Pose.OPEN_PALM, Handedness.RIGHT)
                .at(y = 0.6f)
                .gone(200)
                .reportAs(Handedness.LEFT, score = 0.9f)
                .at(y = 0.6f)
                .moveUp(0.8f, overMs = 250)

        assertThat(engine.processAll(script)).isEmpty()
    }
}
