package dev.manito.core

import dev.manito.gestures.EngineConfig
import dev.manito.gestures.GestureId
import dev.manito.gestures.HandPreference
import dev.manito.gestures.calibration.Calibration

/** Ajustes que elige el usuario (RF-10, RF-16, RF-17). */
data class ManitoSettings(
    val hand: HandPreference = HandPreference.BOTH,
    /** Segundos que los gestos quedan armados; `null` = siempre armado, sin pose de activación (RF-16.8). */
    val armedSeconds: Int? = 10,
    /** Minutos sin mano antes de apagar la visión; `null` = nunca (RF-3). */
    val autoOffMinutes: Int? = 2,
    /** Gestos desactivados en la pantalla Gestos (RF-9). */
    val disabled: Set<GestureId> = emptySet(),
    /** Cuánto hay que sostener cada pose antes de que actúe (RF-10). */
    val sensitivity: Sensitivity = Sensitivity.MEDIUM,
    /** Una vibración corta cuando un gesto actúa. */
    val vibrate: Boolean = true,
    /** Tamaño de la esfera flotante. */
    val sphereSize: SphereSize = SphereSize.NORMAL,
    /** Qué acción hace cada gesto que se puede cambiar (diseño 17). */
    val actions: ActionMap = ActionMap(),
    /** Las poses grabadas con la mano del usuario (diseño 16); van encima de las de fábrica. */
    val calibration: Calibration = Calibration.EMPTY,
) {
    fun engineConfig(base: EngineConfig = EngineConfig()): EngineConfig {
        val k = sensitivity.holdFactor
        fun hold(ms: Long) = (ms * k).toLong()
        return base.copy(
            handPreference = hand,
            requireActivationPose = armedSeconds != null,
            activationWindowMs = (armedSeconds ?: DEFAULT_ARMED_SECONDS) * 1_000L,
            enabledGestures = GestureId.entries.toSet() - disabled,
            armHoldMs = hold(base.armHoldMs),
            pauseHoldMs = hold(base.pauseHoldMs),
            navHoldMs = hold(base.navHoldMs),
            okHoldMs = hold(base.okHoldMs),
            poseScrollHoldMs = hold(base.poseScrollHoldMs),
            poseScrollZoomHoldMs = hold(base.poseScrollZoomHoldMs),
            volumeHoldMs = hold(base.volumeHoldMs),
            zoomHoldMs = hold(base.zoomHoldMs),
            calibration = calibration,
        )
    }

    /** Cuántas manos busca la cámara: dos solo con el zoom activo, que gasta algo más de batería. */
    val maxHands: Int get() = if (GestureId.ZOOM in disabled) 1 else 2

    companion object {
        val ARMED_OPTIONS: List<Int?> = listOf(5, 10, 30, null)
        val AUTO_OFF_OPTIONS: List<Int?> = listOf(2, 5, 10, null)
        const val DEFAULT_ARMED_SECONDS = 10
        const val MIN_ARMED_SECONDS = 5
        const val MAX_ARMED_SECONDS = 30
    }
}

/**
 * Sensibilidad de los gestos: cuánto hay que sostener cada pose. Alta reconoce antes, pero se dispara más fácil sin
 * querer; baja pide sostener más.
 */
enum class Sensitivity(
    val holdFactor: Float,
) {
    LOW(1.5f),
    MEDIUM(1f),
    HIGH(0.7f),
}

/** Tamaños de la esfera, en dp del círculo (diseño "Ajustes": Chica, Normal, Grande). */
enum class SphereSize(
    val dp: Int,
) {
    SMALL(44),
    NORMAL(56),
    LARGE(68),
}

/** Guarda los ajustes como texto, para `SharedPreferences`. */
object SettingsCodec {
    const val HAND = "mano"
    const val ARMED = "armado"
    const val AUTO_OFF = "apagado"
    const val DISABLED = "desactivados"
    const val SENSITIVITY = "sensibilidad"
    const val VIBRATE = "vibrar"
    const val SPHERE_SIZE = "tamano_esfera"
    const val ACTIONS = "acciones"
    const val CALIBRATION = "calibracion"
    val KEYS = listOf(HAND, ARMED, AUTO_OFF, DISABLED, SENSITIVITY, VIBRATE, SPHERE_SIZE, ACTIONS, CALIBRATION)

