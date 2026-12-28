package dev.manito.settings

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Si el modo desarrollador está activado: muestra el grabador de gestos en Ajustes. Queda guardado entre reinicios. */
class DeveloperPrefs(
    context: Context,
) {
    private val prefs = context.getSharedPreferences("desarrollador", Context.MODE_PRIVATE)
    private val mutable = MutableStateFlow(prefs.getBoolean(KEY, false))

    val enabled: StateFlow<Boolean> = mutable.asStateFlow()

    fun setEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY, enabled) }
        mutable.value = enabled
    }

    private companion object {
        const val KEY = "activo"
    }
}
