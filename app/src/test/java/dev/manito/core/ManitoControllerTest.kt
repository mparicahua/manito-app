package dev.manito.core

import dev.manito.gestures.EngineConfig
import dev.manito.gestures.calibration.Calibration
import dev.manito.gestures.calibration.CalibrationResult
import dev.manito.gestures.features.Posture
import dev.manito.gestures.NavTarget
import dev.manito.gestures.ScrollMode
import dev.manito.gestures.model.CannedGesture
import dev.manito.gestures.model.CannedGestureType
import dev.manito.gestures.model.Hand
import dev.manito.gestures.model.HandFrame
import dev.manito.gestures.model.Handedness
import dev.manito.gestures.model.Landmark
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** Pruebas de la máquina de estados de la visión en ManitoController (T2.2, RF-3, RF-5). */
@OptIn(ExperimentalCoroutinesApi::class)
class ManitoControllerTest {
    private val scrolls = mutableListOf<Pair<Boolean, Float>>()
    private val scrollAreas = mutableListOf<ScreenArea?>()
    private val steadyFlags = mutableListOf<Boolean>()
    private val cursor = mutableListOf<Triple<Float, Float, Boolean>>()
    private var cursorHidden = 0
    private val taps = mutableListOf<Triple<Float, Float, ScreenArea?>>()
    private val avoided = mutableListOf<ScreenArea?>()
    private val volumeSteps = mutableListOf<Boolean>()
    private val navigations = mutableListOf<NavTarget>()
    private val zoomSteps = mutableListOf<Boolean>()
    private var screenshots = 0
    private val systemActions = mutableListOf<QuickAction>()
    private val actions =
        object : GestureActions {
            override fun scroll(
                swipeUp: Boolean,
                magnitude: Float,
                area: ScreenArea?,
                steady: Boolean,
            ) {
                scrolls += swipeUp to magnitude
                scrollAreas += area
                steadyFlags += steady
            }

            override fun screenshot() {
                screenshots++
            }

            override fun showCursor(
                x: Float,
                y: Float,
                pressed: Boolean,
            ) {
                cursor += Triple(x, y, pressed)
            }

            override fun hideCursor() {
                cursorHidden++
            }

            override fun tap(
                x: Float,
                y: Float,
                area: ScreenArea?,
                avoid: ScreenArea?,
            ) {
                taps += Triple(x, y, area)
                avoided += avoid
            }

            override fun zoom(zoomIn: Boolean) {
                zoomSteps += zoomIn
            }

            override fun navigate(target: NavTarget) {
                navigations += target
            }

            override fun volume(up: Boolean) {
                volumeSteps += up
            }

            override fun systemAction(action: QuickAction) {
                systemActions += action
            }
        }

    private fun TestScope.controller(
        autoOffMinutes: Int? = 2,
        naturalScroll: Boolean = true,
        engineConfig: EngineConfig = EngineConfig(scrollMode = ScrollMode.SWIPE, requireActivationPose = false),
    ) = ManitoController(backgroundScope, { testScheduler.currentTime }, engineConfig, autoOffMinutes, naturalScroll)

    private fun ManitoController.turnOn() {
        onVisionStarting()
        onCameraReady()
    }

    /** Mano abierta (o puño) del tamaño 0,2, con el centro de la palma en ([x], [y]). */
    private fun hand(
        y: Float,
        fist: Boolean = false,
    ): Hand {
        val offsets =
            if (fist) {
                FIST
            } else {
                OPEN
            }
        val landmarks = offsets.map { (dx, dy) -> Landmark(0.5f + dx * 0.2f, y + (dy + 0.75f) * 0.2f) }
        val gesture = if (fist) CannedGestureType.CLOSED_FIST else CannedGestureType.OPEN_PALM
        return Hand(landmarks, Handedness.RIGHT, 0.95f, CannedGesture(gesture, 0.9f))
    }

    /** Fotogramas cada 66 ms durante [ms] con la mano quieta en [y], o moviéndose hasta [toY]. */
    private fun TestScope.feed(
        controller: ManitoController,
        ms: Long,
        y: Float,
        toY: Float = y,
        fist: Boolean = false,
    ) {
        val steps = (ms / 66).toInt().coerceAtLeast(1)
        for (i in 1..steps) {
            advanceTimeBy(66)
            val currentY = y + (toY - y) * i / steps
            controller.onHandFrame(HandFrame(testScheduler.currentTime, listOf(hand(currentY, fist))))
        }
    }

    /** Gesto OK quieto durante [ms]. */
    private fun TestScope.feedOk(
        controller: ManitoController,
        ms: Long,
    ) {
        val steps = (ms / 66).toInt()
        repeat(steps) {
            advanceTimeBy(66)
            val landmarks = OK.map { (dx, dy) -> Landmark(0.5f + dx * 0.2f, 0.5f + (dy + 0.75f) * 0.2f) }
            controller.onHandFrame(HandFrame(testScheduler.currentTime, listOf(Hand(landmarks, Handedness.RIGHT, 0.95f, null))))
        }
    }

    /** Pose quieta (índice arriba o paz) durante [ms]. */
    private fun TestScope.feedPose(
        controller: ManitoController,
        ms: Long,
        victory: Boolean,
    ) {
        val steps = (ms / 66).toInt()
        val offsets = if (victory) VICTORY else POINTING
        val gesture = CannedGesture(if (victory) CannedGestureType.VICTORY else CannedGestureType.POINTING_UP, 0.9f)
        repeat(steps) {
            advanceTimeBy(66)
            val landmarks = offsets.map { (dx, dy) -> Landmark(0.5f + dx * 0.2f, 0.5f + (dy + 0.75f) * 0.2f) }
            controller.onHandFrame(HandFrame(testScheduler.currentTime, listOf(Hand(landmarks, Handedness.RIGHT, 0.95f, gesture))))
        }
    }

