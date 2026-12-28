package dev.manito.gestures.testsupport

import dev.manito.gestures.model.CannedGesture
import dev.manito.gestures.model.CannedGestureType
import dev.manito.gestures.model.Hand
import dev.manito.gestures.model.HandFrame
import dev.manito.gestures.model.Handedness
import dev.manito.gestures.model.Landmark
import kotlin.math.roundToInt

/** Tamaño de mano por defecto en las pruebas, en coordenadas normalizadas (muñeca → base del dedo medio). */
const val SIZE = 0.2f

/** Un fotograma cada 66 ms, unos 15 por segundo (design.md §4). */
const val FRAME_MS = 66L

/** Convierte tamaños de mano a coordenadas normalizadas con el tamaño por defecto. */
fun sizes(handSizes: Float): Float = handSizes * SIZE

/** Empieza un guion de fotogramas con una mano física [handedness] en la postura [pose]. */
fun hand(
    pose: Pose = Pose.OPEN_PALM,
    handedness: Handedness = Handedness.RIGHT,
): HandScript = HandScript(pose, handedness)

/**
 * Construye secuencias de [HandFrame] que se leen como frases:
 * `hand(OPEN_PALM).at(y = 0.6f).moveTo(y = 0.46f, overMs = 250)`.
 *
 * La posición es la del centro de la palma. La mano física define la forma de los puntos (una mano izquierda
 * es el espejo de la derecha); [reportAs] cambia solo la etiqueta que "diría" MediaPipe, sin mover los puntos.
 */
