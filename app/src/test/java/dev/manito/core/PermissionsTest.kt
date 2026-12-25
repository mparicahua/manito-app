package dev.manito.core

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** Modelo de permisos y decisión de consentimiento (RF-1, RF-14, T4.1). */
class PermissionsTest {
    private val none = PermissionStatus(camera = false, notifications = false, accessibility = false)
    private val all = PermissionStatus(camera = true, notifications = true, accessibility = true)

    @Test
    fun `en Android 13 o más se piden cámara, notificaciones y accesibilidad, en ese orden`() {
        assertThat(PermissionFlow.steps(sdk = 34))
            .containsExactly(PermissionStep.CAMERA, PermissionStep.NOTIFICATIONS, PermissionStep.ACCESSIBILITY)
    }

    @Test
    fun `antes de Android 13 las notificaciones no se piden`() {
        assertThat(PermissionFlow.steps(sdk = 32)).containsExactly(PermissionStep.CAMERA, PermissionStep.ACCESSIBILITY)
    }

    @Test
    fun `el paso actual es el primero que falta`() {
        val steps = PermissionFlow.steps(34)

        assertThat(PermissionFlow.current(steps, none, ConsentDecision.NONE)).isEqualTo(PermissionStep.CAMERA)
        assertThat(PermissionFlow.current(steps, none.copy(camera = true), ConsentDecision.NONE))
            .isEqualTo(PermissionStep.NOTIFICATIONS)
        assertThat(PermissionFlow.current(steps, none.copy(camera = true, notifications = true), ConsentDecision.NONE))
            .isEqualTo(PermissionStep.ACCESSIBILITY)
        assertThat(PermissionFlow.current(steps, all, ConsentDecision.NONE)).isNull()
    }

    @Test
    fun `las notificaciones se pueden saltar`() {
        val steps = PermissionFlow.steps(34)

        val current = PermissionFlow.current(steps, none.copy(camera = true), ConsentDecision.NONE, skippedNotifications = true)

        assertThat(current).isEqualTo(PermissionStep.ACCESSIBILITY)
    }

    @Test
    fun `si dijo Ahora no a la accesibilidad el recorrido termina sin ella`() {
        val steps = PermissionFlow.steps(34)
        val status = none.copy(camera = true, notifications = true)

        assertThat(PermissionFlow.current(steps, status, ConsentDecision.DECLINED)).isNull()
    }

    @Test
    fun `con el permiso ya dado la decisión no importa`() {
        assertThat(PermissionFlow.current(PermissionFlow.steps(34), all, ConsentDecision.DECLINED)).isNull()
    }

    @Test
    fun `la pantalla de consentimiento vuelve a aparecer al intentar un gesto si dijo Ahora no`() {
        assertThat(PermissionFlow.askConsentBeforeGestures(accessibility = false, decision = ConsentDecision.DECLINED)).isTrue()
        assertThat(PermissionFlow.askConsentBeforeGestures(accessibility = false, decision = ConsentDecision.NONE)).isTrue()
        assertThat(PermissionFlow.askConsentBeforeGestures(accessibility = true, decision = ConsentDecision.DECLINED)).isFalse()
    }

    @Test
    fun `si ya aceptó y fue a Ajustes no se le vuelve a preguntar al encender`() {
        assertThat(PermissionFlow.askConsentBeforeGestures(accessibility = false, decision = ConsentDecision.ACCEPTED)).isFalse()
    }

    @Test
    fun `la decisión guardada se lee y se escribe como texto`() {
        for (decision in ConsentDecision.entries) {
            assertThat(ConsentDecision.parse(decision.name)).isEqualTo(decision)
        }
        assertThat(ConsentDecision.parse(null)).isEqualTo(ConsentDecision.NONE)
        assertThat(ConsentDecision.parse("otra cosa")).isEqualTo(ConsentDecision.NONE)
    }

    @Test
    fun `el recorrido se muestra al abrir si falta la cámara o la accesibilidad y no lo terminó antes`() {
        assertThat(PermissionFlow.showOnLaunch(none, ConsentDecision.NONE, flowFinished = false)).isTrue()
        assertThat(PermissionFlow.showOnLaunch(all, ConsentDecision.NONE, flowFinished = false)).isFalse()
        assertThat(PermissionFlow.showOnLaunch(none, ConsentDecision.NONE, flowFinished = true)).isFalse()
        assertThat(PermissionFlow.showOnLaunch(all.copy(notifications = false), ConsentDecision.NONE, flowFinished = false)).isFalse()
    }

    @Test
    fun `el progreso cuenta los pasos hechos`() {
        val steps = PermissionFlow.steps(34)

        assertThat(PermissionFlow.position(steps, PermissionStep.CAMERA)).isEqualTo(1)
        assertThat(PermissionFlow.position(steps, PermissionStep.ACCESSIBILITY)).isEqualTo(3)
    }
}