    /** Los dos índices arriba: la mano derecha en [rightX] y la izquierda en 1 − [rightX], moviéndose hasta [toRightX]. */
    private fun TestScope.feedZoom(
        controller: ManitoController,
        ms: Long,
        rightX: Float,
        toRightX: Float = rightX,
    ) {
        val steps = (ms / 66).toInt()
        val gesture = CannedGesture(CannedGestureType.POINTING_UP, 0.9f)
        for (i in 1..steps) {
            advanceTimeBy(66)
            val x = rightX + (toRightX - rightX) * i / steps
            val right = POINTING.map { (dx, dy) -> Landmark(x + dx * 0.2f, 0.5f + (dy + 0.75f) * 0.2f) }
            val left = POINTING.map { (dx, dy) -> Landmark(1 - x - dx * 0.2f, 0.5f + (dy + 0.75f) * 0.2f) }
            controller.onHandFrame(
                HandFrame(
                    testScheduler.currentTime,
                    listOf(Hand(right, Handedness.RIGHT, 0.95f, gesture), Hand(left, Handedness.LEFT, 0.95f, gesture)),
                ),
            )
        }
    }

    @Test
    fun `separar los dos índices acerca con zoom`() =
        runTest {
            val c = poseController()
            c.registerActions(actions)
            c.turnOn()

            feedZoom(c, 500, rightX = 0.7f)
            feedZoom(c, 600, rightX = 0.7f, toRightX = 0.9f)

            assertThat(zoomSteps).isNotEmpty().allMatch { it }
            assertThat(scrolls).isEmpty()
        }

    @Test
    fun `en práctica el zoom solo se cuenta`() =
        runTest {
            val c = poseController()
            c.registerActions(actions)
            c.turnOn()
            c.setPracticeMode(true)

            feedZoom(c, 500, rightX = 0.7f)
            feedZoom(c, 600, rightX = 0.7f, toRightX = 0.9f)

            assertThat(zoomSteps).isEmpty()
            assertThat(c.log.value.map { it.text }).anyMatch { it.contains("acerco") }
        }

    @Test
    fun `aplicar ajustes cambia los gestos sin apagar la visión`() =
        runTest {
            val c = poseController()
            c.registerActions(actions)
            c.turnOn()

            c.applySettings(ManitoSettings(armedSeconds = null, disabled = setOf(dev.manito.gestures.GestureId.SCROLL)))
            feedPose(c, 1_500, victory = true)

            assertThat(c.state.value.vision).isEqualTo(VisionState.ACTIVE)
            assertThat(scrolls).isEmpty()
        }

    @Test
    fun `con apagado automático en nunca la visión sigue sin mano`() =
        runTest {
            val c = controller()
            c.applySettings(ManitoSettings(autoOffMinutes = null))
            c.turnOn()

            advanceTimeBy(10 * 60_000L)
            runCurrent()

            assertThat(c.state.value.vision).isEqualTo(VisionState.ACTIVE)
        }

    @Test
    fun `cambiar el apagado automático con la visión encendida usa el nuevo tiempo`() =
        runTest {
            val c = controller()
            c.turnOn()
            c.applySettings(ManitoSettings(autoOffMinutes = 5))

            advanceTimeBy(3 * 60_000L)
            runCurrent()
            assertThat(c.state.value.vision).isEqualTo(VisionState.ACTIVE)
            advanceTimeBy(3 * 60_000L)
            runCurrent()
            assertThat(c.state.value.vision).isEqualTo(VisionState.OFF)
        }

    @Test
    fun `la ventana de armado de los ajustes es la que usa la esfera`() =
        runTest {
            val c = poseController()

            c.applySettings(ManitoSettings(armedSeconds = 30))

            assertThat(c.engineConfig.activationWindowMs).isEqualTo(30_000)
        }

    /** Pulgar arriba (o abajo con [down]) quieto durante [ms]; MediaPipe lo reconoce. */
    private fun TestScope.feedThumb(
        controller: ManitoController,
        ms: Long,
        down: Boolean = false,
    ) {
        val steps = (ms / 66).toInt()
        val gesture = CannedGesture(if (down) CannedGestureType.THUMB_DOWN else CannedGestureType.THUMB_UP, 0.9f)
        repeat(steps) {
            advanceTimeBy(66)
            val pose = if (down) THUMB_DOWN else THUMB_UP
            val landmarks = pose.map { (dx, dy) -> Landmark(0.5f + dx * 0.2f, 0.5f + (dy + 0.75f) * 0.2f) }
            controller.onHandFrame(HandFrame(testScheduler.currentTime, listOf(Hand(landmarks, Handedness.RIGHT, 0.95f, gesture))))
        }
    }

    @Test
    fun `pulgar arriba va a Inicio y pulgar abajo vuelve atrás`() =
        runTest {
            val c = poseController()
            c.registerActions(actions)
            c.turnOn()

            feedThumb(c, 800)
            feed(c, 400, y = 0.5f, fist = true)
            feedThumb(c, 1_000, down = true)

            assertThat(navigations).containsExactly(NavTarget.HOME, NavTarget.BACK)
        }

