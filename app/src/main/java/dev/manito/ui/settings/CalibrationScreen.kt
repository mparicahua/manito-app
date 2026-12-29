package dev.manito.ui.settings

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.manito.R
import dev.manito.core.CalibrationView
import dev.manito.gestures.calibration.Calibration
import dev.manito.gestures.calibration.CalibrationResult
import dev.manito.gestures.features.Posture
import dev.manito.gestures.model.HandFrame
import dev.manito.ui.components.BigButton
import dev.manito.ui.components.ManitoHeader
import dev.manito.ui.practice.HandView
import dev.manito.ui.practice.VisionOffCard
import dev.manito.ui.practice.postureName
import dev.manito.ui.theme.ManitoAmber
import dev.manito.ui.theme.ManitoPalette
import dev.manito.ui.theme.ManitoTurquoise

/**
 * Calibrar los gestos con tu mano (diseño 16): la lista de poses con su versión (de fábrica o tuya), la grabación de
 * dos segundos y el resultado. Restablecer borra tu versión.
 */
@Composable
fun CalibrationScreen(
    calibration: Calibration,
    recording: CalibrationView?,
    visionOn: Boolean,
    frame: HandFrame?,
    livePosture: Posture?,
    onTurnOn: () -> Unit,
    onRecord: (Posture) -> Unit,
    onSave: (CalibrationView) -> Unit,
    onClose: () -> Unit,
    onReset: (Posture?) -> Unit,
    onPractice: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), contentAlignment = Alignment.TopCenter) {
            Column(
                modifier = Modifier.widthIn(max = 640.dp).padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ManitoHeader(stringResource(R.string.calibration_title), onBack = onBack)
                when {
                    recording == null -> PoseList(calibration, visionOn, livePosture, onTurnOn, onRecord, onReset)
                    recording.result == null -> Recording(recording, frame)
                    else -> Result(recording, onSave, onRecord, onClose, onReset, onPractice)
                }
            }
        }
    }
}

@Composable
private fun PoseList(
    calibration: Calibration,
    visionOn: Boolean,
    livePosture: Posture?,
    onTurnOn: () -> Unit,
    onRecord: (Posture) -> Unit,
    onReset: (Posture?) -> Unit,
) {
    Text(stringResource(R.string.calibration_intro), style = MaterialTheme.typography.bodyMedium, color = ManitoPalette.TextMuted)
    if (!visionOn) {
        VisionOffCard(onTurnOn)
    } else {
        Text(
            if (livePosture == null) {
                stringResource(R.string.calibration_live_none)
            } else {
                stringResource(R.string.calibration_live, stringResource(postureName(livePosture)))
            },
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = ManitoTurquoise,
        )
    }
    Calibration.CALIBRATABLE.forEach { posture ->
        val mine = posture in calibration.poses
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = ManitoPalette.Card,
            border = BorderStroke(1.dp, ManitoPalette.Line),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(postureName(posture)), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                    Chip(stringResource(if (mine) R.string.calibration_mine else R.string.calibration_factory), mine)
                }
                if (mine) {
                    TextButton(onClick = { onReset(posture) }) {
                        Text(stringResource(R.string.calibration_reset_one), color = ManitoPalette.TextSoft)
                    }
                }
                TextButton(onClick = { onRecord(posture) }, enabled = visionOn) {
                    Text(stringResource(if (mine) R.string.calibration_again else R.string.calibration_record), fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
    if (!calibration.isEmpty) BigButton(stringResource(R.string.calibration_reset_all), onClick = { onReset(null) }, outlined = true)
}

@Composable
private fun Chip(
    text: String,
    mine: Boolean,
) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = if (mine) ManitoTurquoise else ManitoPalette.TextMuted,
        modifier =
            Modifier
                .background(if (mine) ManitoPalette.TurquoiseTile else ManitoPalette.CardRaised, RoundedCornerShape(8.dp))
                .padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

@Composable
private fun Recording(
    view: CalibrationView,
    frame: HandFrame?,
) {
    val progress by animateFloatAsState(view.progress, label = "calibración")
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = ManitoPalette.Card,
        border = BorderStroke(1.dp, ManitoPalette.Line),
        modifier = Modifier.fillMaxWidth().height(280.dp),
    ) {
        Box {
            HandView(frame, ManitoTurquoise, Modifier.fillMaxHeight().fillMaxWidth())
            Box(Modifier.align(Alignment.TopEnd).padding(14.dp).size(58.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.size(58.dp),
                    color = ManitoTurquoise,
                    trackColor = ManitoPalette.Track,
                    strokeWidth = 6.dp,
                )
            }
        }
    }
    Text(
        stringResource(R.string.calibration_hold, stringResource(postureName(view.posture)).lowercase()),
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold,
    )
    Text(
        stringResource(if (view.handVisible) R.string.calibration_hold_text else R.string.calibration_no_hand),
        style = MaterialTheme.typography.bodyMedium,
        color = if (view.handVisible) ManitoPalette.TextSoft else ManitoAmber,
    )
}

@Composable
private fun Result(
    view: CalibrationView,
    onSave: (CalibrationView) -> Unit,
    onRecord: (Posture) -> Unit,
    onClose: () -> Unit,
    onReset: (Posture?) -> Unit,
    onPractice: () -> Unit,
) {
    val name = stringResource(postureName(view.posture)).lowercase()
    when (val result = view.result) {
        is CalibrationResult.Saved -> {
            // Se guarda en cuanto termina; esta pantalla solo lo cuenta.
            LaunchedEffect(view) { onSave(view) }
            Message(stringResource(R.string.calibration_saved, name), stringResource(R.string.calibration_saved_text), ManitoTurquoise)
            BigButton(stringResource(R.string.calibration_try), onClick = onPractice)
            BigButton(stringResource(R.string.calibration_again), onClick = { onRecord(view.posture) }, outlined = true)
            TextButton(onClick = { onReset(view.posture) }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.calibration_reset_factory), color = Color(0xFFF28B82), fontWeight = FontWeight.SemiBold)
            }
            TextButton(onClick = onClose, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.calibration_done)) }
        }
        else -> {
            val text =
                when (result) {
                    CalibrationResult.TooFew -> stringResource(R.string.calibration_too_few)
                    CalibrationResult.TooShaky -> stringResource(R.string.calibration_too_shaky)
                    is CalibrationResult.TooClose ->
                        stringResource(R.string.calibration_too_close, stringResource(postureName(result.other)).lowercase())
                    else -> ""
                }
            Message(stringResource(R.string.calibration_not_saved), text, ManitoAmber)
            BigButton(stringResource(R.string.calibration_retry), onClick = { onRecord(view.posture) })
            BigButton(stringResource(R.string.calibration_cancel), onClick = onClose, outlined = true)
        }
    }
}

@Composable
private fun Message(
    title: String,
    text: String,
    accent: Color,
) {
    Surface(shape = RoundedCornerShape(22.dp), color = ManitoPalette.Card, border = BorderStroke(1.dp, accent.copy(alpha = 0.5f))) {
        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = accent)
            Text(text, style = MaterialTheme.typography.bodyMedium, color = ManitoPalette.TextSoft)
        }
    }
}

