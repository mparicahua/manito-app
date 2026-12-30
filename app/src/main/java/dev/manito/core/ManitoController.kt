package dev.manito.core

import dev.manito.gestures.Direction
import dev.manito.gestures.EngineConfig
import dev.manito.gestures.GestureEngine
import dev.manito.gestures.EngineDiagnostics
import dev.manito.gestures.GestureEvent
import dev.manito.gestures.calibration.Calibration
import dev.manito.gestures.calibration.CalibrationRecorder
import dev.manito.gestures.features.Posture
import dev.manito.gestures.GestureOutcome
import dev.manito.gestures.NavTarget
import dev.manito.gestures.ZoomDirection
import dev.manito.gestures.model.HandFrame
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Estado global de Manito y sus órdenes (design.md §2, §6.3). Recibe los fotogramas de la mano, los pasa por el
 * motor de gestos y manda las acciones al servicio de accesibilidad.
 *
 * No usa nada de Android: el tiempo viene de [now] y los temporizadores corren en [scope], así la máquina de estados
 * se prueba con un reloj virtual (T2.2). Los fotogramas llegan desde el hilo de MediaPipe, así que los cambios de
 * estado van sincronizados.
 */
class ManitoController(
    private val scope: CoroutineScope,
    private val now: () -> Long,
    engineConfig: EngineConfig = EngineConfig(),
    /** Minutos sin mano antes de apagar la visión; `null` = nunca (RF-3, design.md §9). */
    private var autoOffMinutes: Int? = 2,
    /** Scroll natural: la mano sube y el contenido sube, como arrastrar con el dedo (RF-4.2). */
    private val naturalScroll: Boolean = true,
    /** Dónde escribir el registro (Logcat en la app). */
    private val logger: (String) -> Unit = {},
) {
    /** Configuración del motor; cambia con los ajustes sin reiniciar la visión (RF-10.2). */
    @Volatile var engineConfig: EngineConfig = engineConfig
        private set

    /** La configuración de partida, sobre la que se aplican los ajustes. */
    private val baseConfig = engineConfig

    private val mutableState = MutableStateFlow(ManitoState())
    val state: StateFlow<ManitoState> = mutableState.asStateFlow()

    private val lock = Any()
    private var engine = GestureEngine(engineConfig)
    private var actions: GestureActions? = null
    private var frameListener: ((HandFrame) -> Unit)? = null
    private var autoOffJob: Job? = null
    private var lastHandAtMs = 0L

    /** El servicio de cámara empezó a encender la visión. */
    fun onVisionStarting() =
        synchronized(lock) {
            if (mutableState.value.vision == VisionState.OFF) {
                mutableState.update { it.copy(vision = VisionState.STARTING, lastError = null) }
            }
        }

    /** La cámara y MediaPipe están listos: empieza una sesión de visión, desarmada (RF-16.1). */
    fun onCameraReady() =
        synchronized(lock) {
            if (mutableState.value.vision != VisionState.STARTING) return@synchronized
            engine = GestureEngine(engineConfig)
            mutableDiagnostics.value = engine.diagnostics
            lastHandAtMs = now()
            mutableState.update {
                it.copy(
                    vision = VisionState.ACTIVE,
                    armed = !engineConfig.requireActivationPose,
                    handDetected = false,
                )
            }
            startAutoOff()
        }

    /** Falló la cámara o MediaPipe. */
    fun onCameraError(message: String) =
        synchronized(lock) {
            turnOff(OffReason.ERROR, message)
        }

    /** Apaga la visión (el usuario, la notificación o el propio controlador). */
    fun stopVision(reason: OffReason = OffReason.USER) =
        synchronized(lock) {
            turnOff(reason, null)
        }

    /** Se apagó la pantalla: la visión se apaga (RF-3). */
    fun onScreenOff() = stopVision(OffReason.SCREEN_OFF)

    /** Un fotograma de la mano desde HandTracker. */
    fun onHandFrame(frame: HandFrame) {
        val pendingScroll: GestureEvent.Scroll?
        val pendingScreenshot: Boolean
        val pendingCursor: GestureEvent.CursorMoved?
        val pendingTap: GestureEvent.CursorClick?
        val pendingHide: Boolean
        val pendingVolume: List<Boolean>
        val pendingNav: NavTarget?
        val pendingSystem: QuickAction?
        val pendingZoom: List<Boolean>
        val tapArea: ScreenArea?
        val avoidArea: ScreenArea?
        val scrollArea: ScreenArea?
        val target: GestureActions?
        synchronized(lock) {
            val vision = mutableState.value.vision
            if (vision != VisionState.ACTIVE && vision != VisionState.PAUSED) return
            frameListener?.invoke(frame)
            rememberFrame(frame)
            val hasHand = frame.hands.isNotEmpty()
            if (hasHand) lastHandAtMs = now()
            var scroll: GestureEvent.Scroll? = null
            var screenshot = false
            var cursor: GestureEvent.CursorMoved? = null
            var tap: GestureEvent.CursorClick? = null
            var hide = false
            val volume = mutableListOf<Boolean>()
            var nav: NavTarget? = null
            var system: QuickAction? = null
            val zoom = mutableListOf<Boolean>()
            // En práctica el scroll va solo al texto de prueba; si no se ve, no se desliza nada.
            val area = if (practiceMode) practiceArea else null
            val canScroll = !practiceMode || area != null
            var next = mutableState.value.copy(handDetected = hasHand)
            val previousOutcome = engine.diagnostics.lastOutcome
            // Mientras se graba una calibración, el motor no procesa nada (un puño grabado no pausa): solo se mira la
            // forma de la mano.
            val events = if (feedCalibration(frame)) emptyList() else engine.process(frame)
            val diagnostics = engine.diagnostics
            mutableDiagnostics.value = diagnostics
            mutableLastFrame.value = frame
            if (practiceMode) {
                val posture = if (diagnostics.handVisible) diagnostics.posture else null
                mutablePractice.value = practiceMonitor.onFrame(frame.timestampMs, posture, events, engineConfig)
            }
            diagnostics.lastOutcome?.takeIf { it !== previousOutcome }?.let {
                if (!isRepeatedStep(it) && !isRepeatedVolume(it)) addLog(OutcomeText.describe(it, practiceMode, actionMap))
            }
            for (event in events) {
                next =
                    when (event) {
                        GestureEvent.Armed -> next.copy(armed = true)
                        GestureEvent.Disarmed -> {
                            hide = true
                            next.copy(armed = false)
                        }
                        GestureEvent.TogglePause -> {
                            hide = true
                            next.copy(vision = if (next.vision == VisionState.PAUSED) VisionState.ACTIVE else VisionState.PAUSED)
                        }
                        GestureEvent.OkSign, is GestureEvent.Navigate -> {
                            // La acción que el usuario eligió para el gesto (diseño 17). En práctica solo vale la
                            // captura: lo demás saldría de la pantalla.
                            when (val action = actionMap.quickFor(event)) {
                                null, QuickAction.NONE -> Unit
                                QuickAction.SCREENSHOT -> if (next.vision == VisionState.ACTIVE) screenshot = true
                                QuickAction.HOME, QuickAction.BACK ->
                                    if (next.vision == VisionState.ACTIVE && !practiceMode) {
                                        nav = if (action == QuickAction.HOME) NavTarget.HOME else NavTarget.BACK
                                    }
                                else -> if (next.vision == VisionState.ACTIVE && !practiceMode) system = action
                            }
                            next
                        }
                        is GestureEvent.Scroll -> {
                            // Con la pose, el gesto puede tener otra dirección o ninguna (diseño 17).
                            val mapped = if (event.steady) actionMap.scrollFor(event.direction)?.let { event.copy(direction = it) } else event
                            if (next.vision == VisionState.ACTIVE && canScroll && mapped != null) scroll = mapped
                            next
                        }
                        is GestureEvent.CursorMoved -> {
                            if (next.vision == VisionState.ACTIVE) {
                                cursor = event
                                hide = false
                            }
                            next
                        }
                        is GestureEvent.CursorClick -> {
                            if (next.vision == VisionState.ACTIVE) tap = event
                            next
                        }
                        GestureEvent.CursorHidden -> {
                            hide = true
                            next
                        }
                        is GestureEvent.Zoom -> {
                            // En práctica no se hace zoom: solo se cuenta en el registro.
                            if (next.vision == VisionState.ACTIVE && !practiceMode) zoom += event.direction == ZoomDirection.IN
                            next
                        }
                        is GestureEvent.Volume -> {
                            if (next.vision == VisionState.ACTIVE) volume += event.direction == Direction.UP
                            next
                        }
                    }
            }
            mutableState.value = next
            pendingScroll = scroll
            pendingScreenshot = screenshot
            pendingCursor = cursor
            pendingHide = hide
            pendingVolume = volume
            pendingNav = nav
            pendingSystem = system
            pendingZoom = zoom
            avoidArea = sphereArea
            // En práctica el toque solo vale sobre el botón de prueba; sin el botón a la vista no se toca nada.
            val testButton = if (practiceMode) practiceTapArea else null
            pendingTap = tap?.takeIf { !practiceMode || testButton != null }
            tapArea = testButton
            scrollArea = area
            target = actions
            if ((scroll != null || screenshot || tap != null || volume.isNotEmpty() || nav != null || system != null || zoom.isNotEmpty()) && target == null) {
                addLog("El gesto no llegó a la pantalla: el servicio de accesibilidad de Manito no está conectado.")
            }
        }
        // La acción se ejecuta fuera del bloqueo: el servicio de accesibilidad puede tardar.
        pendingScroll?.let {
            // Con la pose, la dirección es la de la página: subir la página es deslizar el dedo hacia abajo.
            val swipeUp = if (it.steady) it.direction == Direction.DOWN else (it.direction == Direction.UP) == naturalScroll
            target?.scroll(swipeUp = swipeUp, magnitude = it.magnitude, area = scrollArea, steady = it.steady)
        }
        if (pendingScreenshot) target?.screenshot()
        pendingCursor?.let {
            val (x, y) = CursorZone.toScreen(it.x, it.y)
            target?.showCursor(x, y, it.pressed)
        }
        if (pendingHide) target?.hideCursor()
        pendingTap?.let {
            val (x, y) = CursorZone.toScreen(it.x, it.y)
            target?.tap(x, y, tapArea, avoidArea)
        }
        pendingVolume.forEach { up -> target?.volume(up) }
        pendingNav?.let { target?.navigate(it) }
        pendingSystem?.let { target?.systemAction(it) }
        pendingZoom.forEach { zoomIn -> target?.zoom(zoomIn) }
    }

    /** El servicio de accesibilidad se conecta (con sus acciones) o se desconecta (`null`). */
    fun registerActions(actions: GestureActions?) =
        synchronized(lock) {
            this.actions = actions
            mutableState.update { it.copy(accessibilityReady = actions != null) }
        }

    private val mutableDiagnostics = MutableStateFlow(EngineDiagnostics())

    /** Lo que el motor ve y qué pasó con el último movimiento, para la pantalla de práctica. */
    val diagnostics: StateFlow<EngineDiagnostics> = mutableDiagnostics.asStateFlow()

    private val mutableLastFrame = MutableStateFlow<HandFrame?>(null)

    /** El último fotograma de la mano, para dibujar los puntos en la pantalla de práctica. */
    val lastFrame: StateFlow<HandFrame?> = mutableLastFrame.asStateFlow()

    private val mutableLog = MutableStateFlow<List<LogEntry>>(emptyList())

    /** Registro de lo que pasó, el más reciente primero (máximo [LOG_SIZE] líneas). */
    val log: StateFlow<List<LogEntry>> = mutableLog.asStateFlow()

    private var calibrationRecorder: CalibrationRecorder? = null
    private var calibrationBase = Calibration.EMPTY
    private val mutableCalibration = MutableStateFlow<CalibrationView?>(null)

    /** La grabación de calibración en curso o recién terminada (diseño 16), o `null` si no hay ninguna. */
    val calibration: StateFlow<CalibrationView?> = mutableCalibration.asStateFlow()

    /** Empieza a grabar [posture] para la calibración personal; [current] es lo ya calibrado, para no confundirlas. */
    fun startCalibration(
        posture: Posture,
        current: Calibration,
    ) = synchronized(lock) {
        calibrationRecorder = CalibrationRecorder(posture)
        calibrationBase = current
        mutableCalibration.value = CalibrationView(posture)
    }

    /** Cierra la grabación o su resultado. */
    fun closeCalibration() =
        synchronized(lock) {
            calibrationRecorder = null
            mutableCalibration.value = null
        }

    /** Suma la mano del fotograma a la grabación en curso; `true` si se está grabando (y los gestos no actúan). */
    private fun feedCalibration(frame: HandFrame): Boolean {
        val recorder = calibrationRecorder ?: return false
        if (mutableCalibration.value?.result != null) return false
        val hand = engine.peekHand(frame)
        recorder.add(hand, frame.timestampMs)
        mutableCalibration.value =
            CalibrationView(
                posture = recorder.target,
                progress = recorder.progress,
                handVisible = hand != null,
                result = if (recorder.isDone) recorder.result(calibrationBase) else null,
            )
        return true
    }

    private val recent = ArrayDeque<HandFrame>()

    private fun rememberFrame(frame: HandFrame) {
        recent.addLast(frame)
        while (recent.isNotEmpty() && frame.timestampMs - recent.first().timestampMs > RECENT_FRAMES_MS) recent.removeFirst()
    }

    /**
     * Los fotogramas del último segundo y medio (con la visión encendida), para guardar los puntos de la mano de un
     * intento de la prueba de precisión.
     */
    fun recentFrames(): List<HandFrame> = synchronized(lock) { recent.toList() }

    @Volatile private var practiceMode = false

    /** Qué hace cada gesto que el usuario puede cambiar (diseño 17). */
    private var actionMap = ActionMap()

    private val practiceMonitor = PracticeMonitor()
    private val mutablePractice = MutableStateFlow(PracticeView())

    /** Lo que muestra Probar gestos: la pose, la acción, el anillo, las poses más vistas y las ya probadas. */
    val practice: StateFlow<PracticeView> = mutablePractice.asStateFlow()

    /** En modo práctica se reconocen los gestos pero no se ejecutan acciones (design.md §10, modo Probar). */
    fun setPracticeMode(enabled: Boolean) {
        synchronized(lock) {
            if (practiceMode && !enabled) {
                practiceMonitor.reset()
                mutablePractice.value = PracticeView()
            }
            practiceMode = enabled
        }
    }

    @Volatile private var practiceArea: ScreenArea? = null

    /** Dónde está el texto de prueba en la pantalla de práctica, o `null` si no se ve. */
    fun setPracticeArea(area: ScreenArea?) {
        practiceArea = area
    }

    @Volatile private var practiceTapArea: ScreenArea? = null

    /** Dónde está el botón de prueba del clic en la pantalla de práctica, o `null` si no se ve. */
    fun setPracticeTapArea(area: ScreenArea?) {
        practiceTapArea = area
    }

    /** Aplica los ajustes al momento, sin apagar la visión (RF-10.2). */
    fun applySettings(settings: ManitoSettings) =
        synchronized(lock) {
            val config = settings.engineConfig(baseConfig)
            engineConfig = config
            engine.updateConfig(config)
            autoOffMinutes = settings.autoOffMinutes
            actionMap = settings.actions
            val state = mutableState.value
            if (state.vision == VisionState.ACTIVE || state.vision == VisionState.PAUSED) {
                if (!config.requireActivationPose) mutableState.update { it.copy(armed = true) }
                startAutoOff()
            }
        }

    /** Dónde está la esfera en la pantalla (píxeles), o `null` si no se ve: el clic no la toca (RF-7). */
    fun setSphereArea(area: ScreenArea?) {
        sphereArea = area
    }

    @Volatile private var sphereArea: ScreenArea? = null

    /** El servicio de accesibilidad cuenta cómo terminó el toque. */
    fun onTapResult(result: TapResult) = addLog(OutcomeText.tap(result))

    /** El servicio de accesibilidad cuenta si Android tomó la captura. */
    fun onScreenshotResult(success: Boolean) = addLog(OutcomeText.screenshot(success))

    /** El servicio de accesibilidad cuenta si Android hizo el deslizamiento o lo canceló. */
    fun onScrollDispatched(success: Boolean) {
        val quiet = synchronized(lock) { (quietDispatches > 0).also { if (it) quietDispatches-- } }
        // Los pasos repetidos de una pose no llenan el registro; un fallo siempre se cuenta.
        if (!success || !quiet) addLog(OutcomeText.dispatched(success))
    }

    // Serie de pasos con la pose quieta: solo el primero queda en el registro.
    private var lastStepAtMs = Long.MIN_VALUE / 2
    private var lastStepDirection: Direction? = null
    private var quietDispatches = 0

    private fun isRepeatedStep(outcome: GestureOutcome): Boolean {
        val event = (outcome as? GestureOutcome.Accepted)?.event as? GestureEvent.Scroll ?: return false
        if (!event.steady) return false
        val repeated = event.direction == lastStepDirection && outcome.timestampMs - lastStepAtMs <= STEP_RUN_GAP_MS
        lastStepAtMs = outcome.timestampMs
        lastStepDirection = event.direction
        if (repeated) quietDispatches++
        return repeated
    }

    // Serie de pasos de volumen: solo el primero de cada sentido queda en el registro.
    private var lastVolumeAtMs = Long.MIN_VALUE / 2
    private var lastVolumeDirection: Direction? = null

    private fun isRepeatedVolume(outcome: GestureOutcome): Boolean {
        val event = (outcome as? GestureOutcome.Accepted)?.event as? GestureEvent.Volume ?: return false
        val repeated = event.direction == lastVolumeDirection && outcome.timestampMs - lastVolumeAtMs <= STEP_RUN_GAP_MS
        lastVolumeAtMs = outcome.timestampMs
        lastVolumeDirection = event.direction
        return repeated
    }

    private fun addLog(text: String) {
        logger(text)
        val entry = LogEntry(now(), text)
        mutableLog.update { (listOf(entry) + it).take(LOG_SIZE) }
    }

    /** Escucha cada fotograma que llega mientras la visión está encendida (para el grabador de depuración). */
    fun setFrameListener(listener: ((HandFrame) -> Unit)?) =
        synchronized(lock) {
            frameListener = listener
        }

    private fun turnOff(
        reason: OffReason,
        error: String?,
    ) {
        if (mutableState.value.vision == VisionState.OFF) return
        actions?.hideCursor()
        autoOffJob?.cancel()
        autoOffJob = null
        mutableState.update {
            it.copy(
                vision = VisionState.OFF,
                armed = false,
                handDetected = false,
                lastOffReason = reason,
                lastError = error,
            )
        }
    }

    private fun startAutoOff() {
        autoOffJob?.cancel()
        val minutes = autoOffMinutes ?: return
        val limitMs = minutes * 60_000L
        autoOffJob =
            scope.launch {
                while (true) {
                    val remaining = synchronized(lock) { limitMs - (now() - lastHandAtMs) }
                    if (remaining <= 0) {
                        stopVision(OffReason.NO_HAND)
                        return@launch
                    }
                    delay(remaining)
                }
            }
    }
}

/**
 * La zona central de la imagen (del 15 % al 85 %) se estira a toda la pantalla, para llegar a los bordes con el cursor
 * sin sacar la mano del cuadro (design.md §5.2, puntero).
 */
object CursorZone {
    const val START = 0.15f
    const val END = 0.85f

    fun toScreen(
        x: Float,
        y: Float,
    ): Pair<Float, Float> = stretch(x) to stretch(y)

    private fun stretch(value: Float) = ((value - START) / (END - START)).coerceIn(0f, 1f)
}

/** Una línea del registro de la pantalla de práctica. */
data class LogEntry(
    val timestampMs: Long,
    val text: String,
)

const val LOG_SIZE = 10

/** Dos deslizamientos de la pose más separados que esto empiezan otra serie en el registro. */
private const val STEP_RUN_GAP_MS = 1_500L

/** Cuánto se guarda de los últimos fotogramas para los puntos de la mano de la prueba de precisión. */
const val RECENT_FRAMES_MS = 1_500L