    @Test
    fun `con otra acción elegida el pulgar arriba hace esa acción`() =
        runTest {
            val c = poseController()
            c.registerActions(actions)
            c.applySettings(
                ManitoSettings(
                    armedSeconds = null,
                    actions = ActionMap().with(ActionGesture.THUMB_UP, QuickAction.RECENTS).with(ActionGesture.THUMB_DOWN, QuickAction.SCREENSHOT),
                ),
            )
            c.turnOn()

            feedThumb(c, 800)
            feed(c, 400, y = 0.5f, fist = true)
            feedThumb(c, 1_000, down = true)

            assertThat(navigations).isEmpty()
            assertThat(systemActions).containsExactly(QuickAction.RECENTS)
            assertThat(screenshots).isEqualTo(1)
            assertThat(c.log.value.map { it.text }).anyMatch { it.contains("apps recientes") }
        }

    @Test
    fun `un gesto puesto en nada no hace nada`() =
        runTest {
            val c = poseController()
            c.registerActions(actions)
            c.applySettings(ManitoSettings(armedSeconds = null, actions = ActionMap().with(ActionGesture.THUMB_UP, QuickAction.NONE)))
            c.turnOn()

            feedThumb(c, 800)

            assertThat(navigations).isEmpty()
            assertThat(systemActions).isEmpty()
        }

    @Test
    fun `calibrar el pulgar arriba graba dos segundos sin actuar y da la pose personal`() =
        runTest {
            val c = poseController()
            c.registerActions(actions)
            c.turnOn()

            c.startCalibration(Posture.THUMB_UP, Calibration.EMPTY)
            assertThat(c.calibration.value).isEqualTo(CalibrationView(Posture.THUMB_UP))
            feedThumb(c, 1_000)
            assertThat(c.calibration.value!!.progress).isBetween(0.4f, 0.6f)
            assertThat(c.calibration.value!!.handVisible).isTrue()
            assertThat(c.calibration.value!!.result).isNull()
            feedThumb(c, 1_200)

            assertThat(navigations).isEmpty()
            val result = c.calibration.value!!.result
            assertThat(result).isInstanceOf(CalibrationResult.Saved::class.java)

            // Con la calibración guardada, el pulgar vuelve a actuar.
            val saved = (result as CalibrationResult.Saved).prototype
            c.closeCalibration()
            c.applySettings(ManitoSettings(armedSeconds = null, calibration = Calibration().with(Posture.THUMB_UP, saved)))
            feedThumb(c, 1_000)
            assertThat(c.calibration.value).isNull()
            assertThat(navigations).containsExactly(NavTarget.HOME)
        }

    @Test
    fun `guarda solo el último segundo y medio de fotogramas para la prueba de precisión`() =
        runTest {
            val c = poseController()
            assertThat(c.recentFrames()).isEmpty()
            c.turnOn()

            feed(c, 3_000, y = 0.5f)

            val frames = c.recentFrames()
            assertThat(frames).isNotEmpty()
            assertThat(frames.last().timestampMs - frames.first().timestampMs).isLessThanOrEqualTo(RECENT_FRAMES_MS)
            assertThat(frames.last().timestampMs).isEqualTo(testScheduler.currentTime)
        }

    @Test
    fun `en práctica el pulgar no sale de la pantalla y lo explica`() =
        runTest {
            val c = poseController()
            c.registerActions(actions)
            c.turnOn()
            c.setPracticeMode(true)

            feedThumb(c, 800)

            assertThat(navigations).isEmpty()
            assertThat(c.log.value.map { it.text }).anyMatch { it.contains("Inicio") && it.contains("práctica") }
        }

    /** Tres dedos (índice, medio y anular) durante [ms], con la palma moviéndose de [y] a [toY]. */
    private fun TestScope.feedThree(
        controller: ManitoController,
        ms: Long,
        y: Float = 0.5f,
        toY: Float = y,
    ) {
        val steps = (ms / 66).toInt()
        for (i in 1..steps) {
            advanceTimeBy(66)
            val currentY = y + (toY - y) * i / steps
            val landmarks = THREE.map { (dx, dy) -> Landmark(0.5f + dx * 0.2f, currentY + (dy + 0.75f) * 0.2f) }
            controller.onHandFrame(HandFrame(testScheduler.currentTime, listOf(Hand(landmarks, Handedness.RIGHT, 0.95f, null))))
        }
    }

    @Test
    fun `tres dedos subiendo la mano suben el volumen y lo cuentan en el registro`() =
        runTest {
            val c = poseController()
            c.registerActions(actions)
            c.turnOn()

            feedThree(c, 500)
            // La mano mide 0,2: subir 0,2 es un tamaño de mano, tres pasos de 0,3.
            feedThree(c, 660, y = 0.5f, toY = 0.3f)

            assertThat(volumeSteps).containsExactly(true, true, true)
            assertThat(scrolls).isEmpty()
            assertThat(c.log.value.map { it.text }).anyMatch { it.startsWith("Sí: sube el volumen") }
        }

    @Test
    fun `tres dedos bajando la mano bajan el volumen`() =
        runTest {
            val c = poseController()
            c.registerActions(actions)
            c.turnOn()

            feedThree(c, 500)
            feedThree(c, 660, y = 0.5f, toY = 0.64f)

            assertThat(volumeSteps).containsExactly(false, false)
        }

    @Test
    fun `en pausa el volumen no cambia`() =
        runTest {
            val c = poseController()
            c.registerActions(actions)
            c.turnOn()

            feed(c, 1_300, y = 0.5f, fist = true)
            feedThree(c, 500)
            feedThree(c, 660, y = 0.5f, toY = 0.3f)

            assertThat(c.state.value.vision).isEqualTo(VisionState.PAUSED)
            assertThat(volumeSteps).isEmpty()
        }

