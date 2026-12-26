package dev.manito.core

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource

/** El botón "Manito" del menú rápido (RF-13, T3.2). */
class TileLogicTest {
    @ParameterizedTest
    @EnumSource(value = VisionState::class, names = ["STARTING", "ACTIVE", "PAUSED"])
    fun `con la visión encendida el botón está activo`(vision: VisionState) {
        assertThat(TileLogic.status(vision, cameraGranted = true)).isEqualTo(TileStatus.ACTIVE)
    }

    @Test
    fun `con la visión apagada está inactivo`() {
        assertThat(TileLogic.status(VisionState.OFF, cameraGranted = true)).isEqualTo(TileStatus.INACTIVE)
    }

    @Test
    fun `sin permiso de cámara no está disponible`() {
        assertThat(TileLogic.status(VisionState.OFF, cameraGranted = false)).isEqualTo(TileStatus.UNAVAILABLE)
    }

    @Test
    fun `tocarlo apagado enciende, encendido apaga y sin permiso abre la app`() {
        assertThat(TileLogic.onClick(TileStatus.INACTIVE)).isEqualTo(TileAction.START_VISION)
        assertThat(TileLogic.onClick(TileStatus.ACTIVE)).isEqualTo(TileAction.STOP_VISION)
        assertThat(TileLogic.onClick(TileStatus.UNAVAILABLE)).isEqualTo(TileAction.OPEN_APP)
    }

    @Test
    fun `ofrece añadir el botón una sola vez, cuando la visión se encendió bien y en Android 13 o más`() {
        assertThat(TileLogic.shouldOfferTile(VisionState.ACTIVE, alreadyOffered = false, sdk = 33)).isTrue()
        assertThat(TileLogic.shouldOfferTile(VisionState.ACTIVE, alreadyOffered = true, sdk = 34)).isFalse()
        assertThat(TileLogic.shouldOfferTile(VisionState.STARTING, alreadyOffered = false, sdk = 34)).isFalse()
        assertThat(TileLogic.shouldOfferTile(VisionState.ACTIVE, alreadyOffered = false, sdk = 32)).isFalse()
    }

    @Test
    fun `el botón Esfera se ve encendido con la esfera visible y apagado con ella oculta`() {
        assertThat(TileLogic.sphereStatus(visible = true, accessibilityReady = true)).isEqualTo(TileStatus.ACTIVE)
        assertThat(TileLogic.sphereStatus(visible = false, accessibilityReady = true)).isEqualTo(TileStatus.INACTIVE)
    }

    @Test
    fun `sin accesibilidad el botón Esfera no está disponible y abre la app`() {
        val status = TileLogic.sphereStatus(visible = true, accessibilityReady = false)

        assertThat(status).isEqualTo(TileStatus.UNAVAILABLE)
        assertThat(TileLogic.onSphereClick(status)).isEqualTo(SphereTileAction.OPEN_APP)
    }

    @Test
    fun `tocar el botón Esfera la oculta o la muestra`() {
        assertThat(TileLogic.onSphereClick(TileStatus.ACTIVE)).isEqualTo(SphereTileAction.HIDE)
        assertThat(TileLogic.onSphereClick(TileStatus.INACTIVE)).isEqualTo(SphereTileAction.SHOW)
    }
}