    private const val ALWAYS = "siempre"
    private const val NEVER = "nunca"

    fun encode(settings: ManitoSettings): Map<String, String> =
        mapOf(
            HAND to settings.hand.name,
            ARMED to (settings.armedSeconds?.toString() ?: ALWAYS),
            AUTO_OFF to (settings.autoOffMinutes?.toString() ?: NEVER),
            DISABLED to settings.disabled.joinToString(",") { it.name },
            SENSITIVITY to settings.sensitivity.name,
            VIBRATE to settings.vibrate.toString(),
            SPHERE_SIZE to settings.sphereSize.name,
            ACTIONS to settings.actions.encode(),
            CALIBRATION to settings.calibration.encode(),
        )

    /** Lee lo guardado; lo que falte o no se entienda (una versión vieja, un valor roto) vuelve a su valor por defecto. */
    fun decode(values: Map<String, String?>): ManitoSettings {
        val defaults = ManitoSettings()
        val hand = HandPreference.entries.firstOrNull { it.name == values[HAND] } ?: defaults.hand
        val armed =
            when (val raw = values[ARMED]) {
                null -> defaults.armedSeconds
                ALWAYS -> null
                else ->
                    raw.toIntOrNull()?.coerceIn(ManitoSettings.MIN_ARMED_SECONDS, ManitoSettings.MAX_ARMED_SECONDS)
                        ?: defaults.armedSeconds
            }
        val autoOff =
            when (val raw = values[AUTO_OFF]) {
                null -> defaults.autoOffMinutes
                NEVER -> null
                else -> raw.toIntOrNull()?.takeIf { it > 0 } ?: defaults.autoOffMinutes
            }
        val disabled =
            values[DISABLED]
                .orEmpty()
                .split(",")
                .mapNotNull { name -> GestureId.entries.firstOrNull { it.name == name.trim() } }
                .toSet()
        val sensitivity = Sensitivity.entries.firstOrNull { it.name == values[SENSITIVITY] } ?: defaults.sensitivity
        val vibrate = values[VIBRATE]?.toBooleanStrictOrNull() ?: defaults.vibrate
        val sphereSize = SphereSize.entries.firstOrNull { it.name == values[SPHERE_SIZE] } ?: defaults.sphereSize
        return ManitoSettings(
            hand,
            armed,
            autoOff,
            disabled,
            sensitivity,
            vibrate,
            sphereSize,
            ActionMap.decode(values[ACTIONS]),
            Calibration.decode(values[CALIBRATION]),
        )
    }
}

/** Categorías de la pantalla Gestos, como en el diseño. */
enum class GestureCategory {
    NAVIGATE,
    SYSTEM,
    TOUCH,
    MEDIA,
    VISION,
}

/** Una fila de la pantalla Gestos. */
data class CatalogEntry(
    val id: GestureId,
    val category: GestureCategory,
)

/** Lo que muestra la pantalla Gestos (RF-9). */
object GestureCatalog {
    val entries: List<CatalogEntry> =
        GestureId.entries.map { id ->
            val category =
                when (id) {
                    GestureId.SCROLL -> GestureCategory.NAVIGATE
                    GestureId.NAVIGATION, GestureId.SCREENSHOT -> GestureCategory.SYSTEM
                    GestureId.CURSOR, GestureId.ZOOM -> GestureCategory.TOUCH
                    GestureId.VOLUME -> GestureCategory.MEDIA
                    GestureId.PAUSE -> GestureCategory.VISION
                }
            CatalogEntry(id, category)
        }.sortedBy { it.category.ordinal }

    /** Las filas de una categoría; `null` = Todos. */
    fun filter(category: GestureCategory?): List<CatalogEntry> = entries.filter { category == null || it.category == category }

    fun activeCount(settings: ManitoSettings): Int = entries.count { it.id !in settings.disabled }

    fun toggle(
        settings: ManitoSettings,
        id: GestureId,
    ): ManitoSettings = settings.copy(disabled = if (id in settings.disabled) settings.disabled - id else settings.disabled + id)
}
