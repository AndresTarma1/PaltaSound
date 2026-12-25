package example.nucleus.navigation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.hazeBlur
import dev.chrisbanes.haze.blur.materials.HazeMaterials
import example.nucleus.generated.resources.Res
import example.nucleus.generated.resources.*
import example.nucleus.ui.components.glass.LocalContentHaze
import example.nucleus.ui.components.glass.LocalLiquidGlass
import example.nucleus.data.theme.NavigationRailPosition
import example.nucleus.ui.themes.LocalThemeConfig
import org.jetbrains.compose.resources.stringResource

/**
 * Menu flotante alternativo al rail: una sola pildora siempre visible con
 * los destinos como circulos (el diseno del preview del Estudio de diseno),
 * en vez del speed-dial desplegable anterior. Con Liquid Glass la pildora
 * es una lente; sin el, superficie solida translucida con borde y sombra.
 * El tamano de icono y el indicador de seleccion siguen la config del tema.
 */
@Composable
internal fun NavigationFabMenu(
    mainTabs: List<TabInfo>,
    bottomTabs: List<TabInfo>,
    activeConfig: ScreenConfig,
    onTabClick: (ScreenConfig) -> Unit,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = LocalContentHaze.current,
    blurEnabled: Boolean = true,
) {
    val glassEnabled = LocalLiquidGlass.current
    val contentHaze = hazeState ?: LocalContentHaze.current
    val useGlass = glassEnabled && contentHaze != null
    val useBlur = !useGlass && hazeState != null
    val blurStyle = when {
        !useBlur -> null
        blurEnabled -> HazeMaterials.ultraThin(containerColor = MaterialTheme.colorScheme.surfaceContainer)
        else -> NoRailHazeBlurStyle
    }
    val railLayout = LocalThemeConfig.current.layout
    val pillShape = RoundedCornerShape(50)
    // Bloquea los taps en los huecos de la pildora sin consumir (mismo motivo
    // que en el MiniPlayer: un bloqueador cancelaria los taps, ver alli).
    val blockedModifier = modifier.clickable(
        interactionSource = remember { MutableInteractionSource() },
        indication = null,
        onClick = {},
    )
    val horizontal = railLayout.navigationRailPosition == NavigationRailPosition.TOP ||
        railLayout.navigationRailPosition == NavigationRailPosition.BOTTOM
    val items: @Composable () -> Unit = {
        if (horizontal) {
            Row(
                modifier = Modifier.padding(8.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                (mainTabs + bottomTabs).forEach { tab ->
                    FabPillItem(
                        tab = tab,
                        selected = tab.config == activeConfig,
                        showIndicator = railLayout.navigationRailShowIndicator,
                        iconSizeDp = railLayout.navigationRailIconSizeDp,
                        onClick = { onTabClick(tab.config) },
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier.padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                (mainTabs + bottomTabs).forEach { tab ->
                    FabPillItem(
                        tab = tab,
                        selected = tab.config == activeConfig,
                        showIndicator = railLayout.navigationRailShowIndicator,
                        iconSizeDp = railLayout.navigationRailIconSizeDp,
                        onClick = { onTabClick(tab.config) },
                    )
                }
            }
        }
    }
    if (useGlass) {
        GlassRailContainer(
            hazeState = contentHaze,
            shape = pillShape,
            elevation = 8.dp,
            modifier = blockedModifier,
        ) {
            items()
        }
    } else if (useBlur && blurStyle != null) {
        Box(
            modifier = Modifier
                .shadow(8.dp, pillShape, clip = false)
                .clip(pillShape)
                .then(blockedModifier)
                .hazeBlur(
                    input = HazeInput.Sources(hazeState),
                    style = blurStyle,
                )
                .then(
                    if (!blurEnabled) {
                        Modifier.background(MaterialTheme.colorScheme.surfaceContainer, pillShape)
                    } else Modifier
                )
                .border(
                    1.dp,
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                    pillShape,
                ),
        ) {
            items()
        }
    } else {
        Surface(
            modifier = blockedModifier,
            shape = pillShape,
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
            shadowElevation = 8.dp,
        ) {
            items()
        }
    }
}

@Composable
private fun FabPillItem(
    tab: TabInfo,
    selected: Boolean,
    showIndicator: Boolean,
    iconSizeDp: Int,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = Modifier.size(52.dp).clip(CircleShape)
            .background(
                if (selected && showIndicator) scheme.secondaryContainer else Color.Transparent,
            )
            .clickable(onClick = onClick)
            .pointerHoverIcon(PointerIcon.Hand),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = tab.icon,
            contentDescription = navLabel(tab.config),
            tint = if (selected) scheme.primary else scheme.onSurfaceVariant,
            modifier = Modifier.size(iconSizeDp.dp),
        )
    }
}

@Composable
internal fun navLabel(config: ScreenConfig): String = when (config) {
    ScreenConfig.Home -> stringResource(Res.string.nav_home)
    ScreenConfig.Search -> stringResource(Res.string.nav_search)
    ScreenConfig.Library -> stringResource(Res.string.nav_library)
    ScreenConfig.Account -> stringResource(Res.string.nav_account)
    ScreenConfig.Settings -> stringResource(Res.string.nav_settings)
    else -> ""
}
