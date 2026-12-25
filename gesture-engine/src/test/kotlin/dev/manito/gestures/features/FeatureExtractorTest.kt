package dev.manito.gestures.features

import dev.manito.gestures.EngineConfig
import dev.manito.gestures.model.CannedGestureType
import dev.manito.gestures.model.HandLandmark
import dev.manito.gestures.testsupport.FRAME_MS
import dev.manito.gestures.testsupport.Pose
import dev.manito.gestures.testsupport.SIZE
import dev.manito.gestures.testsupport.hand
import dev.manito.gestures.testsupport.sizes
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.within
import org.junit.jupiter.api.Test
import kotlin.math.hypot

class FeatureExtractorTest {
    private val extractor = FeatureExtractor(EngineConfig())

    private fun first(script: dev.manito.gestures.testsupport.HandScript) =
        script.all.first().let {
            it to
                it.hands.single()
        }

    @Test
    fun `el tamaño de la mano es la distancia de la muñeca a la base del dedo medio`() {
        val (frame, hand) = first(hand(Pose.OPEN_PALM).at(x = 0.4f, y = 0.6f, size = 0.25f, holdMs = 0))

        val features = extractor.extract(hand, frame.timestampMs)

        assertThat(features.handSize).isCloseTo(0.25f, within(1e-4f))
    }

    @Test
    fun `el centro de la palma es el promedio de la muñeca y las bases de los dedos`() {
        val (frame, hand) = first(hand(Pose.OPEN_PALM).at(x = 0.4f, y = 0.6f, holdMs = 0))
        val ids =
            listOf(
                HandLandmark.WRIST,
                HandLandmark.INDEX_MCP,
                HandLandmark.MIDDLE_MCP,
                HandLandmark.RING_MCP,
                HandLandmark.PINKY_MCP,
            )

        val features = extractor.extract(hand, frame.timestampMs)

        assertThat(features.palmCenter.x).isCloseTo(ids.map { hand[it].x }.average().toFloat(), within(1e-5f))
        assertThat(features.palmCenter.y).isCloseTo(ids.map { hand[it].y }.average().toFloat(), within(1e-5f))
        assertThat(features.palmCenter.x).isCloseTo(0.4f, within(1e-5f))
        assertThat(features.palmCenter.y).isCloseTo(0.6f, within(1e-5f))
    }

    @Test
    fun `con la mano abierta los cinco dedos están extendidos`() {
        val (frame, hand) = first(hand(Pose.OPEN_PALM).at(holdMs = 0))

        assertThat(
            extractor.extract(hand, frame.timestampMs).extendedFingers,
        ).containsExactlyInAnyOrder(*Finger.entries.toTypedArray())
    }

    @Test
    fun `con el puño ningún dedo está extendido`() {
        val (frame, hand) = first(hand(Pose.FIST).at(holdMs = 0))

        assertThat(extractor.extract(hand, frame.timestampMs).extendedFingers).isEmpty()
    }

    @Test
    fun `señalando solo el índice está extendido`() {
        val (frame, hand) = first(hand(Pose.POINTING).at(holdMs = 0))

        assertThat(extractor.extract(hand, frame.timestampMs).extendedFingers).containsExactly(Finger.INDEX)
    }

    @Test
    fun `la apertura de pinza es la distancia entre las puntas del pulgar y del índice en tamaños de mano`() {
        val (frame, hand) = first(hand(Pose.OPEN_PALM).at(holdMs = 0))
        val expected =
            hypot(
                hand[HandLandmark.THUMB_TIP].x - hand[HandLandmark.INDEX_TIP].x,
                hand[HandLandmark.THUMB_TIP].y - hand[HandLandmark.INDEX_TIP].y,
            ) / SIZE

        assertThat(extractor.extract(hand, frame.timestampMs).pinchAperture).isCloseTo(expected, within(1e-4f))
    }

    @Test
    fun `el ancho de la palma separa la mano de frente de la mano de canto`() {
        val (frontFrame, front) = first(hand(Pose.OPEN_PALM).at(holdMs = 0))
        val (edgeFrame, edge) = first(hand(Pose.EDGE).at(holdMs = 0))
        val expected =
            hypot(
                front[HandLandmark.INDEX_MCP].x - front[HandLandmark.PINKY_MCP].x,
                front[HandLandmark.INDEX_MCP].y - front[HandLandmark.PINKY_MCP].y,
            ) / SIZE

        assertThat(extractor.extract(front, frontFrame.timestampMs).palmWidth).isCloseTo(expected, within(1e-4f))
        assertThat(FeatureExtractor().extract(edge, edgeFrame.timestampMs).palmWidth).isLessThan(0.3f)
    }

