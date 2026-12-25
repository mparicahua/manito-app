package dev.manito.gestures.recording

import dev.manito.gestures.model.CannedGesture
import dev.manito.gestures.model.CannedGestureType
import dev.manito.gestures.model.Hand
import dev.manito.gestures.model.HandFrame
import dev.manito.gestures.model.Handedness
import dev.manito.gestures.model.Landmark
import kotlinx.serialization.json.Json

/** Convierte entre fotogramas del motor y el JSON de las grabaciones (RF-12). */
object RecordingCodec {
    private val json =
        Json {
            prettyPrint = false
            ignoreUnknownKeys = true
            encodeDefaults = true
        }

    /** Arma una grabación con [label] a partir de [frames]; los tiempos quedan relativos al primero. */
    fun fromFrames(
        label: String,
        frames: List<HandFrame>,
    ): Recording {
        val start = frames.firstOrNull()?.timestampMs ?: 0L
        return Recording(
            label = label,
            frames =
                frames.map { frame ->
                    RecordedFrame(t = frame.timestampMs - start, hands = frame.hands.map(::recordHand))
                },
        )
    }

    /** Devuelve los fotogramas de [recording], listos para el motor. */
    fun toFrames(recording: Recording): List<HandFrame> =
        recording.frames.map { frame -> HandFrame(timestampMs = frame.t, hands = frame.hands.map(::readHand)) }

    fun encode(recording: Recording): String = json.encodeToString(Recording.serializer(), recording)

    fun decode(text: String): Recording {
        val recording = json.decodeFromString(Recording.serializer(), text)
        require(recording.version <= Recording.CURRENT_VERSION) {
            "La grabación usa la versión ${recording.version} del formato; este motor lee hasta la " +
                "${Recording.CURRENT_VERSION}."
        }
        return recording
    }

    private fun recordHand(hand: Hand): RecordedHand =
        RecordedHand(
            handedness = hand.handedness.name,
            score = hand.handednessScore,
            gesture = hand.cannedGesture?.type?.name,
            gestureScore = hand.cannedGesture?.score ?: 0f,
            landmarks = hand.landmarks.map { listOf(it.x, it.y, it.z) },
        )

    private fun readHand(hand: RecordedHand): Hand {
        val landmarks =
            hand.landmarks.map { point ->
                require(point.size >= 2) { "Cada punto necesita al menos x e y" }
                Landmark(point[0], point[1], point.getOrElse(2) { 0f })
            }
        return Hand(
            landmarks = landmarks,
            handedness = Handedness.valueOf(hand.handedness),
            handednessScore = hand.score,
            cannedGesture = hand.gesture?.let { CannedGesture(CannedGestureType.valueOf(it), hand.gestureScore) },
        )
    }
}
