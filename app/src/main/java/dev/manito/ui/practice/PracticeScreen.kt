package dev.manito.ui.practice

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.manito.R
import dev.manito.core.LogEntry
import dev.manito.core.ManitoState
import dev.manito.core.ScreenArea
import dev.manito.core.VisionState
import dev.manito.gestures.ActivationGate
import dev.manito.gestures.EngineDiagnostics
import dev.manito.gestures.features.Posture
import dev.manito.gestures.model.HandFrame
import dev.manito.ui.theme.ManitoAmber
import dev.manito.ui.theme.ManitoTurquoise

/**
 * Pantalla de práctica (modo Probar, design.md §10, adelantado de T6.3): dice en vivo si Manito ve la mano, en qué
 * postura, si los gestos están armados y si entendió el último movimiento, con "Sí" o "No" y el motivo. Dibuja los
 * puntos de la mano tal como los ve el motor (nunca la imagen), y no ejecuta acciones.
 */
@Composable
fun PracticeScreen(
    state: ManitoState,
    diagnostics: EngineDiagnostics,
    frame: HandFrame?,
    log: List<LogEntry>,
    onTurnOn: () -> Unit,
    onBack: () -> Unit,
    onTextArea: (ScreenArea?) -> Unit,
    modifier: Modifier = Modifier,
    onTapArea: (ScreenArea?) -> Unit = {},
) {
    val visionOn = state.vision == VisionState.ACTIVE || state.vision == VisionState.PAUSED
    // La pantalla en sí no se desplaza: solo el texto de prueba recibe el scroll de Manito.
    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = onBack) { Text(stringResource(R.string.practice_back)) }
                Text(
                    stringResource(R.string.practice_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Text(stringResource(R.string.practice_intro), style = MaterialTheme.typography.bodyMedium)
            if (!visionOn) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.practice_vision_off), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Button(onClick = onTurnOn) { Text(stringResource(R.string.home_turn_on)) }
                }
            }
            Text(
                stringResource(R.string.practice_how),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            StatusRow(diagnostics, visionOn)
            LastAnswer(log)
            Row(
                modifier = Modifier.fillMaxWidth().weight(1f),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // El botón de prueba del clic va arriba del visor de la mano (pedido de Mharco, 2026-12-26).
                Column(
                    modifier = Modifier.weight(0.4f).fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    TapTestButton(onTapArea)
                    HandView(frame, Modifier.fillMaxWidth().weight(1f))
                }
                PracticeText(onTextArea, Modifier.weight(0.6f).fillMaxHeight())
            }
        }
    }
}

/**
 * Texto largo que se desplaza con el deslizamiento real del servicio de accesibilidad (el mismo que llega a
 * Chrome). Cuenta su posición en la pantalla para que el trazo caiga sobre él.
 */
