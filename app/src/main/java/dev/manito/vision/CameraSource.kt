package dev.manito.vision

import android.content.Context
import android.os.SystemClock
import android.util.Size
import androidx.camera.core.CameraSelector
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
 */
class CameraSource(
    private val context: Context,
    private val lifecycleOwner: LifecycleOwner,
    maxFps: Int,
    private val analyzer: (ImageProxy) -> Unit,
) {
    private val limiter = FrameLimiter(maxFps)
    private val executor: ExecutorService = Executors.newSingleThreadExecutor()
    private var provider: ProcessCameraProvider? = null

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
                    val analysis =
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
                            ).setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                            .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                            .build()
                    analysis.setAnalyzer(executor) { image ->
                        if (limiter.shouldProcess(SystemClock.uptimeMillis())) analyzer(image) else image.close()
                    }
                    cameraProvider.unbindAll()
                    cameraProvider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_FRONT_CAMERA, analysis)
                    onReady()
                } catch (e: Exception) {
                    onError(e.message ?: "No se pudo abrir la cámara")
                }
            },
            ContextCompat.getMainExecutor(context),
        )
    }

    fun stop() {
        provider?.unbindAll()
        provider = null
        executor.shutdown()
    }

    private companion object {
        const val TARGET_WIDTH = 640
        const val TARGET_HEIGHT = 480
    }
}
