package dev.manito.report

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import dev.manito.core.AccuracyLog
import dev.manito.core.ManitoController
import dev.manito.core.PracticePose
import dev.manito.core.TestAngle
import dev.manito.core.TestAttempt
import dev.manito.core.TestDistance
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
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
 * La prueba de precisión de Probar gestos (T7.1): guarda cada intento y sus puntos de la mano en la carpeta de la app,
 * para no perderlos si Android la cierra, y exporta el reporte y los puntos a Descargas/Manito.
 */
class AccuracyStore(
    private val context: Context,
    private val controller: ManitoController,
    private val scope: CoroutineScope,
) {
    /** Cómo terminó la última exportación. */
    sealed interface Export {
        data object Idle : Export

        data object Saving : Export

        data class Saved(
            val folder: String,
            val uris: List<Uri>,
        ) : Export

        data class Failed(
            val message: String,
        ) : Export
    }

    private val dir = File(context.filesDir, "precision").apply { mkdirs() }
    private val attemptsFile = File(dir, "intentos.csv")
    private val pointsFile = File(dir, "puntos.jsonl")
    private val lock = Any()
    private val log = AccuracyLog.fromCsv(attemptsFile.takeIf { it.exists() }?.readText())

    private val mutableAttempts = MutableStateFlow(log.attempts)
    val attempts: StateFlow<List<TestAttempt>> = mutableAttempts.asStateFlow()

    private val mutableExport = MutableStateFlow<Export>(Export.Idle)
    val export: StateFlow<Export> = mutableExport.asStateFlow()

    /** Anota un intento con los puntos de la mano del último segundo y medio. */
    fun add(
        gesture: PracticePose,
        ok: Boolean,
        distance: TestDistance,
        angle: TestAngle,
        detected: PracticePose?,
        note: String,
    ) {
        val attempt = TestAttempt(gesture, ok, distance, angle, detected, note.trim(), System.currentTimeMillis())
        val frames = controller.recentFrames().filter { it.hands.isNotEmpty() }
        synchronized(lock) {
            log.add(attempt)
            mutableAttempts.value = log.attempts
        }
        mutableExport.value = Export.Idle
        scope.launch(Dispatchers.IO) {
            synchronized(lock) {
                attemptsFile.writeText(log.csv())
                if (frames.isNotEmpty()) pointsFile.appendText(AccuracyLog.pointsLine(attempt, frames) + "\n")
            }
        }
    }

    /** Borra el último intento y sus puntos. */
    fun undo() {
        val last = synchronized(lock) { log.attempts.lastOrNull() } ?: return
        synchronized(lock) {
            log.undo()
            mutableAttempts.value = log.attempts
        }
        scope.launch(Dispatchers.IO) {
            synchronized(lock) {
                attemptsFile.writeText(log.csv())
                val label = "\"${AccuracyLog.pointsLabel(last)}\""
                if (pointsFile.exists()) pointsFile.writeText(pointsFile.readLines().filterNot { label in it }.joinToString("") { it + "\n" })
            }
        }
    }

    /** Empieza de nuevo: borra todos los intentos y sus puntos (los reportes ya exportados quedan en Descargas). */
    fun clear() {
        synchronized(lock) {
            log.clear()
            mutableAttempts.value = emptyList()
        }
        mutableExport.value = Export.Idle
        scope.launch(Dispatchers.IO) {
            synchronized(lock) {
                attemptsFile.delete()
                pointsFile.delete()
            }
        }
    }

    /** Guarda el reporte y los puntos en Descargas/Manito. [header] dice en qué equipo se probó. */
    fun exportReport(header: String) {
        if (mutableExport.value == Export.Saving) return
        mutableExport.value = Export.Saving
        scope.launch {
            mutableExport.value =
                try {
                    withContext(Dispatchers.IO) { save(header) }
                } catch (e: Exception) {
                    Export.Failed(e.message ?: "No se pudo guardar el reporte")
                }
        }
    }

    private fun save(header: String): Export.Saved {
        val (report, points) = synchronized(lock) { log.report(header) to (pointsFile.takeIf { it.exists() }?.readText().orEmpty()) }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.ROOT).format(Date())
        val files = mutableListOf("precision_$stamp.txt" to report)
        if (points.isNotBlank()) files += "precision_${stamp}_puntos.jsonl" to points
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val uris =
                files.map { (name, text) ->
                    val values =
                        ContentValues().apply {
                            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                            put(MediaStore.MediaColumns.MIME_TYPE, "text/plain")
                            put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/$FOLDER")
                        }
                    val uri =
                        resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                            ?: error("Android no dejó crear el archivo en Descargas")
                    resolver.openOutputStream(uri)?.use { it.write(text.toByteArray()) } ?: error("No se pudo escribir el archivo")
                    uri
                }
            return Export.Saved("Descargas/$FOLDER", uris)
        }
        // Android 9: Descargas pide permiso; queda en la carpeta de la app, que en esa versión sí se ve.
        val out = File(context.getExternalFilesDir(null) ?: context.filesDir, "precision").apply { mkdirs() }
        files.forEach { (name, text) -> File(out, name).writeText(text) }
        return Export.Saved("Android/data/${context.packageName}/files/precision", emptyList())
    }

    private companion object {
        const val FOLDER = "Manito"
    }
}
