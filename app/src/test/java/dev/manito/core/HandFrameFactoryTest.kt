package dev.manito.core

import dev.manito.gestures.model.CannedGestureType
import dev.manito.gestures.model.Handedness
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.within
import org.junit.jupiter.api.Test

class HandFrameFactoryTest {
    private fun raw(
        label: String = "Right",
        gesture: String? = "Open_Palm",
        x: Float = 0.2f,
        y: Float = 0.7f,
    ) = RawHand(List(21) { Triple(x, y, 0.01f) }, label, 0.9f, gesture, 0.8f)

    @Test
    fun `sin manos da un fotograma vacío con su tiempo`() {
        val frame = HandFrameFactory(CoordinateMapper(0, mirrored = false)).create(1_000, emptyList())

        assertThat(frame.timestampMs).isEqualTo(1_000)
        assertThat(frame.hands).isEmpty()
    }

    @Test
    fun `los puntos pasan a la vista del usuario`() {
        val frame = HandFrameFactory(CoordinateMapper(90, mirrored = true)).create(0, listOf(raw()))
        val point = frame.hands.single().landmarks.first()

        assertThat(point.x).isCloseTo(0.7f, within(1e-6f))
        assertThat(point.y).isCloseTo(0.2f, within(1e-6f))
        assertThat(point.z).isEqualTo(0.01f)
    }

    @Test
    fun `por defecto se intercambia la lateralidad porque la imagen no viene espejada`() {
        val factory = HandFrameFactory(CoordinateMapper(0, mirrored = true))

        assertThat(factory.create(0, listOf(raw("Right"))).hands.single().handedness).isEqualTo(Handedness.LEFT)
        assertThat(factory.create(0, listOf(raw("Left"))).hands.single().handedness).isEqualTo(Handedness.RIGHT)
    }

    @Test
    fun `sin intercambio la lateralidad queda como la da MediaPipe`() {
        val factory = HandFrameFactory(CoordinateMapper(0, mirrored = true), swapHandedness = false)
        val hand = factory.create(0, listOf(raw("Right"))).hands.single()

        assertThat(hand.handedness).isEqualTo(Handedness.RIGHT)
        assertThat(hand.handednessScore).isEqualTo(0.9f)
    }

    @Test
    fun `los nombres de los gestos de MediaPipe se traducen`() {
        val expected =
            mapOf(
                "None" to CannedGestureType.NONE,
                "Closed_Fist" to CannedGestureType.CLOSED_FIST,
                "Open_Palm" to CannedGestureType.OPEN_PALM,
                "Pointing_Up" to CannedGestureType.POINTING_UP,
                "Thumb_Down" to CannedGestureType.THUMB_DOWN,
                "Thumb_Up" to CannedGestureType.THUMB_UP,
                "Victory" to CannedGestureType.VICTORY,
                "ILoveYou" to CannedGestureType.I_LOVE_YOU,
            )
        val factory = HandFrameFactory(CoordinateMapper(0, mirrored = false))
        expected.forEach { (name, type) ->
            val gesture = factory.create(0, listOf(raw(gesture = name))).hands.single().cannedGesture
            assertThat(gesture?.type).`as`(name).isEqualTo(type)
            assertThat(gesture?.score).isEqualTo(0.8f)
        }
    }

    @Test
    fun `un gesto desconocido o ausente queda sin gesto`() {
        val factory = HandFrameFactory(CoordinateMapper(0, mirrored = false))

        assertThat(factory.create(0, listOf(raw(gesture = "Rock"))).hands.single().cannedGesture).isNull()
        assertThat(factory.create(0, listOf(raw(gesture = null))).hands.single().cannedGesture).isNull()
    }

    @Test
    fun `una mano con menos de 21 puntos se descarta`() {
        val broken = RawHand(List(5) { Triple(0.5f, 0.5f, 0f) }, "Right", 0.9f, null, 0f)

        assertThat(HandFrameFactory(CoordinateMapper(0, mirrored = false)).create(0, listOf(broken)).hands).isEmpty()
    }
}
