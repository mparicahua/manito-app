package dev.manito.vision

import android.content.Context
import android.hardware.display.DisplayManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Size
import android.view.Display
import androidx.camera.core.CameraSelector
import androidx.camera.core.CameraState
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import dev.manito.core.FrameLimiter
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Cámara frontal con CameraX `ImageAnalysis` (design.md §4, T2.4): 640×480, RGBA_8888, solo el fotograma más
 * reciente, y como máximo [maxFps] análisis por segundo para cuidar la batería.
 *
 * La rotación de la imagen sigue a la de la pantalla, también si se gira el dispositivo con la visión encendida.
 * Esto importa en las tablets, cuya orientación natural es horizontal: con la rotación equivocada, un movimiento
 * vertical de la mano llega al motor como horizontal y nunca cuenta como scroll.
 */
class CameraSource(
    private val context: Context,
    private val lifecycleOwner: LifecycleOwner,
    maxFps: Int,
    private val analyzer: (ImageProxy) -> Unit,
) {
    private val limiter = FrameLimiter(maxFps)
    private val executor: ExecutorService = Executors.newSingleThreadExecutor()
    private val displayManager = context.getSystemService(DisplayManager::class.java)
    private var provider: ProcessCameraProvider? = null
    private var analysis: ImageAnalysis? = null

    private val displayListener =
        object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(displayId: Int) = Unit

            override fun onDisplayRemoved(displayId: Int) = Unit

            override fun onDisplayChanged(displayId: Int) {
                if (displayId == Display.DEFAULT_DISPLAY) analysis?.targetRotation = currentRotation()
            }
        }

    fun start(
        onReady: () -> Unit,
        onError: (String) -> Unit,
    ) {
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener(
            {
                try {
                    val cameraProvider = future.get()
                    provider = cameraProvider
                    if (!cameraProvider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)) {
                        onError("Este dispositivo no tiene cámara frontal")
                        return@addListener
                    }
                    val imageAnalysis =
                        ImageAnalysis
                            .Builder()
                            .setResolutionSelector(
                                ResolutionSelector
                                    .Builder()
                                    .setResolutionStrategy(
                                        ResolutionStrategy(
                                            Size(TARGET_WIDTH, TARGET_HEIGHT),
                                            ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER,
                                        ),
                                    ).build(),
                            ).setTargetRotation(currentRotation())
                            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                            .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                            .build()
                    imageAnalysis.setAnalyzer(executor) { image ->
                        if (limiter.shouldProcess(SystemClock.uptimeMillis())) analyzer(image) else image.close()
                    }
                    analysis = imageAnalysis
                    displayManager.registerDisplayListener(displayListener, Handler(Looper.getMainLooper()))
                    cameraProvider.unbindAll()
                    val camera = cameraProvider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_FRONT_CAMERA, imageAnalysis)
                    // Si otra app toma la cámara o falla, la visión se apaga con un aviso (RF-3.5).
                    camera.cameraInfo.cameraState.observe(lifecycleOwner) { state ->
                        val error = state.error ?: return@observe
                        if (state.type == CameraState.Type.CLOSED || error.type == CameraState.ErrorType.CRITICAL) {
                            onError(cameraErrorText(error.code))
                        }
                    }
                    onReady()
                } catch (e: Exception) {
                    onError(e.message ?: "No se pudo abrir la cámara")
                }
            },
            ContextCompat.getMainExecutor(context),
        )
    }

    private fun cameraErrorText(code: Int): String =
        when (code) {
            CameraState.ERROR_CAMERA_IN_USE, CameraState.ERROR_MAX_CAMERAS_IN_USE -> "Otra app está usando la cámara"
            CameraState.ERROR_CAMERA_DISABLED -> "La cámara está desactivada en este dispositivo"
            CameraState.ERROR_DO_NOT_DISTURB_MODE_ENABLED -> "El modo No molestar bloquea la cámara"
            else -> "La cámara dejó de funcionar"
        }

    fun stop() {
        displayManager.unregisterDisplayListener(displayListener)
        provider?.unbindAll()
        provider = null
        analysis = null
        executor.shutdown()
    }

    private fun currentRotation(): Int = displayManager.getDisplay(Display.DEFAULT_DISPLAY)?.rotation ?: 0

    private companion object {
        const val TARGET_WIDTH = 640
        const val TARGET_HEIGHT = 480
    }
}
