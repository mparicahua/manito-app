package dev.manito.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.Icon
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.manito.R
import dev.manito.core.ManitoSettings
import dev.manito.core.Sensitivity
import dev.manito.core.SphereSize
import dev.manito.gestures.HandPreference
import dev.manito.ui.components.ManitoHeader
import dev.manito.ui.components.SectionTitle
import dev.manito.ui.components.SegmentedChoice
import dev.manito.ui.theme.ManitoPalette
import dev.manito.ui.theme.ManitoTurquoise

/** La esfera en Ajustes: mostrarla u ocultarla, el mismo ajuste que el botón "Esfera" del menú rápido. */
data class SphereSetting(
    val visible: Boolean,
    val accessibilityReady: Boolean,
    val onVisible: (Boolean) -> Unit,
)

/**
 * Pantalla Ajustes (RF-10, diseño "Ajustes"): la mano para los gestos, el apagado automático, cuánto duran armados y
 * la esfera. Cada cambio se guarda y se aplica al momento, sin apagar la visión.
 */
@Composable
fun SettingsScreen(
    settings: ManitoSettings,
    onChange: ((ManitoSettings) -> ManitoSettings) -> Unit,
    sphere: SphereSetting,
    modifier: Modifier = Modifier,
    /** `null` con el modo desarrollador apagado. */
    developer: DeveloperUi? = null,
    /** Un toque en la línea de la versión: siete seguidos activan el modo desarrollador. */
    onVersionTap: () -> Unit = {},
    /** Abre "Calibrar gestos" (diseño 16). */
    onCalibrate: () -> Unit = {},
) {
    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), contentAlignment = Alignment.TopCenter) {
            Column(
                modifier = Modifier.widthIn(max = 640.dp).padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                ManitoHeader(stringResource(R.string.settings_title))
                Section(R.string.settings_hand) {
                    Text(stringResource(R.string.settings_hand_question), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                    SegmentedChoice(
                        options = listOf(HandPreference.RIGHT, HandPreference.LEFT, HandPreference.BOTH),
                        selected = settings.hand,
                        label = {
                            stringResource(
                                when (it) {
                                    HandPreference.RIGHT -> R.string.settings_hand_right
                                    HandPreference.LEFT -> R.string.settings_hand_left
                                    HandPreference.BOTH -> R.string.settings_hand_both
                                },
                            )
                        },
                        onPick = { hand -> onChange { it.copy(hand = hand) } },
                    )
                    Note(stringResource(R.string.settings_hand_text))
                    Text(stringResource(R.string.settings_sensitivity), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                    SegmentedChoice(
                        options = Sensitivity.entries,
                        selected = settings.sensitivity,
                        label = {
                            stringResource(
                                when (it) {
                                    Sensitivity.LOW -> R.string.settings_sensitivity_low
                                    Sensitivity.MEDIUM -> R.string.settings_sensitivity_medium
                                    Sensitivity.HIGH -> R.string.settings_sensitivity_high
                                },
                            )
                        },
                        onPick = { value -> onChange { it.copy(sensitivity = value) } },
                    )
                    Note(stringResource(R.string.settings_sensitivity_text))
                }
                Section(R.string.settings_vision) {
                    Text(stringResource(R.string.settings_auto_off), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                    SegmentedChoice(
                        options = ManitoSettings.AUTO_OFF_OPTIONS,
                        selected = settings.autoOffMinutes,
                        label = { it?.let { m -> stringResource(R.string.settings_minutes, m) } ?: stringResource(R.string.settings_never) },
                        onPick = { minutes -> onChange { it.copy(autoOffMinutes = minutes) } },
                    )
                    Note(stringResource(R.string.settings_auto_off_text))
                }
                Section(R.string.settings_activation) {
                    Text(stringResource(R.string.settings_activation_text), style = MaterialTheme.typography.bodyMedium, color = ManitoPalette.TextSoft)
                    Text(stringResource(R.string.settings_armed_for), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                    SegmentedChoice(
                        options = ManitoSettings.ARMED_OPTIONS,
                        selected = settings.armedSeconds,
                        label = { it?.let { s -> stringResource(R.string.settings_seconds, s) } ?: stringResource(R.string.settings_always) },
                        onPick = { seconds -> onChange { it.copy(armedSeconds = seconds) } },
                    )
                    if (settings.armedSeconds == null) Note(stringResource(R.string.settings_always_note))
                }
                Section(R.string.settings_sphere) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(stringResource(R.string.settings_sphere_show), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                            Note(
                                stringResource(
                                    if (sphere.accessibilityReady) R.string.settings_sphere_show_text else R.string.home_sphere_needs_accessibility,
                                ),
                            )
                        }
                        Switch(checked = sphere.visible, onCheckedChange = sphere.onVisible)
                    }
                    Text(stringResource(R.string.settings_sphere_size), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Box(Modifier.size(72.dp), contentAlignment = Alignment.Center) {
                            Box(Modifier.size(settings.sphereSize.dp.dp).background(ManitoTurquoise, CircleShape))
                        }
                        SegmentedChoice(
                            options = SphereSize.entries,
                            selected = settings.sphereSize,
                            label = {
                                stringResource(
                                    when (it) {
                                        SphereSize.SMALL -> R.string.settings_sphere_small
                                        SphereSize.NORMAL -> R.string.settings_sphere_normal
                                        SphereSize.LARGE -> R.string.settings_sphere_large
                                    },
                                )
                            },
                            onPick = { value -> onChange { it.copy(sphereSize = value) } },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(stringResource(R.string.settings_vibrate), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                            Note(stringResource(R.string.settings_vibrate_text))
                        }
                        Switch(checked = settings.vibrate, onCheckedChange = { on -> onChange { it.copy(vibrate = on) } })
                    }
                }
                Section(R.string.settings_your_gestures) {
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable(onClick = onCalibrate),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(stringResource(R.string.settings_calibrate), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                            Note(
                                if (settings.calibration.isEmpty) {
                                    stringResource(R.string.settings_calibrate_text)
                                } else {
                                    stringResource(R.string.settings_calibrate_count, settings.calibration.poses.size)
                                },
                            )
                        }
                        Icon(painterResource(R.drawable.ic_chevron), contentDescription = null, tint = ManitoPalette.TextMuted)
                    }
                }
                developer?.let { ui -> Section(R.string.settings_developer) { DeveloperContent(ui) } }
                Text(
                    stringResource(R.string.settings_footer),
                    style = MaterialTheme.typography.bodySmall,
                    color = ManitoPalette.TextMuted,
                    textAlign = TextAlign.Center,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = onVersionTap,
                            ),
                )
            }
        }
    }
}

@Composable
private fun Section(
    title: Int,
    content: @Composable () -> Unit,
) {
    SectionTitle(stringResource(title))
    Surface(shape = RoundedCornerShape(20.dp), color = ManitoPalette.Card, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { content() }
    }
}

@Composable
private fun Note(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = ManitoPalette.TextMuted)
}
