package dev.manito.gestures.recognizers

import dev.manito.gestures.EngineConfig
import dev.manito.gestures.GestureEvent
import dev.manito.gestures.features.Finger
import dev.manito.gestures.features.HandFeatures
import dev.manito.gestures.features.OneEuroFilter
import dev.manito.gestures.features.Point
import dev.manito.gestures.features.Posture

/**
 * Cursor y clic (RF-7, cambio del 2026-12-25). Con la pose "te quiero" (pulgar, índice y meñique arriba) el cursor
 * sigue la punta del índice, filtrada con One Euro. Pegar el pulgar al costado de la mano y soltarlo antes de
 * [EngineConfig.clickMaxMs] es un clic, como un gatillo: el índice no se mueve, y además el cursor queda quieto
 * mientras el pulgar está pegado, así el clic cae donde apuntaba. No usa la pinza, que se confunde con el gesto OK.
 */
class CursorRecognizer(
    var config: EngineConfig = EngineConfig(),
) {
    enum class State {
        IDLE,

        /** Con la pose en los primeros fotogramas. */
        CANDIDATE,

        /** El cursor se ve. */
        ACTIVE,
    }

    var state: State = State.IDLE
        private set

    private var confirmed = 0
    private var lostSinceMs: Long? = null
    private var pressed = false
    private var pressedAtMs = 0L
    private var frozen: Point? = null
    private val filterX = OneEuroFilter(config.cursorMinCutoff, config.cursorBeta)
    private val filterY = OneEuroFilter(config.cursorMinCutoff, config.cursorBeta)

    /** [tip] es la punta del índice en la vista del usuario (sin espejar la mano izquierda). */
    fun process(
        features: HandFeatures?,
        tip: Point?,
        timestampMs: Long,
    ): GestureEvent? {
        if (features == null || tip == null) return hide()
        if (!isCursorHand(features)) {
            if (state == State.IDLE) return null
            val since = lostSinceMs ?: timestampMs.also { lostSinceMs = it }
            return if (timestampMs - since > config.postureGraceMs) hide() else null
        }
        lostSinceMs = null
        val point = Point(filterX.filter(tip.x, timestampMs), filterY.filter(tip.y, timestampMs))
        if (state != State.ACTIVE) {
            confirmed++
            state = State.CANDIDATE
            if (confirmed < config.confirmFrames) return null
            state = State.ACTIVE
        }
        trigger(features.thumbGap, point, timestampMs)?.let { return it }
        val shown = frozen ?: point
        return GestureEvent.CursorMoved(shown.x, shown.y, pressed)
    }

    fun reset() {
        state = State.IDLE
        confirmed = 0
        lostSinceMs = null
        pressed = false
        frozen = null
        filterX.reset()
        filterY.reset()
    }

    /** El pulgar como gatillo, con histéresis: pegado bajo [EngineConfig.thumbPressMax], suelto sobre la otra marca. */
    private fun trigger(
        gap: Float,
        point: Point,
        timestampMs: Long,
    ): GestureEvent? {
        if (!pressed && gap < config.thumbPressMax) {
            pressed = true
            pressedAtMs = timestampMs
            frozen = point
        } else if (pressed && gap > config.thumbReleaseMin) {
            pressed = false
            val at = frozen ?: point
            frozen = null
            if (timestampMs - pressedAtMs <= config.clickMaxMs) return GestureEvent.CursorClick(at.x, at.y)
        }
        return null
    }

    private fun hide(): GestureEvent? {
        val wasVisible = state == State.ACTIVE
        reset()
        return if (wasVisible) GestureEvent.CursorHidden else null
    }

    private fun isCursorHand(features: HandFeatures): Boolean =
        features.posture == Posture.I_LOVE_YOU || features.extendedFingers - Finger.THUMB == CURSOR_FINGERS

    private companion object {
        val CURSOR_FINGERS = setOf(Finger.INDEX, Finger.PINKY)
    }
}
