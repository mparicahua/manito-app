package dev.manito.gestures.calibration

import dev.manito.gestures.EngineConfig
import dev.manito.gestures.GestureEngine
import dev.manito.gestures.GestureEvent
import dev.manito.gestures.features.FeatureExtractor
import dev.manito.gestures.features.Posture
import dev.manito.gestures.model.CannedGestureType
import dev.manito.gestures.model.Hand
import dev.manito.gestures.model.HandFrame
import dev.manito.gestures.testsupport.FRAME_MS
import dev.manito.gestures.testsupport.Pose
import dev.manito.gestures.testsupport.hand
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** Calibración personal de las poses (diseño 16). */
class CalibrationTest {
    /** Una mano en [pose], sin gesto de MediaPipe para que decidan los puntos. */
    private fun shape(
        pose: Pose,
        y: Float = 0.5f,
    ): Hand =
        hand(pose)
            .canned(null)
            .at(y = y, holdMs = 0)
            .all
            .first()
            .hands
            .first()

    /** Graba [pose] los dos segundos de la calibración, moviendo un poco la mano. */
    private fun record(
        target: Posture,
        pose: Pose,
        existing: Calibration = Calibration.EMPTY,
        everyOther: Pose? = null,
    ): CalibrationResult {
        val recorder = CalibrationRecorder(target)
        var t = 0L
        var i = 0
        while (!recorder.isDone) {
            val now = if (everyOther != null && i % 2 == 1) everyOther else pose
            recorder.add(shape(now, y = 0.5f + (i % 5) * 0.01f), t)
            t += FRAME_MS
            i++
        }
        return recorder.result(existing)
    }

    private fun calibrated(
        target: Posture,
        pose: Pose,
        base: Calibration = Calibration.EMPTY,
    ): Calibration = base.with(target, (record(target, pose, base) as CalibrationResult.Saved).prototype)

    private fun posture(
        pose: Pose,
        calibration: Calibration,
    ): Posture =
        FeatureExtractor(EngineConfig(calibration = calibration))
            .extract(shape(pose), 0)
            .posture

    @Test
    fun `sin calibrar el pulgar a medias es duda, como de fábrica`() {
        assertThat(posture(Pose.THUMB_HALF, Calibration.EMPTY)).isEqualTo(Posture.UNSURE)
    }

    @Test
    fun `si tu puño deja el pulgar a medias, al calibrarlo ese puño pausa`() {
        val mine = calibrated(Posture.CLOSED_FIST, Pose.THUMB_HALF)

        assertThat(posture(Pose.THUMB_HALF, mine)).isEqualTo(Posture.CLOSED_FIST)
    }

    @Test
    fun `calibrar el puño no se traga el pulgar arriba bien hecho ni las otras poses`() {
        val mine = calibrated(Posture.CLOSED_FIST, Pose.THUMB_HALF)

        assertThat(posture(Pose.THUMB_UP, mine)).isEqualTo(Posture.THUMB_UP)
        assertThat(posture(Pose.POINTING, mine)).isEqualTo(Posture.POINTING_UP)
        assertThat(posture(Pose.OPEN_PALM, mine)).isEqualTo(Posture.OPEN_PALM)
    }

    @Test
    fun `restablecer una pose vuelve a la versión de fábrica`() {
        val mine = calibrated(Posture.CLOSED_FIST, Pose.THUMB_HALF).without(Posture.CLOSED_FIST)

        assertThat(mine.isEmpty).isTrue()
        assertThat(posture(Pose.THUMB_HALF, mine)).isEqualTo(Posture.UNSURE)
    }

    @Test
    fun `una pose muy parecida a otra ya calibrada no se guarda`() {
        val mine = calibrated(Posture.CLOSED_FIST, Pose.FIST)

        // Grabar el puño otra vez como si fuera el pulgar arriba.
        val result = record(Posture.THUMB_UP, Pose.FIST, mine)

        assertThat(result).isEqualTo(CalibrationResult.TooClose(Posture.CLOSED_FIST))
    }

