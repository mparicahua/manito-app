package dev.manito.core

import dev.manito.gestures.Direction
import dev.manito.gestures.EngineConfig
import dev.manito.gestures.GestureEvent
import dev.manito.gestures.NavTarget
import dev.manito.gestures.features.Posture
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.within
import org.junit.jupiter.api.Test

/** Lo que muestra Probar gestos: la pose, el anillo de sostener, las poses que se alternan y las ya probadas. */
class PracticeMonitorTest {
    private val config = EngineConfig()

    /** Alimenta [ms] de fotogramas cada 33 ms, con la pose que da [pose] para cada uno. */
    private fun PracticeMonitor.feed(
        fromMs: Long,
        ms: Long,
        events: List<GestureEvent> = emptyList(),
        pose: (Int) -> Posture?,
    ): PracticeView {
        var view = PracticeView()
        var i = 0
        var t = fromMs
        while (t <= fromMs + ms) {
            view = onFrame(t, pose(i), if (i == 0) events else emptyList(), config)
            t += 33
            i++
        }
        return view
    }

    @Test
    fun `el puño sostenido llena el anillo de la pausa`() {
        val monitor = PracticeMonitor()

        val half = monitor.feed(0, 500) { Posture.CLOSED_FIST }
        assertThat(half.action).isEqualTo(PracticeAction.PAUSE)
        assertThat(half.progress).isCloseTo(0.5f, within(0.05f))

        val full = monitor.feed(533, 700) { Posture.CLOSED_FIST }
        assertThat(full.progress).isEqualTo(1f)
        assertThat(full.candidates.first()).isEqualTo(PoseCandidate(Posture.CLOSED_FIST, 1f))
        assertThat(full.doubt).isFalse()
    }

    @Test
    fun `el anillo vuelve a empezar cuando cambia la pose`() {
        val monitor = PracticeMonitor()
        monitor.feed(0, 900) { Posture.CLOSED_FIST }

        val view = monitor.onFrame(933, Posture.THUMB_UP, emptyList(), config)

        assertThat(view.action).isEqualTo(PracticeAction.HOME)
        assertThat(view.progress).isEqualTo(0f)
    }

    @Test
    fun `si el puño y el pulgar arriba se alternan hay duda`() {
        val monitor = PracticeMonitor()

        val view = monitor.feed(0, 1_000) { if (it % 2 == 0) Posture.CLOSED_FIST else Posture.THUMB_UP }

        assertThat(view.doubt).isTrue()
        assertThat(view.fistOrThumb).isTrue()
        assertThat(view.candidates.map { it.posture }).containsExactlyInAnyOrder(Posture.CLOSED_FIST, Posture.THUMB_UP)
    }

    @Test
    fun `otras dos poses que se alternan dan duda sin el aviso del puño`() {
        val monitor = PracticeMonitor()

        val view = monitor.feed(0, 1_000) { if (it % 2 == 0) Posture.POINTING_UP else Posture.VICTORY }

        assertThat(view.doubt).isTrue()
        assertThat(view.fistOrThumb).isFalse()
    }

    @Test
    fun `solo cuenta el último segundo`() {
        val monitor = PracticeMonitor()
        monitor.feed(0, 2_000) { Posture.THUMB_UP }

        val view = monitor.feed(2_033, 1_100) { Posture.CLOSED_FIST }

        assertThat(view.candidates.map { it.posture }).containsExactly(Posture.CLOSED_FIST)
    }

    @Test
    fun `muestra como mucho tres poses, de más a menos vista`() {
        val monitor = PracticeMonitor()
        val poses = listOf(Posture.CLOSED_FIST, Posture.CLOSED_FIST, Posture.THUMB_UP, Posture.OPEN_PALM, Posture.OK)

        val view = monitor.feed(0, 900) { poses[it % poses.size] }

        assertThat(view.candidates).hasSize(3)
        assertThat(view.candidates.first().posture).isEqualTo(Posture.CLOSED_FIST)
        assertThat(view.candidates.map { it.share }).isSortedAccordingTo(compareByDescending { it })
    }

    @Test
    fun `sin mano no hay acción ni anillo`() {
        val view = PracticeMonitor().feed(0, 300) { null }

        assertThat(view.handVisible).isFalse()
        assertThat(view.action).isEqualTo(PracticeAction.NONE)
        assertThat(view.progress).isEqualTo(0f)
        assertThat(view.candidates).isEmpty()
    }

    @Test
    fun `el cursor actúa enseguida`() {
        val view = PracticeMonitor().onFrame(0, Posture.I_LOVE_YOU, emptyList(), config)

        assertThat(view.action).isEqualTo(PracticeAction.CURSOR)
        assertThat(view.progress).isEqualTo(1f)
    }

    @Test
    fun `los gestos que salen marcan las poses probadas y se conservan al salir`() {
        val monitor = PracticeMonitor()
        monitor.onFrame(0, Posture.THUMB_UP, listOf(GestureEvent.Navigate(NavTarget.HOME)), config)
        monitor.onFrame(33, Posture.VICTORY, listOf(GestureEvent.Scroll(Direction.DOWN, 1f, steady = true)), config)
        monitor.reset()

        val view = monitor.onFrame(66, Posture.CLOSED_FIST, listOf(GestureEvent.TogglePause), config)

        assertThat(view.tried).containsExactlyInAnyOrder(PracticePose.THUMB_UP, PracticePose.VICTORY, PracticePose.FIST)
    }

    @Test
    fun `cada pose tiene su acción y su tiempo`() {
        assertThat(PracticeMonitor.actionOf(Posture.THUMB_DOWN)).isEqualTo(PracticeAction.BACK)
        assertThat(PracticeMonitor.actionOf(Posture.THREE_FINGERS)).isEqualTo(PracticeAction.VOLUME)
        assertThat(PracticeMonitor.holdMs(Posture.OPEN_PALM, config)).isEqualTo(config.armHoldMs)
        assertThat(PracticeMonitor.holdMs(Posture.THUMB_UP, config)).isEqualTo(config.navHoldMs)
        assertThat(PracticeMonitor.holdMs(Posture.I_LOVE_YOU, config)).isNull()
    }
}
