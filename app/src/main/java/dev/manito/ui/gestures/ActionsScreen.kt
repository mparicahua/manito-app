package dev.manito.ui.gestures

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.manito.R
import dev.manito.core.ActionGesture
import dev.manito.core.ActionMap
import dev.manito.core.QuickAction
import dev.manito.core.ScrollAction
import dev.manito.ui.components.BigButton
import dev.manito.ui.components.ManitoHeader
import dev.manito.ui.theme.ManitoPalette
import dev.manito.ui.theme.ManitoTurquoise

/**
 * "Qué hace cada gesto" (diseño 17): los gestos a los que se les puede cambiar la acción. Al tocar uno se abre una
 * hoja abajo con sus acciones posibles.
 */
@Composable
fun ActionsScreen(
    actions: ActionMap,
    onChange: (ActionMap) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var open by rememberSaveable { mutableStateOf<ActionGesture?>(null) }
    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), contentAlignment = Alignment.TopCenter) {
                Column(
                    modifier = Modifier.widthIn(max = 640.dp).padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    ManitoHeader(stringResource(R.string.actions_title), onBack = onBack)
                    Text(stringResource(R.string.actions_intro), style = MaterialTheme.typography.bodyMedium, color = ManitoPalette.TextMuted)
                    ActionGesture.entries.forEach { gesture ->
                        Surface(
                            onClick = { open = gesture },
                            shape = RoundedCornerShape(16.dp),
                            color = ManitoPalette.Card,
                            border = BorderStroke(1.dp, ManitoPalette.Line),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.heightIn(min = 58.dp).padding(horizontal = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(
                                    stringResource(gestureName(gesture)),
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    stringResource(actionName(actions.of(gesture))),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = ManitoTurquoise,
                                )
                                Icon(painterResource(R.drawable.ic_chevron), contentDescription = null, tint = ManitoPalette.TextMuted)
                            }
                        }
                    }
                    Text(stringResource(R.string.actions_fixed), style = MaterialTheme.typography.bodySmall, color = ManitoPalette.TextMuted)
                    if (!actions.isFactory) {
                        BigButton(stringResource(R.string.actions_reset), onClick = { onChange(ActionMap()) }, outlined = true)
                    }
                }
            }
            open?.let { gesture ->
                BackHandler { open = null }
                ActionSheet(
                    gesture = gesture,
                    selected = actions.of(gesture),
                    onPick = { action ->
                        onChange(actions.with(gesture, action))
                        open = null
                    },
                    onDismiss = { open = null },
                )
            }
        }
    }
}

/** La hoja de abajo con las acciones de un gesto, como en el diseño. */
@Composable
private fun ActionSheet(
    gesture: ActionGesture,
    selected: Any,
    onPick: (Any) -> Unit,
    onDismiss: () -> Unit,
) {
    val scrim = remember { MutableInteractionSource() }
    val sheet = remember { MutableInteractionSource() }
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.55f))
            .clickable(interactionSource = scrim, indication = null, onClick = onDismiss),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Surface(
            shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
            color = ManitoPalette.Card,
            modifier =
                Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth()
                    .clickable(interactionSource = sheet, indication = null, onClick = {}),
        ) {
            Column(
                modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 26.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    Modifier
                        .align(Alignment.CenterHorizontally)
                        .width(40.dp)
                        .height(4.dp)
                        .background(ManitoPalette.Outline, RoundedCornerShape(2.dp)),
                )
                Text(
                    stringResource(gestureName(gesture)),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 6.dp),
                )
                gesture.options.forEach { option ->
                    val chosen = option == selected
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .border(1.dp, if (chosen) ManitoTurquoise else ManitoPalette.Line, RoundedCornerShape(14.dp))
                                .background(if (chosen) ManitoPalette.TurquoiseDeep else ManitoPalette.Background, RoundedCornerShape(14.dp))
                                .selectable(selected = chosen, role = Role.RadioButton, onClick = { onPick(option) })
                                .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            Modifier
                                .size(20.dp)
                                .border(if (chosen) 6.dp else 2.dp, if (chosen) ManitoTurquoise else ManitoPalette.Outline, CircleShape),
                        )
                        Text(
                            stringResource(actionName(option)),
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = if (chosen) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (chosen) ManitoPalette.Text else ManitoPalette.TextSoft,
                        )
                    }
                }
            }
        }
    }
}

@StringRes
fun gestureName(gesture: ActionGesture): Int =
    when (gesture) {
        ActionGesture.THUMB_UP -> R.string.actions_gesture_thumb_up
        ActionGesture.THUMB_DOWN -> R.string.actions_gesture_thumb_down
        ActionGesture.OK -> R.string.actions_gesture_ok
        ActionGesture.POINTING_UP -> R.string.actions_gesture_pointing
        ActionGesture.VICTORY -> R.string.actions_gesture_victory
    }

@StringRes
fun actionName(action: Any): Int =
    when (action) {
        QuickAction.HOME -> R.string.action_home
        QuickAction.BACK -> R.string.action_back
        QuickAction.RECENTS -> R.string.action_recents
        QuickAction.SCREENSHOT -> R.string.action_screenshot
        QuickAction.NOTIFICATIONS -> R.string.action_notifications
        QuickAction.LOCK_SCREEN -> R.string.action_lock
        ScrollAction.PAGE_UP -> R.string.action_page_up
        ScrollAction.PAGE_DOWN -> R.string.action_page_down
        else -> R.string.action_none
    }
