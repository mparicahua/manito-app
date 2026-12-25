package dev.manito.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** Acento turquesa de Manito (design.md §10). */
val ManitoTurquoise = Color(0xFF3DD9C1)

/** Ámbar para el estado de pausa (design.md §10). */
val ManitoAmber = Color(0xFFFFB547)

private val ManitoColors =
    darkColorScheme(
        primary = ManitoTurquoise,
        onPrimary = Color(0xFF00201B),
        secondary = ManitoTurquoise,
        tertiary = ManitoAmber,
        background = Color(0xFF0E1116),
        onBackground = Color(0xFFE6E9EF),
        surface = Color(0xFF161A21),
        onSurface = Color(0xFFE6E9EF),
        surfaceVariant = Color(0xFF1F242D),
        onSurfaceVariant = Color(0xFFA9B1BE),
    )

/** Tema oscuro de Manito; la app siempre usa el esquema oscuro. */
@Composable
fun ManitoTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = ManitoColors, content = content)
}
