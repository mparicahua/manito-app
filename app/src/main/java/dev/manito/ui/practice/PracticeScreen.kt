package dev.manito.ui.practice

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.manito.R
import dev.manito.core.LogEntry
import dev.manito.core.ManitoState
import dev.manito.core.PracticeAction
import dev.manito.core.PracticePose
import dev.manito.core.PracticeView
import dev.manito.core.ScreenArea
import dev.manito.core.VisionState
import dev.manito.gestures.ActivationGate
import dev.manito.gestures.EngineDiagnostics
import dev.manito.gestures.GestureEvent
import dev.manito.gestures.GestureOutcome
import dev.manito.gestures.ZoomDirection
import dev.manito.gestures.features.Posture
import dev.manito.gestures.model.HandFrame
import dev.manito.gestures.model.Handedness
import dev.manito.ui.components.ManitoHeader
import dev.manito.ui.components.SectionTitle
import dev.manito.ui.theme.ManitoAmber
import dev.manito.ui.theme.ManitoPalette
import dev.manito.ui.theme.ManitoTurquoise
import kotlin.math.ceil

/**
 * Pantalla Probar gestos (diseño "Probar gestos, propuesta nueva", aprobado por Mharco el 2026-12-28): el visor con la
 * mano y lo que haría Manito, con un anillo que se llena mientras se sostiene la pose; "Lo que ve Manito" con las tres
 * poses más vistas en el último segundo y un aviso cuando dos se parecen; una zona de prueba con clic, scroll y zoom; y
 * la fila de poses ya probadas. Nada de esto llega a otras apps: en esta pantalla Manito no ejecuta acciones fuera de
 * la zona de prueba.
 */
@Composable
fun PracticeScreen(
    state: ManitoState,
    diagnostics: EngineDiagnostics,
    frame: HandFrame?,
    practice: PracticeView,
    log: List<LogEntry>,
    onTurnOn: () -> Unit,
    onTextArea: (ScreenArea?) -> Unit,
    modifier: Modifier = Modifier,
    onTapArea: (ScreenArea?) -> Unit = {},
    /** La prueba de precisión (diseño 18); `null` la esconde. */
    accuracy: AccuracyUi? = null,
) {
    val visionOn = state.vision == VisionState.ACTIVE || state.vision == VisionState.PAUSED
    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), contentAlignment = Alignment.TopCenter) {
            Column(
                modifier = Modifier.widthIn(max = 640.dp).padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ManitoHeader(stringResource(R.string.practice_title), subtitle = stringResource(R.string.practice_subtitle)) {
                    GateTag(diagnostics, frame, visionOn)
                }
                if (!visionOn) VisionOffCard(onTurnOn)
                Viewer(frame, diagnostics, practice, visionOn)
                SeenCard(practice, log)
                TestZone(diagnostics, onTapArea, onTextArea)
                TriedRow(practice.tried)
                accuracy?.let { AccuracyCard(it) }
            }
        }
    }
}

/** "Armada · 7 s", "Desarmada", "En pausa" o "Visión apagada", arriba a la derecha. */
@Composable
private fun GateTag(
    diagnostics: EngineDiagnostics,
    frame: HandFrame?,
    visionOn: Boolean,
) {
    val (text, color, background) =
        when {
            !visionOn -> Triple(stringResource(R.string.practice_tag_off), ManitoPalette.TextMuted, ManitoPalette.Line)
            diagnostics.gate == ActivationGate.State.PAUSED ->
                Triple(stringResource(R.string.gate_paused), ManitoAmber, ManitoPalette.AmberTile)
            diagnostics.gate == ActivationGate.State.ARMED -> {
                val until = diagnostics.armedUntilMs
                val now = frame?.timestampMs
                val label =
                    if (until != null && now != null) {
                        val seconds = ceil((until - now).coerceAtLeast(0) / 1000.0).toInt()
                        stringResource(R.string.practice_tag_armed_seconds, seconds)
                    } else {
                        stringResource(R.string.practice_tag_armed)
                    }
                Triple(label, ManitoPalette.TurquoiseSoft, ManitoPalette.TurquoiseTile)
            }
            else -> Triple(stringResource(R.string.practice_tag_disarmed), ManitoPalette.TextSoft, ManitoPalette.Line)
        }
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.SemiBold,
        color = color,
        modifier = Modifier.background(background, RoundedCornerShape(10.dp)).padding(horizontal = 10.dp, vertical = 6.dp),
    )
}

