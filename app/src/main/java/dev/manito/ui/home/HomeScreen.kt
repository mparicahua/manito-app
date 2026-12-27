package dev.manito.ui.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.manito.R
import dev.manito.core.ConsentDecision
import dev.manito.core.ManitoState
import dev.manito.core.PermissionStatus
import dev.manito.core.PermissionStep
import dev.manito.core.VisionState
import dev.manito.ui.components.ManitoCard
import dev.manito.ui.theme.ManitoAmber
import dev.manito.ui.theme.ManitoPalette
import dev.manito.ui.theme.ManitoTheme
import dev.manito.ui.theme.ManitoTurquoise
import dev.manito.vision.LandmarkRecorder

/** Lo que Inicio muestra en sus accesos, ya armado en texto. */
data class HomeShortcuts(
    val onGestures: () -> Unit,
    val onPractice: () -> Unit,
    val onSettings: () -> Unit,
    val onHelp: () -> Unit,
    /** "7 de 7 activos". */
    val gesturesActive: String,
    /** "Se apaga sola a los 2 min". */
    val autoOff: String,
)

/**
 * Pantalla de Inicio con el diseño "Inicio": saludo con el estado de los permisos, la tarjeta grande de la visión,
 * cuatro accesos (Gestos, Probar gestos, Batería y Ayuda) y los botones del menú rápido. En la tablet el contenido
 * no pasa de 640 dp de ancho.
 */
@Composable
fun HomeScreen(
    state: ManitoState,
    cameraDenied: Boolean,
    onTurnOn: () -> Unit,
    onTurnOff: () -> Unit,
    shortcuts: HomeShortcuts,
    modifier: Modifier = Modifier,
    /** `null` antes de Android 13: entonces se explica cómo añadir los botones a mano. */
    onAddTile: (() -> Unit)? = null,
    recorder: RecorderUi? = null,
    permissions: PermissionsSummary? = null,
) {
    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), contentAlignment = Alignment.TopCenter) {
            Column(
                modifier = Modifier.widthIn(max = 640.dp).padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Header(permissions)
                VisionCard(state, cameraDenied, onTurnOn, onTurnOff)
                permissions?.takeIf { it.needsAttention }?.let { PermissionsCard(it) }
                ShortcutGrid(shortcuts)
                TileRow(onAddTile)
                recorder?.let {
                    RecorderCard(it, visionOn = state.vision == VisionState.ACTIVE || state.vision == VisionState.PAUSED)
                }
            }
        }
    }
}

/** El estado de los permisos para Inicio (RF-1). */
data class PermissionsSummary(
    val steps: List<PermissionStep>,
    val status: PermissionStatus,
    val decision: ConsentDecision,
    /** Android bloquea la accesibilidad por ajustes restringidos: mostrar los pasos (RF-1.6). */
    val restricted: Boolean,
    val onReview: () -> Unit,
    val onOpenAppSettings: () -> Unit,
) {
    val allDone: Boolean get() = status.camera && status.notifications && status.accessibility

    /** Falta la cámara o la accesibilidad (las notificaciones solo informan), o Android la bloquea. */
    val needsAttention: Boolean get() = restricted || !status.camera || !status.accessibility
}

/** Lo que la pantalla necesita del grabador de depuración. */
data class RecorderUi(
    val state: LandmarkRecorder.State,
    val onRecord: (String) -> Unit,
)

@Composable
private fun Header(permissions: PermissionsSummary?) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(stringResource(R.string.home_greeting), style = MaterialTheme.typography.bodyMedium, color = ManitoPalette.TextMuted)
            Text(stringResource(R.string.home_title), style = MaterialTheme.typography.headlineLarge)
        }
        if (permissions != null) {
            val ok = permissions.allDone
            Surface(
                onClick = permissions.onReview,
                shape = RoundedCornerShape(16.dp),
                color = ManitoPalette.Card,
                border = BorderStroke(1.dp, ManitoPalette.Line),
            ) {
                Row(
                    modifier = Modifier.height(32.dp).padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(Modifier.size(8.dp).background(if (ok) ManitoTurquoise else ManitoAmber, CircleShape))
                    Text(
                        stringResource(if (ok) R.string.home_permissions_ready else R.string.home_permissions_missing_title),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = ManitoPalette.TextSoft,
                    )
                }
            }
        }
    }
}

