package dev.manito.core

import dev.manito.gestures.Direction
import dev.manito.gestures.GestureEvent
import dev.manito.gestures.GestureOutcome
import dev.manito.gestures.NavTarget
import dev.manito.gestures.ZoomDirection
import dev.manito.gestures.ScrollRejection
import java.util.Locale

/** Frases en español para la pantalla de práctica, el registro y Logcat. */
object OutcomeText {
    private val spanish = Locale.forLanguageTag("es")

    fun describe(
        outcome: GestureOutcome,
        practice: Boolean = false,
        actions: ActionMap = ActionMap(),
    ): String =
        when (outcome) {
            is GestureOutcome.Accepted -> accepted(outcome.event, practice, actions)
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

    fun tap(result: TapResult): String =
        when (result) {
            TapResult.DONE -> "Toque enviado a la pantalla."
            TapResult.FAILED -> "Android no hizo el toque: revisa que la accesibilidad de Manito siga activa."
            TapResult.OUTSIDE_TEST_BUTTON -> "El clic cayó fuera del botón de prueba: apunta al botón y vuelve a probar."
            TapResult.ON_SPHERE -> "No toqué: el cursor estaba sobre la esfera de Manito. Para abrir su menú, tócala con el dedo."
        }

    fun dispatched(success: Boolean): String =
        if (success) {
            "Scroll enviado a la pantalla."
        } else {
            "Android no hizo el scroll: revisa que la accesibilidad de Manito siga activa."
        }

    private fun accepted(
        event: GestureEvent,
        practice: Boolean,
        actions: ActionMap,
    ): String =
        when (event) {
            is GestureEvent.Scroll -> {
                val direction = if (event.steady) actions.scrollFor(event.direction) else event.direction
                if (direction == null) return "Sí: reconocí el gesto, pero lo tienes puesto para que no haga nada."
                val where = if (direction == Direction.UP) "arriba" else "abajo"
                val suffix = if (practice) " Se desliza el texto de prueba." else ""
                "Sí: scroll hacia $where.$suffix"
            }
            GestureEvent.Armed -> "Gestos armados: tienes unos segundos para hacer un gesto."
            GestureEvent.Disarmed -> "Gestos desarmados: pasó el tiempo sin gestos."
            GestureEvent.TogglePause -> "Reconocí el puño: pausa o reanudación."
            GestureEvent.OkSign -> quick("gesto OK", actions.quickFor(event), practice)
            is GestureEvent.CursorClick ->
                if (practice) "Sí: clic. En práctica solo toca si el cursor está sobre el botón de prueba." else "Sí: clic donde apunta el cursor."
            is GestureEvent.CursorMoved -> "Cursor en pantalla."
            GestureEvent.CursorHidden -> "Cursor escondido."
            is GestureEvent.Zoom -> {
                val what = if (event.direction == ZoomDirection.IN) "acerco con zoom" else "alejo con zoom"
                if (practice) "Sí: $what. En práctica no hago zoom en esta pantalla." else "Sí: $what."
            }
            is GestureEvent.Navigate ->
                quick(if (event.target == NavTarget.HOME) "pulgar arriba" else "pulgar abajo", actions.quickFor(event), practice)
            is GestureEvent.Volume -> if (event.direction == Direction.UP) "Sí: sube el volumen." else "Sí: baja el volumen."
        }

    /** Un gesto de acción rápida con la acción que el usuario le puso (diseño 17). */
    private fun quick(
        gesture: String,
        action: QuickAction?,
        practice: Boolean,
    ): String =
        when (action) {
            null, QuickAction.NONE -> "Sí: $gesture, pero lo tienes puesto para que no haga nada."
            QuickAction.SCREENSHOT -> "Sí: $gesture, pido una captura de pantalla."
            else -> {
                val what =
                    when (action) {
                        QuickAction.HOME -> "Inicio"
                        QuickAction.BACK -> "Volver"
                        QuickAction.RECENTS -> "apps recientes"
                        QuickAction.NOTIFICATIONS -> "notificaciones"
                        else -> "bloquear la pantalla"
                    }
                if (practice) "Sí: $gesture, $what. En práctica no salgo de esta pantalla." else "Sí: $gesture, $what."
            }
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
            is GestureEvent.CursorClick -> "el clic"
            is GestureEvent.Volume -> "el volumen"
            is GestureEvent.Navigate -> "el pulgar"
            is GestureEvent.Zoom -> "el zoom"
            GestureEvent.Armed, GestureEvent.Disarmed, is GestureEvent.CursorMoved, GestureEvent.CursorHidden -> "un gesto"
        }
}
