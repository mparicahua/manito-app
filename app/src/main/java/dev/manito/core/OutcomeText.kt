package dev.manito.core

import dev.manito.gestures.GestureOutcome

/** Frases en español para la pantalla de práctica, el registro y Logcat. */
object OutcomeText {
    fun describe(
        outcome: GestureOutcome,
        practice: Boolean = false,
    ): String = TODO("práctica: implementar después de las pruebas")

    fun dispatched(success: Boolean): String = TODO("práctica: implementar después de las pruebas")
}