    @Test
    fun `el gesto OK se reconoce por los puntos aunque MediaPipe diga mano abierta`() {
        val (frame, hand) = first(hand(Pose.OK).at(holdMs = 0))
        val (frame2, hand2) = first(hand(Pose.OK).canned(CannedGestureType.OPEN_PALM, 0.9f).at(holdMs = 0))

        assertThat(extractor.extract(hand, frame.timestampMs).posture).isEqualTo(Posture.OK)
        assertThat(FeatureExtractor().extract(hand2, frame2.timestampMs).posture).isEqualTo(Posture.OK)
    }

    @Test
    fun `el puño y el índice no son el gesto OK aunque el pulgar quede cerca`() {
        val (fistFrame, fist) = first(hand(Pose.FIST).canned(null).at(holdMs = 0))
        val (pointFrame, point) = first(hand(Pose.POINTING).canned(null).at(holdMs = 0))

        assertThat(extractor.extract(fist, fistFrame.timestampMs).posture).isNotEqualTo(Posture.OK)
        assertThat(FeatureExtractor().extract(point, pointFrame.timestampMs).posture).isNotEqualTo(Posture.OK)
    }

    @Test
    fun `la postura es la de MediaPipe cuando su puntaje alcanza`() {
        val (frame, hand) = first(hand(Pose.OPEN_PALM).canned(CannedGestureType.VICTORY, 0.8f).at(holdMs = 0))

        assertThat(extractor.extract(hand, frame.timestampMs).posture).isEqualTo(Posture.VICTORY)
    }

    @Test
    fun `con puntaje bajo de MediaPipe la mano abierta se deduce de los dedos`() {
        val (frame, hand) = first(hand(Pose.OPEN_PALM).canned(CannedGestureType.CLOSED_FIST, 0.3f).at(holdMs = 0))

        assertThat(extractor.extract(hand, frame.timestampMs).posture).isEqualTo(Posture.OPEN_PALM)
    }

    @Test
    fun `sin gesto de MediaPipe el puño se deduce de los dedos`() {
        val (frame, hand) = first(hand(Pose.FIST).canned(null).at(holdMs = 0))

        assertThat(extractor.extract(hand, frame.timestampMs).posture).isEqualTo(Posture.CLOSED_FIST)
    }

    @Test
    fun `el gesto NONE de MediaPipe no cuenta y la postura se deduce`() {
        val (frame, hand) = first(hand(Pose.FIST).canned(CannedGestureType.NONE, 0.99f).at(holdMs = 0))

        assertThat(extractor.extract(hand, frame.timestampMs).posture).isEqualTo(Posture.CLOSED_FIST)
    }

    @Test
    fun `sin gesto de MediaPipe y con dedos mezclados la postura es desconocida`() {
        val (frame, hand) = first(hand(Pose.MIXED).at(holdMs = 0))

        assertThat(extractor.extract(hand, frame.timestampMs).posture).isEqualTo(Posture.UNKNOWN)
    }

    @Test
    fun `sin gesto de MediaPipe, solo el índice extendido es el índice arriba`() {
        val (frame, hand) = first(hand(Pose.POINTING).canned(null).at(holdMs = 0))

        assertThat(extractor.extract(hand, frame.timestampMs).posture).isEqualTo(Posture.POINTING_UP)
    }

    @Test
    fun `sin gesto de MediaPipe, índice y medio extendidos son el símbolo de paz`() {
        val (frame, hand) = first(hand(Pose.VICTORY).canned(null).at(holdMs = 0))

        assertThat(extractor.extract(hand, frame.timestampMs).posture).isEqualTo(Posture.VICTORY)
    }

    @Test
    fun `índice, medio y anular extendidos son tres dedos aunque MediaPipe diga paz`() {
        val (frame, hand) = first(hand(Pose.THREE).canned(CannedGestureType.VICTORY).at(holdMs = 0))

        assertThat(extractor.extract(hand, frame.timestampMs).posture).isEqualTo(Posture.THREE_FINGERS)
    }

