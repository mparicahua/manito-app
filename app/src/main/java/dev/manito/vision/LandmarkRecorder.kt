package dev.manito.vision

import android.content.Context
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
 * Grabador de puntos de la mano para las pruebas del motor (RF-12, T2.7). Solo se muestra en la compilación de
 * depuración. Guarda JSON (nunca imágenes) en `Android/data/dev.manito/files/grabaciones/`, de donde se copian a
 * `gesture-engine/src/test/resources/fixtures/`.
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
        ) : State

        data class Saved(
            val fileName: String,
            val frames: Int,
        ) : State

        data class Failed(
            val message: String,
        ) : State
    }

    private val mutableState = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = mutableState.asStateFlow()

    /** Graba [durationMs] milisegundos de fotogramas con la etiqueta [label] (por ejemplo `scroll_arriba`). */
    fun record(
        label: String,
        durationMs: Long = DEFAULT_DURATION_MS,
    ) {
        if (mutableState.value is State.Recording) return
        val cleanLabel = sanitize(label)
        val frames = mutableListOf<HandFrame>()
        mutableState.value = State.Recording(cleanLabel)
        controller.setFrameListener { frame -> synchronized(frames) { frames += frame } }
        scope.launch {
            delay(durationMs)
            controller.setFrameListener(null)
            val captured = synchronized(frames) { frames.toList() }
            mutableState.value =
                try {
                    val file = withContext(Dispatchers.IO) { save(cleanLabel, captured) }
                    State.Saved(file.name, captured.size)
                } catch (e: Exception) {
                    State.Failed(e.message ?: "No se pudo guardar la grabación")
                }
        }
    }

    private fun save(
        label: String,
        frames: List<HandFrame>,
    ): File {
        val dir = File(context.getExternalFilesDir(null) ?: context.filesDir, "grabaciones").apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.ROOT).format(Date())
        val file = File(dir, "${label}_$stamp.json")
        file.writeText(RecordingCodec.encode(RecordingCodec.fromFrames(label, frames)) + "\n")
        return file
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
    }
}
