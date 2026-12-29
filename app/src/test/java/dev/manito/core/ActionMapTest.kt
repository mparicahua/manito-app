package dev.manito.core

import dev.manito.gestures.Direction
import dev.manito.gestures.GestureEvent
import dev.manito.gestures.NavTarget
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class ActionMapTest {
    @Test
    fun `de fábrica cada gesto hace lo de siempre`() {
        val map = ActionMap()

        assertThat(map.quickFor(GestureEvent.Navigate(NavTarget.HOME))).isEqualTo(QuickAction.HOME)
        assertThat(map.quickFor(GestureEvent.Navigate(NavTarget.BACK))).isEqualTo(QuickAction.BACK)
        assertThat(map.quickFor(GestureEvent.OkSign)).isEqualTo(QuickAction.SCREENSHOT)
        assertThat(map.scrollFor(Direction.UP)).isEqualTo(Direction.UP)
        assertThat(map.scrollFor(Direction.DOWN)).isEqualTo(Direction.DOWN)
    }

    @Test
    fun `un gesto cambiado hace la acción elegida`() {
        val map =
            ActionMap()
                .with(ActionGesture.THUMB_UP, QuickAction.RECENTS)
                .with(ActionGesture.OK, QuickAction.NONE)

        assertThat(map.quickFor(GestureEvent.Navigate(NavTarget.HOME))).isEqualTo(QuickAction.RECENTS)
        assertThat(map.quickFor(GestureEvent.OkSign)).isEqualTo(QuickAction.NONE)
        assertThat(map.quickFor(GestureEvent.Navigate(NavTarget.BACK))).isEqualTo(QuickAction.BACK)
    }

    @Test
    fun `el scroll se puede invertir o apagar por gesto`() {
        val map =
            ActionMap()
                .with(ActionGesture.POINTING_UP, ScrollAction.PAGE_DOWN)
                .with(ActionGesture.VICTORY, ScrollAction.NONE)

        assertThat(map.scrollFor(Direction.UP)).isEqualTo(Direction.DOWN)
        assertThat(map.scrollFor(Direction.DOWN)).isNull()
    }

    @Test
    fun `los gestos que no son de acción rápida no tienen acción`() {
        assertThat(ActionMap().quickFor(GestureEvent.TogglePause)).isNull()
        assertThat(ActionMap().quickFor(GestureEvent.Armed)).isNull()
    }

    @Test
    fun `cada gesto ofrece solo las acciones que le van`() {
        assertThat(ActionGesture.THUMB_UP.options).contains(QuickAction.HOME, QuickAction.RECENTS, QuickAction.NONE)
        assertThat(ActionGesture.OK.options).doesNotContain(ScrollAction.PAGE_UP).contains(QuickAction.SCREENSHOT)
        assertThat(ActionGesture.POINTING_UP.options).containsExactly(ScrollAction.PAGE_UP, ScrollAction.PAGE_DOWN, ScrollAction.NONE)
    }

    @Test
    fun `guardar y leer las acciones devuelve lo mismo`() {
        val map =
            ActionMap()
                .with(ActionGesture.THUMB_DOWN, QuickAction.NOTIFICATIONS)
                .with(ActionGesture.VICTORY, ScrollAction.PAGE_UP)

        assertThat(ActionMap.decode(map.encode())).isEqualTo(map)
    }

    @Test
    fun `una acción desconocida o que no le va al gesto vuelve a la de fábrica`() {
        val read = ActionMap.decode("THUMB_UP=VOLAR,OK=PAGE_UP,PINKY=HOME,THUMB_DOWN=LOCK_SCREEN,basura")

        assertThat(read.of(ActionGesture.THUMB_UP)).isEqualTo(QuickAction.HOME)
        assertThat(read.of(ActionGesture.OK)).isEqualTo(QuickAction.SCREENSHOT)
        assertThat(read.of(ActionGesture.THUMB_DOWN)).isEqualTo(QuickAction.LOCK_SCREEN)
        assertThat(ActionMap.decode(null)).isEqualTo(ActionMap())
    }

    @Test
    fun `los ajustes guardan las acciones`() {
        val settings = ManitoSettings(actions = ActionMap().with(ActionGesture.OK, QuickAction.HOME))

        assertThat(SettingsCodec.decode(SettingsCodec.encode(settings)).actions).isEqualTo(settings.actions)
        assertThat(ActionMap().isFactory).isTrue()
        assertThat(settings.actions.isFactory).isFalse()
    }
}
