package dev.manito.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.manito.R

/** Acento turquesa de Manito (design.md §10, diseño "Manito"). */
val ManitoTurquoise = Color(0xFF3DD9C1)

/** Ámbar para el estado de pausa (design.md §10). */
val ManitoAmber = Color(0xFFFFB067)

/** Colores del diseño, para lo que el esquema de Material no cubre. */
object ManitoPalette {
    val Background = Color(0xFF0F1115)
    val Card = Color(0xFF1A1D24)
    val CardRaised = Color(0xFF22262F)
    val Track = Color(0xFF2A2F3A)
    val Line = Color(0xFF262B35)
    val Outline = Color(0xFF3A404C)
    val Text = Color(0xFFF2F4F7)
    val TextSoft = Color(0xFFC9D0DC)
    val TextMuted = Color(0xFF9AA3B2)
    val TurquoiseDeep = Color(0xFF12302C)
    val TurquoiseLine = Color(0xFF2A6B62)
    val TurquoiseSoft = Color(0xFFA9E8DE)
    val TurquoiseTile = Color(0xFF16332F)
    val OnTurquoise = Color(0xFF0B1F1C)
    val NavBar = Color(0xFF14171C)
    val AmberTile = Color(0xFF3A2A16)
    val Ring = Color(0xFF2A2F3A)
    val RingOn = Color(0xFF1F4A44)
}

/** Títulos con Space Grotesk; texto con Inter (las dos con licencia OFL, en assets/licencias). */
val SpaceGrotesk =
    FontFamily(
        Font(R.font.space_grotesk_medium, FontWeight.Medium),
        Font(R.font.space_grotesk_semibold, FontWeight.SemiBold),
        Font(R.font.space_grotesk_bold, FontWeight.Bold),
    )

val Inter =
    FontFamily(
        Font(R.font.inter_regular, FontWeight.Normal),
        Font(R.font.inter_medium, FontWeight.Medium),
        Font(R.font.inter_semibold, FontWeight.SemiBold),
    )

private val ManitoColors =
    darkColorScheme(
        primary = ManitoTurquoise,
        onPrimary = ManitoPalette.OnTurquoise,
        primaryContainer = ManitoPalette.TurquoiseDeep,
        onPrimaryContainer = ManitoPalette.TurquoiseSoft,
        // Chips elegidos y la marca de la barra de navegación: turquesa con texto oscuro, como en el diseño.
        secondary = ManitoTurquoise,
        onSecondary = ManitoPalette.OnTurquoise,
        secondaryContainer = ManitoTurquoise,
        onSecondaryContainer = ManitoPalette.OnTurquoise,
        tertiary = ManitoAmber,
        background = ManitoPalette.Background,
        onBackground = ManitoPalette.Text,
        surface = ManitoPalette.Background,
        onSurface = ManitoPalette.Text,
        surfaceVariant = ManitoPalette.Card,
        onSurfaceVariant = ManitoPalette.TextMuted,
        surfaceContainerLowest = ManitoPalette.Background,
        surfaceContainerLow = ManitoPalette.Card,
        surfaceContainer = ManitoPalette.Card,
        surfaceContainerHigh = ManitoPalette.Card,
        surfaceContainerHighest = ManitoPalette.CardRaised,
        surfaceBright = ManitoPalette.CardRaised,
        surfaceDim = ManitoPalette.Background,
        outline = ManitoPalette.Outline,
        outlineVariant = ManitoPalette.Line,
        error = Color(0xFFFF8A80),
    )

private val ManitoShapes =
    Shapes(
        extraSmall = RoundedCornerShape(10.dp),
        small = RoundedCornerShape(12.dp),
        medium = RoundedCornerShape(18.dp),
        large = RoundedCornerShape(24.dp),
        extraLarge = RoundedCornerShape(28.dp),
    )

private fun grotesk(
    size: Int,
    weight: FontWeight = FontWeight.Bold,
) = TextStyle(fontFamily = SpaceGrotesk, fontWeight = weight, fontSize = size.sp, letterSpacing = (-0.01).em)

private fun inter(
    size: Int,
    weight: FontWeight = FontWeight.Normal,
    line: Int = size + 6,
) = TextStyle(fontFamily = Inter, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp)

private val ManitoTypography =
    Typography(
        displaySmall = grotesk(36),
        headlineLarge = grotesk(30),
        headlineMedium = grotesk(28),
        headlineSmall = grotesk(26),
        titleLarge = inter(20, FontWeight.SemiBold),
        titleMedium = inter(18, FontWeight.SemiBold),
        titleSmall = inter(15, FontWeight.SemiBold),
        bodyLarge = inter(16),
        bodyMedium = inter(14),
        bodySmall = inter(13),
        labelLarge = inter(15, FontWeight.SemiBold),
        labelMedium = inter(13, FontWeight.SemiBold),
        labelSmall = inter(12, FontWeight.Medium),
    )

/** Tema oscuro de Manito; la app siempre usa el esquema oscuro. */
@Composable
fun ManitoTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = ManitoColors, shapes = ManitoShapes, typography = ManitoTypography, content = content)
}
