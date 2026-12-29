package dev.manito.ui.gestures

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import dev.manito.R
import dev.manito.core.GestureCatalog
import dev.manito.core.GestureCategory
import dev.manito.core.ManitoSettings
import dev.manito.gestures.GestureId
import dev.manito.ui.components.FilterPill
import dev.manito.ui.components.IconBadge
import dev.manito.ui.components.ManitoHeader
import dev.manito.ui.components.Tag
import dev.manito.ui.theme.ManitoPalette
import dev.manito.ui.theme.ManitoTurquoise

/**
 * Pantalla Gestos (RF-9, diseño "Gestos"): cada gesto con su pose, lo que hace y un interruptor, con filtros por
 * tipo. Arriba, la pose de activación lleva a Ajustes. Al final, Apps recientes, que todavía no tiene pose.
 */
@Composable
fun GesturesScreen(
    settings: ManitoSettings,
    onToggle: (GestureId) -> Unit,
    onSettings: () -> Unit,
    onActions: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var filter by rememberSaveable { mutableStateOf<GestureCategory?>(null) }
    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), contentAlignment = Alignment.TopCenter) {
            Column(
                modifier = Modifier.widthIn(max = 640.dp).padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ManitoHeader(stringResource(R.string.gestures_title), subtitle = stringResource(R.string.gestures_subtitle)) {
                    Tag(stringResource(R.string.gestures_count, GestureCatalog.activeCount(settings), GestureCatalog.entries.size))
                }
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterPill(stringResource(R.string.gestures_all), selected = filter == null, onClick = { filter = null })
                    GestureCategory.entries.forEach { category ->
                        FilterPill(
                            stringResource(categoryName(category)),
                            selected = filter == category,
                            onClick = { filter = category },
                        )
                    }
                }
                ActivationCard(settings, onSettings)
                ActionsCard(changed = !settings.actions.isFactory, onActions = onActions)
                GestureCatalog.filter(filter).forEach { entry ->
                    GestureRow(entry.id, enabled = entry.id !in settings.disabled, onToggle = { onToggle(entry.id) })
                }
                if (filter == null || filter == GestureCategory.SYSTEM) RecentAppsRow()
            }
        }
    }
}

@Composable
private fun ActivationCard(
    settings: ManitoSettings,
    onSettings: () -> Unit,
) {
    Surface(
        onClick = onSettings,
        shape = RoundedCornerShape(22.dp),
        color = ManitoPalette.TurquoiseDeep,
        border = BorderStroke(1.dp, ManitoPalette.TurquoiseLine),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.size(52.dp).border(5.dp, ManitoTurquoise, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painterResource(R.drawable.ic_nav_gestures),
                    contentDescription = null,
                    tint = ManitoTurquoise,
                    modifier = Modifier.size(22.dp),
                )
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    stringResource(R.string.gestures_activation_first).uppercase(),
                    style = MaterialTheme.typography.labelMedium,
                    letterSpacing = 0.08.em,
                    color = ManitoPalette.TurquoiseSoft,
                )
                Text(
                    stringResource(R.string.gestures_activation_title),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                val seconds = settings.armedSeconds
                Text(
                    if (seconds == null) {
                        stringResource(R.string.gestures_activation_always)
                    } else {
                        stringResource(R.string.gestures_activation_text, seconds)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = ManitoPalette.TurquoiseSoft,
                )
            }
            Icon(painterResource(R.drawable.ic_chevron), contentDescription = null, tint = ManitoPalette.TurquoiseSoft)
        }
    }
}

/** Entrada a "Qué hace cada gesto" (diseño 17). */
@Composable
private fun ActionsCard(
    changed: Boolean,
    onActions: () -> Unit,
) {
    Surface(
        onClick = onActions,
        shape = RoundedCornerShape(20.dp),
        color = ManitoPalette.Card,
        border = BorderStroke(1.dp, ManitoPalette.Line),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconBadge(R.drawable.ic_apps, size = 46.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(stringResource(R.string.actions_title), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                Text(
                    stringResource(if (changed) R.string.actions_card_changed else R.string.actions_card_text),
                    style = MaterialTheme.typography.bodySmall,
                    color = ManitoPalette.TextMuted,
                )
            }
            Icon(painterResource(R.drawable.ic_chevron), contentDescription = null, tint = ManitoPalette.TextMuted)
        }
    }
}

@Composable
private fun GestureRow(
    id: GestureId,
    enabled: Boolean,
    onToggle: () -> Unit,
) {
    val (icon, pose, action) = describe(id)
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = ManitoPalette.Card,
        border = BorderStroke(1.dp, ManitoPalette.Line),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, top = 12.dp, bottom = 12.dp, end = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconBadge(icon, size = 46.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(stringResource(pose), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                Tag(stringResource(action), active = enabled)
            }
            Switch(checked = enabled, onCheckedChange = { onToggle() })
        }
    }
}

/** Apps recientes no tiene pose todavía: se muestra en gris y punteado, como en el diseño. */
@Composable
private fun RecentAppsRow() {
    val outline = ManitoPalette.Outline
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .drawBehind {
                    drawRoundRect(
                        color = outline,
                        cornerRadius = CornerRadius(20.dp.toPx()),
                        style = Stroke(width = density, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f * density, 4f * density))),
                    )
                }.padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(R.drawable.ic_apps), contentDescription = null, tint = ManitoPalette.TextMuted)
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                stringResource(R.string.gestures_recents),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = ManitoPalette.TextSoft,
            )
            Text(stringResource(R.string.gestures_recents_text), style = MaterialTheme.typography.bodySmall, color = ManitoPalette.TextMuted)
        }
    }
}

private data class GestureLook(
    @param:DrawableRes val icon: Int,
    @param:StringRes val pose: Int,
    @param:StringRes val action: Int,
)

private fun describe(id: GestureId): GestureLook =
    when (id) {
        GestureId.SCROLL -> GestureLook(R.drawable.ic_sphere_arrow_up, R.string.gesture_scroll_pose, R.string.gesture_scroll_action)
        GestureId.NAVIGATION -> GestureLook(R.drawable.ic_sphere_home, R.string.gesture_nav_pose, R.string.gesture_nav_action)
        GestureId.SCREENSHOT -> GestureLook(R.drawable.ic_sphere_camera, R.string.gesture_ok_pose, R.string.gesture_ok_action)
        GestureId.CURSOR -> GestureLook(R.drawable.ic_sphere_tap, R.string.gesture_cursor_pose, R.string.gesture_cursor_action)
        GestureId.ZOOM -> GestureLook(R.drawable.ic_sphere_zoom_in, R.string.gesture_zoom_pose, R.string.gesture_zoom_action)
        GestureId.VOLUME -> GestureLook(R.drawable.ic_sphere_volume_up, R.string.gesture_volume_pose, R.string.gesture_volume_action)
        GestureId.PAUSE -> GestureLook(R.drawable.ic_sphere_pause, R.string.gesture_pause_pose, R.string.gesture_pause_action)
    }

@StringRes
private fun categoryName(category: GestureCategory): Int =
    when (category) {
        GestureCategory.NAVIGATE -> R.string.category_navigate
        GestureCategory.SYSTEM -> R.string.category_system
        GestureCategory.TOUCH -> R.string.category_touch
        GestureCategory.MEDIA -> R.string.category_media
        GestureCategory.VISION -> R.string.category_vision
    }
