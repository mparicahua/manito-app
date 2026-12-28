package dev.manito.ui.help

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.manito.R
import dev.manito.ui.components.BigButton
import dev.manito.ui.components.ManitoHeader
import dev.manito.ui.theme.ManitoPalette
import dev.manito.ui.theme.ManitoTurquoise

/** Una pregunta frecuente y su respuesta. */
private data class Faq(
    @param:StringRes val question: Int,
    @param:StringRes val answer: Int,
)

private val FAQS =
    listOf(
        Faq(R.string.help_q_camera, R.string.help_a_camera),
        Faq(R.string.help_q_hand, R.string.help_a_hand),
        Faq(R.string.help_q_accidental, R.string.help_a_accidental),
        Faq(R.string.help_q_accessibility, R.string.help_a_accessibility),
        Faq(R.string.help_q_battery, R.string.help_a_battery),
    )

/**
 * Pantalla Ayuda (diseño "Ayuda"): preguntas frecuentes que se abren de una en una, y abajo los botones para
 * practicar los gestos o volver a ver la bienvenida (el recorrido de permisos).
 */
@Composable
fun HelpScreen(
    onBack: () -> Unit,
    onPractice: () -> Unit,
    onWelcome: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var open by rememberSaveable { mutableIntStateOf(0) }
    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), contentAlignment = Alignment.TopCenter) {
            Column(
                modifier = Modifier.widthIn(max = 640.dp).padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                ManitoHeader(stringResource(R.string.help_title), onBack = onBack)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FAQS.forEachIndexed { index, faq ->
                        FaqItem(faq, expanded = index == open, onToggle = { open = if (index == open) -1 else index })
                    }
                }
                BigButton(stringResource(R.string.help_practice), onPractice)
                OutlinedButton(
                    onClick = onWelcome,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, ManitoPalette.Outline),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) {
                    Text(stringResource(R.string.help_welcome), style = MaterialTheme.typography.labelLarge, color = ManitoPalette.Text)
                }
            }
        }
    }
}

@Composable
private fun FaqItem(
    faq: Faq,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    Surface(shape = RoundedCornerShape(16.dp), color = ManitoPalette.Card, modifier = Modifier.fillMaxWidth()) {
        Column {
            Surface(onClick = onToggle, color = ManitoPalette.Card) {
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 54.dp)
                            .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        stringResource(faq.question),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f).padding(vertical = 12.dp),
                    )
                    Icon(
                        painterResource(if (expanded) R.drawable.ic_minus else R.drawable.ic_plus),
                        contentDescription = null,
                        tint = if (expanded) ManitoTurquoise else ManitoPalette.TextMuted,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            AnimatedVisibility(visible = expanded) {
                Text(
                    stringResource(faq.answer),
                    style = MaterialTheme.typography.bodyMedium,
                    color = ManitoPalette.TextSoft,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                )
            }
        }
    }
}
