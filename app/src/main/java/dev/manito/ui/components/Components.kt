package dev.manito.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.manito.R
import dev.manito.ui.theme.ManitoPalette
import dev.manito.ui.theme.ManitoTurquoise

/**
 * Encabezado de una pantalla: título grande en Space Grotesk, una línea opcional debajo, algo a la derecha y la flecha
 * para volver solo en las pantallas que no están en la barra (Ayuda).
 */
@Composable
fun ManitoHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(top = 8.dp),
        verticalAlignment = if (subtitle != null) Alignment.Bottom else Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (onBack != null) {
            IconButton(onClick = onBack, modifier = Modifier.offset(x = (-10).dp)) {
                Icon(painterResource(R.drawable.ic_back), contentDescription = stringResource(R.string.practice_back))
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                title,
                style = if (onBack != null) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground,
            )
            subtitle?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = ManitoPalette.TextMuted) }
        }
        trailing()
    }
}

/** Botón principal del diseño: ancho, alto y turquesa; [outlined] para la acción contraria (apagar). */
@Composable
fun BigButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    outlined: Boolean = false,
    enabled: Boolean = true,
) {
    val shape = RoundedCornerShape(16.dp)
    if (outlined) {
        OutlinedButton(
            onClick = onClick,
            enabled = enabled,
            shape = shape,
            border = BorderStroke(1.dp, ManitoTurquoise),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = ManitoTurquoise),
            modifier = modifier.fillMaxWidth().height(52.dp),
        ) { Text(text, style = MaterialTheme.typography.labelLarge) }
    } else {
        Button(
            onClick = onClick,
            enabled = enabled,
            shape = shape,
            modifier = modifier.fillMaxWidth().height(52.dp),
        ) { Text(text, style = MaterialTheme.typography.labelLarge) }
    }
}

/** Tarjeta del diseño: gris #1A1D24 y muy redondeada; [highlighted] la pinta turquesa oscuro con borde. */
@Composable
fun ManitoCard(
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    corner: Dp = 20.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(corner)
    Surface(
        shape = shape,
        color = if (highlighted) ManitoPalette.TurquoiseDeep else ManitoPalette.Card,
        border = if (highlighted) BorderStroke(1.dp, ManitoPalette.TurquoiseLine) else null,
        modifier = modifier.then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
    }
}

/** Icono dentro de un círculo o un cuadrado redondeado, como en las filas del diseño. */
@Composable
fun IconBadge(
    @DrawableRes icon: Int,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    background: Color = ManitoPalette.TurquoiseTile,
    tint: Color = ManitoTurquoise,
    round: Boolean = false,
) {
    Box(
        modifier = modifier.size(size).background(background, if (round) CircleShape else RoundedCornerShape(14.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(icon), contentDescription = null, tint = tint, modifier = Modifier.size(size * 0.5f))
    }
}

/** Título de sección en mayúsculas pequeñas, como "VISIÓN Y BATERÍA" en Ajustes. */
@Composable
fun SectionTitle(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(top = 6.dp, start = 4.dp),
    )
}

/**
 * Selector de opciones del diseño (Ajustes): una franja oscura con la opción elegida en turquesa. Cada opción ocupa
 * lo mismo.
 */
@Composable
fun <T> SegmentedChoice(
    options: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    onPick: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .background(ManitoPalette.Background, RoundedCornerShape(12.dp))
                .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        options.forEach { option ->
            val chosen = option == selected
            Box(
                modifier =
                    Modifier
                        .weight(1f)
                        .height(40.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (chosen) ManitoTurquoise else Color.Transparent)
                        .selectable(selected = chosen, role = Role.RadioButton, onClick = { onPick(option) }),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label(option),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (chosen) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (chosen) ManitoPalette.OnTurquoise else ManitoPalette.TextSoft,
                    maxLines = 1,
                )
            }
        }
    }
}

/** Chip de filtro del diseño (Gestos): relleno turquesa si está elegido, borde fino si no. */
@Composable
fun FilterPill(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier =
            modifier
                .height(36.dp)
                .clip(shape)
                .then(
                    if (selected) {
                        Modifier.background(ManitoTurquoise)
                    } else {
                        Modifier.border(1.dp, ManitoPalette.Outline, shape)
                    },
                ).selectable(selected = selected, role = Role.Tab, onClick = onClick)
                .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) ManitoPalette.OnTurquoise else ManitoPalette.TextSoft,
        )
    }
}

/** Etiqueta pequeña con fondo, como "Scroll arriba" bajo cada pose o "7 de 7" en Gestos. */
@Composable
fun Tag(
    text: String,
    modifier: Modifier = Modifier,
    active: Boolean = true,
) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.SemiBold,
        color = if (active) ManitoTurquoise else ManitoPalette.TextMuted,
        modifier =
            modifier
                .background(if (active) ManitoPalette.TurquoiseTile else ManitoPalette.Line, RoundedCornerShape(8.dp))
                .padding(horizontal = 8.dp, vertical = 3.dp),
    )
}
