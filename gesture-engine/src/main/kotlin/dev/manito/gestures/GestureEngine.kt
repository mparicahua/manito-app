package dev.manito.gestures

import dev.manito.gestures.features.FeatureExtractor
import dev.manito.gestures.features.HandFeatures
import dev.manito.gestures.features.Point
import dev.manito.gestures.features.Posture
import dev.manito.gestures.model.Hand
import dev.manito.gestures.model.HandFrame
import dev.manito.gestures.model.HandLandmark
import dev.manito.gestures.model.Handedness
import dev.manito.gestures.recognizers.CursorRecognizer
import dev.manito.gestures.recognizers.FistHoldRecognizer
import dev.manito.gestures.recognizers.NavigationRecognizer
import dev.manito.gestures.recognizers.OkSignRecognizer
import dev.manito.gestures.recognizers.PoseScrollRecognizer
import dev.manito.gestures.recognizers.ScrollRecognizer
import dev.manito.gestures.recognizers.VolumeRecognizer
import dev.manito.gestures.recognizers.ZoomRecognizer

/**
 * Motor de gestos: recibe un [HandFrame] por fotograma y devuelve los [GestureEvent] reconocidos.
 * Es determinista: con la misma secuencia de fotogramas siempre da los mismos eventos (design.md §5.4).
 *
 * Por fotograma:
 * 1. elige la mano según el ajuste "Mano para los gestos" (RF-17) y la lleva a la mano canónica derecha;
 * 2. calcula sus características y se las pasa a cada reconocedor activado (RF-9);
 * 3. el árbitro elige un solo gesto si hay varios candidatos;
 * 4. la compuerta de activación decide si el gesto pasa (RF-16) y lleva la pausa (RF-5).
 */
