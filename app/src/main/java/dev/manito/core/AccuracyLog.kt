package dev.manito.core

import dev.manito.gestures.features.Posture
import dev.manito.gestures.model.HandFrame
import dev.manito.gestures.recording.RecordingCodec

/** A qué distancia de la cámara se hizo un intento de la prueba de precisión. */
enum class TestDistance(
    val label: String,
) {
    NEAR("cerca"),
    MID("media"),
    FAR("lejos"),
}

/** Con qué ángulo se mostró la mano en un intento. */
enum class TestAngle(
    val label: String,
) {
    FRONT("de frente"),
    SIDE("de lado"),
    TILTED("inclinada"),
}

/** Un intento de la prueba de precisión (T7.1): qué gesto se hizo, si Manito lo reconoció y en qué condiciones. */
data class TestAttempt(
    val gesture: PracticePose,
    val ok: Boolean,
    val distance: TestDistance,
    val angle: TestAngle,
    /** Si salió mal, lo que Manito vio en su lugar; `null` = no vio nada o no se anotó. */
    val detected: PracticePose? = null,
    val note: String = "",
    val atMs: Long = 0,
)

/** Cuántos intentos salieron bien de cuántos. */
data class Rate(
    val ok: Int = 0,
    val total: Int = 0,
) {
    val percent: Int get() = if (total == 0) 0 else Math.round(ok * 100f / total)

    operator fun plus(attempt: TestAttempt) = Rate(ok + if (attempt.ok) 1 else 0, total + 1)

    override fun toString() = "$ok de $total ($percent %)"
}

/** Los porcentajes de la prueba de precisión. */
data class AccuracySummary(
    val total: Rate,
    val byGesture: Map<PracticePose, Rate>,
    val byDistance: Map<TestDistance, Rate>,
    val byAngle: Map<TestAngle, Rate>,
    /** Por gesto, distancia y ángulo: dónde falla cada uno. */
    val byCondition: Map<Triple<PracticePose, TestDistance, TestAngle>, Rate>,
    /** Las confusiones: qué gesto se hizo y qué vio Manito en su lugar, con cuántas veces. */
    val confusions: Map<Pair<PracticePose, PracticePose>, Int>,
)

/**
 * Registro de la prueba de precisión (T7.1): el usuario hace un gesto, anota si Manito lo reconoció y en qué
 * condiciones, y al final saca un reporte con los porcentajes. Se guarda como CSV para no perderlo si Android cierra
 * la app a la mitad.
 */
