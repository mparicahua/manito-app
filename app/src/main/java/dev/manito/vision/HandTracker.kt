package dev.manito.vision

import android.content.Context
import android.os.SystemClock
import android.util.Log
import androidx.camera.core.ImageProxy
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.framework.image.MPImage
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.gesturerecognizer.GestureRecognizer
import com.google.mediapipe.tasks.vision.gesturerecognizer.GestureRecognizerResult
import dev.manito.core.CoordinateMapper
import dev.manito.core.HandFrameFactory
import dev.manito.core.RawHand
import dev.manito.gestures.model.HandFrame

/**
 * Envoltura de MediaPipe `GestureRecognizer` en modo `LIVE_STREAM` (design.md §4, T2.5). Traduce cada resultado a
 * un [HandFrame] con los puntos en la vista del usuario y registra en Logcat (etiqueta `Manito`) los fotogramas por
 * segundo, la latencia y la lateralidad, para medirlos en el celular (T2.8).
 */
class HandTracker(
    context: Context,
    private val onFrame: (HandFrame) -> Unit,
    private val onError: (String) -> Unit,
) {
    @Volatile private var rotationDegrees = 0

    @Volatile private var lastTimestampMs = 0L
    private var statsWindowStart = 0L
    private var statsFrames = 0
    private var statsLatencySum = 0L

    private val recognizer: GestureRecognizer = createRecognizer(context)

    /** Recibe un fotograma de CameraX; siempre cierra la imagen. */
    fun analyze(image: ImageProxy) {
        val bitmap =
            try {
                rotationDegrees = image.imageInfo.rotationDegrees
                image.toBitmap()
            } finally {
                image.close()
            }
        var timestamp = SystemClock.uptimeMillis()
        if (timestamp <= lastTimestampMs) timestamp = lastTimestampMs + 1
        lastTimestampMs = timestamp
        recognizer.recognizeAsync(BitmapImageBuilder(bitmap).build(), timestamp)
    }

    fun close() {
        recognizer.close()
    }

    private fun createRecognizer(context: Context): GestureRecognizer =
        try {
            GestureRecognizer.createFromOptions(context, options(Delegate.GPU))
        } catch (e: Exception) {
            Log.w(TAG, "GPU no disponible para MediaPipe, uso CPU: ${e.message}")
            GestureRecognizer.createFromOptions(context, options(Delegate.CPU))
        }

    private fun options(delegate: Delegate) =
        GestureRecognizer.GestureRecognizerOptions
            .builder()
            .setBaseOptions(
                BaseOptions
                    .builder()
                    .setModelAssetPath(MODEL)
                    .setDelegate(delegate)
                    .build(),
            ).setRunningMode(RunningMode.LIVE_STREAM)
            .setNumHands(1)
            .setMinHandDetectionConfidence(MIN_CONFIDENCE)
            .setMinHandPresenceConfidence(MIN_CONFIDENCE)
            .setMinTrackingConfidence(MIN_CONFIDENCE)
            .setResultListener(::onResult)
            .setErrorListener { e -> onError(e.message ?: "Error de MediaPipe") }
            .build()

    private fun onResult(
        result: GestureRecognizerResult,
        @Suppress("UNUSED_PARAMETER") input: MPImage,
    ) {
        val raws =
            result.landmarks().mapIndexed { i, points ->
                val handedness = result.handedness().getOrNull(i)?.firstOrNull()
                val gesture = result.gestures().getOrNull(i)?.firstOrNull()
                RawHand(
                    points = points.map { Triple(it.x(), it.y(), it.z()) },
                    handednessLabel = handedness?.categoryName() ?: "Right",
                    handednessScore = handedness?.score() ?: 0f,
                    gestureName = gesture?.categoryName(),
                    gestureScore = gesture?.score() ?: 0f,
                )
            }
        val factory = HandFrameFactory(CoordinateMapper(rotationDegrees, mirrored = true))
        val frame = factory.create(result.timestampMs(), raws)
        logStats(result.timestampMs(), frame)
        onFrame(frame)
    }

    private fun logStats(
        frameTimestampMs: Long,
        frame: HandFrame,
    ) {
        val now = SystemClock.uptimeMillis()
        if (statsWindowStart == 0L) statsWindowStart = now
        statsFrames++
        statsLatencySum += now - frameTimestampMs
        if (now - statsWindowStart >= STATS_WINDOW_MS) {
            val fps = statsFrames * 1000f / (now - statsWindowStart)
            val latency = statsLatencySum / statsFrames
            val hand = frame.hands.firstOrNull()
            val handText = hand?.let { "mano=${it.handedness} (${"%.2f".format(it.handednessScore)})" } ?: "sin mano"
            Log.i(TAG, "fps=${"%.1f".format(fps)} latencia=${latency}ms rotación=$rotationDegrees $handText")
            statsWindowStart = now
            statsFrames = 0
            statsLatencySum = 0
        }
    }

    private companion object {
        const val TAG = "Manito"
        const val MODEL = "gesture_recognizer.task"
        const val MIN_CONFIDENCE = 0.5f
        const val STATS_WINDOW_MS = 1_000L
    }
}
