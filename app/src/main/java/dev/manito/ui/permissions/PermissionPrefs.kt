package dev.manito.ui.permissions

import android.content.Context
import androidx.core.content.edit
import dev.manito.core.ConsentDecision

/** Lo que se recuerda del recorrido de permisos (RF-14.3): la decisión de Accesibilidad y si el recorrido terminó. */
class PermissionPrefs(
    context: Context,
) {
    private val prefs = context.getSharedPreferences("permisos", Context.MODE_PRIVATE)

    var accessibilityDecision: ConsentDecision
        get() = ConsentDecision.parse(prefs.getString(KEY_DECISION, null))
        set(value) = prefs.edit { putString(KEY_DECISION, value.name) }

    var flowFinished: Boolean
        get() = prefs.getBoolean(KEY_FINISHED, false)
        set(value) = prefs.edit { putBoolean(KEY_FINISHED, value) }

    var skippedNotifications: Boolean
        get() = prefs.getBoolean(KEY_SKIPPED_NOTIFICATIONS, false)
        set(value) = prefs.edit { putBoolean(KEY_SKIPPED_NOTIFICATIONS, value) }

    private companion object {
        const val KEY_DECISION = "accesibilidad"
        const val KEY_FINISHED = "recorrido_terminado"
        const val KEY_SKIPPED_NOTIFICATIONS = "notificaciones_saltadas"
    }
}
