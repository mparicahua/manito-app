package dev.manito.vision

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import dev.manito.core.ManitoController
import dev.manito.gestures.model.HandFrame
import dev.manito.gestures.recording.RecordingCodec
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Grabador de puntos de la mano para ajustar el motor con manos reales (RF-12, T2.7), en el modo desarrollador de
 * Ajustes. Guarda JSON (nunca imágenes) en Descargas/Manito, donde se ve con la app Archivos y se puede compartir; de
 * ahí se copian a `gesture-engine/src/test/resources/fixtures/`. Antes guardaba en `Android/data`, que Android 11 o
 * más esconde del usuario: por eso parecía que no grababa nada.
 *
 * Mientras graba, los gestos no actúan (como en Probar gestos), para que hacer la pose no mueva la pantalla.
 */
class LandmarkRecorder(
    private val context: Context,
    private val controller: ManitoController,
    private val scope: CoroutineScope,
) {
    sealed interface State {
        data object Idle : State

        data class Recording(
            val label: String,
            val seconds: Int,
        ) : State

        data class Saved(
            val fileName: String,
            val frames: Int,
            /** Fotogramas en los que se vio al menos una mano. */
            val framesWithHand: Int,
            /** Dónde quedó, para mostrarlo ("Descargas/Manito"). */
            val folder: String,
            /** Para compartir el archivo; `null` en Android 9, donde queda en la carpeta de la app. */
            val uri: Uri?,
        ) : State

        data class Failed(
            val message: String,
        ) : State
    }

    private val mutableState = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = mutableState.asStateFlow()

    /** Graba [durationMs] milisegundos de fotogramas con la etiqueta [label] (por ejemplo `puno_pausa`). */
    fun record(
        label: String,
        durationMs: Long = DEFAULT_DURATION_MS,
    ) {
        if (mutableState.value is State.Recording) return
        val cleanLabel = sanitize(label)
        val frames = mutableListOf<HandFrame>()
        val seconds = (durationMs / 1_000).toInt()
        mutableState.value = State.Recording(cleanLabel, seconds)
        controller.setPracticeMode(true)
        controller.setFrameListener { frame -> synchronized(frames) { frames += frame } }
        scope.launch {
            for (left in seconds - 1 downTo 0) {
                delay(1_000)
                if (left > 0) mutableState.value = State.Recording(cleanLabel, left)
            }
            controller.setFrameListener(null)
            controller.setPracticeMode(false)
            val captured = synchronized(frames) { frames.toList() }
            val withHand = captured.count { it.hands.isNotEmpty() }
            mutableState.value =
                when {
                    captured.isEmpty() -> State.Failed(NO_FRAMES)
                    withHand == 0 -> State.Failed(NO_HAND)
                    else ->
                        try {
                            withContext(Dispatchers.IO) { save(cleanLabel, captured, withHand) }
                        } catch (e: Exception) {
                            State.Failed(e.message ?: "No se pudo guardar la grabación")
                        }
                }
        }
    }

    private fun save(
        label: String,
        frames: List<HandFrame>,
        withHand: Int,
    ): State.Saved {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.ROOT).format(Date())
        val name = "${label}_$stamp.json"
        val json = RecordingCodec.encode(RecordingCodec.fromFrames(label, frames)) + "\n"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values =
                ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                    put(MediaStore.MediaColumns.MIME_TYPE, "application/json")
                    put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/$FOLDER")
                }
            val resolver = context.contentResolver
            val uri =
                resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: error("Android no dejó crear el archivo en Descargas")
            resolver.openOutputStream(uri)?.use { it.write(json.toByteArray()) } ?: error("No se pudo escribir el archivo")
            return State.Saved(name, frames.size, withHand, "Descargas/$FOLDER", uri)
        }
        // Android 9: Descargas pide permiso; queda en la carpeta de la app, que en esa versión sí se ve.
        val dir = File(context.getExternalFilesDir(null) ?: context.filesDir, "grabaciones").apply { mkdirs() }
        File(dir, name).writeText(json)
        return State.Saved(name, frames.size, withHand, "Android/data/${context.packageName}/files/grabaciones", null)
    }

    private fun sanitize(label: String): String =
        label
            .trim()
            .lowercase(Locale.ROOT)
            .replace(Regex("\\s+"), "_")
            .replace(Regex("[^\\p{L}\\p{N}_]"), "")
            .ifEmpty { "grabacion" }

    private companion object {
        const val DEFAULT_DURATION_MS = 5_000L
        const val FOLDER = "Manito"
        const val NO_FRAMES = "No llegó ningún fotograma: enciende la visión antes de grabar."
        const val NO_HAND = "No vi tu mano en ningún momento: ponla frente a la cámara y vuelve a grabar."
    }
}
