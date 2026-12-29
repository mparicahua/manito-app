package dev.manito.core

import dev.manito.gestures.NavTarget

/** Estado de la visión (design.md §6.3). */
enum class VisionState {
    OFF,
    STARTING,
    ACTIVE,
    PAUSED,
}

/** Por qué se apagó la visión la última vez. */
enum class OffReason {
    USER,
    NO_HAND,
    SCREEN_OFF,
    ERROR,
}

/** El estado de Manito que ven la app, el servicio de cámara y, más adelante, la esfera y el botón del menú rápido. */
data class ManitoState(
    val vision: VisionState = VisionState.OFF,
    /** Los gestos están armados con la pose de activación (RF-16). */
    val armed: Boolean = false,
    val handDetected: Boolean = false,
    /** El servicio de accesibilidad está conectado y puede hacer el scroll. */
    val accessibilityReady: Boolean = false,
    val lastOffReason: OffReason? = null,
    val lastError: String? = null,
)

/** Un rectángulo de la pantalla, en píxeles. */
data class ScreenArea(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {
    /** Si ([x], [y]) cae dentro, con [margin] de más por cada lado. */
    fun contains(
        x: Float,
        y: Float,
        margin: Float = 0f,
    ): Boolean = x >= left - margin && x <= right + margin && y >= top - margin && y <= bottom + margin
}

/** Acciones sobre otras apps; las hace el servicio de accesibilidad (design.md §7). */
interface GestureActions {
    /**
     * Desliza un dedo hacia arriba ([swipeUp]) o hacia abajo. [magnitude] es la velocidad del gesto de la mano en
     * tamaños de mano por segundo: más rápido, deslizamiento más corto y con más inercia. Con [area] el trazo cae
     * dentro de ese rectángulo (el texto de prueba de la pantalla de práctica); sin él, en el centro de la pantalla.
     * Con [steady] es un paso suave de la pose quieta: más corto y sin impulso al final, para encadenar varios.
     */
    fun scroll(
        swipeUp: Boolean,
        magnitude: Float,
        area: ScreenArea? = null,
        steady: Boolean = false,
    )

    /** Toma una captura de pantalla (RF-18). */
    fun screenshot()

    /** Muestra el cursor en ([x], [y]), coordenadas normalizadas de la pantalla; [pressed] = pulgar pegado (RF-7). */
    fun showCursor(
        x: Float,
        y: Float,
        pressed: Boolean,
    ) = Unit

    fun hideCursor() = Unit

    /**
     * Toca la pantalla en ([x], [y]), coordenadas normalizadas. Con [area] (el botón de prueba de la pantalla de
     * práctica) solo toca si el punto cae dentro.
     */
    fun tap(
        x: Float,
        y: Float,
        area: ScreenArea? = null,
        avoid: ScreenArea? = null,
    ) = Unit

    /** Un paso de zoom en el centro de la pantalla: dos dedos que se separan ([zoomIn]) o se juntan (RF-8). */
    fun zoom(zoomIn: Boolean) = Unit

    /** Va a Inicio o vuelve atrás (RF-15). */
    fun navigate(target: NavTarget) = Unit

    /** Sube ([up]) o baja un paso el volumen de lo que suena (RF-8). */
    fun volume(up: Boolean) = Unit

    /** Una acción del sistema elegida para un gesto (apps recientes, notificaciones, bloquear; diseño 17). */
    fun systemAction(action: QuickAction) = Unit
}

/** Cómo terminó un toque del cursor. */
enum class TapResult {
    DONE,
    FAILED,
    OUTSIDE_TEST_BUTTON,
    ON_SPHERE,
}