@Composable
internal fun VisionOffCard(onTurnOn: () -> Unit) {
    Surface(shape = RoundedCornerShape(20.dp), color = ManitoPalette.Card, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                stringResource(R.string.practice_vision_off),
                style = MaterialTheme.typography.bodyMedium,
                color = ManitoPalette.TextSoft,
                modifier = Modifier.weight(1f),
            )
            Button(onClick = onTurnOn, shape = RoundedCornerShape(14.dp)) { Text(stringResource(R.string.home_turn_on)) }
        }
    }
}

/** El visor: la mano a la izquierda (ámbar si hay duda) y a la derecha el anillo con la acción que haría. */
@Composable
private fun Viewer(
    frame: HandFrame?,
    diagnostics: EngineDiagnostics,
    practice: PracticeView,
    visionOn: Boolean,
) {
    val doubt = practice.doubt
    val accent = if (doubt) ManitoAmber else ManitoTurquoise
    Surface(
        shape = RoundedCornerShape(26.dp),
        color = ManitoPalette.Card,
        border = BorderStroke(1.dp, ManitoPalette.Line),
        modifier = Modifier.fillMaxWidth().height(220.dp),
    ) {
        Box {
            HandView(frame, accent, Modifier.fillMaxHeight().fillMaxWidth(0.55f))
            HandChip(diagnostics, visionOn, Modifier.align(Alignment.TopStart).padding(12.dp))
            Column(
                modifier = Modifier.align(Alignment.CenterEnd).padding(end = 14.dp).width(150.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                val action = if (doubt) null else practice.action.takeIf { practice.handVisible }
                val progress by animateFloatAsState(if (doubt) 0.35f else practice.progress, label = "anillo")
                ActionRing(progress, accent, icon = action?.let(::actionIcon) ?: R.drawable.ic_help)
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        when {
                            doubt -> stringResource(R.string.practice_unsure)
                            action == null || action == PracticeAction.NONE -> stringResource(R.string.practice_no_action)
                            else -> stringResource(actionName(action))
                        },
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                        color = if (action == null || action == PracticeAction.NONE) ManitoPalette.TextSoft else accent,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        actionNote(practice, diagnostics, visionOn),
                        style = MaterialTheme.typography.bodySmall,
                        fontSize = 12.sp,
                        color = ManitoPalette.TextMuted,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
private fun HandChip(
    diagnostics: EngineDiagnostics,
    visionOn: Boolean,
    modifier: Modifier = Modifier,
) {
    val seen = visionOn && diagnostics.handVisible
    Row(
        modifier = modifier.background(ManitoPalette.Background, RoundedCornerShape(10.dp)).padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.size(8.dp).background(if (seen) ManitoTurquoise else ManitoPalette.Outline, CircleShape))
        Text(
            stringResource(
                when {
                    !seen -> R.string.practice_no_hand
                    diagnostics.handedness == Handedness.LEFT -> R.string.practice_left_hand
                    else -> R.string.practice_right_hand
                },
            ),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

/** El anillo que se llena mientras se sostiene la pose, con el icono de la acción en el centro. */
@Composable
private fun ActionRing(
    progress: Float,
    color: Color,
    @DrawableRes icon: Int,
) {
    Box(Modifier.size(76.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 7.dp.toPx()
            val inset = stroke / 2
            val arcSize = androidx.compose.ui.geometry.Size(size.width - stroke, size.height - stroke)
            drawArc(ManitoPalette.Line, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
            drawArc(color, -90f, 360f * progress, false, Offset(inset, inset), arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
        }
        Icon(painterResource(icon), contentDescription = null, tint = color, modifier = Modifier.size(28.dp))
    }
}

/** "Lo que ve Manito": las tres poses más vistas en el último segundo, con su barra y su porcentaje. */
@Composable
private fun SeenCard(
    practice: PracticeView,
    log: List<LogEntry>,
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = ManitoPalette.Card,
        border = BorderStroke(1.dp, ManitoPalette.Line),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    stringResource(R.string.practice_seen_title).uppercase(),
                    style = MaterialTheme.typography.labelMedium,
                    letterSpacing = 0.08.em,
                    color = ManitoPalette.TextMuted,
                    modifier = Modifier.weight(1f),
                )
                Text(stringResource(R.string.practice_live), style = MaterialTheme.typography.labelSmall, color = ManitoPalette.TextMuted)
            }
            if (practice.candidates.isEmpty()) {
                Text(stringResource(R.string.practice_seen_empty), style = MaterialTheme.typography.bodySmall, color = ManitoPalette.TextMuted)
            }
            practice.candidates.forEachIndexed { index, candidate ->
                val top = index == 0 || practice.doubt && index == 1
                val color = if (practice.doubt) ManitoAmber else ManitoTurquoise
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        stringResource(postureName(candidate.posture)),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (top) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (top) ManitoPalette.Text else ManitoPalette.TextMuted,
                        maxLines = 1,
                        modifier = Modifier.width(112.dp),
                    )
                    Box(Modifier.weight(1f).height(8.dp).background(ManitoPalette.Line, RoundedCornerShape(4.dp))) {
                        Box(
                            Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(candidate.share.coerceIn(0.02f, 1f))
                                .background(if (top) color else ManitoPalette.Outline, RoundedCornerShape(4.dp)),
                        )
                    }
                    Text(
                        stringResource(R.string.practice_percent, (candidate.share * 100).toInt()),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (top) ManitoPalette.Text else ManitoPalette.TextMuted,
                        textAlign = TextAlign.End,
                        modifier = Modifier.width(44.dp),
                    )
                }
            }
            if (practice.doubt) {
                Row(
                    modifier = Modifier.fillMaxWidth().background(ManitoPalette.AmberTile, RoundedCornerShape(14.dp)).padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(painterResource(R.drawable.ic_warning), contentDescription = null, tint = ManitoAmber, modifier = Modifier.size(18.dp))
                    Text(
                        stringResource(if (practice.fistOrThumb) R.string.practice_doubt_fist else R.string.practice_doubt),
                        style = MaterialTheme.typography.bodySmall,
                        color = AMBER_TEXT,
                    )
                }
            }
            log.firstOrNull()?.let {
                Text(
                    stringResource(R.string.practice_last_line, it.text),
                    style = MaterialTheme.typography.bodySmall,
                    color = ManitoPalette.TextMuted,
                )
            }
        }
    }
}

/** La zona de prueba: clic con contador, un texto que se desplaza y el zoom en porcentaje. */
@Composable
private fun TestZone(
    diagnostics: EngineDiagnostics,
    onTapArea: (ScreenArea?) -> Unit,
    onTextArea: (ScreenArea?) -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        TapTestBox(onTapArea, Modifier.weight(1f))
        ScrollTestBox(onTextArea, Modifier.weight(1f))
        ZoomTestBox(diagnostics, Modifier.weight(1f))
    }
}

/** El clic del cursor en práctica solo toca este cuadro, y cuenta los clics (RF-7). */
@Composable
private fun TapTestBox(
    onTapArea: (ScreenArea?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    var clicks by rememberSaveable { mutableIntStateOf(0) }
    DisposableEffect(Unit) { onDispose { onTapArea(null) } }
    Surface(
        onClick = { clicks++ },
        shape = RoundedCornerShape(20.dp),
        color = ManitoPalette.TurquoiseDeep,
        border = BorderStroke(1.dp, ManitoPalette.TurquoiseLine),
        modifier =
            modifier.height(ZONE_HEIGHT).onGloballyPositioned { coordinates ->
                onTapArea(screenArea(view, coordinates.boundsInWindow()))
            },
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Text(stringResource(R.string.practice_tap_here), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = ManitoPalette.TurquoiseSoft)
            Text("$clicks", style = MaterialTheme.typography.headlineSmall, color = ManitoTurquoise)
            Text(stringResource(R.string.practice_clicks), style = MaterialTheme.typography.labelSmall, color = ManitoPalette.TurquoiseSoft)
        }
    }
}

/** Un texto corto que se desplaza con el deslizamiento real del servicio de accesibilidad, el mismo que llega a Chrome. */
@Composable
private fun ScrollTestBox(
    onTextArea: (ScreenArea?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    DisposableEffect(Unit) { onDispose { onTextArea(null) } }
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = ManitoPalette.Card,
        border = BorderStroke(1.dp, ManitoPalette.Line),
        modifier =
            modifier.height(ZONE_HEIGHT).onGloballyPositioned { coordinates ->
                onTextArea(screenArea(view, coordinates.boundsInWindow()))
            },
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(R.string.practice_scroll), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = ManitoPalette.TextSoft)
            repeat(SCROLL_LINES) { i ->
                Text(
                    stringResource(R.string.practice_scroll_line, i + 1),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (i % 5 == 4) ManitoTurquoise else ManitoPalette.TextMuted,
                )
            }
        }
    }
}

