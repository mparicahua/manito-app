package dev.manito.vision

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import dev.manito.ManitoApp
import dev.manito.R
import dev.manito.core.ManitoState
import dev.manito.core.VisionState
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/**
 * Servicio en primer plano de tipo cámara (design.md §6, T2.3). Abre la cámara frontal, pasa cada fotograma por
 * MediaPipe y entrega los puntos de la mano al controlador. Se apaga solo cuando el controlador pasa a Apagada
 * (botón, notificación, apagado automático o pantalla apagada).
 *
 * En esta fase se inicia desde un botón de la app, con la pantalla visible (requisito de Android 14 para los
 * servicios de cámara). La esfera y el menú rápido llegan en la Fase 3.
 */
class VisionService : LifecycleService() {
    private val controller get() = (application as ManitoApp).container.controller
    private var camera: CameraSource? = null
    private var tracker: HandTracker? = null
    private var visionWasOn = false

    private val screenOffReceiver =
        object : BroadcastReceiver() {
            override fun onReceive(
                context: Context,
                intent: Intent,
            ) {
                controller.onScreenOff()
            }
        }

    override fun onCreate() {
        super.onCreate()
        createChannel()
        lifecycleScope.launch {
            controller.state.collect { state ->
                if (state.vision != VisionState.OFF) {
                    visionWasOn = true
                } else if (visionWasOn) {
                    stopSelf()
                }
            }
        }
        // La notificación dice si los gestos están armados y qué pasó con el último gesto: en otra app es la única
        // forma de saberlo sin la computadora.
        lifecycleScope.launch {
            combine(controller.state, controller.log) { state, log -> Triple(state.vision, state.armed, log.firstOrNull()?.text) }
                .distinctUntilChanged()
                .collect { (vision, _, _) ->
                    if (vision == VisionState.ACTIVE || vision == VisionState.PAUSED) {
                        getSystemService(NotificationManager::class.java)
                            .notify(NOTIFICATION_ID, buildNotification(controller.state.value))
                    }
                }
        }
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        super.onStartCommand(intent, flags, startId)
        if (intent?.action == ACTION_STOP) {
            controller.stopVision()
            stopSelf()
            return START_NOT_STICKY
        }
        if (camera != null) return START_NOT_STICKY

        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            buildNotification(controller.state.value),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA else 0,
        )
        controller.onVisionStarting()
        try {
            val maxHands = (application as ManitoApp).container.settings.settings.value.maxHands
            val handTracker = HandTracker(this, controller::onHandFrame, { controller.onCameraError(it) }, maxHands)
            tracker = handTracker
            camera =
                CameraSource(this, this, MAX_FPS, handTracker::analyze).also {
                    it.start(onReady = controller::onCameraReady, onError = controller::onCameraError)
                }
        } catch (e: Exception) {
            controller.onCameraError(e.message ?: "No se pudo iniciar MediaPipe")
            stopSelf()
            return START_NOT_STICKY
        }
        ContextCompat.registerReceiver(
            this,
            screenOffReceiver,
            IntentFilter(Intent.ACTION_SCREEN_OFF),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        camera?.stop()
        camera = null
        tracker?.close()
        tracker = null
        runCatching { unregisterReceiver(screenOffReceiver) }
        controller.stopVision()
        super.onDestroy()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel =
                NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.notification_channel),
                    NotificationManager.IMPORTANCE_LOW,
                )
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun buildNotification(state: ManitoState): android.app.Notification {
        val status =
            getString(
                when {
                    state.vision == VisionState.PAUSED -> R.string.notification_paused
                    state.vision == VisionState.ACTIVE && state.armed -> R.string.notification_armed
                    state.vision == VisionState.ACTIVE -> R.string.notification_disarmed
                    else -> R.string.notification_text
                },
            )
        val last = controller.log.value.firstOrNull()?.text
        val details = if (last != null) "$status\n${getString(R.string.notification_last, last)}" else status
        return NotificationCompat
            .Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_hand)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(status)
            .setStyle(NotificationCompat.BigTextStyle().bigText(details))
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .addAction(
                0,
                getString(R.string.notification_turn_off),
                PendingIntent.getService(
                    this,
                    0,
                    Intent(this, VisionService::class.java).setAction(ACTION_STOP),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                ),
            ).build()
    }

    companion object {
        private const val CHANNEL_ID = "vision"
        private const val NOTIFICATION_ID = 1
        private const val MAX_FPS = 15
        private const val ACTION_STOP = "dev.manito.action.STOP_VISION"

        /** Enciende la visión. Llamar con una pantalla de la app visible (Android 14+). */
        fun start(context: Context) {
            ContextCompat.startForegroundService(context, Intent(context, VisionService::class.java))
        }

        fun stop(context: Context) {
            context.startService(Intent(context, VisionService::class.java).setAction(ACTION_STOP))
        }
    }
}