class HandScript internal constructor(
    private var pose: Pose,
    private val physical: Handedness,
) {
    private val frames = mutableListOf<HandFrame>()
    private var time = 0L
    private var x = 0.5f
    private var y = 0.5f
    private var size = SIZE
    private var label = physical
    private var labelScore = 0.95f
    private var canned: CannedGesture? = defaultCanned(pose)

    private var drained = 0

    val all: List<HandFrame> get() = frames.toList()

    /** Devuelve los fotogramas añadidos desde la última vez que se llamó, para seguir el mismo guion por partes. */
    fun drain(): List<HandFrame> = frames.subList(drained, frames.size).toList().also { drained = frames.size }

    /** Coloca la mano y la deja quieta [holdMs] (por defecto 300 ms, lo justo para confirmar la postura). */
    fun at(
        x: Float = this.x,
        y: Float = this.y,
        size: Float = this.size,
        holdMs: Long = 300,
    ): HandScript {
        this.x = x
        this.y = y
        this.size = size
        emit()
        return hold(holdMs)
    }

    /** Mantiene la mano quieta [ms] milisegundos. */
    fun hold(ms: Long): HandScript {
        val end = time + ms
        while (time + FRAME_MS <= end) {
            time += FRAME_MS
            emit()
        }
        return this
    }

    /** Mueve el centro de la palma en línea recta hasta ([x], [y]) en [overMs] milisegundos. */
    fun moveTo(
        x: Float = this.x,
        y: Float = this.y,
        overMs: Long,
    ): HandScript {
        val steps = (overMs.toDouble() / FRAME_MS).roundToInt().coerceAtLeast(1)
        val (x0, y0, t0) = Triple(this.x, this.y, time)
        for (i in 1..steps) {
            val f = i.toFloat() / steps
            this.x = x0 + (x - x0) * f
            this.y = y0 + (y - y0) * f
            time = t0 + overMs * i / steps
            emit()
        }
        return this
    }

    /** Mueve la mano [handSizes] tamaños de mano hacia arriba (positivo) o hacia abajo (negativo). */
    fun moveUp(
        handSizes: Float,
        overMs: Long,
    ): HandScript = moveTo(y = y - handSizes * size, overMs = overMs)

    /**
     * Mueve la mano [handSizes] tamaños de mano hacia arriba como lo hace una mano de verdad: arranca despacio,
     * acelera y frena al final (curva coseno), con un ángulo de [degrees] respecto de la vertical.
     */
    fun swipeUp(
        handSizes: Float,
        overMs: Long,
        degrees: Float = 0f,
    ): HandScript {
        val steps = (overMs.toDouble() / FRAME_MS).roundToInt().coerceAtLeast(1)
        val (x0, y0, t0) = Triple(this.x, this.y, time)
        val radians = Math.toRadians(degrees.toDouble())
        val dx = (handSizes * size * kotlin.math.sin(radians)).toFloat()
        val dy = (-handSizes * size * kotlin.math.cos(radians)).toFloat()
        for (i in 1..steps) {
            val f = ((1 - kotlin.math.cos(Math.PI * i / steps)) / 2).toFloat()
            this.x = x0 + dx * f
            this.y = y0 + dy * f
            time = t0 + overMs * i / steps
            emit()
        }
        return this
    }

    /** La mano sale del cuadro durante [ms] milisegundos (fotogramas sin manos). */
    fun gone(ms: Long): HandScript {
        val end = time + ms
        while (time + FRAME_MS <= end) {
            time += FRAME_MS
            frames += HandFrame(time, emptyList())
        }
        return this
    }

    /** Cambia la postura sin mover la mano. */
    fun pose(pose: Pose): HandScript {
        this.pose = pose
        canned = defaultCanned(pose)
        return this
    }

    /** Cambia el gesto que informa MediaPipe (o lo quita con `null`). */
    fun canned(
        type: CannedGestureType?,
        score: Float = 0.9f,
    ): HandScript {
        canned = type?.let { CannedGesture(it, score) }
        return this
    }

    /** Cambia solo la etiqueta de lateralidad que informa MediaPipe, no la mano física. */
    fun reportAs(
        handedness: Handedness,
        score: Float = 0.95f,
    ): HandScript {
        label = handedness
        labelScore = score
        return this
    }

    private fun emit() {
        frames += HandFrame(time, listOf(buildHand()))
    }

    private fun buildHand(): Hand {
        val (px, py) = pose.palmOffset
        val mirror = if (physical == Handedness.LEFT) -1f else 1f
        val landmarks =
            pose.offsets.map { (dx, dy) ->
                Landmark(x = x + mirror * (dx - px) * size, y = y + (dy - py) * size)
            }
        return Hand(landmarks, label, labelScore, canned)
    }

    private companion object {
        fun defaultCanned(pose: Pose): CannedGesture? =
            when (pose) {
                Pose.OPEN_PALM, Pose.EDGE -> CannedGesture(CannedGestureType.OPEN_PALM, 0.9f)

                Pose.FIST, Pose.FIST_LOOSE_THUMB -> CannedGesture(CannedGestureType.CLOSED_FIST, 0.9f)

                Pose.POINTING -> CannedGesture(CannedGestureType.POINTING_UP, 0.9f)

                Pose.VICTORY -> CannedGesture(CannedGestureType.VICTORY, 0.9f)

                Pose.OK -> null

                // MediaPipe no tiene un gesto OK entrenado
                Pose.MIXED -> null

                // MediaPipe no tiene tres dedos entrenado
                Pose.THREE -> null

                Pose.THUMB_UP -> CannedGesture(CannedGestureType.THUMB_UP, 0.9f)

                Pose.THUMB_DOWN, Pose.THUMB_DOWN_TILTED -> CannedGesture(CannedGestureType.THUMB_DOWN, 0.9f)

                Pose.THUMB_SIDE, Pose.THUMB_HALF -> null

                Pose.I_LOVE_YOU -> CannedGesture(CannedGestureType.I_LOVE_YOU, 0.9f)

                Pose.I_LOVE_YOU_PRESSED -> null // con el pulgar pegado MediaPipe no lo reconoce
            }
    }
}

/** Pasa todos los fotogramas del guion por el motor. */
fun dev.manito.gestures.GestureEngine.processAll(script: HandScript): List<dev.manito.gestures.GestureEvent> =
    processAll(script.all)

/** Pasa por el motor solo los fotogramas nuevos del guion (ver [HandScript.drain]). */
fun dev.manito.gestures.GestureEngine.feed(script: HandScript): List<dev.manito.gestures.GestureEvent> =
    processAll(script.drain())

/** Junta dos guiones fotograma a fotograma, como si MediaPipe viera las dos manos a la vez. */
fun together(
    a: HandScript,
    b: HandScript,
): List<HandFrame> = a.all.zip(b.all) { fa, fb -> HandFrame(fa.timestampMs, fa.hands + fb.hands) }