@Composable
private fun PracticeText(
    onTextArea: (ScreenArea?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    DisposableEffect(Unit) { onDispose { onTextArea(null) } }
    Card(
        modifier =
            modifier.onGloballyPositioned { coordinates ->
                val origin = IntArray(2).also { view.rootView.getLocationOnScreen(it) }
                val bounds = coordinates.boundsInWindow()
                onTextArea(
                    ScreenArea(
                        left = bounds.left + origin[0],
                        top = bounds.top + origin[1],
                        right = bounds.right + origin[0],
                        bottom = bounds.bottom + origin[1],
                    ),
                )
            },
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.practice_text_title), style = MaterialTheme.typography.titleMedium)
            PRACTICE_PARAGRAPHS.forEachIndexed { i, paragraph ->
                Text("${i + 1}. $paragraph", style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

/**
 * Botón para probar el clic del cursor (RF-7): en la pantalla de práctica el toque del gatillo solo se hace si el
 * cursor está sobre este botón. Cuenta los clics que recibe.
 */
@Composable
private fun TapTestButton(onTapArea: (ScreenArea?) -> Unit) {
    val view = LocalView.current
    var clicks by remember { mutableIntStateOf(0) }
    DisposableEffect(Unit) { onDispose { onTapArea(null) } }
    Button(
        onClick = { clicks++ },
        modifier =
            Modifier.fillMaxWidth().heightIn(min = 96.dp).onGloballyPositioned { coordinates ->
                val origin = IntArray(2).also { view.rootView.getLocationOnScreen(it) }
                val bounds = coordinates.boundsInWindow()
                onTapArea(
                    ScreenArea(
                        left = bounds.left + origin[0],
                        top = bounds.top + origin[1],
                        right = bounds.right + origin[0],
                        bottom = bounds.bottom + origin[1],
                    ),
                )
            },
    ) { Text(stringResource(R.string.practice_tap_button, clicks)) }
}

@Composable
private fun StatusRow(
    diagnostics: EngineDiagnostics,
    visionOn: Boolean,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
        val seen = visionOn && diagnostics.handVisible
        StatusTile(
            title = stringResource(R.string.practice_see_hand),
            value = stringResource(if (seen) R.string.practice_yes else R.string.practice_no),
            color = if (seen) ManitoTurquoise else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        StatusTile(
            title = stringResource(R.string.practice_posture),
            value =
                if (seen) {
                    stringResource(
                        when (diagnostics.posture) {
                            Posture.OPEN_PALM -> R.string.posture_open
                            Posture.CLOSED_FIST -> R.string.posture_fist
                            Posture.POINTING_UP -> R.string.posture_pointing
                            Posture.VICTORY -> R.string.posture_victory
                            Posture.I_LOVE_YOU -> R.string.posture_cursor
                            Posture.OK -> R.string.posture_ok
                            Posture.THREE_FINGERS -> R.string.posture_volume
                            Posture.THUMB_UP -> R.string.posture_thumb_up
                            Posture.THUMB_DOWN -> R.string.posture_thumb_down
                            else -> R.string.posture_other
                        },
                    )
                } else {
                    "—"
                },
            color = if (diagnostics.posture == Posture.OPEN_PALM) ManitoTurquoise else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        StatusTile(
            title = stringResource(R.string.practice_gestures),
            value =
                stringResource(
                    when (diagnostics.gate) {
                        ActivationGate.State.ARMED -> R.string.gate_armed
                        ActivationGate.State.DISARMED -> R.string.gate_disarmed
                        ActivationGate.State.PAUSED -> R.string.gate_paused
                    },
                ),
            color =
                when (diagnostics.gate) {
                    ActivationGate.State.ARMED -> ManitoTurquoise
                    ActivationGate.State.DISARMED -> MaterialTheme.colorScheme.onSurfaceVariant
                    ActivationGate.State.PAUSED -> ManitoAmber
                },
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun StatusTile(
    title: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Card(modifier = modifier) {
        Column(Modifier.padding(12.dp)) {
            Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleLarge, color = color, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun LastAnswer(log: List<LogEntry>) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(R.string.practice_last), style = MaterialTheme.typography.labelLarge)
            val text = log.firstOrNull()?.text ?: stringResource(R.string.practice_waiting)
            val color =
                when {
                    text.startsWith("Sí") -> ManitoTurquoise
                    text.startsWith("No") -> ManitoAmber
                    else -> MaterialTheme.colorScheme.onSurface
                }
            Text(text, style = MaterialTheme.typography.titleMedium, color = color)
            // Las líneas anteriores muestran, por ejemplo, si Android hizo el deslizamiento o tomó la captura.
            log.drop(1).take(3).forEach {
                Text("• ${it.text}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Dibuja los 21 puntos de la mano con sus huesos, en la vista del usuario (como un espejo). */
@Composable
private fun HandView(
    frame: HandFrame?,
    modifier: Modifier = Modifier,
) {
    val bones = HAND_BONES
    val hands = frame?.hands.orEmpty()
    Canvas(
        modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(16.dp)),
    ) {
        // Todas las manos que ve MediaPipe (dos con el zoom activo), para comprobar los gestos de dos manos.
        hands.forEach { hand ->
            val points = hand.landmarks.map { Offset(it.x * size.width, it.y * size.height) }
            bones.forEach { (a, b) -> drawLine(ManitoTurquoise.copy(alpha = 0.6f), points[a], points[b], strokeWidth = 6f) }
            points.forEach { drawCircle(ManitoTurquoise, radius = 10f, center = it) }
        }
    }
}

private val HAND_BONES =
    listOf(
        0 to 1, 1 to 2, 2 to 3, 3 to 4,
        0 to 5, 5 to 6, 6 to 7, 7 to 8,
        5 to 9, 9 to 10, 10 to 11, 11 to 12,
        9 to 13, 13 to 14, 14 to 15, 15 to 16,
        13 to 17, 0 to 17, 17 to 18, 18 to 19, 19 to 20,
    )

private val PRACTICE_PARAGRAPHS =
    List(30) {
        "Lorem ipsum dolor sit amet, consectetur adipiscing elit. Sed do eiusmod tempor incididunt ut labore et " +
            "dolore magna aliqua. Ut enim ad minim veniam, quis nostrud exercitation ullamco laboris nisi ut aliquip " +
            "ex ea commodo consequat."
    }