/**
 * La tarjeta grande del diseño: apagada en gris con el botón turquesa; encendida en turquesa oscuro con el botón de
 * borde. Arriba a la derecha, el ojo dentro de unos anillos.
 */
@Composable
private fun VisionCard(
    state: ManitoState,
    cameraDenied: Boolean,
    onTurnOn: () -> Unit,
    onTurnOff: () -> Unit,
) {
    val vision = state.vision
    val on = vision != VisionState.OFF
    val paused = vision == VisionState.PAUSED
    val shape = RoundedCornerShape(28.dp)
    val ring = if (on) ManitoPalette.RingOn else ManitoPalette.Ring
    val ringInner = if (on) ManitoPalette.TurquoiseLine else ManitoPalette.Ring
    Surface(
        shape = shape,
        color = if (on) ManitoPalette.TurquoiseDeep else ManitoPalette.Card,
        border = BorderStroke(1.dp, if (on) ManitoPalette.TurquoiseLine else ManitoPalette.Line),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Box {
            // Anillos decorativos que salen de la esquina, como en el diseño.
            Box(
                Modifier
                    .matchParentSize()
                    .clip(shape)
                    .drawBehind {
                        val center = Offset(size.width - 49.dp.toPx(), 49.dp.toPx())
                        drawCircle(ring, radius = 95.dp.toPx(), center = center, style = Stroke(density))
                        drawCircle(ringInner, radius = 65.dp.toPx(), center = center, style = Stroke(density))
                    },
            )
            Box(
                modifier =
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(14.dp)
                        .size(70.dp)
                        .background(
                            when {
                                !on -> ManitoPalette.Track
                                paused -> ManitoAmber
                                else -> ManitoTurquoise
                            },
                            CircleShape,
                        ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painterResource(if (on) R.drawable.ic_eye else R.drawable.ic_eye_off),
                    contentDescription = null,
                    tint = if (on) ManitoPalette.OnTurquoise else ManitoPalette.TextMuted,
                    modifier = Modifier.size(30.dp),
                )
            }
            Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                Column(Modifier.widthIn(max = 220.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val soft = if (on) ManitoPalette.TurquoiseSoft else ManitoPalette.TextMuted
                    Text(
                        stringResource(R.string.home_vision_label).uppercase(),
                        style = MaterialTheme.typography.labelMedium,
                        letterSpacing = 0.08.em,
                        color = soft,
                    )
                    AnimatedContent(targetState = vision, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "vision") {
                        Text(
                            stringResource(
                                when (it) {
                                    VisionState.OFF -> R.string.home_vision_off_short
                                    VisionState.STARTING -> R.string.home_vision_starting_short
                                    VisionState.ACTIVE -> if (state.armed) R.string.home_armed_short else R.string.home_looking_short
                                    VisionState.PAUSED -> R.string.home_paused_title
                                },
                            ),
                            style = MaterialTheme.typography.headlineSmall,
                        )
                    }
                    Text(
                        stringResource(
                            when {
                                vision == VisionState.OFF -> R.string.home_vision_off_text
                                paused -> R.string.home_paused_text
                                vision == VisionState.STARTING -> R.string.home_starting_text
                                state.armed -> R.string.home_armed_text
                                state.handDetected -> R.string.home_open_hand_text
                                else -> R.string.home_hand_not_seen
                            },
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = soft,
                    )
                }
                state.lastError?.let {
                    Text(
                        stringResource(R.string.home_last_error, it),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                if (cameraDenied && !on) {
                    Text(stringResource(R.string.home_camera_denied), style = MaterialTheme.typography.bodySmall, color = ManitoPalette.TextMuted)
                }
                if (on) {
                    OutlinedButton(
                        onClick = onTurnOff,
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, ManitoTurquoise),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = ManitoTurquoise),
                        modifier = Modifier.fillMaxWidth().height(54.dp),
                    ) { Text(stringResource(R.string.home_turn_off), style = MaterialTheme.typography.labelLarge, fontSize = 16.sp) }
                } else {
                    Button(
                        onClick = onTurnOn,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth().height(54.dp),
                    ) {
                        Icon(painterResource(R.drawable.ic_power), contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(10.dp))
                        Text(stringResource(R.string.home_turn_on), style = MaterialTheme.typography.labelLarge, fontSize = 16.sp)
                    }
                }
            }
        }
    }
}

/** Los cuatro accesos del diseño: Gestos, Probar gestos, Batería y Ayuda. */
@Composable
private fun ShortcutGrid(shortcuts: HomeShortcuts) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.height(IntrinsicSize.Min)) {
            Shortcut(
                R.drawable.ic_nav_gestures,
                stringResource(R.string.home_gestures),
                shortcuts.gesturesActive,
                shortcuts.onGestures,
                Modifier.weight(1f).fillMaxHeight(),
            )
            Shortcut(
                R.drawable.ic_nav_practice,
                stringResource(R.string.home_practice),
                stringResource(R.string.home_practice_text),
                shortcuts.onPractice,
                Modifier.weight(1f).fillMaxHeight(),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.height(IntrinsicSize.Min)) {
            Shortcut(
                R.drawable.ic_battery,
                stringResource(R.string.home_battery),
                shortcuts.autoOff,
                shortcuts.onSettings,
                Modifier.weight(1f).fillMaxHeight(),
                tile = ManitoPalette.AmberTile,
                tint = ManitoAmber,
            )
            Shortcut(
                R.drawable.ic_help,
                stringResource(R.string.help_title),
                stringResource(R.string.home_help_text),
                shortcuts.onHelp,
                Modifier.weight(1f).fillMaxHeight(),
                tile = ManitoPalette.Line,
                tint = ManitoPalette.TextSoft,
            )
        }
    }
}

