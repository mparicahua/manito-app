package dev.manito.gestures.recording

import dev.manito.gestures.model.HandFrame

/** Convierte entre fotogramas del motor y el JSON de las grabaciones (RF-12). */
object RecordingCodec {
    /** Arma una grabación con [label] a partir de [frames]; los tiempos quedan relativos al primero. */
    fun fromFrames(
        label: String,
        frames: List<HandFrame>,
    ): Recording = TODO("T1.9: implementar después de las pruebas")

    /** Devuelve los fotogramas de [recording], listos para el motor. */
    fun toFrames(recording: Recording): List<HandFrame> = TODO("T1.9: implementar después de las pruebas")

    fun encode(recording: Recording): String = TODO("T1.9: implementar después de las pruebas")

    fun decode(json: String): Recording = TODO("T1.9: implementar después de las pruebas")
}