/** El zoom no sale de la pantalla en práctica: aquí sube o baja un porcentaje con cada paso. */
@Composable
private fun ZoomTestBox(
    diagnostics: EngineDiagnostics,
    modifier: Modifier = Modifier,
) {
    var zoom by rememberSaveable { mutableFloatStateOf(1f) }
    var lastSeen by rememberSaveable { mutableStateOf(0L) }
    val outcome = diagnostics.lastOutcome
    LaunchedEffect(outcome) {
        val event = (outcome as? GestureOutcome.Accepted)?.event as? GestureEvent.Zoom ?: return@LaunchedEffect
        if (outcome.timestampMs == lastSeen) return@LaunchedEffect
        lastSeen = outcome.timestampMs
        zoom = (if (event.direction == ZoomDirection.IN) zoom * ZOOM_STEP else zoom / ZOOM_STEP).coerceIn(0.25f, 8f)
    }
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = ManitoPalette.Card,
        border = BorderStroke(1.dp, ManitoPalette.Line),
        modifier = modifier.height(ZONE_HEIGHT),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Text(stringResource(R.string.practice_zoom), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = ManitoPalette.TextSoft)
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                val side = (30 * zoom.coerceIn(0.5f, 1.4f)).dp
                Box(Modifier.size(side).border(2.dp, ManitoTurquoise, RoundedCornerShape(8.dp)))
                Text(
                    stringResource(R.string.practice_percent, (zoom * 100).toInt()),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

/** "Probados": las 11 poses. Se marcan solas cuando el gesto sale bien, y también se pueden marcar a mano. */
@Composable
private fun TriedRow(tried: Set<PracticePose>) {
    var manual by rememberSaveable { mutableStateOf(setOf<String>()) }
    val done = PracticePose.entries.filter { it in tried || it.name in manual }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            SectionTitle(stringResource(R.string.practice_tried), Modifier.weight(1f))
            Text(
                stringResource(R.string.gestures_count, done.size, PracticePose.entries.size),
                style = MaterialTheme.typography.labelMedium,
                color = ManitoTurquoise,
            )
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PracticePose.entries.forEach { pose ->
                val checked = pose in done
                Surface(
                    onClick = { manual = if (pose.name in manual) manual - pose.name else manual + pose.name },
                    shape = RoundedCornerShape(18.dp),
                    color = if (checked) ManitoPalette.TurquoiseTile else Color.Transparent,
                    border = if (checked) null else BorderStroke(1.dp, ManitoPalette.Outline),
                ) {
                    Row(
                        modifier = Modifier.height(36.dp).padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (checked) {
                            Icon(painterResource(R.drawable.ic_perm_check), contentDescription = null, tint = ManitoTurquoise, modifier = Modifier.size(14.dp))
                        }
                        Text(
                            stringResource(poseName(pose)),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = if (checked) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (checked) ManitoTurquoise else ManitoPalette.TextSoft,
                        )
                    }
                }
            }
        }
    }
}

