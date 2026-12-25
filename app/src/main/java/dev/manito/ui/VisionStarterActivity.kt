package dev.manito.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.core.content.ContextCompat
import dev.manito.vision.VisionService

/**
 * Pantalla transparente que enciende la visión y se cierra enseguida (design.md §6, T3.3). Android 14+ no deja crear
 * el servicio de cámara desde segundo plano, pero sí desde una pantalla visible de la app; la esfera y el botón del
 * menú rápido abren esta pantalla, que inicia [VisionService] y desaparece sin animación. El usuario sigue en la app
 * que estaba usando.
 */
class VisionStarterActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            VisionService.start(this)
        } else {
            // Sin permiso de cámara se abre Manito para pedirlo.
            startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        finish()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
    }
}
