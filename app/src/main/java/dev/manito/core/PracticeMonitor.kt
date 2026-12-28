package dev.manito.core

import dev.manito.gestures.Direction
import dev.manito.gestures.EngineConfig
import dev.manito.gestures.GestureEvent
import dev.manito.gestures.NavTarget
import dev.manito.gestures.features.Posture

/** Las 11 poses de la fila "Probados" de Probar gestos (diseño "Probar gestos, propuesta nueva"). */
enum class PracticePose {
    OPEN_HAND,
    POINTING,
    VICTORY,
    I_LOVE_YOU,
    TRIGGER,
    OK,
    FIST,
    THUMB_UP,
    THUMB_DOWN,
    THREE,
    TWO_INDEX,
}

/** Lo que haría Manito con la pose que ve. */
enum class PracticeAction {
    ARM,
    SCROLL_UP,
    SCROLL_DOWN,
    CURSOR,
    SCREENSHOT,
    PAUSE,
    HOME,
    BACK,
    VOLUME,
    NONE,
}

/** Una de las poses más vistas en el último segundo, con la fracción de fotogramas (0 a 1). */
data class PoseCandidate(
    val posture: Posture,
    val share: Float,
)

/** Lo que muestra Probar gestos, calculado en cada fotograma mientras la pantalla está abierta. */
data class PracticeView(
    val handVisible: Boolean = false,
    val posture: Posture? = null,
    val action: PracticeAction = PracticeAction.NONE,
    /** Cuánto del tiempo de sostener la pose ya pasó, de 0 a 1 (el anillo del visor). */
    val progress: Float = 0f,
    /** Las tres poses más vistas en el último segundo, de más a menos. */
    val candidates: List<PoseCandidate> = emptyList(),
    /** Dos poses se alternan: Manito no está seguro y no hace nada hasta verlo claro. */
    val doubt: Boolean = false,
    /** La duda es entre el puño y un pulgar (arriba o abajo): el aviso explica cómo distinguirlos. */
    val fistOrThumb: Boolean = false,
    /** Las poses que ya salieron bien desde que se abrió la app. */
    val tried: Set<PracticePose> = emptySet(),
)

/**
 * Sigue la pose de cada fotograma durante el último segundo para Probar gestos: cuál ve Manito, cuánto lleva
 * sostenida, cuáles se alternan con ella y qué poses ya funcionaron. Sin nada de Android.
 */
class PracticeMonitor(
    private val windowMs: Long = WINDOW_MS,
) {
    private val history = ArrayDeque<Pair<Long, Posture?>>()
    private var current: Posture? = null
    private var since = 0L
    private val tried = mutableSetOf<PracticePose>()

    /** Un fotograma: la pose que vio el motor ([posture] `null` si no hay mano) y los gestos que emitió. */
    fun onFrame(
        timestampMs: Long,
        posture: Posture?,
        events: List<GestureEvent>,
        config: EngineConfig,
    ): PracticeView {
        history.addLast(timestampMs to posture)
        while (history.isNotEmpty() && timestampMs - history.first().first > windowMs) history.removeFirst()
        if (posture != current) {
            current = posture
            since = timestampMs
        }
        events.forEach { event -> poseOf(event)?.let(tried::add) }
        val seen = history.mapNotNull { it.second }
        val candidates =
            seen
                .groupingBy { it }
                .eachCount()
                .entries
                .sortedByDescending { it.value }
                .take(MAX_CANDIDATES)
                .map { PoseCandidate(it.key, it.value.toFloat() / seen.size) }
        val unsure = posture == Posture.UNSURE
        val doubt = unsure || candidates.size >= 2 && candidates[1].share >= DOUBT_SHARE
        val pair = candidates.take(2).map { it.posture }.toSet()
        val thumbs = Posture.THUMB_UP in pair || Posture.THUMB_DOWN in pair || Posture.UNSURE in pair
        val fistOrThumb = unsure || doubt && (Posture.CLOSED_FIST in pair || Posture.UNSURE in pair) && thumbs
        val action = posture?.let(::actionOf) ?: PracticeAction.NONE
        val hold = posture?.let { holdMs(it, config) }
        val progress =
            when {
                posture == null || action == PracticeAction.NONE -> 0f
                hold == null || hold <= 0 -> 1f
                else -> ((timestampMs - since).toFloat() / hold).coerceIn(0f, 1f)
            }
        return PracticeView(
            handVisible = posture != null,
            posture = posture,
            action = action,
            progress = progress,
            candidates = candidates,
            doubt = doubt,
            fistOrThumb = fistOrThumb,
            tried = tried.toSet(),
        )
    }

    /** Se cerró la pantalla: la pose vuelve a contarse de cero; las poses ya probadas se conservan. */
    fun reset() {
        history.clear()
        current = null
    }

    companion object {
        const val WINDOW_MS = 1_000L
        const val MAX_CANDIDATES = 3

        /** Si la segunda pose ocupa al menos esto del último segundo, hay duda. */
        const val DOUBT_SHARE = 0.3f

        fun actionOf(posture: Posture): PracticeAction =
            when (posture) {
                Posture.OPEN_PALM -> PracticeAction.ARM
                Posture.POINTING_UP -> PracticeAction.SCROLL_UP
                Posture.VICTORY -> PracticeAction.SCROLL_DOWN
                Posture.I_LOVE_YOU -> PracticeAction.CURSOR
                Posture.OK -> PracticeAction.SCREENSHOT
                Posture.CLOSED_FIST -> PracticeAction.PAUSE
                Posture.THUMB_UP -> PracticeAction.HOME
                Posture.THUMB_DOWN -> PracticeAction.BACK
                Posture.THREE_FINGERS -> PracticeAction.VOLUME
                Posture.UNSURE, Posture.UNKNOWN -> PracticeAction.NONE
            }

        /** Cuánto hay que sostener la pose para que actúe; `null` si actúa enseguida (el cursor). */
        fun holdMs(
            posture: Posture,
            config: EngineConfig,
        ): Long? =
            when (posture) {
                Posture.OPEN_PALM -> config.armHoldMs
                Posture.POINTING_UP, Posture.VICTORY -> config.poseScrollHoldMs
                Posture.OK -> config.okHoldMs
                Posture.CLOSED_FIST -> config.pauseHoldMs
                Posture.THUMB_UP, Posture.THUMB_DOWN -> config.navHoldMs
                Posture.THREE_FINGERS -> config.volumeHoldMs
                Posture.I_LOVE_YOU, Posture.UNSURE, Posture.UNKNOWN -> null
            }

        /** La pose de la fila "Probados" que un gesto del motor demuestra. */
        fun poseOf(event: GestureEvent): PracticePose? =
            when (event) {
                GestureEvent.Armed -> PracticePose.OPEN_HAND
                is GestureEvent.Scroll -> if (event.direction == Direction.UP) PracticePose.POINTING else PracticePose.VICTORY
                is GestureEvent.CursorMoved -> PracticePose.I_LOVE_YOU
                is GestureEvent.CursorClick -> PracticePose.TRIGGER
                GestureEvent.OkSign -> PracticePose.OK
                GestureEvent.TogglePause -> PracticePose.FIST
                is GestureEvent.Navigate -> if (event.target == NavTarget.HOME) PracticePose.THUMB_UP else PracticePose.THUMB_DOWN
                is GestureEvent.Volume -> PracticePose.THREE
                is GestureEvent.Zoom -> PracticePose.TWO_INDEX
                GestureEvent.Disarmed, GestureEvent.CursorHidden -> null
            }
    }
}