@Composable
private fun Shortcut(
    icon: Int,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tile: Color = ManitoPalette.TurquoiseTile,
    tint: Color = ManitoTurquoise,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(22.dp),
        color = ManitoPalette.Card,
        border = BorderStroke(1.dp, ManitoPalette.Line),
        modifier = modifier,
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(40.dp).background(tile, RoundedCornerShape(13.dp)), contentAlignment = Alignment.Center) {
                Icon(painterResource(icon), contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
            }
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = ManitoPalette.TextMuted)
            }
        }
    }
}

/** Permisos que faltan, y los pasos si Android bloquea la accesibilidad (RF-1.6). */
@Composable
private fun PermissionsCard(summary: PermissionsSummary) {
    ManitoCard(modifier = Modifier.fillMaxWidth()) {
        if (summary.restricted) {
            Text(stringResource(R.string.home_restricted_title), style = MaterialTheme.typography.titleSmall, color = ManitoAmber)
            Text(stringResource(R.string.home_restricted_text), style = MaterialTheme.typography.bodySmall, color = ManitoPalette.TextSoft)
            TextButton(onClick = summary.onOpenAppSettings) { Text(stringResource(R.string.perm_open_app_settings)) }
        } else {
            Text(stringResource(R.string.home_permissions_missing_title), style = MaterialTheme.typography.titleSmall)
            Text(stringResource(R.string.home_permissions_missing_text), style = MaterialTheme.typography.bodySmall, color = ManitoPalette.TextMuted)
            Button(onClick = summary.onReview, shape = RoundedCornerShape(14.dp)) { Text(stringResource(R.string.home_permissions_review)) }
        }
    }
}

/** Los botones Manito y Esfera del menú rápido: un toque pide añadirlos (Android 13 o más). */
@Composable
private fun TileRow(onAddTile: (() -> Unit)?) {
    Surface(
        onClick = { onAddTile?.invoke() },
        enabled = onAddTile != null,
        shape = RoundedCornerShape(20.dp),
        color = ManitoPalette.Card,
        border = BorderStroke(1.dp, ManitoPalette.Line),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(Modifier.size(30.dp).background(ManitoTurquoise, RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
                    Icon(painterResource(R.drawable.ic_eye), null, tint = ManitoPalette.OnTurquoise, modifier = Modifier.size(16.dp))
                }
                Box(Modifier.size(30.dp).background(ManitoPalette.Line, RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
                    Box(Modifier.size(12.dp).border(2.dp, ManitoPalette.TextSoft, CircleShape))
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(R.string.home_tile_title), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    stringResource(if (onAddTile != null) R.string.home_tile_hint else R.string.home_tile_manual),
                    style = MaterialTheme.typography.bodySmall,
                    color = ManitoPalette.TextMuted,
                )
            }
            if (onAddTile != null) {
                Icon(painterResource(R.drawable.ic_chevron), contentDescription = null, tint = ManitoPalette.TextMuted)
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
    ManitoCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
            shortcuts = HomeShortcuts({}, {}, {}, {}, "7 de 7 activos", "Se apaga sola a los 2 min"),
            recorder = RecorderUi(LandmarkRecorder.State.Idle) {},
        )
    }
}
