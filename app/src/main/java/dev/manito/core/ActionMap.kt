package dev.manito.core

import dev.manito.gestures.Direction
import dev.manito.gestures.GestureEvent
import dev.manito.gestures.NavTarget

/** Lo que puede hacer un gesto de una sola vez (pulgar arriba, pulgar abajo, OK). */
enum class QuickAction {
    HOME,
    BACK,
    RECENTS,
    SCREENSHOT,
    NOTIFICATIONS,
    LOCK_SCREEN,
    NONE,
}

/** Lo que puede hacer un gesto de scroll sostenido (índice arriba, paz). */
enum class ScrollAction {
    PAGE_UP,
    PAGE_DOWN,
    NONE,
}

/**
 * Los gestos a los que el usuario les puede cambiar la acción (diseño 17). El puño siempre pausa, para poder parar todo,
 * y tres dedos, "te quiero" y los dos índices hacen cosas que no se pueden pasar a otro gesto (volumen, cursor, zoom).
 */
enum class ActionGesture(
    val options: List<Any>,
) {
    THUMB_UP(QuickAction.entries),
    THUMB_DOWN(QuickAction.entries),
    OK(QuickAction.entries),
    POINTING_UP(ScrollAction.entries),
    VICTORY(ScrollAction.entries),
}

/** Qué acción hace cada gesto que se puede cambiar. Lo que no se cambia queda como de fábrica. */
data class ActionMap(
    private val chosen: Map<ActionGesture, Any> = emptyMap(),
) {
    /** La acción de [gesture]: la elegida o, si no, la de fábrica. */
    fun of(gesture: ActionGesture): Any = chosen[gesture] ?: FACTORY.getValue(gesture)

    /** Cambia la acción de [gesture]; una que no le va se ignora. Elegir la de fábrica borra el cambio. */
    fun with(
        gesture: ActionGesture,
        action: Any,
    ): ActionMap =
        when {
            action !in gesture.options -> this
            action == FACTORY[gesture] -> copy(chosen = chosen - gesture)
            else -> copy(chosen = chosen + (gesture to action))
        }

    val isFactory: Boolean get() = chosen.isEmpty()

    /** La acción rápida que toca para [event] (pulgar arriba o abajo, OK), o `null` si no es uno de esos. */
    fun quickFor(event: GestureEvent): QuickAction? =
        when (event) {
            is GestureEvent.Navigate ->
                of(if (event.target == NavTarget.HOME) ActionGesture.THUMB_UP else ActionGesture.THUMB_DOWN) as QuickAction
            GestureEvent.OkSign -> of(ActionGesture.OK) as QuickAction
            else -> null
        }

    /**
     * Hacia dónde va la página con el scroll por pose: [direction] es la del motor (arriba = índice, abajo = paz).
     * `null` = ese gesto no hace nada.
     */
    fun scrollFor(direction: Direction): Direction? {
        val gesture = if (direction == Direction.UP) ActionGesture.POINTING_UP else ActionGesture.VICTORY
        return when (of(gesture) as ScrollAction) {
            ScrollAction.PAGE_UP -> Direction.UP
            ScrollAction.PAGE_DOWN -> Direction.DOWN
            ScrollAction.NONE -> null
        }
    }

    /** Texto para `SharedPreferences`: solo lo cambiado, como `THUMB_UP=RECENTS,OK=NONE`. */
    fun encode(): String = chosen.entries.joinToString(",") { (gesture, action) -> "${gesture.name}=${(action as Enum<*>).name}" }

    companion object {
        val FACTORY: Map<ActionGesture, Any> =
            mapOf(
                ActionGesture.THUMB_UP to QuickAction.HOME,
                ActionGesture.THUMB_DOWN to QuickAction.BACK,
                ActionGesture.OK to QuickAction.SCREENSHOT,
                ActionGesture.POINTING_UP to ScrollAction.PAGE_UP,
                ActionGesture.VICTORY to ScrollAction.PAGE_DOWN,
            )

        /** Lee lo guardado; un gesto o una acción que no se entienda se deja de fábrica. */
        fun decode(text: String?): ActionMap =
            text
                .orEmpty()
                .split(",")
                .mapNotNull { pair ->
                    val (gestureName, actionName) = pair.split("=").takeIf { it.size == 2 } ?: return@mapNotNull null
                    val gesture = ActionGesture.entries.firstOrNull { it.name == gestureName.trim() } ?: return@mapNotNull null
                    val action = gesture.options.firstOrNull { (it as Enum<*>).name == actionName.trim() } ?: return@mapNotNull null
                    gesture to action
                }.fold(ActionMap()) { map, (gesture, action) -> map.with(gesture, action) }
    }
}
