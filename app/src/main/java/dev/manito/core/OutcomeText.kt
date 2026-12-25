package dev.manito.core

import dev.manito.gestures.Direction
import dev.manito.gestures.GestureEvent
import dev.manito.gestures.GestureOutcome
import dev.manito.gestures.ScrollRejection
import java.util.Locale

/** Frases en español para la pantalla de práctica, el registro y Logcat. */
object OutcomeText {
    private val spanish = Locale.forLanguageTag("es")

    fun describe(
        outcome: GestureOutcome,
        practice: Boolean = false,
    ): String =
        when (outcome) {
            is GestureOutcome.Accepted -> accepted(outcome.event, practice)
            is GestureOutcome.Blocked ->
                when (outcome.reason) {
                    GestureOutcome.BlockReason.DISARMED ->
                        "Reconocí ${name(outcome.event)}, pero los gestos están desarmados. " +
                            "Muestra la mano abierta quieta 1 s para armarlos."
                    GestureOutcome.BlockReason.PAUSED ->
                        "Reconocí ${name(outcome.event)}, pero estás en pausa. Cierra el puño 1 s para seguir."
                }
            is GestureOutcome.Rejected -> rejected(outcome.rejection)
        }

    fun screenshot(success: Boolean): String =
        if (success) "Android tomó la captura de pantalla." else "Android no tomó la captura de pantalla."

    fun dispatched(success: Boolean): String =
        if (success) {
            "Scroll enviado a la pantalla."
        } else {
            "Android no hizo el scroll: revisa que la accesibilidad de Manito siga activa."
        }

    private fun accepted(
        event: GestureEvent,
        practice: Boolean,
    ): String =
        when (event) {
            is GestureEvent.Scroll -> {
                val where = if (event.direction == Direction.UP) "arriba" else "abajo"
                val suffix = if (practice) " Se desliza el texto de prueba." else ""
                "Sí: scroll hacia $where.$suffix"
            }
            GestureEvent.Armed -> "Gestos armados: tienes unos segundos para hacer un gesto."
            GestureEvent.Disarmed -> "Gestos desarmados: pasó el tiempo sin gestos."
            GestureEvent.TogglePause -> "Reconocí el puño: pausa o reanudación."
            GestureEvent.OkSign -> "Sí: gesto OK, pido una captura de pantalla."
            else -> ""
        }

    private fun rejected(rejection: ScrollRejection): String =
        when (rejection.reason) {
            ScrollRejection.Reason.TOO_TILTED ->
                "No: el movimiento fue muy inclinado (${rejection.angleDegrees.toInt()}° de la vertical). " +
                    "Mueve la mano recta hacia arriba o hacia abajo."
            ScrollRejection.Reason.TOO_SHORT ->
                "No: el movimiento fue corto (${"%.1f".format(spanish, rejection.distance)} tamaños de mano). " +
                    "Muévela un poco más, como el largo de tu mano."
            ScrollRejection.Reason.TOO_SLOW -> "No: el movimiento fue muy lento. Muévela con más decisión."
        }

    private fun name(event: GestureEvent): String =
        when (event) {
            is GestureEvent.Scroll -> "un scroll"
            GestureEvent.TogglePause -> "el puño"
            GestureEvent.OkSign -> "el gesto OK"
            GestureEvent.Armed, GestureEvent.Disarmed -> "un gesto"
            else -> "un gesto"
        }
}
