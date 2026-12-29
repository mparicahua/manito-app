package dev.manito.core

import dev.manito.gestures.EngineConfig
import dev.manito.gestures.calibration.Calibration
import dev.manito.gestures.calibration.HandShape
import dev.manito.gestures.calibration.PosePrototype
import dev.manito.gestures.features.Posture
import dev.manito.gestures.GestureId
import dev.manito.gestures.HandPreference
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** Ajustes de Manito (RF-10, T6.1): valores por defecto, qué cambian en el motor y cómo se guardan. */
class SettingsTest {
    @Test
    fun `por defecto van las dos manos, armado 10 s, apagado a los 2 min y todos los gestos`() {
        val defaults = ManitoSettings()

        assertThat(defaults.hand).isEqualTo(HandPreference.BOTH)
        assertThat(defaults.armedSeconds).isEqualTo(10)
        assertThat(defaults.autoOffMinutes).isEqualTo(2)
        assertThat(defaults.disabled).isEmpty()
        assertThat(defaults.engineConfig().enabledGestures).containsExactlyInAnyOrder(*GestureId.entries.toTypedArray())
    }

    @Test
    fun `la mano y la ventana de armado llegan al motor`() {
        val config = ManitoSettings(hand = HandPreference.LEFT, armedSeconds = 30).engineConfig()

        assertThat(config.handPreference).isEqualTo(HandPreference.LEFT)
        assertThat(config.activationWindowMs).isEqualTo(30_000)
        assertThat(config.requireActivationPose).isTrue()
    }

    @Test
    fun `siempre armado apaga la pose de activación`() {
        assertThat(ManitoSettings(armedSeconds = null).engineConfig().requireActivationPose).isFalse()
    }

    @Test
    fun `un gesto desactivado sale del motor y los demás siguen`() {
        val config = ManitoSettings(disabled = setOf(GestureId.VOLUME, GestureId.ZOOM)).engineConfig()

        assertThat(config.enabledGestures).doesNotContain(GestureId.VOLUME, GestureId.ZOOM).contains(GestureId.SCROLL)
    }

    @Test
    fun `los ajustes conservan el resto de la configuración base`() {
        val base = EngineConfig(poseScrollRepeatMs = 777)

        assertThat(ManitoSettings().engineConfig(base).poseScrollRepeatMs).isEqualTo(777)
    }

    @Test
    fun `la cámara busca dos manos solo con el zoom activo`() {
        assertThat(ManitoSettings().maxHands).isEqualTo(2)
        assertThat(ManitoSettings(disabled = setOf(GestureId.ZOOM)).maxHands).isEqualTo(1)
    }

    @Test
    fun `guardar y leer devuelve los mismos ajustes`() {
        val settings =
            ManitoSettings(
                hand = HandPreference.RIGHT,
                armedSeconds = null,
                autoOffMinutes = null,
                disabled = setOf(GestureId.PAUSE, GestureId.SCREENSHOT),
                sensitivity = Sensitivity.HIGH,
                vibrate = false,
                sphereSize = SphereSize.LARGE,
            )

        assertThat(SettingsCodec.decode(SettingsCodec.encode(settings))).isEqualTo(settings)
    }

    @Test
    fun `sin nada guardado se leen los valores por defecto`() {
        assertThat(SettingsCodec.decode(emptyMap())).isEqualTo(ManitoSettings())
    }

    @Test
    fun `valores viejos o rotos se corrigen sin perder los demás`() {
        val read =
            SettingsCodec.decode(
                mapOf(
                    SettingsCodec.HAND to "MEDIO",
                    SettingsCodec.ARMED to "3",
                    SettingsCodec.AUTO_OFF to "x",
                    SettingsCodec.DISABLED to "VOLUME,GESTO_QUE_YA_NO_EXISTE",
                ),
            )

        assertThat(read.hand).isEqualTo(HandPreference.BOTH)
        assertThat(read.armedSeconds).isEqualTo(5)
        assertThat(read.autoOffMinutes).isEqualTo(2)
        assertThat(read.disabled).containsExactly(GestureId.VOLUME)
    }

    @Test
    fun `las opciones de la pantalla incluyen el valor por defecto`() {
        assertThat(ManitoSettings.ARMED_OPTIONS).containsAll(listOf(10, null))
        assertThat(ManitoSettings.AUTO_OFF_OPTIONS).containsAll(listOf(2, null))
    }

    @Test
    fun `la sensibilidad media deja los tiempos como están`() {
        val base = EngineConfig()
        val config = ManitoSettings().engineConfig(base)

        assertThat(config.navHoldMs).isEqualTo(base.navHoldMs)
        assertThat(config.pauseHoldMs).isEqualTo(base.pauseHoldMs)
        assertThat(config.armHoldMs).isEqualTo(base.armHoldMs)
    }

    @Test
    fun `alta sensibilidad acorta lo que hay que sostener y baja lo alarga`() {
        val base = EngineConfig()
        val high = ManitoSettings(sensitivity = Sensitivity.HIGH).engineConfig(base)
        val low = ManitoSettings(sensitivity = Sensitivity.LOW).engineConfig(base)

        listOf(EngineConfig::navHoldMs, EngineConfig::pauseHoldMs, EngineConfig::okHoldMs, EngineConfig::armHoldMs).forEach { hold ->
            assertThat(hold(high)).isLessThan(hold(base))
            assertThat(hold(low)).isGreaterThan(hold(base))
        }
        // La pausa con baja sensibilidad sigue siendo más larga que Inicio: no se cruzan.
        assertThat(low.pauseHoldMs).isGreaterThan(low.navHoldMs)
        assertThat(high.pauseHoldMs).isGreaterThan(high.navHoldMs)
    }

    @Test
    fun `por defecto vibra y la esfera es normal`() {
        assertThat(ManitoSettings().vibrate).isTrue()
        assertThat(ManitoSettings().sphereSize).isEqualTo(SphereSize.NORMAL)
        assertThat(ManitoSettings().sensitivity).isEqualTo(Sensitivity.MEDIUM)
    }

    @Test
    fun `una sensibilidad o un tamaño desconocidos vuelven al valor por defecto`() {
        val read =
            SettingsCodec.decode(
                mapOf(SettingsCodec.SENSITIVITY to "TURBO", SettingsCodec.SPHERE_SIZE to "XL", SettingsCodec.VIBRATE to "quizas"),
            )

        assertThat(read.sensitivity).isEqualTo(Sensitivity.MEDIUM)
        assertThat(read.sphereSize).isEqualTo(SphereSize.NORMAL)
        assertThat(read.vibrate).isTrue()
    }

    @Test
    fun `la calibración se guarda y llega al motor`() {
        val mine = Calibration().with(Posture.CLOSED_FIST, PosePrototype(List(HandShape.SIZE) { 0.5f }, 0.2f))
        val settings = ManitoSettings(calibration = mine)

        assertThat(SettingsCodec.decode(SettingsCodec.encode(settings)).calibration).isEqualTo(mine)
        assertThat(settings.engineConfig().calibration).isEqualTo(mine)
        assertThat(SettingsCodec.decode(emptyMap()).calibration.isEmpty).isTrue()
    }
}
