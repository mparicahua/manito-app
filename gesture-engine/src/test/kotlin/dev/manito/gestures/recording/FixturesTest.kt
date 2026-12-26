package dev.manito.gestures.recording

import dev.manito.gestures.Direction
import dev.manito.gestures.EngineConfig
import dev.manito.gestures.GestureEngine
import dev.manito.gestures.GestureEvent
import dev.manito.gestures.ScrollMode
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.MethodSource
import java.io.File

/**
 * Recorre las grabaciones de `src/test/resources/fixtures/` (RF-12, T1.9). Lo que se espera sale del principio del
 * nombre del archivo:
 *
 * | Nombre | Se espera |
 * |--------|-----------|
 * | `armar_*` | exactamente un `Armed` (con la pose de activación encendida) |
 * | `scroll_arriba_*` | exactamente un `Scroll(UP)` (ya armado) |
 * | `scroll_abajo_*` | exactamente un `Scroll(DOWN)` (ya armado) |
 * | `puño_*` o `puno_*` | exactamente un `TogglePause` (ya armado) |
 * | `mano_libre_*` | nada (ya armado, el caso más exigente) |
 *
 * Hoy hay grabaciones sintéticas; las reales del celular se suman en la Fase 2 (T2.7).
 */
class FixturesTest {
    @ParameterizedTest(name = "{0}")
    @MethodSource("fixtures")
    fun `cada grabación produce lo que dice su nombre`(name: String) {
        val recording = RecordingCodec.decode(File(FIXTURES_DIR, name).readText())
        val (config, expected) = expectationFor(name)

        val events = GestureEngine(config).processAll(RecordingCodec.toFrames(recording))

        assertThat(events.map(::describe)).`as`(name).containsExactlyElementsOf(expected)
    }

    private fun expectationFor(name: String): Pair<EngineConfig, List<String>> {
        val armedConfig = EngineConfig(scrollMode = ScrollMode.SWIPE, requireActivationPose = false)
        return when {
            name.startsWith("armar_") -> EngineConfig(scrollMode = ScrollMode.SWIPE) to listOf("Armed")
            name.startsWith("scroll_arriba_") -> armedConfig to listOf("Scroll(UP)")
            name.startsWith("scroll_abajo_") -> armedConfig to listOf("Scroll(DOWN)")
            name.startsWith("puño_") || name.startsWith("puno_") -> armedConfig to listOf("TogglePause")
            name.startsWith("mano_libre_") -> armedConfig to emptyList()
            else -> error("No sé qué esperar de $name: el nombre debe empezar por armar_, scroll_arriba_, …")
        }
    }

    private fun describe(event: GestureEvent): String =
        when (event) {
            is GestureEvent.Scroll -> "Scroll(${if (event.direction == Direction.UP) "UP" else "DOWN"})"
            GestureEvent.Armed -> "Armed"
            GestureEvent.Disarmed -> "Disarmed"
            GestureEvent.TogglePause -> "TogglePause"
            GestureEvent.OkSign -> "OkSign"
            is GestureEvent.CursorMoved -> "CursorMoved"
            is GestureEvent.CursorClick -> "CursorClick"
            GestureEvent.CursorHidden -> "CursorHidden"
            is GestureEvent.Zoom -> "Zoom(${event.direction})"
            is GestureEvent.Navigate -> "Navigate(${event.target})"
            is GestureEvent.Volume -> "Volume(${if (event.direction == Direction.UP) "UP" else "DOWN"})"
        }

    companion object {
        private val FIXTURES_DIR: File =
            File(
                requireNotNull(
                    FixturesTest::class.java.getResource("/fixtures"),
                ) { "Falta src/test/resources/fixtures" }.toURI(),
            )

        @JvmStatic
        fun fixtures(): List<String> =
            FIXTURES_DIR
                .listFiles { file -> file.extension == "json" }
                .orEmpty()
                .map { it.name }
                .sorted()
    }
}
