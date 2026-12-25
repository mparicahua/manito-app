package dev.manito.overlay

import android.content.Context
import androidx.core.content.edit
import dev.manito.core.SpherePosition
import dev.manito.core.SphereSide
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Lo que se recuerda de la esfera y del botón del menú rápido. Los ajustes completos con DataStore llegan en la
 * Fase 6; esto son tres valores sueltos.
 */
class SpherePrefs(
    context: Context,
) {
    private val prefs = context.getSharedPreferences("esfera", Context.MODE_PRIVATE)
    private val mutableVisible = MutableStateFlow(prefs.getBoolean(KEY_VISIBLE, true))

    /** Si el usuario quiere ver la esfera (se muestra cuando el servicio de accesibilidad está conectado). */
    val visible: StateFlow<Boolean> = mutableVisible.asStateFlow()

    fun setVisible(visible: Boolean) {
        prefs.edit { putBoolean(KEY_VISIBLE, visible) }
        mutableVisible.value = visible
    }

    /** Borde y altura relativa de la esfera (RF-2.2). */
    var position: SpherePosition
        get() {
            val side = prefs.getString(KEY_SIDE, null)?.let { runCatching { SphereSide.valueOf(it) }.getOrNull() }
            return if (side == null) SpherePosition.DEFAULT else SpherePosition(side, prefs.getFloat(KEY_Y, 0.4f))
        }
        set(value) =
            prefs.edit {
                putString(KEY_SIDE, value.side.name)
                putFloat(KEY_Y, value.yFraction)
            }

    /** Si ya se ofreció añadir el botón al menú rápido (RF-13.7). */
    var tileOffered: Boolean
        get() = prefs.getBoolean(KEY_TILE_OFFERED, false)
        set(value) = prefs.edit { putBoolean(KEY_TILE_OFFERED, value) }

    private companion object {
        const val KEY_VISIBLE = "visible"
        const val KEY_SIDE = "lado"
        const val KEY_Y = "altura"
        const val KEY_TILE_OFFERED = "boton_ofrecido"
    }
}
