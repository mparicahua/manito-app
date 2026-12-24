package dev.manito.gestures

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class GestureEngineModuleTest {
    @Test
    fun `el módulo del motor compila y corre en la JVM`() {
        assertThat(GestureEngineModule.name()).isEqualTo("gesture-engine")
    }
}
