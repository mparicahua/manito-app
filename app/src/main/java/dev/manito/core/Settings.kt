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
    /** Las poses grabadas con la mano del usuario (diseño 16); van encima de las de fábrica. */
    val calibration: Calibration = Calibration.EMPTY,
) {
    fun engineConfig(base: EngineConfig = EngineConfig()): EngineConfig =
        base.copy(
            handPreference = hand,
            requireActivationPose = armedSeconds != null,
            activationWindowMs = (armedSeconds ?: DEFAULT_ARMED_SECONDS) * 1_000L,
            enabledGestures = GestureId.entries.toSet() - disabled,
            calibration = calibration,
        )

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

/** Guarda los ajustes como texto, para `SharedPreferences`. */
object SettingsCodec {
    const val HAND = "mano"
    const val ARMED = "armado"
    const val AUTO_OFF = "apagado"
    const val DISABLED = "desactivados"
    const val CALIBRATION = "calibracion"
    val KEYS = listOf(HAND, ARMED, AUTO_OFF, DISABLED, CALIBRATION)

    private const val ALWAYS = "siempre"
    private const val NEVER = "nunca"

    fun encode(settings: ManitoSettings): Map<String, String> =
        mapOf(
            HAND to settings.hand.name,
            ARMED to (settings.armedSeconds?.toString() ?: ALWAYS),
            AUTO_OFF to (settings.autoOffMinutes?.toString() ?: NEVER),
            DISABLED to settings.disabled.joinToString(",") { it.name },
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
        return ManitoSettings(hand, armed, autoOff, disabled, Calibration.decode(values[CALIBRATION]))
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
