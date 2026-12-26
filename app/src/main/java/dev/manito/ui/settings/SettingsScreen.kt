package dev.manito.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.manito.R
import dev.manito.core.ManitoSettings
import dev.manito.gestures.HandPreference

/**
 * Pantalla Ajustes (RF-10, diseño "Ajustes"): apagado automático, mano para los gestos y cuánto duran armados. Cada
 * cambio se guarda y se aplica al momento, sin apagar la visión.
 */
@Composable
fun SettingsScreen(
    settings: ManitoSettings,
    onChange: ((ManitoSettings) -> ManitoSettings) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = onBack) { Text(stringResource(R.string.practice_back)) }
                Text(
                    stringResource(R.string.settings_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Section(R.string.settings_vision) {
                Text(stringResource(R.string.settings_auto_off), style = MaterialTheme.typography.titleSmall)
                Choices(
                    options = ManitoSettings.AUTO_OFF_OPTIONS,
                    selected = settings.autoOffMinutes,
                    label = { it?.let { m -> stringResource(R.string.settings_minutes, m) } ?: stringResource(R.string.settings_never) },
                    onPick = { minutes -> onChange { it.copy(autoOffMinutes = minutes) } },
                )
            }
            Section(R.string.settings_hand) {
                Text(stringResource(R.string.settings_hand_text), style = MaterialTheme.typography.bodySmall)
                Choices(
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
            }
            Section(R.string.settings_activation) {
                Text(stringResource(R.string.settings_activation_text), style = MaterialTheme.typography.bodySmall)
                Text(stringResource(R.string.settings_armed_for), style = MaterialTheme.typography.titleSmall)
                Choices(
                    options = ManitoSettings.ARMED_OPTIONS,
                    selected = settings.armedSeconds,
                    label = { it?.let { s -> stringResource(R.string.settings_seconds, s) } ?: stringResource(R.string.settings_always) },
                    onPick = { seconds -> onChange { it.copy(armedSeconds = seconds) } },
                )
                if (settings.armedSeconds == null) {
                    Text(
                        stringResource(R.string.settings_always_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Text(
                stringResource(R.string.settings_footer),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun Section(
    title: Int,
    content: @Composable () -> Unit,
) {
    Text(
        stringResource(title).uppercase(),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { content() }
    }
}

@Composable
private fun <T> Choices(
    options: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    onPick: (T) -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { option ->
            FilterChip(selected = option == selected, onClick = { onPick(option) }, label = { Text(label(option)) })
        }
    }
}
