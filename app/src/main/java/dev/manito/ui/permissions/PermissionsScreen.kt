package dev.manito.ui.permissions

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.manito.R
import dev.manito.core.ConsentDecision
import dev.manito.core.PermissionFlow
import dev.manito.core.PermissionStatus
import dev.manito.core.PermissionStep
import dev.manito.ui.theme.ManitoTurquoise

/** Lo que la pantalla de permisos necesita saber. */
data class PermissionsUi(
    val steps: List<PermissionStep>,
    /** El paso que se muestra; `null` = recorrido terminado. */
    val current: PermissionStep?,
    val status: PermissionStatus,
    val decision: ConsentDecision,
    /** El usuario negó la cámara y Android ya no muestra el diálogo: hay que ir a Ajustes. */
    val cameraBlocked: Boolean,
    /** Android 13+ e instalada desde un archivo: puede pedir "Permitir ajustes restringidos". */
    val mayBeRestricted: Boolean,
)

/** Acciones de la pantalla de permisos. */
data class PermissionsActions(
    val onAllowCamera: () -> Unit,
    val onOpenAppSettings: () -> Unit,
    val onAllowNotifications: () -> Unit,
    val onSkipNotifications: () -> Unit,
    val onAcceptAccessibility: () -> Unit,
    val onDeclineAccessibility: () -> Unit,
    val onPractice: () -> Unit,
    val onHome: () -> Unit,
)

/**
 * Recorrido de permisos (RF-1, RF-14, T4.2–T4.4), con el diseño "Permisos" de Manito: un paso por pantalla, del más
 * común al más delicado, cada uno con su motivo antes del diálogo de Android. La Accesibilidad tiene su propia pantalla
 * de consentimiento, con "Acepto, ir a Ajustes" y "Ahora no"; sin aceptar no se abren los Ajustes.
 */
@Composable
fun PermissionsScreen(
    ui: PermissionsUi,
    actions: PermissionsActions,
    modifier: Modifier = Modifier,
) {
    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Header(ui, actions.onHome)
            Column(
                modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).widthIn(max = 640.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                when (ui.current) {
                    PermissionStep.CAMERA -> CameraStep(ui)
                    PermissionStep.NOTIFICATIONS -> NotificationsStep()
                    PermissionStep.ACCESSIBILITY -> AccessibilityConsent(ui.mayBeRestricted)
                    null -> DoneStep(ui)
                }
                StepList(ui)
            }
            Buttons(ui, actions)
        }
    }
}

@Composable
private fun Header(
    ui: PermissionsUi,
    onClose: () -> Unit,
) {
    val label =
        ui.current?.let { stringResource(R.string.perm_step_label, PermissionFlow.position(ui.steps, it), ui.steps.size) }
            ?: stringResource(R.string.perm_complete)
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        TextButton(onClick = onClose) { Text(stringResource(R.string.perm_close)) }
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
    }
    val progress = ui.current?.let { PermissionFlow.position(ui.steps, it).toFloat() / ui.steps.size } ?: 1f
    LinearProgressIndicator(
        progress = { progress },
        modifier = Modifier.fillMaxWidth().height(6.dp),
        color = ManitoTurquoise,
        trackColor = MaterialTheme.colorScheme.surfaceVariant,
    )
}