class AccuracyLog(
    attempts: List<TestAttempt> = emptyList(),
) {
    private val list = attempts.toMutableList()

    val attempts: List<TestAttempt> get() = list.toList()

    fun add(attempt: TestAttempt) {
        list += attempt
    }

    /** Borra el último intento, por si se anotó mal. */
    fun undo() {
        if (list.isNotEmpty()) list.removeAt(list.lastIndex)
    }

    fun clear() = list.clear()

    fun summary(): AccuracySummary =
        AccuracySummary(
            total = list.fold(Rate()) { rate, attempt -> rate + attempt },
            byGesture = rates { it.gesture },
            byDistance = rates { it.distance },
            byAngle = rates { it.angle },
            byCondition = rates { Triple(it.gesture, it.distance, it.angle) },
            confusions =
                list
                    .filter { !it.ok && it.detected != null && it.detected != it.gesture }
                    .groupingBy { it.gesture to it.detected!! }
                    .eachCount(),
        )

    private fun <K> rates(key: (TestAttempt) -> K): Map<K, Rate> =
        list.groupBy(key).mapValues { (_, attempts) -> attempts.fold(Rate()) { rate, attempt -> rate + attempt } }

    /** Los intentos en CSV, uno por línea, con encabezado. */
    fun csv(): String =
        buildString {
            append(CSV_HEADER).append('\n')
            list.forEach { a ->
                append(
                    listOf(
                        a.atMs.toString(),
                        a.gesture.name,
                        if (a.ok) "bien" else "mal",
                        a.detected?.name.orEmpty(),
                        a.distance.name,
                        a.angle.name,
                        quote(a.note),
                    ).joinToString(","),
                ).append('\n')
            }
        }

    /** El reporte para compartir: el resumen legible y, al final, los intentos en CSV. */
    fun report(header: String = ""): String {
        val s = summary()
        return buildString {
            append("Prueba de precisión de Manito\n")
            if (header.isNotBlank()) append(header).append('\n')
            append('\n')
            append("Total: ").append(s.total).append('\n')
            append("\nPor gesto\n")
            s.byGesture.toSortedMap(compareBy { it.ordinal }).forEach { (g, r) -> append("- ").append(name(g)).append(": ").append(r).append('\n') }
            append("\nPor distancia\n")
            s.byDistance.toSortedMap(compareBy { it.ordinal }).forEach { (d, r) -> append("- ").append(d.label).append(": ").append(r).append('\n') }
            append("\nPor ángulo\n")
            s.byAngle.toSortedMap(compareBy { it.ordinal }).forEach { (a, r) -> append("- ").append(a.label).append(": ").append(r).append('\n') }
            val weak = s.byCondition.filterValues { it.total > 0 && it.percent < WEAK_PERCENT }
            if (weak.isNotEmpty()) {
                append("\nDonde más falla (menos de $WEAK_PERCENT %)\n")
                weak.entries
                    .sortedBy { it.value.percent }
                    .forEach { (k, r) -> append("- ").append(name(k.first)).append(", ").append(k.second.label).append(", ").append(k.third.label).append(": ").append(r).append('\n') }
            }
            if (s.confusions.isNotEmpty()) {
                append("\nConfusiones\n")
                s.confusions.entries
                    .sortedByDescending { it.value }
                    .forEach { (k, n) -> append("- ").append(name(k.first)).append(" leído como ").append(name(k.second)).append(": ").append(n).append(if (n == 1) " vez\n" else " veces\n") }
            }
            append("\nIntentos (CSV)\n")
            append(csv())
        }
    }

    companion object {
        const val CSV_HEADER = "tiempo_ms,gesto,resultado,visto,distancia,angulo,nota"
        const val WEAK_PERCENT = 80

        /** Lee el CSV guardado; una línea rota se salta. */
        fun fromCsv(text: String?): AccuracyLog =
            AccuracyLog(
                text
                    .orEmpty()
                    .lineSequence()
                    .filter { it.isNotBlank() && it != CSV_HEADER }
                    .mapNotNull(::parse)
                    .toList(),
            )

        private fun parse(line: String): TestAttempt? {
            val cells = split(line)
            if (cells.size < 6) return null
            val gesture = PracticePose.entries.firstOrNull { it.name == cells[1] } ?: return null
            val ok =
                when (cells[2]) {
                    "bien" -> true
                    "mal" -> false
                    else -> return null
                }
            val distance = TestDistance.entries.firstOrNull { it.name == cells[4] } ?: return null
            val angle = TestAngle.entries.firstOrNull { it.name == cells[5] } ?: return null
            return TestAttempt(
                gesture = gesture,
                ok = ok,
                distance = distance,
                angle = angle,
                detected = PracticePose.entries.firstOrNull { it.name == cells[3] },
                note = cells.getOrElse(6) { "" },
                atMs = cells[0].toLongOrNull() ?: 0,
            )
        }

        private fun quote(text: String): String =
            if (text.any { it == ',' || it == '"' || it == '\n' }) "\"" + text.replace("\"", "\"\"").replace('\n', ' ') + "\"" else text

        private fun split(line: String): List<String> {
            val cells = mutableListOf<String>()
            val cell = StringBuilder()
            var quoted = false
            var i = 0
            while (i < line.length) {
                val c = line[i]
                when {
                    quoted && c == '"' && line.getOrNull(i + 1) == '"' -> {
                        cell.append('"')
                        i++
                    }
                    c == '"' -> quoted = !quoted
                    c == ',' && !quoted -> {
                        cells += cell.toString()
                        cell.clear()
                    }
                    else -> cell.append(c)
                }
                i++
            }
            cells += cell.toString()
            return cells
        }

        /**
         * Una línea del archivo de puntos de la prueba: los puntos de la mano de [frames] (los fotogramas del último
         * momento antes de anotar) en el formato del grabador, con la etiqueta que lo une al intento por su tiempo.
         */
        fun pointsLine(
            attempt: TestAttempt,
            frames: List<HandFrame>,
        ): String = RecordingCodec.encode(RecordingCodec.fromFrames(pointsLabel(attempt), frames))

        /** La etiqueta de los puntos de un intento: `intento_<tiempo_ms>_<gesto>_<bien|mal>`. */
        fun pointsLabel(attempt: TestAttempt): String =
            "intento_${attempt.atMs}_${attempt.gesture.name}_${if (attempt.ok) "bien" else "mal"}"

        /** Nombre de una pose en el reporte. */
        fun name(pose: PracticePose): String =
            when (pose) {
                PracticePose.OPEN_HAND -> "Mano abierta"
                PracticePose.POINTING -> "Índice arriba"
                PracticePose.VICTORY -> "Paz"
                PracticePose.I_LOVE_YOU -> "Te quiero"
                PracticePose.TRIGGER -> "Clic (gatillo)"
                PracticePose.OK -> "OK"
                PracticePose.FIST -> "Puño"
                PracticePose.THUMB_UP -> "Pulgar arriba"
                PracticePose.THUMB_DOWN -> "Pulgar abajo"
                PracticePose.THREE -> "Tres dedos"
                PracticePose.TWO_INDEX -> "Dos índices"
            }

        /** La pose de Probar que corresponde a lo que ve el motor, o `null` si no es una pose del catálogo. */
        fun poseOf(posture: Posture?): PracticePose? =
            when (posture) {
                Posture.OPEN_PALM -> PracticePose.OPEN_HAND
                Posture.POINTING_UP -> PracticePose.POINTING
                Posture.VICTORY -> PracticePose.VICTORY
                Posture.I_LOVE_YOU -> PracticePose.I_LOVE_YOU
                Posture.OK -> PracticePose.OK
                Posture.CLOSED_FIST -> PracticePose.FIST
                Posture.THUMB_UP -> PracticePose.THUMB_UP
                Posture.THUMB_DOWN -> PracticePose.THUMB_DOWN
                Posture.THREE_FINGERS -> PracticePose.THREE
                else -> null
            }
    }
}