/** Dibuja los 21 puntos de cada mano con sus huesos, en la vista del usuario (como un espejo). */
@Composable
internal fun HandView(
    frame: HandFrame?,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val hands = frame?.hands.orEmpty()
    Canvas(modifier = modifier.padding(top = 28.dp, bottom = 8.dp, start = 8.dp)) {
        // Todas las manos que ve MediaPipe (dos con el zoom activo), para comprobar los gestos de dos manos.
        hands.forEach { hand ->
            val points = hand.landmarks.map { Offset(it.x * size.width, it.y * size.height) }
            HAND_BONES.forEach { (a, b) -> drawLine(color, points[a], points[b], strokeWidth = 2.5.dp.toPx(), cap = StrokeCap.Round) }
            points.forEach { drawCircle(ManitoPalette.Text, radius = 3.dp.toPx(), center = it) }
        }
    }
}

@Composable
private fun actionNote(
    practice: PracticeView,
    diagnostics: EngineDiagnostics,
    visionOn: Boolean,
): String =
    when {
        !visionOn -> stringResource(R.string.practice_note_off)
        !practice.handVisible -> stringResource(R.string.practice_note_no_hand)
        practice.doubt -> stringResource(R.string.practice_note_unsure)
        practice.action == PracticeAction.NONE -> stringResource(R.string.practice_note_none)
        practice.action != PracticeAction.ARM && diagnostics.gate == ActivationGate.State.DISARMED ->
            stringResource(R.string.practice_note_disarmed)
        practice.progress >= 1f -> stringResource(R.string.practice_note_done)
        else -> stringResource(R.string.practice_note_hold)
    }

