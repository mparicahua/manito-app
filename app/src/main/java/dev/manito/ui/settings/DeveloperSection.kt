package dev.manito.ui.settings

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.manito.R
import dev.manito.ui.theme.ManitoAmber
import dev.manito.ui.theme.ManitoPalette
import dev.manito.ui.theme.ManitoTurquoise
import dev.manito.vision.LandmarkRecorder

/** Lo que Ajustes necesita para el modo desarrollador y su grabador de gestos. */
data class DeveloperUi(
    val recorder: LandmarkRecorder.State,
    val visionOn: Boolean,
    val onRecord: (String) -> Unit,
    val onShare: (Uri) -> Unit,
    val onDisable: () -> Unit,
)

/** El grabador de gestos (T2.7), visible solo con el modo desarrollador activado. */
@Composable
internal fun DeveloperContent(ui: DeveloperUi) {
    var label by rememberSaveable { mutableStateOf("puno_pausa") }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(R.string.recorder_title), style = MaterialTheme.typography.titleSmall)
        Text(stringResource(R.string.dev_text), style = MaterialTheme.typography.bodySmall, color = ManitoPalette.TextMuted)
        OutlinedTextField(
            value = label,
            onValueChange = { label = it },
            label = { Text(stringResource(R.string.recorder_label)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        val recording = ui.recorder is LandmarkRecorder.State.Recording
        Button(
            onClick = { ui.onRecord(label) },
            enabled = ui.visionOn && !recording,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
        ) { Text(stringResource(R.string.recorder_record)) }
        when (val state = ui.recorder) {
            LandmarkRecorder.State.Idle ->
                if (!ui.visionOn) Status(stringResource(R.string.recorder_needs_vision), ManitoPalette.TextMuted)

            is LandmarkRecorder.State.Recording ->
                Status(stringResource(R.string.recorder_recording, state.seconds), ManitoTurquoise)

            is LandmarkRecorder.State.Saved -> {
                Status(
                    stringResource(R.string.recorder_saved_full, state.fileName, state.frames, state.framesWithHand, state.folder),
                    ManitoTurquoise,
                )
                state.uri?.let { uri ->
                    OutlinedButton(onClick = { ui.onShare(uri) }, shape = RoundedCornerShape(14.dp)) {
                        Text(stringResource(R.string.recorder_share))
                    }
                }
            }

            is LandmarkRecorder.State.Failed -> Status(state.message, ManitoAmber)
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = ui.onDisable) { Text(stringResource(R.string.dev_off), color = ManitoPalette.TextMuted) }
        }
    }
}

@Composable
private fun Status(
    text: String,
    color: androidx.compose.ui.graphics.Color,
) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = color)
}
