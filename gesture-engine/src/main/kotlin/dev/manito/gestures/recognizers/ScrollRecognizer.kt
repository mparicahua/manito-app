package dev.manito.gestures.recognizers

import dev.manito.gestures.Direction
import dev.manito.gestures.EngineConfig
import dev.manito.gestures.GestureEvent
import dev.manito.gestures.ScrollRejection
import dev.manito.gestures.features.HandFeatures
import dev.manito.gestures.features.Point
import dev.manito.gestures.features.Posture
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.tan

/**
 * Reconoce el scroll vertical con la mano abierta (RF-4, design.md §5.2).
 *
 * - La mano abierta tiene que confirmarse durante [EngineConfig.confirmFrames] fotogramas. Ya confirmada, una
 *   postura que MediaPipe no sabe decir (desconocida) no corta el movimiento, y otra postura se tolera
 *   [EngineConfig.postureGraceMs].
 * - El desplazamiento se mide desde el punto de partida, que acompaña a la mano mientras está en reposo (velocidad
 *   bajo [EngineConfig.scrollRestVelocity]). Así se cuenta el movimiento entero, también su arranque lento, y un
 *   movimiento lento que se acumula no termina en scroll.
 * - Dispara cuando el desplazamiento vertical supera [EngineConfig.scrollThreshold], la velocidad vertical llegó
 *   alguna vez a [EngineConfig.scrollMinVelocity] en ese movimiento y el ángulo está dentro de
 *   [EngineConfig.scrollMaxAngleDegrees].
 * - Después espera el enfriamiento **y** que la mano descanse en la zona neutra alrededor del punto de partida,
 *   para que la mano que regresa (aunque se pase) no haga un scroll contrario. Si descansa
 *   [EngineConfig.scrollRestartRestMs] en otro lugar, ese lugar es el nuevo punto de partida.
 */
