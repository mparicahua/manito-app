package dev.manito.ui.practice

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.manito.R
import dev.manito.core.AccuracyLog
import dev.manito.core.PracticePose
import dev.manito.core.TestAngle
import dev.manito.core.TestAttempt
import dev.manito.core.TestDistance
import dev.manito.report.AccuracyStore
import dev.manito.ui.components.BigButton
import dev.manito.ui.components.FilterPill
import dev.manito.ui.components.SegmentedChoice
import dev.manito.ui.theme.ManitoAmber
import dev.manito.ui.theme.ManitoPalette
import dev.manito.ui.theme.ManitoTurquoise

/** Lo que necesita la tarjeta de la prueba de precisión. */
data class AccuracyUi(
    val attempts: List<TestAttempt>,
    val export: AccuracyStore.Export,
    /** Lo que Manito ve ahora, para ofrecerlo como "lo que vio" si el intento salió mal. */
    val seen: List<PracticePose>,
    val onAdd: (PracticePose, Boolean, TestDistance, TestAngle, PracticePose?, String) -> Unit,
    val onUndo: () -> Unit,
    val onClear: () -> Unit,
    val onExport: () -> Unit,
    val onShare: () -> Unit,
)

/**
 * Prueba de precisión (diseño 18, T7.1): eliges el gesto, la distancia y el ángulo, lo haces y anotas si Manito lo
 * reconoció. Al final exportas el reporte con los porcentajes y los puntos de la mano de cada intento.
 */
@Composable
fun AccuracyCard(ui: AccuracyUi) {
    var gesture by rememberSaveable { mutableStateOf(PracticePose.FIST) }
    var distance by rememberSaveable { mutableStateOf(TestDistance.NEAR) }
    var angle by rememberSaveable { mutableStateOf(TestAngle.FRONT) }
    var note by rememberSaveable { mutableStateOf("") }
    var failing by rememberSaveable { mutableStateOf(false) }
    var confirmClear by rememberSaveable { mutableStateOf(false) }
    fun add(
        ok: Boolean,
        detected: PracticePose?,
    ) {
        ui.onAdd(gesture, ok, distance, angle, detected, note)
        note = ""
        failing = false
        confirmClear = false
    }
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = ManitoPalette.Card,
        border = BorderStroke(1.dp, ManitoPalette.Line),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.accuracy_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(stringResource(R.string.accuracy_intro), style = MaterialTheme.typography.bodySmall, color = ManitoPalette.TextMuted)
            Label(R.string.accuracy_gesture)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PracticePose.entries.forEach { pose ->
                    FilterPill(stringResource(poseName(pose)), selected = pose == gesture, onClick = {
                        gesture = pose
                        failing = false
                    })
                }
            }
            Label(R.string.accuracy_distance)
            SegmentedChoice(
                options = TestDistance.entries,
                selected = distance,
                label = { stringResource(distanceName(it)) },
                onPick = { distance = it },
            )
            Label(R.string.accuracy_angle)
            SegmentedChoice(
                options = TestAngle.entries,
                selected = angle,
                label = { stringResource(angleName(it)) },
                onPick = { angle = it },
            )
            OutlinedTextField(
                value = note,
                onValueChange = { note = it.take(MAX_NOTE) },
                label = { Text(stringResource(R.string.accuracy_note)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            if (!failing) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    BigButton(stringResource(R.string.accuracy_ok), onClick = { add(true, null) }, modifier = Modifier.weight(1f))
                    BigButton(stringResource(R.string.accuracy_bad), onClick = { failing = true }, modifier = Modifier.weight(1f), outlined = true)
                }
            } else {
                Text(stringResource(R.string.accuracy_what_seen), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = ManitoAmber)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterPill(stringResource(R.string.accuracy_seen_nothing), selected = false, onClick = { add(false, null) })
                    ui.seen.filter { it != gesture }.forEach { pose ->
                        FilterPill(stringResource(poseName(pose)), selected = false, onClick = { add(false, pose) })
                    }
                    FilterPill(stringResource(R.string.accuracy_cancel), selected = false, onClick = { failing = false })
                }
            }
            Summary(ui.attempts)
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (ui.attempts.isNotEmpty()) {
                    TextButton(onClick = ui.onUndo) { Text(stringResource(R.string.accuracy_undo)) }
                    TextButton(onClick = {
                        if (confirmClear) ui.onClear()
                        confirmClear = !confirmClear
                    }) {
                        Text(
                            stringResource(if (confirmClear) R.string.accuracy_clear_confirm else R.string.accuracy_clear),
                            color = if (confirmClear) Color(0xFFF28B82) else ManitoPalette.TextSoft,
                        )
                    }
                }
            }
            if (ui.attempts.isNotEmpty()) BigButton(stringResource(R.string.accuracy_export), onClick = ui.onExport, enabled = ui.export != AccuracyStore.Export.Saving)
            when (val export = ui.export) {
                is AccuracyStore.Export.Saved -> {
                    Text(stringResource(R.string.accuracy_saved, export.folder), style = MaterialTheme.typography.bodySmall, color = ManitoTurquoise)
                    if (export.uris.isNotEmpty()) BigButton(stringResource(R.string.recorder_share), onClick = ui.onShare, outlined = true)
                }
                is AccuracyStore.Export.Failed -> Text(export.message, style = MaterialTheme.typography.bodySmall, color = ManitoAmber)
                else -> Unit
            }
        }
    }
}

@Composable
private fun Label(text: Int) {
    Text(stringResource(text), style = MaterialTheme.typography.labelLarge, color = ManitoPalette.TextSoft)
}

@Composable
private fun Summary(attempts: List<TestAttempt>) {
    if (attempts.isEmpty()) {
        Text(stringResource(R.string.accuracy_empty), style = MaterialTheme.typography.bodySmall, color = ManitoPalette.TextMuted)
        return
    }
    val total = AccuracyLog(attempts).summary().total
    val last = attempts.last()
    Text(
        stringResource(R.string.accuracy_count, total.total, total.percent),
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.SemiBold,
    )
    Text(
        stringResource(
            R.string.accuracy_last,
            stringResource(poseName(last.gesture)),
            stringResource(distanceName(last.distance)),
            stringResource(angleName(last.angle)),
            stringResource(if (last.ok) R.string.accuracy_result_ok else R.string.accuracy_result_bad),
        ),
        style = MaterialTheme.typography.bodySmall,
        color = ManitoPalette.TextMuted,
    )
}

private fun distanceName(distance: TestDistance): Int =
    when (distance) {
        TestDistance.NEAR -> R.string.accuracy_near
        TestDistance.MID -> R.string.accuracy_mid
        TestDistance.FAR -> R.string.accuracy_far
    }

private fun angleName(angle: TestAngle): Int =
    when (angle) {
        TestAngle.FRONT -> R.string.accuracy_front
        TestAngle.SIDE -> R.string.accuracy_side
        TestAngle.TILTED -> R.string.accuracy_tilted
    }

private const val MAX_NOTE = 80