    @Test
    fun `el toque lleva el lugar de la esfera para no tocarla`() =
        runTest {
            val c = poseController()
            c.registerActions(actions)
            c.turnOn()
            val sphere = ScreenArea(900f, 400f, 1000f, 500f)
            c.setSphereArea(sphere)

            feedCursor(c, 800)
            feedCursor(c, 264, pressed = true)
            feedCursor(c, 264)

            assertThat(avoided).containsExactly(sphere)
        }

    @Test
    fun `sin esfera a la vista el toque no evita nada`() =
        runTest {
            val c = poseController()
            c.registerActions(actions)
            c.turnOn()
            c.setSphereArea(ScreenArea(900f, 400f, 1000f, 500f))
            c.setSphereArea(null)

            feedCursor(c, 800)
            feedCursor(c, 264, pressed = true)
            feedCursor(c, 264)

            assertThat(avoided).containsExactly(null)
        }

    @Test
    fun `un clic sobre la esfera queda en el registro`() =
        runTest {
            val c = poseController()

            c.onTapResult(TapResult.ON_SPHERE)

            assertThat(c.log.value.first().text).contains("esfera")
        }

    /** La pose "te quiero" con la mano centrada en ([x], 0,5); con [pressed] el pulgar va pegado (gatillo). */
    private fun TestScope.feedCursor(
        controller: ManitoController,
        ms: Long,
        x: Float = 0.5f,
        pressed: Boolean = false,
    ) {
        val steps = (ms / 66).toInt()
        val offsets = if (pressed) ILY_PRESSED else ILY
        val gesture = if (pressed) null else CannedGesture(CannedGestureType.I_LOVE_YOU, 0.9f)
        repeat(steps) {
            advanceTimeBy(66)
            val landmarks = offsets.map { (dx, dy) -> Landmark(x + dx * 0.2f, 0.5f + (dy + 0.75f) * 0.2f) }
            controller.onHandFrame(HandFrame(testScheduler.currentTime, listOf(Hand(landmarks, Handedness.RIGHT, 0.95f, gesture))))
        }
    }

    @Test
    fun `la pose te quiero muestra el cursor estirando la zona activa a toda la pantalla`() =
        runTest {
            val c = poseController()
            c.registerActions(actions)
            c.turnOn()

            feedCursor(c, 800, x = 0.5f)

            // La punta del índice queda en x = 0,5 - 0,4 · 0,2 = 0,42 de la imagen: (0,42 - 0,15) / 0,7 ≈ 0,386 de la pantalla.
            assertThat(cursor).isNotEmpty()
            assertThat(cursor.last().first).isCloseTo(0.386f, org.assertj.core.api.Assertions.within(0.01f))
            assertThat(cursor.last().third).isFalse()
        }

    @Test
    fun `el gatillo hace un toque donde estaba el cursor y lo cuenta en el registro`() =
        runTest {
            val c = poseController()
            c.registerActions(actions)
            c.turnOn()

            feedCursor(c, 800)
            feedCursor(c, 264, pressed = true)
            feedCursor(c, 264)

            assertThat(taps).hasSize(1)
            assertThat(taps.single().first).isCloseTo(cursor.first { it.third }.first, org.assertj.core.api.Assertions.within(0.001f))
            assertThat(taps.single().third).isNull()
            assertThat(c.log.value.map { it.text }).anyMatch { it.startsWith("Sí: clic") }
        }

    @Test
    fun `al dejar la pose el cursor se esconde`() =
        runTest {
            val c = poseController()
            c.registerActions(actions)
            c.turnOn()

            feedCursor(c, 800)
            feed(c, 800, y = 0.5f, fist = true)

            assertThat(cursorHidden).isGreaterThanOrEqualTo(1)
        }

    @Test
    fun `al apagar la visión el cursor se esconde`() =
        runTest {
            val c = poseController()
            c.registerActions(actions)
            c.turnOn()

            feedCursor(c, 800)
            c.stopVision()

            assertThat(cursorHidden).isGreaterThanOrEqualTo(1)
        }

    @Test
    fun `en práctica el toque solo vale sobre el botón de prueba`() =
        runTest {
            val c = poseController()
            c.registerActions(actions)
            c.turnOn()
            val button = ScreenArea(100f, 200f, 400f, 300f)
            c.setPracticeMode(true)
            c.setPracticeTapArea(button)

            feedCursor(c, 800)
            feedCursor(c, 264, pressed = true)
            feedCursor(c, 264)

            assertThat(taps.single().third).isEqualTo(button)
        }

    @Test
    fun `en práctica sin botón de prueba a la vista no se toca nada`() =
        runTest {
            val c = poseController()
            c.registerActions(actions)
            c.turnOn()
            c.setPracticeMode(true)

            feedCursor(c, 800)
            feedCursor(c, 264, pressed = true)
            feedCursor(c, 264)

            assertThat(taps).isEmpty()
        }

    @Test
    fun `el resultado del toque queda en el registro`() =
        runTest {
            val c = poseController()

            c.onTapResult(TapResult.DONE)
            assertThat(c.log.value.first().text).startsWith("Toque enviado")
            c.onTapResult(TapResult.OUTSIDE_TEST_BUTTON)
            assertThat(c.log.value.first().text).contains("botón de prueba")
            c.onTapResult(TapResult.FAILED)
            assertThat(c.log.value.first().text).startsWith("Android no hizo el toque")
        }

