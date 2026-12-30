package dev.manito.core

import dev.manito.gestures.features.Posture
import dev.manito.gestures.model.Hand
import dev.manito.gestures.model.HandFrame
import dev.manito.gestures.model.Handedness
import dev.manito.gestures.model.Landmark
import dev.manito.gestures.recording.RecordingCodec
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** Prueba de precisión (T7.1): registro de intentos y reporte. */
class AccuracyLogTest {
    private fun attempt(
        gesture: PracticePose,
        ok: Boolean,
        distance: TestDistance = TestDistance.NEAR,
        angle: TestAngle = TestAngle.FRONT,
        detected: PracticePose? = null,
        note: String = "",
    ) = TestAttempt(gesture, ok, distance, angle, detected, note, atMs = 1_000)

    private fun sample(): AccuracyLog =
        AccuracyLog().apply {
            add(attempt(PracticePose.FIST, true))
            add(attempt(PracticePose.FIST, true, TestDistance.MID))
            add(attempt(PracticePose.FIST, false, TestDistance.FAR, TestAngle.SIDE, detected = PracticePose.THUMB_UP))
            add(attempt(PracticePose.THUMB_UP, true))
        }

    @Test
    fun `el resumen cuenta bien y mal por gesto, distancia y ángulo`() {
        val s = sample().summary()

        assertThat(s.total).isEqualTo(Rate(3, 4))
        assertThat(s.total.percent).isEqualTo(75)
        assertThat(s.byGesture[PracticePose.FIST]).isEqualTo(Rate(2, 3))
        assertThat(s.byGesture[PracticePose.THUMB_UP]).isEqualTo(Rate(1, 1))
        assertThat(s.byDistance[TestDistance.FAR]).isEqualTo(Rate(0, 1))
        assertThat(s.byAngle[TestAngle.FRONT]).isEqualTo(Rate(3, 3))
        assertThat(s.byCondition[Triple(PracticePose.FIST, TestDistance.FAR, TestAngle.SIDE)]).isEqualTo(Rate(0, 1))
        assertThat(s.confusions).containsExactly(java.util.Map.entry(PracticePose.FIST to PracticePose.THUMB_UP, 1))
    }

    @Test
    fun `sin intentos el porcentaje es cero y no hay nada que agrupar`() {
        val s = AccuracyLog().summary()

        assertThat(s.total.percent).isZero()
        assertThat(s.byGesture).isEmpty()
        assertThat(s.confusions).isEmpty()
    }

    @Test
    fun `deshacer borra el último intento y limpiar borra todos`() {
        val log = sample()
        log.undo()
        assertThat(log.attempts).hasSize(3)
        assertThat(log.attempts.last().ok).isFalse()

        log.clear()
        log.undo()
        assertThat(log.attempts).isEmpty()
    }

    @Test
    fun `el CSV se vuelve a leer igual, con notas que tienen comas y comillas`() {
        val log = sample()
        log.add(attempt(PracticePose.OK, false, note = "con luz \"de atrás\", ventana"))

        val read = AccuracyLog.fromCsv(log.csv())

        assertThat(read.attempts).isEqualTo(log.attempts)
        assertThat(log.csv().lines().first()).isEqualTo(AccuracyLog.CSV_HEADER)
    }

    @Test
    fun `una línea rota del CSV se salta sin perder las demás`() {
        val text =
            AccuracyLog.CSV_HEADER + "\n" +
                "1,FIST,bien,,NEAR,FRONT,\n" +
                "2,VOLAR,bien,,NEAR,FRONT,\n" +
                "3,FIST,quizas,,NEAR,FRONT,\n" +
                "4,FIST,mal,THUMB_UP,LEJOS,FRONT,\n" +
                "5,FIST\n" +
                "6,OK,mal,,FAR,TILTED,sin nota\n"

        val read = AccuracyLog.fromCsv(text)

        assertThat(read.attempts.map { it.atMs }).containsExactly(1L, 6L)
        assertThat(AccuracyLog.fromCsv(null).attempts).isEmpty()
    }

    @Test
    fun `el reporte trae el total, los grupos, donde falla, las confusiones y el CSV`() {
        val report = sample().report(header = "Celular: prueba")

        assertThat(report)
            .contains("Celular: prueba")
            .contains("Total: 3 de 4 (75 %)")
            .contains("- Puño: 2 de 3 (67 %)")
            .contains("- lejos: 0 de 1 (0 %)")
            .contains("Donde más falla")
            .contains("- Puño, lejos, de lado: 0 de 1 (0 %)")
            .contains("- Puño leído como Pulgar arriba: 1 vez")
            .contains(AccuracyLog.CSV_HEADER)
    }

    @Test
    fun `cada pose del motor tiene su pose de Probar, menos las que no son pose`() {
        assertThat(AccuracyLog.poseOf(Posture.CLOSED_FIST)).isEqualTo(PracticePose.FIST)
        assertThat(AccuracyLog.poseOf(Posture.THREE_FINGERS)).isEqualTo(PracticePose.THREE)
        assertThat(AccuracyLog.poseOf(Posture.UNSURE)).isNull()
        assertThat(AccuracyLog.poseOf(null)).isNull()
        PracticePose.entries.forEach { assertThat(AccuracyLog.name(it)).isNotBlank() }
        Posture.entries.forEach { AccuracyLog.poseOf(it) }
    }

    @Test
    fun `los puntos de un intento van en una línea con su etiqueta y se pueden volver a leer`() {
        val a = attempt(PracticePose.VICTORY, false, detected = PracticePose.POINTING)
        val frames =
            listOf(100L, 166L).map { t ->
                HandFrame(t, listOf(Hand(List(21) { Landmark(0.5f, 0.5f) }, Handedness.RIGHT, 0.9f, null)))
            }

        val line = AccuracyLog.pointsLine(a, frames)

        assertThat(line).doesNotContain("\n")
        val read = RecordingCodec.decode(line)
        assertThat(read.label).isEqualTo("intento_1000_VICTORY_mal")
        assertThat(RecordingCodec.toFrames(read)).hasSize(2)
    }
}
