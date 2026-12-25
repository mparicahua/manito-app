package dev.manito.core

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** "Ajustes restringidos" de Android 13+ con apps instaladas desde un archivo (RF-1.6, T4.5). */
class RestrictedSettingsTest {
    @Test
    fun `instalada desde un archivo en Android 13 o más puede estar bloqueada`() {
        assertThat(RestrictedSettings.mayBlock(sdk = 34, installer = "com.google.android.packageinstaller")).isTrue()
        assertThat(RestrictedSettings.mayBlock(sdk = 34, installer = null)).isTrue()
    }

    @Test
    fun `instalada desde una tienda no se bloquea`() {
        assertThat(RestrictedSettings.mayBlock(sdk = 34, installer = "com.android.vending")).isFalse()
        assertThat(RestrictedSettings.mayBlock(sdk = 34, installer = "com.sec.android.app.samsungapps")).isFalse()
    }

    @Test
    fun `antes de Android 13 no existe el bloqueo`() {
        assertThat(RestrictedSettings.mayBlock(sdk = 32, installer = null)).isFalse()
    }

    @Test
    fun `se explican los pasos si puede estar bloqueada y la accesibilidad sigue apagada después de aceptar`() {
        assertThat(RestrictedSettings.explain(34, null, ConsentDecision.ACCEPTED, accessibility = false)).isTrue()
        assertThat(RestrictedSettings.explain(34, null, ConsentDecision.ACCEPTED, accessibility = true)).isFalse()
        assertThat(RestrictedSettings.explain(34, null, ConsentDecision.NONE, accessibility = false)).isFalse()
        assertThat(RestrictedSettings.explain(34, "com.android.vending", ConsentDecision.ACCEPTED, accessibility = false)).isFalse()
    }
}