    private fun TestScope.poseController() = controller(engineConfig = EngineConfig(requireActivationPose = false))

    @Test
    fun `el índice arriba sostenido sube la página con un deslizamiento largo por segundo`() =
        runTest {
            val c = poseController()
            c.registerActions(actions)
            c.turnOn()

            feedPose(c, 2_900, victory = false)

            assertThat(scrolls).hasSizeGreaterThanOrEqualTo(3)
            // Subir la página es deslizar el dedo hacia abajo.
            assertThat(scrolls.map { it.first }).allMatch { !it }
            assertThat(steadyFlags).allMatch { it }
        }

    @Test
    fun `la paz sostenida baja la página aunque el scroll natural esté apagado`() =
        runTest {
            val c = controller(naturalScroll = false, engineConfig = EngineConfig(requireActivationPose = false))
            c.registerActions(actions)
            c.turnOn()

            feedPose(c, 1_000, victory = true)

            assertThat(scrolls).isNotEmpty()
            assertThat(scrolls.map { it.first }).allMatch { it }
        }

    @Test
    fun `con el scroll invertido el índice baja la página y la paz puesta en nada no desliza`() =
        runTest {
            val c = poseController()
            c.registerActions(actions)
            c.applySettings(
                ManitoSettings(
                    armedSeconds = null,
                    actions = ActionMap().with(ActionGesture.POINTING_UP, ScrollAction.PAGE_DOWN).with(ActionGesture.VICTORY, ScrollAction.NONE),
                ),
            )
            c.turnOn()

            feedPose(c, 1_000, victory = false)
            assertThat(scrolls).isNotEmpty()
            // Bajar la página es deslizar el dedo hacia arriba.
            assertThat(scrolls.map { it.first }).allMatch { it }

            scrolls.clear()
            feed(c, 600, y = 0.5f, fist = true)
            feedPose(c, 1_500, victory = true)
            assertThat(scrolls).isEmpty()
        }

    @Test
    fun `una serie de deslizamientos deja una sola línea de sí y de enviado en el registro`() =
        runTest {
            val c = poseController()
            c.registerActions(actions)
            c.turnOn()

            feedPose(c, 2_900, victory = false)
            repeat(scrolls.size) { c.onScrollDispatched(true) }

            val texts = c.log.value.map { it.text }
            assertThat(scrolls.size).isGreaterThan(2)
            assertThat(texts.count { it.startsWith("Sí: scroll") }).isEqualTo(1)
            assertThat(texts.count { it.startsWith("Scroll enviado") }).isEqualTo(1)
        }

    @Test
    fun `si un paso de la serie falla, el registro lo dice`() =
        runTest {
            val c = poseController()
            c.registerActions(actions)
            c.turnOn()

            feedPose(c, 1_400, victory = false)
            c.onScrollDispatched(true)
            c.onScrollDispatched(false)

            assertThat(c.log.value.first().text).startsWith("Android no hizo el scroll")
        }

    @Test
    fun `tras soltar la pose, la siguiente serie vuelve a quedar en el registro`() =
        runTest {
            val c = poseController()
            c.registerActions(actions)
            c.turnOn()

            feedPose(c, 700, victory = false)
            empty(c, 1_500)
            feedPose(c, 700, victory = true)

            val texts = c.log.value.map { it.text }
            assertThat(texts.count { it.startsWith("Sí: scroll") }).isEqualTo(2)
        }

    private fun TestScope.empty(
        controller: ManitoController,
        ms: Long,
    ) {
        val steps = (ms / 66).toInt()
        repeat(steps) {
            advanceTimeBy(66)
            controller.onHandFrame(HandFrame(testScheduler.currentTime))
        }
    }

    @Test
    fun `empieza apagada`() =
        runTest {
            assertThat(controller().state.value.vision).isEqualTo(VisionState.OFF)
        }

    @Test
    fun `apagada pasa a encendiendo y luego a activa`() =
        runTest {
            val c = controller()

            c.onVisionStarting()
            assertThat(c.state.value.vision).isEqualTo(VisionState.STARTING)

            c.onCameraReady()
            assertThat(c.state.value.vision).isEqualTo(VisionState.ACTIVE)
        }

    @Test
    fun `un error de cámara al encender la apaga y guarda el motivo`() =
        runTest {
            val c = controller()
            c.onVisionStarting()

            c.onCameraError("La cámara está ocupada")

            assertThat(c.state.value.vision).isEqualTo(VisionState.OFF)
            assertThat(c.state.value.lastOffReason).isEqualTo(OffReason.ERROR)
            assertThat(c.state.value.lastError).isEqualTo("La cámara está ocupada")
        }

    @Test
    fun `cámara lista sin haber empezado a encender no hace nada`() =
        runTest {
            val c = controller()

            c.onCameraReady()

            assertThat(c.state.value.vision).isEqualTo(VisionState.OFF)
        }

    @Test
    fun `apagar desde activa la deja apagada por el usuario`() =
        runTest {
            val c = controller()
            c.turnOn()

            c.stopVision()

            assertThat(c.state.value.vision).isEqualTo(VisionState.OFF)
            assertThat(c.state.value.lastOffReason).isEqualTo(OffReason.USER)
        }

    @Test
    fun `al apagar la pantalla se apaga la visión`() =
        runTest {
            val c = controller()
            c.turnOn()

            c.onScreenOff()

            assertThat(c.state.value.lastOffReason).isEqualTo(OffReason.SCREEN_OFF)
            assertThat(c.state.value.vision).isEqualTo(VisionState.OFF)
        }

