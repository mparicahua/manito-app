package dev.manito.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.manito.R
import dev.manito.core.ManitoState
import dev.manito.core.VisionState
import dev.manito.ui.theme.ManitoAmber
import dev.manito.ui.theme.ManitoTheme
import dev.manito.vision.LandmarkRecorder

/**
 * Pantalla de Inicio del prototipo de la Fase 2: encender y apagar la visión con un botón, ver si la mano está
 * armada y detectada, y abrir los ajustes de accesibilidad. La pantalla completa de permisos con su consentimiento
 * (RF-1, RF-14) llega en la Fase 4.
 */
@Composable
fun HomeScreen(
    state: ManitoState,
    cameraDenied: Boolean,
    onTurnOn: () -> Unit,
    onTurnOff: () -> Unit,
    onOpenAccessibility: () -> Unit,
    onPractice: () -> Unit,
    modifier: Modifier = Modifier,
    sphereVisible: Boolean = true,
    onSphereVisible: (Boolean) -> Unit = {},
    /** `null` antes de Android 13: entonces se explica cómo añadir el botón a mano. */
    onAddTile: (() -> Unit)? = null,
    recorder: RecorderUi? = null,
) {
    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = stringResource(R.string.home_title),
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = stringResource(R.string.home_subtitle),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onBackground,
            )
            VisionCard(state, cameraDenied, onTurnOn, onTurnOff)
            Button(onClick = onPractice, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.home_practice)) }
            AccessibilityCard(state.accessibilityReady, onOpenAccessibility)
            SphereCard(sphereVisible, state.accessibilityReady, onSphereVisible)
            TileCard(onAddTile)
            recorder?.let { RecorderCard(it, visionOn = state.vision == VisionState.ACTIVE || state.vision == VisionState.PAUSED) }
        }
    }
}

/** Lo que la pantalla necesita del grabador de depuración. */
data class RecorderUi(
    val state: LandmarkRecorder.State,
    val onRecord: (String) -> Unit,
)

@Composable
private fun VisionCard(
    state: ManitoState,
    cameraDenied: Boolean,
    onTurnOn: () -> Unit,
    onTurnOff: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val (text, color) =
                when (state.vision) {
                    VisionState.OFF -> stringResource(R.string.home_vision_off) to MaterialTheme.colorScheme.onSurfaceVariant
                    VisionState.STARTING -> stringResource(R.string.home_vision_starting) to MaterialTheme.colorScheme.onSurface
                    VisionState.ACTIVE -> stringResource(R.string.home_vision_active) to MaterialTheme.colorScheme.primary
                    VisionState.PAUSED -> stringResource(R.string.home_vision_paused) to ManitoAmber
                }
            Text(text, style = MaterialTheme.typography.titleMedium, color = color)
            if (state.vision == VisionState.ACTIVE) {
                Text(
                    stringResource(if (state.armed) R.string.home_armed else R.string.home_disarmed),
                    color = if (state.armed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (state.vision == VisionState.ACTIVE || state.vision == VisionState.PAUSED) {
                Text(
                    stringResource(if (state.handDetected) R.string.home_hand_seen else R.string.home_hand_not_seen),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            state.lastError?.let {
                Text(stringResource(R.string.home_last_error, it), color = MaterialTheme.colorScheme.error)
            }
            if (cameraDenied) {
                Text(stringResource(R.string.home_camera_denied), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (state.vision == VisionState.OFF) {
                Button(onClick = onTurnOn) { Text(stringResource(R.string.home_turn_on)) }
            } else {
                OutlinedButton(onClick = onTurnOff) { Text(stringResource(R.string.home_turn_off)) }
            }
        }
    }
}

@Composable
private fun AccessibilityCard(
    ready: Boolean,
    onOpenAccessibility: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (ready) {
                Text(stringResource(R.string.home_accessibility_ready), color = MaterialTheme.colorScheme.primary)
            } else {
                Text(stringResource(R.string.home_accessibility_missing), color = MaterialTheme.colorScheme.onSurface)
                OutlinedButton(onClick = onOpenAccessibility) { Text(stringResource(R.string.home_open_accessibility)) }
            }
        }
    }
}

@Composable
private fun SphereCard(
    visible: Boolean,
    accessibilityReady: Boolean,
    onVisible: (Boolean) -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.home_sphere_title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.home_sphere_text), color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (!accessibilityReady) {
                Text(stringResource(R.string.home_sphere_needs_accessibility), color = MaterialTheme.colorScheme.onSurface)
            }
            if (visible) {
                OutlinedButton(onClick = { onVisible(false) }) { Text(stringResource(R.string.home_sphere_hide)) }
            } else {
                Button(onClick = { onVisible(true) }) { Text(stringResource(R.string.home_sphere_show)) }
            }
        }
    }
}

@Composable
private fun TileCard(onAddTile: (() -> Unit)?) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.home_tile_title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.home_tile_text), color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (onAddTile != null) {
                OutlinedButton(onClick = onAddTile) { Text(stringResource(R.string.home_tile_add)) }
            } else {
                Text(stringResource(R.string.home_tile_manual), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun RecorderCard(
    recorder: RecorderUi,
    visionOn: Boolean,
) {
    var label by remember { mutableStateOf("scroll_arriba") }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.recorder_title), style = MaterialTheme.typography.titleMedium)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text(stringResource(R.string.recorder_label)) },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                Button(
                    onClick = { recorder.onRecord(label) },
                    enabled = visionOn && recorder.state !is LandmarkRecorder.State.Recording,
                ) { Text(stringResource(R.string.recorder_record)) }
            }
            val status =
                when (val s = recorder.state) {
                    LandmarkRecorder.State.Idle -> if (visionOn) null else stringResource(R.string.recorder_needs_vision)
                    is LandmarkRecorder.State.Recording -> stringResource(R.string.recorder_recording)
                    is LandmarkRecorder.State.Saved -> stringResource(R.string.recorder_saved, "${s.fileName} (${s.frames})")
                    is LandmarkRecorder.State.Failed -> s.message
                }
            status?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}

@Preview
@Composable
private fun HomeScreenPreview() {
    ManitoTheme {
        HomeScreen(
            state = ManitoState(vision = VisionState.ACTIVE, armed = true, handDetected = true),
            cameraDenied = false,
            onTurnOn = {},
            onTurnOff = {},
            onOpenAccessibility = {},
            onPractice = {},
            recorder = RecorderUi(LandmarkRecorder.State.Idle) {},
        )
    }
}

