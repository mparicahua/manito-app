package dev.manito.gestures.recognizers

import dev.manito.gestures.Direction
import dev.manito.gestures.EngineConfig
import dev.manito.gestures.GestureEngine
import dev.manito.gestures.GestureEvent
import dev.manito.gestures.GestureEvent.Volume
import dev.manito.gestures.GestureId
import dev.manito.gestures.features.Posture
import dev.manito.gestures.model.CannedGestureType
import dev.manito.gestures.model.Handedness
import dev.manito.gestures.testsupport.Pose
import dev.manito.gestures.testsupport.hand
import dev.manito.gestures.testsupport.processAll
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource

/**
 * Volumen con tres dedos (RF-8, pedido del 2026-12-25): índice, medio y anular arriba; subir la mano sube el volumen y
 * bajarla lo baja, un paso cada [EngineConfig.volumeStep] tamaños de mano. No se confunde con la paz (dos dedos) ni con
 * la mano abierta de la pose de activación.
 */
class VolumeTest {
    private val engine = GestureEngine(EngineConfig(requireActivationPose = false))

    private fun volumes(events: List<GestureEvent>) = events.filterIsInstance<Volume>()

    @ParameterizedTest
    @EnumSource(Handedness::class)
    fun `con tres dedos quietos no cambia el volumen`(handedness: Handedness) {
        val events = engine.processAll(hand(Pose.THREE, handedness).at(holdMs = 1_500))

        assertThat(volumes(events)).isEmpty()
        assertThat(engine.diagnostics.posture).isEqualTo(Posture.THREE_FINGERS)
    }

    @ParameterizedTest
    @EnumSource(Handedness::class)
    fun `subir la mano con tres dedos sube el volumen un paso por cada tramo`(handedness: Handedness) {
        val script = hand(Pose.THREE, handedness).at(holdMs = 500).moveUp(1f, overMs = 600).hold(300)

        val volumes = volumes(engine.processAll(script))

        // Un tamaño de mano con pasos de 0,3: tres pasos.
        assertThat(volumes).hasSize(3)
        assertThat(volumes.map { it.direction }.distinct()).containsExactly(Direction.UP)
    }

    @ParameterizedTest
    @EnumSource(Handedness::class)
    fun `bajar la mano con tres dedos baja el volumen`(handedness: Handedness) {
        val script = hand(Pose.THREE, handedness).at(holdMs = 500).moveUp(-0.7f, overMs = 500).hold(300)

        val volumes = volumes(engine.processAll(script))

        assertThat(volumes).hasSize(2)
        assertThat(volumes.map { it.direction }.distinct()).containsExactly(Direction.DOWN)
    }

    @Test
    fun `subir y luego bajar cambia el sentido sin volver a empezar`() {
        val script =
            hand(
                Pose.THREE,
            ).at(holdMs = 500).moveUp(0.65f, overMs = 400).moveUp(-0.65f, overMs = 400).hold(200)

        val directions = volumes(engine.processAll(script)).map { it.direction }

        assertThat(directions).containsExactly(Direction.UP, Direction.UP, Direction.DOWN, Direction.DOWN)
    }

    @Test
    fun `el movimiento antes de confirmar la pose no cuenta`() {
        // La mano llega subiendo con los tres dedos: el punto de partida se toma cuando la pose ya está confirmada.
        val script =
            hand(Pose.THREE)
                .at(holdMs = 0)
                .moveUp(0.25f, overMs = 200)
                .hold(400)
                .moveUp(0.35f, overMs = 300)

        assertThat(volumes(engine.processAll(script))).hasSize(1)
    }

    @Test
    fun `tres dedos no hacen scroll aunque MediaPipe diga paz`() {
        val script = hand(Pose.THREE).canned(CannedGestureType.VICTORY).at(holdMs = 2_000).moveUp(0.4f, overMs = 300)

        val events = engine.processAll(script)

        assertThat(events.filterIsInstance<GestureEvent.Scroll>()).isEmpty()
        assertThat(volumes(events)).hasSize(1)
    }

    @Test
    fun `tres dedos no arman los gestos aunque MediaPipe diga mano abierta`() {
        val gated = GestureEngine(EngineConfig())

        val events = gated.processAll(hand(Pose.THREE).canned(CannedGestureType.OPEN_PALM).at(holdMs = 2_000))

        assertThat(events).doesNotContain(GestureEvent.Armed)
    }

    @Test
    fun `con la paz sigue el scroll hacia abajo, no el volumen`() {
        val events = engine.processAll(hand(Pose.VICTORY).at(holdMs = 1_400).moveUp(0.6f, overMs = 300))

        assertThat(volumes(events)).isEmpty()
        assertThat(events.filterIsInstance<GestureEvent.Scroll>()).isNotEmpty()
    }

    @Test
    fun `desarmado no cambia el volumen`() {
        val gated = GestureEngine(EngineConfig())

        val events = gated.processAll(hand(Pose.THREE).at(holdMs = 500).moveUp(1f, overMs = 600))

        assertThat(volumes(events)).isEmpty()
    }

    @Test
    fun `armado, cada paso de volumen reinicia la ventana de activación`() {
        val gated = GestureEngine(EngineConfig(activationWindowMs = 1_000))
        val script =
            hand(Pose.OPEN_PALM)
                .at(holdMs = 1_200)
                .pose(Pose.THREE)
                .hold(500)
                .moveUp(0.35f, overMs = 300)
                .hold(700)
                .moveUp(0.35f, overMs = 300)

        val events = gated.processAll(script)

        assertThat(volumes(events)).hasSize(2)
        assertThat(events).doesNotContain(GestureEvent.Disarmed)
    }

    @Test
    fun `con el volumen desactivado no emite nada`() {
        val off =
            GestureEngine(
                EngineConfig(
                    requireActivationPose = false,
                    enabledGestures = setOf(GestureId.SCROLL, GestureId.CURSOR, GestureId.PAUSE, GestureId.SCREENSHOT),
                ),
            )

        assertThat(volumes(off.processAll(hand(Pose.THREE).at(holdMs = 500).moveUp(1f, overMs = 600)))).isEmpty()
    }

    @Test
    fun `al perder la mano se olvida el punto de partida`() {
        val script = hand(Pose.THREE).at(holdMs = 500).gone(500).at(y = 0.3f, holdMs = 500)

        assertThat(volumes(engine.processAll(script))).isEmpty()
    }

    @Test
    fun `un parpadeo breve de la postura no reinicia el punto de partida`() {
        val script =
            hand(Pose.THREE)
                .at(holdMs = 500)
                .moveUp(0.2f, overMs = 200)
                .pose(Pose.MIXED)
                .hold(130)
                .pose(Pose.THREE)
                .moveUp(0.15f, overMs = 150)

        assertThat(volumes(engine.processAll(script))).hasSize(1)
    }

    @Test
    fun `cambiar la configuración en caliente cambia el tramo de cada paso`() {
        val script = hand(Pose.THREE).at(holdMs = 500)
        engine.processAll(script.drain())
        engine.updateConfig(EngineConfig(requireActivationPose = false, volumeStep = 0.5f))

        val events = engine.processAll(script.moveUp(1f, overMs = 600).hold(200).drain())

        assertThat(volumes(events)).hasSize(2)
    }
}