    @Test
    fun `puño 1 s pausa y otro puño 1 s reanuda`() =
        runTest {
            val c = controller()
            c.turnOn()

            feed(c, 1_200, y = 0.5f, fist = true)
            assertThat(c.state.value.vision).isEqualTo(VisionState.PAUSED)

            feed(c, 600, y = 0.5f)
            feed(c, 1_200, y = 0.5f, fist = true)
            assertThat(c.state.value.vision).isEqualTo(VisionState.ACTIVE)
        }

    @Test
    fun `un scroll de la mano llega al servicio de accesibilidad`() =
        runTest {
            val c = controller()
            c.registerActions(actions)
            c.turnOn()

            feed(c, 300, y = 0.6f)
            feed(c, 264, y = 0.6f, toY = 0.44f)

            assertThat(scrolls).hasSize(1)
            assertThat(scrolls.single().first).isTrue()
            assertThat(c.state.value.accessibilityReady).isTrue()
        }

    @Test
    fun `con el scroll invertido la mano que sube desliza hacia abajo`() =
        runTest {
            val c = controller(naturalScroll = false)
            c.registerActions(actions)
            c.turnOn()

            feed(c, 300, y = 0.6f)
            feed(c, 264, y = 0.6f, toY = 0.44f)

            assertThat(scrolls.single().first).isFalse()
        }

    @Test
    fun `en pausa no se hace ningún scroll`() =
        runTest {
            val c = controller()
            c.registerActions(actions)
            c.turnOn()
            feed(c, 1_200, y = 0.6f, fist = true)

            feed(c, 300, y = 0.6f)
            feed(c, 264, y = 0.6f, toY = 0.44f)

            assertThat(scrolls).isEmpty()
        }

    @Test
    fun `sin servicio de accesibilidad el scroll no falla`() =
        runTest {
            val c = controller()
            c.turnOn()

            feed(c, 300, y = 0.6f)
            feed(c, 264, y = 0.6f, toY = 0.44f)

            assertThat(c.state.value.accessibilityReady).isFalse()
            assertThat(c.state.value.vision).isEqualTo(VisionState.ACTIVE)
        }

    @Test
    fun `al desconectarse la accesibilidad deja de recibir scrolls`() =
        runTest {
            val c = controller()
            c.registerActions(actions)
            c.registerActions(null)
            c.turnOn()

            feed(c, 300, y = 0.6f)
            feed(c, 264, y = 0.6f, toY = 0.44f)

            assertThat(scrolls).isEmpty()
            assertThat(c.state.value.accessibilityReady).isFalse()
        }

    @Test
    fun `apagada los fotogramas no hacen nada`() =
        runTest {
            val c = controller()
            c.registerActions(actions)

            feed(c, 300, y = 0.6f)
            feed(c, 264, y = 0.6f, toY = 0.44f)

            assertThat(scrolls).isEmpty()
        }

    @Test
    fun `con la pose de activación pedida el estado muestra cuando se arma`() =
        runTest {
            val c = controller(engineConfig = EngineConfig())
            c.turnOn()
            assertThat(c.state.value.armed).isFalse()

            feed(c, 1_200, y = 0.5f)

            assertThat(c.state.value.armed).isTrue()
        }

    @Test
    fun `el estado dice si hay una mano en el cuadro`() =
        runTest {
            val c = controller()
            c.turnOn()

            feed(c, 132, y = 0.5f)
            assertThat(c.state.value.handDetected).isTrue()

            empty(c, 132)
            assertThat(c.state.value.handDetected).isFalse()
        }

    @Test
    fun `sin mano durante 2 minutos la visión se apaga sola`() =
        runTest {
            val c = controller(autoOffMinutes = 2)
            c.turnOn()

            advanceTimeBy(119_000)
            runCurrent()
            assertThat(c.state.value.vision).isEqualTo(VisionState.ACTIVE)

            advanceTimeBy(2_000)
            runCurrent()
            assertThat(c.state.value.vision).isEqualTo(VisionState.OFF)
            assertThat(c.state.value.lastOffReason).isEqualTo(OffReason.NO_HAND)
        }

    @Test
    fun `ver la mano reinicia la cuenta del apagado automático`() =
        runTest {
            val c = controller(autoOffMinutes = 2)
            c.turnOn()

            advanceTimeBy(100_000)
            feed(c, 132, y = 0.5f)
            advanceTimeBy(100_000)
            runCurrent()

            assertThat(c.state.value.vision).isEqualTo(VisionState.ACTIVE)
        }

    @Test
    fun `en pausa también se apaga sola sin mano`() =
        runTest {
            val c = controller(autoOffMinutes = 1)
            c.turnOn()
            feed(c, 1_200, y = 0.5f, fist = true)

            advanceTimeBy(61_000)
            runCurrent()

            assertThat(c.state.value.vision).isEqualTo(VisionState.OFF)
        }

    @Test
    fun `con el apagado automático en nunca sigue encendida`() =
        runTest {
            val c = controller(autoOffMinutes = null)
            c.turnOn()

            advanceTimeBy(3_600_000)
            runCurrent()

            assertThat(c.state.value.vision).isEqualTo(VisionState.ACTIVE)
        }

    @Test
    fun `después de apagarse el temporizador no vuelve a actuar`() =
        runTest {
            val c = controller(autoOffMinutes = 1)
            c.turnOn()
            c.stopVision()
            c.turnOn()

            advanceTimeBy(30_000)
            runCurrent()
            assertThat(c.state.value.vision).isEqualTo(VisionState.ACTIVE)
            assertThat(c.state.value.lastOffReason).isEqualTo(OffReason.USER)
        }