class ScrollRecognizer(
    var config: EngineConfig = EngineConfig(),
) {
    enum class State {
        /** Sin mano abierta. */
        IDLE,

        /** Mano abierta en los primeros fotogramas, todavía sin confirmar. */
        CANDIDATE,

        /** Mano abierta confirmada: se mide el desplazamiento desde el punto de inicio. */
        TRACKING,

        /** Ya emitió un scroll: espera el enfriamiento y que la mano vuelva a la zona neutra. */
        COOLDOWN,
    }

    var state: State = State.IDLE
        private set

    private var confirmedFrames = 0
    private var anchor = Point(0f, 0f)
    private var emittedAtMs = 0L
    private var postureLostSinceMs: Long? = null
    private var peakVy = 0f
    private var restingSinceMs: Long? = null

    // Movimiento en curso, para explicar por qué no contó (pantalla de práctica y registro).
    private var lastCenter: Point? = null
    private var motionStart: Point? = null
    private var motionPeakDx = 0f
    private var motionPeakDy = 0f
    private var firedInMotion = false
    private var pendingRejection: ScrollRejection? = null

    /** Devuelve el último movimiento que no contó, si hubo uno nuevo, y lo olvida. */
    fun takeRejection(): ScrollRejection? = pendingRejection.also { pendingRejection = null }

    /** Procesa un fotograma; [features] es `null` si no hay mano. Devuelve el scroll si se completó. */
    fun process(
        features: HandFeatures?,
        timestampMs: Long,
    ): GestureEvent.Scroll? {
        if (features == null) {
            reset()
            return null
        }
        val following = state == State.TRACKING || state == State.COOLDOWN
        val stillOpen = features.posture == Posture.OPEN_PALM || (following && features.posture == Posture.UNKNOWN)
        if (!stillOpen) {
            val since = postureLostSinceMs ?: timestampMs.also { postureLostSinceMs = it }
            if (!following || timestampMs - since > config.postureGraceMs) reset()
            return null
        }
        postureLostSinceMs = null
        return when (state) {
            State.IDLE, State.CANDIDATE -> {
                confirm(features)
                null
            }

            State.TRACKING -> {
                track(features, timestampMs)
            }

            State.COOLDOWN -> {
                cool(features, timestampMs)
                null
            }
        }
    }

    fun reset() {
        state = State.IDLE
        confirmedFrames = 0
        postureLostSinceMs = null
        lastCenter = null
        motionStart = null
    }

    private fun confirm(features: HandFeatures) {
        confirmedFrames++
        state = State.CANDIDATE
        if (confirmedFrames >= config.confirmFrames) {
            startTracking(features)
        }
    }

    private fun startTracking(features: HandFeatures) {
        state = State.TRACKING
        anchor = features.palmCenter
        lastCenter = features.palmCenter
        motionStart = null
        peakVy = 0f
        restingSinceMs = null
    }

    private fun track(
        features: HandFeatures,
        timestampMs: Long,
    ): GestureEvent.Scroll? {
        observeMotion(features, timestampMs)
        val scroll = trackScroll(features, timestampMs)
        if (scroll != null) firedInMotion = true
        lastCenter = features.palmCenter
        return scroll
    }

    /**
     * Sigue cada movimiento de la mano (en cualquier dirección) desde que se acelera hasta que se frena. Si terminó
     * sin scroll y no fue solo temblor, deja anotado por qué no contó.
     */
    private fun observeMotion(
        features: HandFeatures,
        timestampMs: Long,
    ) {
        val speed = hypot(features.velocity.vx, features.velocity.vy)
        val start = motionStart
        if (start == null) {
            if (speed >= config.scrollMinVelocity) {
                motionStart = lastCenter ?: features.palmCenter
                motionPeakDx = 0f
                motionPeakDy = 0f
                firedInMotion = false
            }
            return
        }
        val dx = (features.palmCenter.x - start.x) / features.handSize
        val dy = (features.palmCenter.y - start.y) / features.handSize
        if (hypot(dx, dy) > hypot(motionPeakDx, motionPeakDy)) {
            motionPeakDx = dx
            motionPeakDy = dy
        }
        if (speed >= config.scrollMinVelocity) return
        motionStart = null
        val distance = hypot(motionPeakDx, motionPeakDy)
        if (firedInMotion || distance < config.movementNoiseFloor) return
        val angle = Math.toDegrees(atan2(abs(motionPeakDx), abs(motionPeakDy)).toDouble()).toFloat()
        val reason =
            when {
                angle > config.scrollMaxAngleDegrees -> ScrollRejection.Reason.TOO_TILTED
                abs(motionPeakDy) < config.scrollThreshold -> ScrollRejection.Reason.TOO_SHORT
                else -> ScrollRejection.Reason.TOO_SLOW
            }
        pendingRejection = ScrollRejection(reason, abs(motionPeakDy), angle, timestampMs)
    }

    private fun trackScroll(
        features: HandFeatures,
        timestampMs: Long,
    ): GestureEvent.Scroll? {
        val vy = features.velocity.vy
        if (isResting(features)) {
            // Mano en reposo: el punto de partida la acompaña.
            anchor = features.palmCenter
            peakVy = 0f
            return null
        }
        peakVy = max(peakVy, abs(vy))
        val dx = (features.palmCenter.x - anchor.x) / features.handSize
        val dy = (features.palmCenter.y - anchor.y) / features.handSize
        val farEnough = abs(dy) >= config.scrollThreshold
        val maxSlope = tan(Math.toRadians(config.scrollMaxAngleDegrees.toDouble())).toFloat()
        val vertical = abs(dx) <= abs(dy) * maxSlope
        val fastEnough = peakVy >= config.scrollMinVelocity
        if (!farEnough || !vertical || !fastEnough) return null

        state = State.COOLDOWN
        emittedAtMs = timestampMs
        restingSinceMs = null
        return GestureEvent.Scroll(
            direction = if (dy < 0) Direction.UP else Direction.DOWN,
            magnitude = peakVy,
        )
    }

    private fun cool(
        features: HandFeatures,
        timestampMs: Long,
    ) {
        if (!isResting(features)) {
            restingSinceMs = null
            return
        }
        val restingSince = restingSinceMs ?: timestampMs.also { restingSinceMs = it }
        if (timestampMs - emittedAtMs < config.scrollCooldownMs) return
        val center = features.palmCenter
        val distance = hypot(center.x - anchor.x, center.y - anchor.y) / features.handSize
        if (distance <= config.scrollNeutralZone || timestampMs - restingSince >= config.scrollRestartRestMs) {
            // La postura sigue confirmada: se vuelve a seguir desde aquí sin esperar otros fotogramas.
            startTracking(features)
        }
    }

    private fun isResting(features: HandFeatures): Boolean =
        hypot(features.velocity.vx, features.velocity.vy) < config.scrollRestVelocity
}