@DrawableRes
private fun actionIcon(action: PracticeAction): Int =
    when (action) {
        PracticeAction.ARM -> R.drawable.ic_nav_gestures
        PracticeAction.SCROLL_UP -> R.drawable.ic_sphere_arrow_up
        PracticeAction.SCROLL_DOWN -> R.drawable.ic_sphere_arrow_down
        PracticeAction.CURSOR -> R.drawable.ic_sphere_tap
        PracticeAction.SCREENSHOT -> R.drawable.ic_sphere_camera
        PracticeAction.PAUSE -> R.drawable.ic_sphere_pause
        PracticeAction.HOME -> R.drawable.ic_sphere_home
        PracticeAction.BACK -> R.drawable.ic_sphere_back
        PracticeAction.VOLUME -> R.drawable.ic_sphere_volume_up
        PracticeAction.NONE -> R.drawable.ic_help
    }

@StringRes
private fun actionName(action: PracticeAction): Int =
    when (action) {
        PracticeAction.ARM -> R.string.practice_action_arm
        PracticeAction.SCROLL_UP -> R.string.badge_scroll_up
        PracticeAction.SCROLL_DOWN -> R.string.badge_scroll_down
        PracticeAction.CURSOR -> R.string.practice_action_cursor
        PracticeAction.SCREENSHOT -> R.string.practice_action_screenshot
        PracticeAction.PAUSE -> R.string.practice_action_pause
        PracticeAction.HOME -> R.string.badge_home
        PracticeAction.BACK -> R.string.badge_back
        PracticeAction.VOLUME -> R.string.practice_action_volume
        PracticeAction.NONE -> R.string.practice_no_action
    }

@StringRes
internal fun postureName(posture: Posture): Int =
    when (posture) {
        Posture.OPEN_PALM -> R.string.posture_open
        Posture.CLOSED_FIST -> R.string.posture_fist
        Posture.POINTING_UP -> R.string.posture_pointing
        Posture.VICTORY -> R.string.posture_victory
        Posture.I_LOVE_YOU -> R.string.pose_i_love_you
        Posture.OK -> R.string.posture_ok
        Posture.THREE_FINGERS -> R.string.pose_three
        Posture.THUMB_UP -> R.string.pose_thumb_up
        Posture.THUMB_DOWN -> R.string.pose_thumb_down
        Posture.UNSURE -> R.string.pose_unsure
        Posture.UNKNOWN -> R.string.posture_other
    }

@StringRes
internal fun poseName(pose: PracticePose): Int =
    when (pose) {
        PracticePose.OPEN_HAND -> R.string.posture_open
        PracticePose.POINTING -> R.string.posture_pointing
        PracticePose.VICTORY -> R.string.posture_victory
        PracticePose.I_LOVE_YOU -> R.string.pose_i_love_you
        PracticePose.TRIGGER -> R.string.pose_trigger
        PracticePose.OK -> R.string.posture_ok
        PracticePose.FIST -> R.string.posture_fist
        PracticePose.THUMB_UP -> R.string.pose_thumb_up
        PracticePose.THUMB_DOWN -> R.string.pose_thumb_down
        PracticePose.THREE -> R.string.pose_three
        PracticePose.TWO_INDEX -> R.string.pose_two_index
    }

private fun screenArea(
    view: android.view.View,
    bounds: androidx.compose.ui.geometry.Rect,
): ScreenArea {
    val origin = IntArray(2).also { view.rootView.getLocationOnScreen(it) }
    return ScreenArea(
        left = bounds.left + origin[0],
        top = bounds.top + origin[1],
        right = bounds.right + origin[0],
        bottom = bounds.bottom + origin[1],
    )
}

private val ZONE_HEIGHT = 92.dp
private const val SCROLL_LINES = 40
private const val ZOOM_STEP = 1.25f
private val AMBER_TEXT = Color(0xFFFFD9B0)

private val HAND_BONES =
    listOf(
        0 to 1, 1 to 2, 2 to 3, 3 to 4,
        0 to 5, 5 to 6, 6 to 7, 7 to 8,
        5 to 9, 9 to 10, 10 to 11, 11 to 12,
        9 to 13, 13 to 14, 14 to 15, 15 to 16,
        13 to 17, 0 to 17, 17 to 18, 18 to 19, 19 to 20,
    )