@Composable
private fun StepIcon(
    @DrawableRes icon: Int,
    done: Boolean = false,
) {
    Box(
        modifier =
            Modifier
                .size(72.dp)
                .background(if (done) ManitoTurquoise else Color(0xFF16332F), if (done) CircleShape else RoundedCornerShape(22.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painterResource(icon),
            contentDescription = null,
            tint = if (done) Color(0xFF0B1F1C) else ManitoTurquoise,
            modifier = Modifier.size(34.dp),
        )
    }
}

@Composable
private fun Title(@StringRes text: Int) {
    Text(stringResource(text), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
}

@Composable
private fun Body(@StringRes text: Int) {
    Text(stringResource(text), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
}

@Composable
private fun Note(text: String) {
    Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(16.dp)) {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
        )
    }
}

@Composable
private fun CameraStep(ui: PermissionsUi) {
    StepIcon(R.drawable.ic_sphere_camera)
    Title(R.string.perm_camera_title)
    Body(R.string.perm_camera_why)
    Note(stringResource(R.string.perm_camera_how))
    if (ui.cameraBlocked) Note(stringResource(R.string.perm_camera_blocked))
}

@Composable
private fun NotificationsStep() {
    StepIcon(R.drawable.ic_perm_bell)
    Title(R.string.perm_notifications_title)
    Body(R.string.perm_notifications_why)
}

/** Pantalla de consentimiento de Accesibilidad (RF-14): dedicada solo a este permiso. */
@Composable
private fun AccessibilityConsent(mayBeRestricted: Boolean) {
    StepIcon(R.drawable.ic_perm_accessibility)
    Title(R.string.perm_accessibility_title)
    Section(R.string.perm_accessibility_allows_title, R.string.perm_accessibility_allows)
    Section(R.string.perm_accessibility_never_title, R.string.perm_accessibility_never)
    Section(R.string.perm_accessibility_for_title, R.string.perm_accessibility_for)
    Note(stringResource(R.string.perm_accessibility_how))
    if (mayBeRestricted) Note(stringResource(R.string.perm_restricted_hint))
}

@Composable
private fun Section(
    @StringRes title: Int,
    @StringRes text: Int,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(title), style = MaterialTheme.typography.titleMedium, color = ManitoTurquoise)
        Body(text)
    }
}

@Composable
private fun DoneStep(ui: PermissionsUi) {
    StepIcon(R.drawable.ic_perm_check, done = true)
    if (ui.status.accessibility) {
        Title(R.string.perm_done_title)
        Body(R.string.perm_done_text)
    } else {
        Title(R.string.perm_done_partial_title)
        Body(R.string.perm_done_partial_text)
    }
}

/** La lista de pasos con su estado: Listo, Pendiente o No aceptada. */
@Composable
private fun StepList(ui: PermissionsUi) {
    Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
            ui.steps.forEach { step ->
                val (name, done) =
                    when (step) {
                        PermissionStep.CAMERA -> R.string.perm_camera_short to ui.status.camera
                        PermissionStep.NOTIFICATIONS -> R.string.perm_notifications_short to ui.status.notifications
                        PermissionStep.ACCESSIBILITY -> R.string.perm_accessibility_short to ui.status.accessibility
                    }
                val declined = step == PermissionStep.ACCESSIBILITY && !done && ui.decision == ConsentDecision.DECLINED
                Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(name), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    Text(
                        stringResource(
                            when {
                                done -> R.string.perm_state_done
                                declined -> R.string.perm_state_declined
                                else -> R.string.perm_state_pending
                            },
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        color = if (done) ManitoTurquoise else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun Buttons(
    ui: PermissionsUi,
    actions: PermissionsActions,
) {
    Column(Modifier.fillMaxWidth().widthIn(max = 640.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        when (ui.current) {
            PermissionStep.CAMERA -> {
                if (ui.cameraBlocked) {
                    Primary(R.string.perm_open_app_settings, actions.onOpenAppSettings)
                } else {
                    Primary(R.string.perm_camera_cta, actions.onAllowCamera)
                }
            }

            PermissionStep.NOTIFICATIONS -> {
                Primary(R.string.perm_notifications_cta, actions.onAllowNotifications)
                Secondary(R.string.perm_not_now, actions.onSkipNotifications)
            }

            PermissionStep.ACCESSIBILITY -> {
                Primary(R.string.perm_accessibility_accept, actions.onAcceptAccessibility)
                Secondary(R.string.perm_not_now, actions.onDeclineAccessibility)
                Text(
                    stringResource(R.string.perm_opens_settings),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )
            }

            null -> {
                Primary(R.string.perm_try_gestures, actions.onPractice)
                Secondary(R.string.perm_go_home, actions.onHome)
            }
        }
    }
}

@Composable
private fun Primary(
    @StringRes text: Int,
    onClick: () -> Unit,
) {
    Button(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(containerColor = ManitoTurquoise, contentColor = Color(0xFF0B1F1C)),
    ) { Text(stringResource(text), style = MaterialTheme.typography.titleMedium) }
}

@Composable
private fun Secondary(
    @StringRes text: Int,
    onClick: () -> Unit,
) {
    TextButton(onClick = onClick, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
        Text(stringResource(text), style = MaterialTheme.typography.titleMedium)
    }
}