    @Test
    fun `volver a grabar la misma pose reemplaza la anterior`() {
        val first = calibrated(Posture.CLOSED_FIST, Pose.FIST)

        val again = record(Posture.CLOSED_FIST, Pose.THUMB_HALF, first)

        assertThat(again).isInstanceOf(CalibrationResult.Saved::class.java)
    }

    @Test
    fun `si la forma cambia mientras graba, pide sostenerla`() {
        assertThat(
            record(Posture.CLOSED_FIST, Pose.FIST, everyOther = Pose.OPEN_PALM),
        ).isEqualTo(CalibrationResult.TooShaky)
    }

    @Test
    fun `sin la mano a la vista no hay calibración`() {
        val recorder = CalibrationRecorder(Posture.CLOSED_FIST)
        recorder.add(null, 0)
        recorder.add(shape(Pose.FIST), 100)
        recorder.add(null, 2_100)

        assertThat(recorder.isDone).isTrue()
        assertThat(recorder.progress).isEqualTo(1f)
        assertThat(recorder.result()).isEqualTo(CalibrationResult.TooFew)
    }

    @Test
    fun `el avance va de cero a uno con el tiempo`() {
        val recorder = CalibrationRecorder(Posture.CLOSED_FIST)
        assertThat(recorder.progress).isEqualTo(0f)
        recorder.add(shape(Pose.FIST), 1_000)
        recorder.add(shape(Pose.FIST), 2_000)

        assertThat(recorder.progress).isEqualTo(0.5f)
        assertThat(recorder.isDone).isFalse()
    }

    @Test
    fun `dos poses calibradas casi a la misma distancia dejan decidir a la de fábrica`() {
        val fist = HandShape.of(shape(Pose.FIST))
        val up = HandShape.of(shape(Pose.THUMB_UP))
        val middle = FloatArray(HandShape.SIZE) { (fist[it] + up[it]) / 2 }
        val mine =
            Calibration()
                .with(Posture.CLOSED_FIST, PosePrototype(fist.toList(), 5f))
                .with(Posture.THUMB_UP, PosePrototype(up.toList(), 5f))

        assertThat(mine.classify(middle)).isNull()
        assertThat(mine.classify(fist)).isEqualTo(Posture.CLOSED_FIST)
    }

    @Test
    fun `guardar y leer la calibración devuelve lo mismo`() {
        val mine = calibrated(Posture.CLOSED_FIST, Pose.THUMB_HALF)

        assertThat(Calibration.decode(mine.encode())).isEqualTo(mine)
    }

    @Test
    fun `algo roto o raro se lee como sin calibrar`() {
        assertThat(Calibration.decode(null)).isEqualTo(Calibration.EMPTY)
        assertThat(Calibration.decode("")).isEqualTo(Calibration.EMPTY)
        assertThat(Calibration.decode("{no es json")).isEqualTo(Calibration.EMPTY)
        val wrongSize =
            """{"poses":{"CLOSED_FIST":{"center":[1.0,2.0],"radius":0.2},""" +
                """"UNSURE":{"center":[],"radius":1}}}"""
        assertThat(Calibration.decode(wrongSize)).isEqualTo(Calibration.EMPTY)
    }

    @Test
    fun `con el puño calibrado, el motor pausa con tu puño de pulgar a medias`() {
        val mine = calibrated(Posture.CLOSED_FIST, Pose.THUMB_HALF)
        val engine = GestureEngine(EngineConfig(requireActivationPose = false, calibration = mine))

        val events =
            hand(Pose.THUMB_HALF)
                .canned(CannedGestureType.THUMB_UP)
                .at(holdMs = 1_600)
                .all
                .flatMap { engine.process(it) }

        assertThat(events).contains(GestureEvent.TogglePause)
        assertThat(engine.peekHand(hand(Pose.FIST).at(holdMs = 0).all.first())).isNotNull()
        assertThat(engine.peekHand(HandFrame(5_000, emptyList()))).isNull()
    }
}