class GestureEngine(
    config: EngineConfig = EngineConfig(),
) {
    private var config = config
    private val extractor = FeatureExtractor(config)
    private val scroll = ScrollRecognizer(config)
    private val poseScroll = PoseScrollRecognizer(config)
    private val cursor = CursorRecognizer(config)
    private val volume = VolumeRecognizer(config)
    private val navigation = NavigationRecognizer(config)
    private var lastNavMs: Long? = null
    private var lastPauseMs: Long? = null
    private val zoom = ZoomRecognizer(config)

    /** Solo para saber la postura de cada mano del zoom; su velocidad no se usa. */
    private val zoomExtractor = FeatureExtractor(config)

    /** Punta del índice de la mano elegida en la vista del usuario, para el cursor. */
    private var indexTip: Point? = null
    private val fist = FistHoldRecognizer(config)
    private val ok = OkSignRecognizer(config)
    private val gate = ActivationGate(config)

    /** Lateralidad fijada mientras hay un gesto en curso (RF-17.6); `null` si no hay ninguno. */
    private var lockedHandedness: Handedness? = null

    internal val scrollState: ScrollRecognizer.State get() = scroll.state

    /** Lo que el motor ve y qué pasó con el último movimiento (pantalla de práctica). */
    var diagnostics: EngineDiagnostics = EngineDiagnostics(gate = gate.state)
        private set

    /** Estado de la compuerta de activación (RF-16). */
    val gateState: ActivationGate.State get() = gate.state

    fun process(frame: HandFrame): List<GestureEvent> {
        val features = featuresOf(frame)
        val handedness = lockedHandedness
        val candidates = mutableListOf<GestureEvent>()
        if (GestureId.ZOOM in config.enabledGestures) {
            val postures = frame.hands.map { zoomExtractor.extract(it, frame.timestampMs).posture }
            zoom.process(frame.hands, postures, frame.timestampMs)?.let(candidates::add)
        }
        // Con los dos índices arriba es zoom: el índice de una mano no debe hacer scroll a la vez. Tampoco si la otra mano
        // ya está a la vista: puede estar subiendo para el zoom.
        val zooming = zoom.state != ZoomRecognizer.State.IDLE
        val otherHandMayZoom =
            GestureId.ZOOM in config.enabledGestures &&
                frame.hands.size >= 2 &&
                features?.posture == Posture.POINTING_UP
        if (GestureId.SCROLL in config.enabledGestures) {
            when (config.scrollMode) {
                ScrollMode.POSE -> {
                    if (zooming || otherHandMayZoom) {
                        poseScroll.reset()
                    } else {
                        poseScroll.process(features, frame.timestampMs)?.let(candidates::add)
                    }
                }

                ScrollMode.SWIPE -> {
                    scroll.process(features, frame.timestampMs)?.let(candidates::add)
                }
            }
        }
        // Tras navegar no pausa por un momento, y tras pausar no navega: al pasar del pulgar al puño, o al revés, no se
        // dispara el otro gesto por el camino (diseño 11c).
        val sinceNav = lastNavMs?.let { frame.timestampMs - it }
        val sincePause = lastPauseMs?.let { frame.timestampMs - it }
        if (GestureId.PAUSE in config.enabledGestures) {
            if (sinceNav != null && sinceNav < config.pauseNavGapMs) {
                fist.reset()
            } else {
                fist.process(features, frame.timestampMs)?.let(candidates::add)
            }
        }
        if (GestureId.SCREENSHOT in config.enabledGestures) {
            ok.process(features, frame.timestampMs)?.let(candidates::add)
        }
        if (GestureId.CURSOR in config.enabledGestures) {
            cursor.process(features, indexTip, frame.timestampMs)?.let(candidates::add)
        }
        if (GestureId.NAVIGATION in config.enabledGestures) {
            if (sincePause != null && sincePause < config.pauseNavGapMs) {
                navigation.reset()
            } else {
                navigation.process(features, frame.timestampMs)?.let(candidates::add)
            }
        }
        if (GestureId.VOLUME in config.enabledGestures) {
            volume.process(features, frame.timestampMs)?.let(candidates::add)
        }
        val inProgress =
            scroll.state != ScrollRecognizer.State.IDLE ||
                poseScroll.state != PoseScrollRecognizer.State.IDLE ||
                cursor.state != CursorRecognizer.State.IDLE ||
                volume.state != VolumeRecognizer.State.IDLE ||
                navigation.state != NavigationRecognizer.State.IDLE ||
                zoom.state != ZoomRecognizer.State.IDLE ||
                fist.state != FistHoldRecognizer.State.IDLE ||
                ok.state != OkSignRecognizer.State.IDLE
        if (!inProgress) lockedHandedness = null

        val gateBefore = gate.state
        val chosen = GestureArbiter.choose(candidates)
        when (chosen) {
            is GestureEvent.Navigate -> lastNavMs = frame.timestampMs
            GestureEvent.TogglePause -> lastPauseMs = frame.timestampMs
            else -> Unit
        }
        val events = gate.process(features, frame.timestampMs, chosen)
        diagnostics =
            EngineDiagnostics(
                handVisible = features != null,
                handedness = if (features != null) handedness else null,
                posture = features?.posture,
                gate = gate.state,
                lastOutcome = outcomeOf(chosen, events, gateBefore, frame.timestampMs) ?: diagnostics.lastOutcome,
                armedUntilMs = gate.armedUntilMs,
            )
        return events
    }

    private fun outcomeOf(
        chosen: GestureEvent?,
        events: List<GestureEvent>,
        gateBefore: ActivationGate.State,
        timestampMs: Long,
    ): GestureOutcome? {
        val rejection = scroll.takeRejection()
        // El cursor se mueve en cada fotograma: eso no es un gesto que contar, el clic sí.
        val chosen = chosen?.takeUnless { it is GestureEvent.CursorMoved || it == GestureEvent.CursorHidden }
        return when {
            chosen != null && chosen in events -> {
                GestureOutcome.Accepted(chosen, timestampMs)
            }

            chosen != null -> {
                val reason =
                    if (gateBefore == ActivationGate.State.PAUSED) {
                        GestureOutcome.BlockReason.PAUSED
                    } else {
                        GestureOutcome.BlockReason.DISARMED
                    }
                GestureOutcome.Blocked(chosen, reason, timestampMs)
            }

            rejection != null -> {
                GestureOutcome.Rejected(rejection)
            }

            else -> {
                null
            }
        }
    }

    fun processAll(frames: Iterable<HandFrame>): List<GestureEvent> = frames.flatMap { process(it) }

    /** Cambia la configuración en caliente, sin perder el estado (armado, pausa) ni reiniciar la cámara (RF-10.2). */
    fun updateConfig(config: EngineConfig) {
        this.config = config
        extractor.config = config
        scroll.config = config
        poseScroll.config = config
        cursor.config = config
        volume.config = config
        navigation.config = config
        zoom.config = config
        zoomExtractor.config = config
        fist.config = config
        ok.config = config
        gate.config = config
    }

    /**
     * La mano que el motor elegiría en [frame], ya llevada a derecha, sin procesarla (para calibrar, diseño 16): no
     * cambia nada del motor. `null` si no hay una mano que valga.
     */
    fun peekHand(frame: HandFrame): Hand? =
        selectHand(frame.hands)?.let { (hand, handedness) -> HandCanonicalizer.canonicalize(hand, handedness) }

    /** Características de la mano elegida, o `null` si no hay mano (y entonces todo vuelve a inactivo). */
    private fun featuresOf(frame: HandFrame): HandFeatures? {
        val selected = selectHand(frame.hands)
        if (selected == null) {
            extractor.reset()
            lockedHandedness = null
            indexTip = null
            return null
        }
        val (hand, handedness) = selected
        lockedHandedness = handedness
        indexTip = hand.landmarks[HandLandmark.INDEX_TIP].let { Point(it.x, it.y) }
        return extractor.extract(HandCanonicalizer.canonicalize(hand, handedness), frame.timestampMs)
    }

    /** Elige la mano del fotograma y la lateralidad con que se trata. */
    private fun selectHand(hands: List<Hand>): Pair<Hand, Handedness>? {
        if (hands.isEmpty()) return null
        val locked = lockedHandedness
        if (locked != null) {
            // Gesto en curso: se sigue con la mano con que empezó, aunque la etiqueta cambie o baje su confianza.
            val hand =
                hands.firstOrNull { it.handedness == locked && it.handednessScore >= config.handednessMinScore }
                    ?: hands.first()
            return hand to locked
        }
        val hand = hands.firstOrNull { config.handPreference.accepts(it.handedness) } ?: return null
        return hand to hand.handedness
    }

    private fun HandPreference.accepts(handedness: Handedness): Boolean =
        when (this) {
            HandPreference.BOTH -> true
            HandPreference.RIGHT -> handedness == Handedness.RIGHT
            HandPreference.LEFT -> handedness == Handedness.LEFT
        }
}
