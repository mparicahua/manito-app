package dev.manito.core

import dev.manito.gestures.EngineConfig
import dev.manito.gestures.GestureId
import dev.manito.gestures.HandPreference

/** Ajustes que elige el usuario (RF-10, RF-16, RF-17). */
data class ManitoSettings(
    val hand: HandPreference = HandPreference.BOTH,
    /** Segundos que los gestos quedan armados; `null` = siempre armado, sin pose de activación (RF-16.8). */
    val armedSeconds: Int? = 10,
    /** Minutos sin mano antes de apagar la visión; `null` = nunca (RF-3). */
    val autoOffMinutes: Int? = 2,
    /** Gestos desactivados en la pantalla Gestos (RF-9). */
    val disabled: Set<GestureId> = emptySet(),
) {
    fun engineConfig(base: EngineConfig = EngineConfig()): EngineConfig = base

    /** Cuántas manos busca la cámara. */
    val maxHands: Int get() = 1

    companion object {
        val ARMED_OPTIONS: List<Int?> = listOf(5, 10, 30, null)
        val AUTO_OFF_OPTIONS: List<Int?> = listOf(2, 5, 10, null)
    }
}

/** Guarda los ajustes como texto, para `SharedPreferences`. */
object SettingsCodec {
    const val HAND = "mano"
    const val ARMED = "armado"
    const val AUTO_OFF = "apagado"
    const val DISABLED = "desactivados"

    fun encode(settings: ManitoSettings): Map<String, String> = emptyMap()

    fun decode(values: Map<String, String?>): ManitoSettings = ManitoSettings()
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
    val entries: List<CatalogEntry> = emptyList()

    fun filter(category: GestureCategory?): List<CatalogEntry> = entries

    fun activeCount(settings: ManitoSettings): Int = 0

    fun toggle(
        settings: ManitoSettings,
        id: GestureId,
    ): ManitoSettings = settings
}
