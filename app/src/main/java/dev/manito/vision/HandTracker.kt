package dev.manito.vision

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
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
 *
 * Para no cargar el dispositivo: usa la CPU de MediaPipe (XNNPACK), que no compite con la interfaz por la GPU, y
 * reutiliza el mismo bitmap en cada fotograma en vez de crear uno nuevo 15 veces por segundo.
 */
class HandTracker(
    context: Context,
    private val onFrame: (HandFrame) -> Unit,
    private val onError: (String) -> Unit,
    /** Manos que busca MediaPipe: dos solo con el zoom activo, que gasta algo más (RF-8). */
    private val maxHands: Int = 1,
) {
    @Volatile private var rotationDegrees = 0

    @Volatile private var lastTimestampMs = 0L
    private var reusableBitmap: Bitmap? = null
    private var rotatedBitmap: Bitmap? = null
    private val rotationPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val uprightFactory = HandFrameFactory(CoordinateMapper(rotationDegrees = 0, mirrored = true))
    private var statsWindowStart = 0L
    private var statsFrames = 0
    private var statsLatencySum = 0L

    private val recognizer: GestureRecognizer = createRecognizer(context)

    /** Recibe un fotograma de CameraX; siempre cierra la imagen. */
    fun analyze(image: ImageProxy) {
        val bitmap =
            try {
                rotationDegrees = image.imageInfo.rotationDegrees
                upright(copyToBitmap(image), rotationDegrees)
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

    /**
     * Copia la imagen a un bitmap que se reutiliza. MediaPipe copia los píxeles al recibir el fotograma, y el
     * análisis corre en un solo hilo, así que el mismo bitmap sirve para el siguiente.
     */
    private fun copyToBitmap(image: ImageProxy): Bitmap {
        val plane = image.planes.first()
        if (plane.rowStride != image.width * plane.pixelStride) return image.toBitmap()
        val bitmap =
            reusableBitmap?.takeIf { it.width == image.width && it.height == image.height }
                ?: Bitmap.createBitmap(image.width, image.height, Bitmap.Config.ARGB_8888).also { reusableBitmap = it }
        plane.buffer.rewind()
        bitmap.copyPixelsFromBuffer(plane.buffer)
        return bitmap
    }

    /**
     * Gira la imagen para que MediaPipe la vea derecha. El sensor de la cámara frontal suele estar montado de lado (en
     * la tablet en vertical llega girada 90°): sin girarla, sus gestos entrenados leen un pulgar a la izquierda como
     * pulgar abajo. Los puntos salen ya derechos, así que el mapeo después solo espeja.
     */
    private fun upright(
        source: Bitmap,
        degrees: Int,
    ): Bitmap {
        if (degrees == 0) return source
        val sideways = degrees == 90 || degrees == 270
        val width = if (sideways) source.height else source.width
        val height = if (sideways) source.width else source.height
        val target =
            rotatedBitmap?.takeIf { it.width == width && it.height == height }
                ?: Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { rotatedBitmap = it }
        val matrix =
            Matrix().apply {
                postRotate(degrees.toFloat())
                when (degrees) {
                    90 -> postTranslate(source.height.toFloat(), 0f)
                    180 -> postTranslate(source.width.toFloat(), source.height.toFloat())
                    270 -> postTranslate(0f, source.width.toFloat())
                }
            }
        Canvas(target).drawBitmap(source, matrix, rotationPaint)
        return target
    }

    private fun createRecognizer(context: Context): GestureRecognizer {
        Log.i(TAG, "MediaPipe usa la CPU")
        return GestureRecognizer.createFromOptions(context, options(Delegate.CPU))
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
            .setNumHands(maxHands)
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
        // La imagen ya llegó derecha a MediaPipe (ver upright): solo falta espejarla como la ve el usuario.
        val factory = uprightFactory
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
