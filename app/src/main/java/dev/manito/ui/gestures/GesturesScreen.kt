package dev.manito.ui.gestures

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.manito.R
import dev.manito.core.GestureCatalog
import dev.manito.core.GestureCategory
import dev.manito.core.ManitoSettings
import dev.manito.gestures.GestureId
import dev.manito.ui.theme.ManitoTurquoise

/**
 * Pantalla Gestos (RF-9, diseño "Gestos"): cada gesto con su pose, lo que hace y un interruptor. Arriba, la pose de
 * activación lleva a Ajustes, y "Probar" abre la pantalla de práctica, que reconoce sin ejecutar acciones fuera de ella.
 */
@Composable
fun GesturesScreen(
    settings: ManitoSettings,
    onToggle: (GestureId) -> Unit,
    onPractice: () -> Unit,
    onSettings: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var filter by rememberSaveable { mutableStateOf<GestureCategory?>(null) }
    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = onBack) { Text(stringResource(R.string.practice_back)) }
                Text(
                    stringResource(R.string.gestures_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    stringResource(R.string.gestures_active, GestureCatalog.activeCount(settings), GestureCatalog.entries.size),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = filter == null,
                    onClick = { filter = null },
                    label = { Text(stringResource(R.string.gestures_all)) },
                )
                GestureCategory.entries.forEach { category ->
                    FilterChip(
                        selected = filter == category,
                        onClick = { filter = category },
                        label = { Text(stringResource(categoryName(category))) },
                    )
                }
            }
            ActivationCard(settings, onSettings)
            GestureCatalog.filter(filter).forEach { entry ->
                GestureRow(entry.id, enabled = entry.id !in settings.disabled, onToggle = { onToggle(entry.id) })
            }
            OutlinedButton(onClick = onPractice, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.gestures_practice))
            }
            Text(
                stringResource(R.string.gestures_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ActivationCard(
    settings: ManitoSettings,
    onSettings: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth().clickable(onClick = onSettings)) {
        Row(
            modifier = Modifier.padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.size(44.dp).background(ManitoTurquoise, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painterResource(R.drawable.ic_sphere_hand),
                    contentDescription = null,
                    tint = Color(0xFF0B1F1C),
                    modifier = Modifier.size(24.dp),
                )
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(stringResource(R.string.gestures_activation_title), style = MaterialTheme.typography.titleSmall)
                val seconds = settings.armedSeconds
                Text(
                    if (seconds == null) {
                        stringResource(R.string.gestures_activation_always)
                    } else {
                        stringResource(R.string.gestures_activation_text, seconds)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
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
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.size(44.dp).background(Color(0xFF16332F), RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(painterResource(icon), contentDescription = null, tint = ManitoTurquoise, modifier = Modifier.size(22.dp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(stringResource(pose), style = MaterialTheme.typography.titleSmall)
                Text(
                    stringResource(action),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = enabled, onCheckedChange = { onToggle() })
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
