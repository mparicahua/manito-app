package dev.manito.settings

import android.content.Context
import androidx.core.content.edit
import dev.manito.core.ManitoSettings
import dev.manito.core.SettingsCodec
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Guarda los ajustes entre reinicios (RF-10.3) en `SharedPreferences`; el formato y los valores por defecto los decide
 * [SettingsCodec], que está probado sin Android.
 */
class SettingsRepository(
    context: Context,
) {
    private val prefs = context.getSharedPreferences("ajustes", Context.MODE_PRIVATE)
    private val mutable = MutableStateFlow(load())

    val settings: StateFlow<ManitoSettings> = mutable.asStateFlow()

    fun update(change: (ManitoSettings) -> ManitoSettings) {
        val next = change(mutable.value)
        prefs.edit { SettingsCodec.encode(next).forEach { (key, value) -> putString(key, value) } }
        mutable.value = next
    }

    private fun load(): ManitoSettings = SettingsCodec.decode(SettingsCodec.KEYS.associateWith { prefs.getString(it, null) })
}
