package dev.manito.tile

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.util.Log
import dev.manito.ManitoApp
import dev.manito.R
import dev.manito.core.SphereTileAction
import dev.manito.core.TileLogic
import dev.manito.core.TileStatus
import dev.manito.ui.MainActivity

/**
 * Botón "Esfera" del menú rápido (pedido de Mharco, 2026-12-26): muestra u oculta la esfera flotante. No enciende ni
 * apaga la visión, que sigue con el botón "Manito"; con la esfera oculta los gestos siguen funcionando. En modo activo,
 * como el otro botón.
 */
class SphereTileService : TileService() {
    private val container get() = (application as ManitoApp).container

    override fun onStartListening() {
        super.onStartListening()
        refresh()
    }

    override fun onClick() {
        super.onClick()
        when (TileLogic.onSphereClick(status())) {
            SphereTileAction.HIDE -> container.spherePrefs.setVisible(false)
            SphereTileAction.SHOW -> container.spherePrefs.setVisible(true)
            SphereTileAction.OPEN_APP -> openApp()
        }
        refresh()
    }

    private fun status(): TileStatus =
        TileLogic.sphereStatus(container.spherePrefs.visible.value, container.controller.state.value.accessibilityReady)

    private fun refresh() {
        val tile = qsTile ?: return
        val status = status()
        tile.state =
            when (status) {
                TileStatus.ACTIVE -> Tile.STATE_ACTIVE
                TileStatus.INACTIVE -> Tile.STATE_INACTIVE
                TileStatus.UNAVAILABLE -> Tile.STATE_UNAVAILABLE
            }
        tile.label = getString(R.string.tile_sphere_label)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle =
                getString(
                    when (status) {
                        TileStatus.ACTIVE -> R.string.tile_sphere_visible
                        TileStatus.INACTIVE -> R.string.tile_sphere_hidden
                        TileStatus.UNAVAILABLE -> R.string.tile_sphere_no_accessibility
                    },
                )
        }
        tile.updateTile()
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun openApp() {
        val intent = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startActivityAndCollapse(PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE))
            } else {
                @Suppress("DEPRECATION")
                startActivityAndCollapse(intent)
            }
        } catch (e: RuntimeException) {
            Log.w("Manito", "El botón Esfera no pudo abrir la app", e)
        }
    }

    companion object {
        /** Pide a Android que vuelva a dibujar el botón porque la esfera se mostró, se ocultó o cambió la accesibilidad. */
        fun requestUpdate(context: Context) {
            runCatching { requestListeningState(context, ComponentName(context, SphereTileService::class.java)) }
        }
    }
}