    @Test
    fun `cada sesión de visión empieza desarmada aunque la anterior estuviera armada`() =
        runTest {
            val c = controller(engineConfig = EngineConfig())
            c.turnOn()
            feed(c, 1_200, y = 0.5f)
            assertThat(c.state.value.armed).isTrue()

            c.stopVision()
            c.turnOn()

            assertThat(c.state.value.armed).isFalse()
        }

    @Test
    fun `el grabador recibe los fotogramas mientras la visión está encendida`() =
        runTest {
            val c = controller()
            val seen = mutableListOf<HandFrame>()
            c.setFrameListener { seen += it }
            c.turnOn()

            feed(c, 330, y = 0.5f)
            c.setFrameListener(null)
            feed(c, 330, y = 0.5f)

            assertThat(seen).hasSize(5)
        }

    @Test
    fun `en modo práctica el scroll va solo al texto de prueba`() =
        runTest {
            val c = controller()
            val area = ScreenArea(100f, 1_000f, 900f, 1_800f)
            c.registerActions(actions)
            c.setPracticeMode(true)
            c.setPracticeArea(area)
            c.turnOn()

            feed(c, 300, y = 0.6f)
            feed(c, 264, y = 0.6f, toY = 0.44f)

            assertThat(scrollAreas).containsExactly(area)
            assertThat(c.log.value.first().text).startsWith("Sí").contains("texto de prueba")
        }

    @Test
    fun `en modo práctica sin texto de prueba visible no se desliza nada`() =
        runTest {
            val c = controller()
            c.registerActions(actions)
            c.setPracticeMode(true)
            c.turnOn()

            feed(c, 300, y = 0.6f)
            feed(c, 264, y = 0.6f, toY = 0.44f)

            assertThat(scrolls).isEmpty()
        }

    @Test
    fun `al salir del modo práctica el scroll vuelve a llegar a la pantalla`() =
        runTest {
            val c = controller()
            c.registerActions(actions)
            c.setPracticeMode(true)
            c.setPracticeMode(false)
            c.turnOn()

            feed(c, 300, y = 0.6f)
            feed(c, 264, y = 0.6f, toY = 0.44f)

            assertThat(scrolls).hasSize(1)
            assertThat(scrollAreas).containsExactly(null)
        }

    @Test
    fun `el gesto OK pide una captura y el registro dice cómo terminó`() =
        runTest {
            val c = controller()
            c.registerActions(actions)
            c.turnOn()

            feedOk(c, 700)
            assertThat(screenshots).isEqualTo(1)
            assertThat(c.log.value.first().text).startsWith("Sí").contains("captura")

            c.onScreenshotResult(false)
            assertThat(c.log.value.first().text).contains("no tomó")
        }

    @Test
    fun `en modo práctica el gesto OK también pide la captura`() =
        runTest {
            val c = controller()
            c.registerActions(actions)
            c.setPracticeMode(true)
            c.turnOn()

            feedOk(c, 700)

            assertThat(screenshots).isEqualTo(1)
        }

    @Test
    fun `el registro cuenta por qué un movimiento no contó y lo escribe en el logger`() =
        runTest {
            val lines = mutableListOf<String>()
            val c = ManitoController(backgroundScope, { testScheduler.currentTime }, EngineConfig(scrollMode = ScrollMode.SWIPE, requireActivationPose = false), logger = { lines += it })
            c.turnOn()

            feed(c, 300, y = 0.6f)
            feed(c, 132, y = 0.6f, toY = 0.52f)
            feed(c, 400, y = 0.52f)

            assertThat(c.log.value.first().text).startsWith("No").contains("corto")
            assertThat(lines.last()).contains("corto")
        }

    @Test
    fun `el registro cuenta cuando se arma y cuando un scroll llega bloqueado`() =
        runTest {
            val c = controller(engineConfig = EngineConfig(scrollMode = ScrollMode.SWIPE))
            c.turnOn()

            feed(c, 300, y = 0.6f)
            feed(c, 264, y = 0.6f, toY = 0.44f)
            assertThat(c.log.value.first().text).contains("desarmado")

            feed(c, 1_200, y = 0.44f)
            assertThat(c.log.value.first().text).contains("armados")
        }

    @Test
    fun `el registro guarda como máximo 10 líneas, la más reciente primero`() =
        runTest {
            val c = controller()
            c.turnOn()

            repeat(15) { c.onScrollDispatched(it % 2 == 0) }

            assertThat(c.log.value).hasSize(10)
            assertThat(c.log.value.first().text).contains("enviado")
        }

    @Test
    fun `el diagnóstico y el último fotograma siguen a la mano`() =
        runTest {
            val c = controller()
            c.turnOn()

            feed(c, 132, y = 0.5f)

            assertThat(c.diagnostics.value.handVisible).isTrue()
            assertThat(c.lastFrame.value?.hands).hasSize(1)
        }

    @Test
    fun `si se reconoce un scroll sin servicio de accesibilidad el registro lo dice`() =
        runTest {
            val c = controller()
            c.turnOn()

            feed(c, 300, y = 0.6f)
            feed(c, 264, y = 0.6f, toY = 0.44f)

            assertThat(c.log.value.first().text).contains("accesibilidad")
        }

