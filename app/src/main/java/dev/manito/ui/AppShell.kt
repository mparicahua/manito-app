package dev.manito.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.manito.R
import dev.manito.ui.theme.ManitoPalette
import dev.manito.ui.theme.ManitoTurquoise

/** Las pantallas de la app. Las que tienen [inNav] van en la barra de navegación; Ayuda se abre desde Inicio. */
enum class Page(
    @param:StringRes val label: Int,
    @param:DrawableRes val icon: Int,
    val inNav: Boolean = true,
) {
    HOME(R.string.nav_home, R.drawable.ic_nav_home),
    GESTURES(R.string.nav_gestures, R.drawable.ic_nav_gestures),
    PRACTICE(R.string.nav_practice, R.drawable.ic_nav_practice),
    SETTINGS(R.string.nav_settings, R.drawable.ic_nav_settings),
    HELP(R.string.help_title, R.drawable.ic_help, inNav = false),
    ACTIONS(R.string.actions_title, R.drawable.ic_nav_gestures, inNav = false),
    CALIBRATION(R.string.calibration_title, R.drawable.ic_nav_settings, inNav = false),
    ;

    /** La pestaña que queda marcada: Ayuda cuelga de Inicio, "Qué hace cada gesto" de Gestos y la calibración de Ajustes. */
    val tab: Page
        get() =
            when {
                inNav -> this
                this == ACTIONS -> GESTURES
                this == CALIBRATION -> SETTINGS
                else -> HOME
            }

    companion object {
        val tabs: List<Page> = entries.filter { it.inNav }
    }
}

/**
 * El marco de la app: barra de navegación abajo en el celular y barra lateral en la tablet o pantallas anchas
 * (600 dp o más), con el estilo del diseño: fondo casi negro, línea fina arriba y la pestaña elegida en una píldora
 * turquesa oscuro. El cambio de pantalla es un fundido suave.
 */
@Composable
fun AppShell(
    page: Page,
    onPage: (Page) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (Page) -> Unit,
) {
    val wide = LocalConfiguration.current.screenWidthDp >= WIDE_DP
    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (!wide) {
                NavigationBar(
                    containerColor = ManitoPalette.NavBar,
                    tonalElevation = 0.dp,
                    modifier =
                        Modifier.drawBehind {
                            drawLine(ManitoPalette.Line, Offset(0f, 0f), Offset(size.width, 0f), strokeWidth = density)
                        },
                ) {
                    Page.tabs.forEach { item ->
                        val selected = item == page.tab
                        NavigationBarItem(
                            selected = selected,
                            onClick = { onPage(item) },
                            icon = { Icon(painterResource(item.icon), contentDescription = null) },
                            label = { NavLabel(item, selected) },
                            colors =
                                NavigationBarItemDefaults.colors(
                                    selectedIconColor = ManitoTurquoise,
                                    selectedTextColor = ManitoPalette.Text,
                                    indicatorColor = ManitoPalette.TurquoiseTile,
                                    unselectedIconColor = ManitoPalette.TextMuted,
                                    unselectedTextColor = ManitoPalette.TextMuted,
                                ),
                        )
                    }
                }
            }
        },
    ) { padding ->
        Row(Modifier.fillMaxSize().padding(padding)) {
            if (wide) {
                NavigationRail(
                    containerColor = ManitoPalette.NavBar,
                    header = {
                        // El logo del diseño de tablet: la mano en un círculo turquesa.
                        Box(
                            Modifier.padding(top = 12.dp, bottom = 16.dp).size(48.dp).background(ManitoTurquoise, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                painterResource(R.drawable.ic_nav_gestures),
                                contentDescription = null,
                                tint = ManitoPalette.OnTurquoise,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    },
                    modifier =
                        Modifier.fillMaxHeight().drawBehind {
                            drawLine(
                                ManitoPalette.Line,
                                Offset(size.width, 0f),
                                Offset(size.width, size.height),
                                strokeWidth = density,
                            )
                        },
                ) {
                    Page.tabs.forEach { item ->
                        val selected = item == page.tab
                        NavigationRailItem(
                            selected = selected,
                            onClick = { onPage(item) },
                            icon = { Icon(painterResource(item.icon), contentDescription = null) },
                            label = { NavLabel(item, selected) },
                            colors =
                                NavigationRailItemDefaults.colors(
                                    selectedIconColor = ManitoTurquoise,
                                    selectedTextColor = ManitoPalette.Text,
                                    indicatorColor = ManitoPalette.TurquoiseTile,
                                    unselectedIconColor = ManitoPalette.TextMuted,
                                    unselectedTextColor = ManitoPalette.TextMuted,
                                ),
                        )
                    }
                }
            }
            Box(Modifier.weight(1f)) {
                AnimatedContent(
                    targetState = page,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "pantalla",
                ) { content(it) }
            }
        }
    }
}

@Composable
private fun NavLabel(
    page: Page,
    selected: Boolean,
) {
    Text(
        stringResource(page.label),
        style = MaterialTheme.typography.labelSmall,
        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
    )
}

private const val WIDE_DP = 600