    @Test
    fun `sin gesto de MediaPipe, tres dedos se deducen de los puntos`() {
        val (frame, hand) = first(hand(Pose.THREE).at(holdMs = 0))

        assertThat(extractor.extract(hand, frame.timestampMs).posture).isEqualTo(Posture.THREE_FINGERS)
    }

    @Test
    fun `la mano abierta con el meñique dudoso sigue siendo mano abierta si MediaPipe lo dice`() {
        // Pulgar extendido y MediaPipe seguro de la mano abierta: no se toma como tres dedos (no rompe el armado).
        val (frame, hand) = first(hand(Pose.OPEN_PALM).at(holdMs = 0))
        val pinkyFolded =
            hand.copy(
                landmarks =
                    hand.landmarks.mapIndexed { i, point ->
                        if (i in 18..20) hand.landmarks[17].copy(y = hand.landmarks[17].y + 0.001f * i) else point
                    },
            )

        assertThat(extractor.extract(pinkyFolded, frame.timestampMs).posture).isEqualTo(Posture.OPEN_PALM)
    }

    @Test
    fun `cada gesto de MediaPipe se traduce a su postura`() {
        val expected =
            mapOf(
                CannedGestureType.OPEN_PALM to Posture.OPEN_PALM,
                CannedGestureType.CLOSED_FIST to Posture.CLOSED_FIST,
                CannedGestureType.POINTING_UP to Posture.POINTING_UP,
                CannedGestureType.THUMB_UP to Posture.THUMB_UP,
                CannedGestureType.THUMB_DOWN to Posture.THUMB_DOWN,
                CannedGestureType.VICTORY to Posture.VICTORY,
                CannedGestureType.I_LOVE_YOU to Posture.I_LOVE_YOU,
            )
        expected.forEach { (type, posture) ->
            val (frame, hand) = first(hand(Pose.POINTING).canned(type, 0.9f).at(holdMs = 0))
            assertThat(extractor.extract(hand, frame.timestampMs).posture).`as`(type.name).isEqualTo(posture)
        }
    }

    @Test
    fun `en el primer fotograma la velocidad es cero`() {
        val (frame, hand) = first(hand().at(holdMs = 0))

        assertThat(extractor.extract(hand, frame.timestampMs).velocity).isEqualTo(Velocity.ZERO)
    }

    @Test
    fun `la velocidad se mide en tamaños de mano por segundo y se suaviza`() {
        // 2 tamaños de mano hacia arriba en 1 s, a velocidad constante.
        val script = hand().at(y = 0.7f, holdMs = 0).moveTo(y = 0.7f - sizes(2f), overMs = 1000)
        val velocities = script.all.map { extractor.extract(it.hands.single(), it.timestampMs).velocity }
        val raw = -2f

        // Media móvil exponencial con α = 0,5: el primer paso da la mitad de la velocidad real.
        assertThat(velocities[1].vy).isCloseTo(raw * 0.5f, within(0.05f))
        assertThat(velocities[2].vy).isCloseTo(raw * 0.75f, within(0.05f))
        assertThat(velocities.last().vy).isCloseTo(raw, within(0.05f))
        assertThat(velocities.last().vx).isCloseTo(0f, within(1e-4f))
    }

    @Test
    fun `reset borra la velocidad acumulada`() {
        val script = hand().at(y = 0.7f, holdMs = 0).moveTo(y = 0.4f, overMs = 500)
        script.all.forEach { extractor.extract(it.hands.single(), it.timestampMs) }

        extractor.reset()
        val after = hand().at(y = 0.4f, holdMs = 0).all.single()

        assertThat(extractor.extract(after.hands.single(), after.timestampMs + 5_000).velocity).isEqualTo(Velocity.ZERO)
    }

    @Test
    fun `un fotograma con la misma marca de tiempo no cambia la velocidad`() {
        val script = hand().at(y = 0.7f, holdMs = 0).moveTo(y = 0.5f, overMs = 4 * FRAME_MS)
        val frames = script.all
        var last = Velocity.ZERO
        frames.forEach { last = extractor.extract(it.hands.single(), it.timestampMs).velocity }

        val repeated = extractor.extract(frames.first().hands.single(), frames.last().timestampMs).velocity

        assertThat(repeated).isEqualTo(last)
    }
}