    @Test
    fun `un scroll enviado a la pantalla queda en el registro`() =
        runTest {
            val c = controller()
            c.registerActions(actions)
            c.turnOn()

            feed(c, 300, y = 0.6f)
            feed(c, 264, y = 0.6f, toY = 0.44f)

            assertThat(c.log.value.first().text).startsWith("Sí").doesNotContain("práctica")
        }

    private companion object {
        val OPEN =
            listOf(
                0f to 0f, -0.35f to -0.15f, -0.6f to -0.35f, -0.8f to -0.55f, -0.95f to -0.75f,
                -0.3f to -0.95f, -0.35f to -1.35f, -0.38f to -1.6f, -0.4f to -1.85f,
                0f to -1f, 0f to -1.45f, 0f to -1.75f, 0f to -2f,
                0.25f to -0.95f, 0.28f to -1.35f, 0.3f to -1.6f, 0.32f to -1.82f,
                0.48f to -0.85f, 0.55f to -1.15f, 0.6f to -1.35f, 0.63f to -1.55f,
            )
        val OK =
            listOf(
                0f to 0f, -0.35f to -0.15f, -0.55f to -0.4f, -0.62f to -0.65f, -0.55f to -0.9f,
                -0.3f to -0.95f, -0.5f to -1.2f, -0.6f to -1.05f, -0.55f to -0.95f,
                0f to -1f, 0f to -1.45f, 0f to -1.75f, 0f to -2f,
                0.25f to -0.95f, 0.28f to -1.35f, 0.3f to -1.6f, 0.32f to -1.82f,
                0.48f to -0.85f, 0.55f to -1.15f, 0.6f to -1.35f, 0.63f to -1.55f,
            )
        val POINTING =
            listOf(
                0f to 0f, -0.35f to -0.15f, -0.5f to -0.4f, -0.55f to -0.6f, -0.2f to -0.7f,
                -0.3f to -0.95f, -0.35f to -1.35f, -0.38f to -1.6f, -0.4f to -1.85f,
                0f to -1f, 0f to -1.25f, 0f to -1f, 0f to -0.85f,
                0.25f to -0.95f, 0.26f to -1.2f, 0.26f to -0.95f, 0.25f to -0.8f,
                0.48f to -0.85f, 0.5f to -1.05f, 0.5f to -0.85f, 0.48f to -0.72f,
            )
        val VICTORY =
            POINTING.mapIndexed { i, point ->
                when (i) {
                    10 -> 0.05f to -1.45f
                    11 -> 0.08f to -1.75f
                    12 -> 0.1f to -2f
                    else -> point
                }
            }
        val ILY =
            listOf(
                0f to 0f, -0.35f to -0.15f, -0.6f to -0.35f, -0.8f to -0.55f, -0.95f to -0.75f,
                -0.3f to -0.95f, -0.35f to -1.35f, -0.38f to -1.6f, -0.4f to -1.85f,
                0f to -1f, 0f to -1.25f, 0f to -1f, 0f to -0.85f,
                0.25f to -0.95f, 0.26f to -1.2f, 0.26f to -0.95f, 0.25f to -0.8f,
                0.48f to -0.85f, 0.55f to -1.15f, 0.6f to -1.35f, 0.63f to -1.55f,
            )
        /** Índice, medio y anular extendidos; meñique y pulgar recogidos como en el puño (volumen). */
        val THREE =
            listOf(
                0f to 0f, -0.35f to -0.15f, -0.5f to -0.4f, -0.55f to -0.6f, -0.2f to -0.7f,
                -0.3f to -0.95f, -0.35f to -1.35f, -0.38f to -1.6f, -0.4f to -1.85f,
                0f to -1f, 0.05f to -1.45f, 0.08f to -1.75f, 0.1f to -2f,
                0.25f to -0.95f, 0.28f to -1.35f, 0.3f to -1.6f, 0.32f to -1.82f,
                0.48f to -0.85f, 0.5f to -1.05f, 0.5f to -0.85f, 0.48f to -0.72f,
            )
        val ILY_PRESSED =
            ILY.mapIndexed { i, point ->
                when (i) {
                    1 -> -0.3f to -0.2f
                    2 -> -0.4f to -0.45f
                    3 -> -0.4f to -0.68f
                    4 -> -0.36f to -0.84f
                    else -> point
                }
            }
        val FIST =
            listOf(
                0f to 0f, -0.35f to -0.15f, -0.5f to -0.4f, -0.55f to -0.6f, -0.2f to -0.7f,
                -0.3f to -0.95f, -0.32f to -1.2f, -0.3f to -0.95f, -0.28f to -0.8f,
                0f to -1f, 0f to -1.25f, 0f to -1f, 0f to -0.85f,
                0.25f to -0.95f, 0.26f to -1.2f, 0.26f to -0.95f, 0.25f to -0.8f,
                0.48f to -0.85f, 0.5f to -1.05f, 0.5f to -0.85f, 0.48f to -0.72f,
            )

        /** Puño con el pulgar estirado hacia arriba, sobresaliendo de los nudillos. */
        val THUMB_UP =
            FIST.mapIndexed { i, point ->
                when (i) {
                    2 -> -0.45f to -0.5f
                    3 -> -0.5f to -1.0f
                    4 -> -0.52f to -1.5f
                    else -> point
                }
            }

        /** Puño con el pulgar estirado hacia abajo, por debajo de la muñeca. */
        val THUMB_DOWN =
            FIST.mapIndexed { i, point ->
                when (i) {
                    2 -> -0.4f to 0.1f
                    3 -> -0.45f to 0.4f
                    4 -> -0.48f to 0.7f
                    else -> point
                }
            }
    }
}
