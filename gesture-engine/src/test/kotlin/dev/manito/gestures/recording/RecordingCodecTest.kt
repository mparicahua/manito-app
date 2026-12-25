package dev.manito.gestures.recording

import dev.manito.gestures.model.CannedGestureType
import dev.manito.gestures.model.Handedness
import dev.manito.gestures.testsupport.Pose
import dev.manito.gestures.testsupport.hand
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test

/** Pruebas del formato JSON de las grabaciones (RF-12, T1.9). */
class RecordingCodecTest {
    @Test
    fun `una grabación se escribe y se vuelve a leer igual`() {
        val frames =
            hand(Pose.OPEN_PALM, Handedness.LEFT)
                .at(y = 0.6f, holdMs = 200)
                .moveUp(0.7f, overMs = 250)
                .gone(150)
                .all

        val json = RecordingCodec.encode(RecordingCodec.fromFrames("scroll_arriba", frames))
        val back = RecordingCodec.decode(json)

        assertThat(back.label).isEqualTo("scroll_arriba")
        assertThat(back.version).isEqualTo(1)
        assertThat(RecordingCodec.toFrames(back)).isEqualTo(frames)
    }

    @Test
    fun `los tiempos quedan relativos al primer fotograma`() {
        val frames = hand().at(holdMs = 132).all.map { it.copy(timestampMs = it.timestampMs + 123_456) }

        val recording = RecordingCodec.fromFrames("armar", frames)

        assertThat(recording.frames.map { it.t }).containsExactly(0L, 66L, 132L)
    }

    @Test
    fun `lee el JSON tal como lo describe el formato`() {
        val point = "[0.5, 0.5, 0.0]"
        val landmarks = List(21) { point }.joinToString(prefix = "[", postfix = "]")
        val json =
            """
            {
              "version": 1,
              "label": "mano_libre",
              "frames": [
                { "t": 0, "hands": [
                  { "handedness": "RIGHT", "score": 0.97, "gesture": "OPEN_PALM", "gestureScore": 0.91,
                    "landmarks": $landmarks }
                ] },
                { "t": 66, "hands": [] }
              ]
            }
            """.trimIndent()

        val frames = RecordingCodec.toFrames(RecordingCodec.decode(json))

        assertThat(frames).hasSize(2)
        assertThat(frames[0].timestampMs).isZero()
        assertThat(frames[0].hands.single().handedness).isEqualTo(Handedness.RIGHT)
        assertThat(frames[0].hands.single().handednessScore).isEqualTo(0.97f)
        assertThat(
            frames[0]
                .hands
                .single()
                .cannedGesture
                ?.type,
        ).isEqualTo(CannedGestureType.OPEN_PALM)
        assertThat(
            frames[0]
                .hands
                .single()
                .cannedGesture
                ?.score,
        ).isEqualTo(0.91f)
        assertThat(frames[1].hands).isEmpty()
    }

    @Test
    fun `una mano sin gesto de MediaPipe se lee sin gesto`() {
        val frames = hand().canned(null).at(holdMs = 0).all

        val back =
            RecordingCodec.toFrames(
                RecordingCodec.decode(RecordingCodec.encode(RecordingCodec.fromFrames("x", frames))),
            )

        assertThat(
            back
                .single()
                .hands
                .single()
                .cannedGesture,
        ).isNull()
    }

    @Test
    fun `una mano con un número de puntos distinto de 21 se rechaza`() {
        val json = """{"label":"x","frames":[{"t":0,"hands":[{"handedness":"RIGHT","landmarks":[[0.5,0.5,0.0]]}]}]}"""

        assertThatThrownBy { RecordingCodec.toFrames(RecordingCodec.decode(json)) }
            .isInstanceOf(IllegalArgumentException::class.java)
    }

    @Test
    fun `una versión más nueva del formato se rechaza con un mensaje claro`() {
        val json = """{"version":2,"label":"x","frames":[]}"""

        assertThatThrownBy { RecordingCodec.decode(json) }
            .isInstanceOf(IllegalArgumentException::class.java)
            .hasMessageContaining("versión")
    }
}
