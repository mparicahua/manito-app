package dev.manito.tile

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.util.Log
import androidx.core.content.ContextCompat
import dev.manito.ManitoApp
import dev.manito.R
import dev.manito.core.TileAction
import dev.manito.core.TileLogic
import dev.manito.core.TileStatus
import dev.manito.ui.MainActivity
import dev.manito.ui.VisionStarterActivity

/**
 * Botón "Manito" del menú rápido de Android (RF-13, design.md §6.1, T3.6). En modo activo: solo se actualiza cuando
 * la app lo pide con [requestUpdate], así no gasta nada mientras el menú está cerrado.
 */
class ManitoTileService : TileService() {
    private val controller get() = (application as ManitoApp).container.controller

    override fun onStartListening() {
        super.onStartListening()
        refresh()
    }

    override fun onClick() {
        super.onClick()
        when (TileLogic.onClick(status())) {
            TileAction.STOP_VISION -> controller.stopVision()
            TileAction.START_VISION -> if (isLocked) unlockAndRun { open(VisionStarterActivity::class.java) } else open(VisionStarterActivity::class.java)
            TileAction.OPEN_APP -> open(MainActivity::class.java)
        }
        refresh()
    }

    private fun status(): TileStatus {
        val camera = ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        return TileLogic.status(controller.state.value.vision, camera)
    }

    private fun refresh() {
        val tile = qsTile ?: return
        val status = status()
        tile.state =
            when (status) {
                TileStatus.ACTIVE -> Tile.STATE_ACTIVE
                TileStatus.INACTIVE -> Tile.STATE_INACTIVE
                TileStatus.UNAVAILABLE -> Tile.STATE_UNAVAILABLE
            }
        tile.label = getString(R.string.tile_label)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle =
                getString(
                    when (status) {
                        TileStatus.ACTIVE -> R.string.tile_on
                        TileStatus.INACTIVE -> R.string.tile_off
                        TileStatus.UNAVAILABLE -> R.string.tile_no_camera
                    },
                )
        }
        tile.updateTile()
    }

    /** Abre una pantalla de la app y cierra el menú rápido. */
    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun open(activity: Class<*>) {
        val intent = Intent(this, activity).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startActivityAndCollapse(PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE))
            } else {
                @Suppress("DEPRECATION")
                startActivityAndCollapse(intent)
            }
        } catch (e: RuntimeException) {
            Log.w("Manito", "El botón del menú rápido no pudo abrir la app", e)
        }
    }

    companion object {
        /** Pide a Android que vuelva a dibujar el botón porque cambió el estado de la visión. */
        fun requestUpdate(context: Context) {
            runCatching { requestListeningState(context, ComponentName(context, ManitoTileService::class.java)) }
        }
    }
}
