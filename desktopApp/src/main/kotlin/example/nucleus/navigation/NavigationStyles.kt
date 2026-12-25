package example.nucleus.navigation

import example.nucleus.ui.components.common.PButtonIcon
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.draw.clip
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.material3.Surface
import androidx.compose.material.icons.automirrored.rounded.MenuOpen
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Home
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuOpen
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.WideNavigationRail
import androidx.compose.material3.WideNavigationRailDefaults
import androidx.compose.material3.WideNavigationRailItem
import androidx.compose.material3.WideNavigationRailValue
import androidx.compose.material3.rememberWideNavigationRailState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.hazeBlur
import dev.chrisbanes.haze.blur.materials.HazeMaterials
import dev.chrisbanes.haze.glass.hazeGlass
import example.nucleus.ui.components.glass.rememberLiquidGlassStyle
import kotlinx.coroutines.launch
import example.nucleus.generated.resources.Res
import example.nucleus.generated.resources.*
import org.jetbrains.compose.resources.stringResource
import example.nucleus.data.repository.LayoutMode
import example.nucleus.data.theme.NavigationRailPosition
import example.nucleus.data.theme.ThemeLayoutConfig
import example.nucleus.ui.themes.AppShapes
import example.nucleus.ui.themes.LocalChromeSurface
import example.nucleus.ui.themes.LocalIsSolidBackground
import example.nucleus.ui.themes.LocalDimens
import example.nucleus.ui.themes.LocalLayoutMode
import example.nucleus.ui.themes.LocalThemeConfig

/** Estilo sin blur para mantener el nodo Haze montado cuando el rail es sólido. */
internal val NoRailHazeBlurStyle: HazeBlurStyle = HazeBlurStyle {
    blurEnabled(false)
    alpha(0f)
    noiseFactor(0f)
    backgroundColor(Color.Transparent)
    colorEffects(emptyList())
}

/**
 * Contenedor flotante con material Liquid Glass para los rails (BETA).
 *
 * Una sola superficie: el fondo vive DENTRO del estilo Glass, sin Boxes ni
 * bordes extra que se verían como recuadros. Óptica plana (refracción mínima)
 * porque el rail estrecho plegaría la refracción de borde en una banda central.
 */
@Composable
internal fun GlassRailContainer(
    hazeState: HazeState,
    shape: RoundedCornerShape,
    modifier: Modifier = Modifier,
    elevation: Dp = 0.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val style = rememberLiquidGlassStyle(
        shape = shape,
        containerColor = colorScheme.surfaceContainer,
    )
    // Sin clip ni border: GlassStyle.shape ya enmascara la refracción y el
    // clip recortaría la capa expandida del cristal.
    Box(
        modifier = modifier
            .shadow(elevation, shape, clip = false)
            .hazeGlass(
                input = HazeInput.Sources(hazeState),
                style = style,
            ),
        content = content,
    )
}

/**
 * Contenedor del rail cuando no hay blur/cristal que oculte el contenido.
 * En AMOLED el chrome es transparente a propósito (se funde con el negro
 * puro), pero un rail overlay transparente deja leer el contenido que pasa
 * por debajo: ahí se usa el surface más oscuro del esquema (negro puro en
 * BLACK), que se funde con el fondo igualmente.
 */
@Composable
private fun railFallbackContainer(): Color {
    val chrome = LocalChromeSurface.current
    return if (chrome == Color.Transparent) {
        MaterialTheme.colorScheme.surfaceContainerLowest
    } else {
        chrome
    }
}

@Composable
fun NavigationRailDefault(
    activeConfig: ScreenConfig,
    changeQueueVisible: (Boolean) -> Unit,
    rootComponent: RootComponent,
    mainTabs: List<TabInfo>,
    bottomTabs: List<TabInfo>,
    liquidGlass: Boolean = false,
    hazeState: HazeState? = null,
    blurEnabled: Boolean = true,
){
    val square = LocalLayoutMode.current == LayoutMode.SQUARE
    val dimens = LocalDimens.current
    val railLayout = LocalThemeConfig.current.layout
    if (liquidGlass && hazeState != null && !square) {
        // Variante flotante BETA: una sola tarjeta Glass, sin el Surface
        // interno del rail (dos fondos = dos recuadros).
        val railShape = AppShapes.extraLarge
        Box(modifier = Modifier.fillMaxHeight()) {
            GlassRailContainer(
                hazeState = hazeState,
                shape = railShape,
                elevation = 8.dp,
                modifier = Modifier
                    .padding(horizontal = 24.dp, vertical = 32.dp)
                    .fillMaxHeight(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxHeight()
                        .width(railLayout.navigationRailWidthDp.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Spacer(Modifier.height(26.dp))

                    mainTabs.forEach { tab ->
                        NavigationRailItem(
                            selected = activeConfig == tab.config,
                            onClick = {
                                rootComponent.switchTab(tab.config)
                            },
                            icon = { Icon(tab.icon, null, modifier = Modifier.size(railLayout.navigationRailIconSizeDp.dp)) },
                            label = {
                                Text(
                                    when (tab.config) {
                                        ScreenConfig.Home -> stringResource(Res.string.nav_home)
                                        ScreenConfig.Search -> stringResource(Res.string.nav_search)
                                        ScreenConfig.Library -> stringResource(Res.string.nav_library)
                                        else -> ""
                                    }
                                )
                            },
                            modifier = Modifier.pointerHoverIcon(PointerIcon.Hand),
                            alwaysShowLabel = railLayout.navigationRailAlwaysShowLabel,
                            colors = NavigationRailItemDefaults.colors(indicatorColor = if (railLayout.navigationRailShowIndicator) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent),
                        )
                    }

                    Spacer(Modifier.weight(1f))

                    bottomTabs.forEach { tab ->
                        NavigationRailItem(
                            selected = activeConfig == tab.config,
                            onClick = {
                                changeQueueVisible(false)
                                rootComponent.switchTab(tab.config)
                            },
                            icon = { Icon(tab.icon, null, modifier = Modifier.size(railLayout.navigationRailIconSizeDp.dp)) },
                            label = {
                                Text(
                                    when (tab.config) {
                                        ScreenConfig.Account -> stringResource(Res.string.nav_account)
                                        ScreenConfig.Settings -> stringResource(Res.string.nav_settings)
                                        else -> ""
                                    }
                                )
                            },
                            modifier = Modifier.pointerHoverIcon(PointerIcon.Hand),
                            alwaysShowLabel = railLayout.navigationRailAlwaysShowLabel,
                            colors = NavigationRailItemDefaults.colors(indicatorColor = if (railLayout.navigationRailShowIndicator) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent),
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
        return
    }
    val blurState = hazeState?.takeIf { !liquidGlass && !square }
    val blurStyle = if (blurState != null) {
        if (blurEnabled) {
            HazeMaterials.ultraThin(containerColor = MaterialTheme.colorScheme.surfaceContainer)
        } else {
            NoRailHazeBlurStyle
        }
    } else null
    Box(
        modifier = Modifier
            .fillMaxHeight()
            .then(
                if (blurState != null && blurStyle != null) {
                    Modifier.hazeBlur(
                        input = HazeInput.Sources(blurState),
                        style = blurStyle,
                    )
                } else Modifier
            )
    ) {
    NavigationRail(
        modifier = Modifier.width(railLayout.navigationRailWidthDp.dp),
        containerColor = if (blurState != null && blurEnabled) Color.Transparent else railFallbackContainer(),
    ) {

        Spacer(Modifier.height(26.dp))

            mainTabs.forEach { tab ->
                NavigationRailItem(
                    selected = activeConfig == tab.config ||
                        (tab.config == ScreenConfig.YouTubeHome && activeConfig is ScreenConfig.YouTubeWatch),
                    onClick = {
                        rootComponent.switchTab(tab.config)
                    },
                    icon = { Icon(tab.icon, null, modifier = Modifier.size(railLayout.navigationRailIconSizeDp.dp)) },
                    label = {
                        Text(
                            when (tab.config) {
                                ScreenConfig.Home -> stringResource(Res.string.nav_home)
                                ScreenConfig.Search -> stringResource(Res.string.nav_search)
                                ScreenConfig.Library -> stringResource(Res.string.nav_library)
                                ScreenConfig.YouTubeHome -> stringResource(Res.string.nav_home)
                                else -> ""
                            }
                        )
                    },
                    modifier = Modifier.pointerHoverIcon(PointerIcon.Hand),
                    alwaysShowLabel = railLayout.navigationRailAlwaysShowLabel,
                            colors = NavigationRailItemDefaults.colors(indicatorColor = if (railLayout.navigationRailShowIndicator) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent),
                )
            }

            Spacer(Modifier.weight(1f))

            bottomTabs.forEach { tab ->
                NavigationRailItem(
                    selected = activeConfig == tab.config ||
                        (tab.config == ScreenConfig.YouTubeHome && activeConfig is ScreenConfig.YouTubeWatch),
                    onClick = {
                        changeQueueVisible(false)
                        rootComponent.switchTab(tab.config)
                    },
                    icon = { Icon(tab.icon, null, modifier = Modifier.size(railLayout.navigationRailIconSizeDp.dp)) },
                    label = {
                        Text(
                            when (tab.config) {
                                ScreenConfig.Account -> stringResource(Res.string.nav_account)
                                ScreenConfig.Settings -> stringResource(Res.string.nav_settings)
                                else -> ""
                            }
                        )
                    },
                    modifier = Modifier.pointerHoverIcon(PointerIcon.Hand),
                    alwaysShowLabel = railLayout.navigationRailAlwaysShowLabel,
                            colors = NavigationRailItemDefaults.colors(indicatorColor = if (railLayout.navigationRailShowIndicator) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent),
                )
            }
            Spacer(Modifier.height(16.dp))


    }
    if (square) {
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .width(dimens.chromeBorderWidth)
                .background(MaterialTheme.colorScheme.outlineVariant)
        )
    }
    }
}

@Composable
fun WideNavigationRail(
    activeConfig: ScreenConfig,
    changeQueueVisible: (Boolean) -> Unit,
    rootComponent: RootComponent,
    mainTabs: List<TabInfo>,
    bottomTabs: List<TabInfo>,
    liquidGlass: Boolean = false,
    hazeState: HazeState? = null,
    blurEnabled: Boolean = true,
) {
    val square = LocalLayoutMode.current == LayoutMode.SQUARE
    val dimens = LocalDimens.current
    val railLayout = LocalThemeConfig.current.layout
    val state = rememberWideNavigationRailState(
        initialValue = if (railLayout.navigationRailExpandedByDefault) WideNavigationRailValue.Expanded else WideNavigationRailValue.Collapsed,
    )
    val scope = rememberCoroutineScope()
    val isExpanded = state.targetValue == WideNavigationRailValue.Expanded
    val headerDescription = if (isExpanded) "Collapse rail" else "Expand rail"
    if (liquidGlass && hazeState != null && !square) {
        // Variante flotante BETA: columna propia con ancho animado, sin el
        // Surface interno del WideNavigationRail de M3.
        val railShape = AppShapes.extraLarge
        val railWidth by animateDpAsState(
            targetValue = if (isExpanded) railLayout.navigationRailWideExpandedWidthDp.dp else railLayout.navigationRailWideCollapsedWidthDp.dp,
            animationSpec = tween(durationMillis = 280),
            label = "wideRailWidth",
        )
        Box(modifier = Modifier.fillMaxHeight()) {
            GlassRailContainer(
                hazeState = hazeState,
                shape = railShape,
                elevation = 8.dp,
                modifier = Modifier
                    .padding(horizontal = 24.dp, vertical = 32.dp)
                    .fillMaxHeight(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxHeight()
                        .width(railWidth)
                        .padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = if (isExpanded) 12.dp else 0.dp),
                        horizontalArrangement = if (isExpanded) Arrangement.Start else Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val expandStateDescription = stringResource(
                            if (isExpanded) Res.string.state_expanded else Res.string.state_collapsed
                        )
                        PButtonIcon(
                            modifier = Modifier.semantics {
                                stateDescription = expandStateDescription
                            },
                            onClick = {
                                scope.launch {
                                    if (isExpanded) state.collapse() else state.expand()
                                }
                            },
                        ) {
                            if (isExpanded) {
                                Icon(Icons.AutoMirrored.Filled.MenuOpen, headerDescription)
                            } else {
                                Icon(Icons.Filled.Menu, headerDescription)
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    mainTabs.forEach { tab ->
                        WideNavigationRailItem(
                            railExpanded = isExpanded,
                            icon = { Icon(tab.icon, null, modifier = Modifier.size(railLayout.navigationRailIconSizeDp.dp)) },
                            label = {
                                Text(
                                    when (tab.config) {
                                        ScreenConfig.Home -> stringResource(Res.string.nav_home)
                                        ScreenConfig.Search -> stringResource(Res.string.nav_search)
                                        ScreenConfig.Library -> stringResource(Res.string.nav_library)
                                        else -> ""
                                    }
                                )
                            },
                            selected = activeConfig == tab.config,
                            onClick = {
                                rootComponent.switchTab(tab.config)
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    Spacer(Modifier.weight(1f))

                    bottomTabs.forEach { tab ->
                        WideNavigationRailItem(
                            railExpanded = isExpanded,
                            icon = { Icon(tab.icon, contentDescription = null) },
                            label = {
                                Text(
                                    when (tab.config) {
                                        ScreenConfig.Account -> stringResource(Res.string.nav_account)
                                        ScreenConfig.Settings -> stringResource(Res.string.nav_settings)
                                        else -> ""
                                    }
                                )
                            },
                            selected = activeConfig == tab.config,
                            onClick = {
                                changeQueueVisible(false)
                                rootComponent.switchTab(tab.config)
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
        return
    }

    val blurState = hazeState?.takeIf { !liquidGlass && !square }
    val blurStyle = if (blurState != null) {
        if (blurEnabled) {
            HazeMaterials.ultraThin(containerColor = MaterialTheme.colorScheme.surfaceContainer)
        } else {
            NoRailHazeBlurStyle
        }
    } else null
    Box(
        modifier = Modifier
            .fillMaxHeight()
            .then(
                if (blurState != null && blurStyle != null) {
                    Modifier.hazeBlur(
                        input = HazeInput.Sources(blurState),
                        style = blurStyle,
                    )
                } else Modifier
            )
    ) {
    WideNavigationRail(
        state = state,
        colors =  WideNavigationRailDefaults.colors(
            containerColor = if (blurState != null && blurEnabled) Color.Transparent else railFallbackContainer(),
        ),
        header = {
            val expandStateDescription = stringResource(
                if (isExpanded) Res.string.state_expanded else Res.string.state_collapsed
            )
            PButtonIcon(
                modifier =
                    Modifier.padding(start = 24.dp).semantics {
                        stateDescription = expandStateDescription
                    },
                onClick = {
                    scope.launch {
                        if (isExpanded) state.collapse() else state.expand()
                    }
                },
            ) {
                if (isExpanded) {
                    Icon(Icons.AutoMirrored.Filled.MenuOpen, headerDescription)
                } else {
                    Icon(Icons.Filled.Menu, headerDescription)
                }
            }
        }
    ) {
            mainTabs.forEach { tab ->
                WideNavigationRailItem(
                    railExpanded = isExpanded,
                    icon = { Icon(tab.icon, null, modifier = Modifier.size(railLayout.navigationRailIconSizeDp.dp)) },
                    label = {
                        Text(
                            when (tab.config) {
                                ScreenConfig.Home -> stringResource(Res.string.nav_home)
                                ScreenConfig.Search -> stringResource(Res.string.nav_search)
                                ScreenConfig.Library -> stringResource(Res.string.nav_library)
                                ScreenConfig.YouTubeHome -> stringResource(Res.string.nav_home)
                                else -> ""
                            }
                        )
                    },
                    selected = activeConfig == tab.config ||
                        (tab.config == ScreenConfig.YouTubeHome && activeConfig is ScreenConfig.YouTubeWatch),
                    onClick = {
                        rootComponent.switchTab(tab.config)
                    },
                )
            }

            bottomTabs.forEach { tab ->
                WideNavigationRailItem(
                    railExpanded = isExpanded,
                    icon = { Icon(tab.icon, contentDescription = null, modifier = Modifier.size(railLayout.navigationRailIconSizeDp.dp)) },
                    label = {
                        Text(
                            when (tab.config) {
                                ScreenConfig.Account -> stringResource(Res.string.nav_account)
                                ScreenConfig.Settings -> stringResource(Res.string.nav_settings)
                                else -> ""
                            }
                        )
                    },
                    selected = activeConfig == tab.config ||
                        (tab.config == ScreenConfig.YouTubeHome && activeConfig is ScreenConfig.YouTubeWatch),
                    onClick = {
                        changeQueueVisible(false)
                        rootComponent.switchTab(tab.config)
                    },
                )
        }
    }
    if (square) {
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .width(dimens.chromeBorderWidth)
                .background(MaterialTheme.colorScheme.outlineVariant)
        )
    }
    }
}

/**
 * Rail horizontal: la misma navegacion cuando el rail va arriba o abajo.
 * Alto, icono, etiquetas e indicador salen de la config del tema.
 */
@Composable
fun HorizontalNavigationRail(
    activeConfig: ScreenConfig,
    changeQueueVisible: (Boolean) -> Unit,
    rootComponent: RootComponent,
    mainTabs: List<TabInfo>,
    bottomTabs: List<TabInfo>,
) {
    val layout = LocalThemeConfig.current.layout
    val square = LocalLayoutMode.current == LayoutMode.SQUARE
    val borderAtTop = layout.navigationRailPosition == NavigationRailPosition.BOTTOM
    @Composable
    fun SquareBorder() {
        Box(
            modifier = Modifier.fillMaxWidth().height(LocalDimens.current.chromeBorderWidth)
                .background(MaterialTheme.colorScheme.outlineVariant),
        )
    }
    if (square && borderAtTop) SquareBorder()
    Surface(
        modifier = Modifier.fillMaxWidth().height(layout.navigationRailHeightDp.dp),
        color = LocalChromeSurface.current,
    ) {
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            mainTabs.forEach { tab ->
                HorizontalRailItem(tab, layout, activeConfig == tab.config) {
                    rootComponent.switchTab(tab.config)
                }
            }
            Spacer(Modifier.weight(1f))
            bottomTabs.forEach { tab ->
                HorizontalRailItem(tab, layout, activeConfig == tab.config) {
                    changeQueueVisible(false)
                    rootComponent.switchTab(tab.config)
                }
            }
        }
    }
    if (square && !borderAtTop) SquareBorder()
}

@Composable
private fun HorizontalRailItem(
    tab: TabInfo,
    layout: ThemeLayoutConfig,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val bg = if (selected && layout.navigationRailShowIndicator) scheme.secondaryContainer else Color.Transparent
    val content = when {
        selected && layout.navigationRailShowIndicator -> scheme.onSecondaryContainer
        selected -> scheme.primary
        else -> scheme.onSurfaceVariant
    }
    Row(
        modifier = Modifier.height(48.dp).clip(RoundedCornerShape(50)).background(bg)
            .selectable(selected = selected, onClick = onClick, role = Role.Tab)
            .pointerHoverIcon(PointerIcon.Hand)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(tab.icon, null, tint = content, modifier = Modifier.size(layout.navigationRailIconSizeDp.dp))
        if (layout.navigationRailAlwaysShowLabel || selected) {
            Text(
                when (tab.config) {
                    ScreenConfig.Home -> stringResource(Res.string.nav_home)
                    ScreenConfig.Search -> stringResource(Res.string.nav_search)
                    ScreenConfig.Library -> stringResource(Res.string.nav_library)
                    ScreenConfig.Account -> stringResource(Res.string.nav_account)
                    ScreenConfig.Settings -> stringResource(Res.string.nav_settings)
                    ScreenConfig.YouTubeHome -> stringResource(Res.string.nav_home)
                    else -> ""
                },
                color = content,
                maxLines = 1,
            )
        }
    }
}
/**
 * Rail compacto: colapso, navegación principal y acciones inferiores. Sin logo,
 * Me gusta ni crear: solo lo esencial. Fondo transparente para que se vea el
 * fondo real de la app. Se expande con etiquetas desde el icono de panel.
 */
@Composable
fun CompactNavigationRail(
    activeConfig: ScreenConfig,
    changeQueueVisible: (Boolean) -> Unit,
    rootComponent: RootComponent,
    hazeState: HazeState? = null,
    blurEnabled: Boolean = true,
) {
    val railLayout = LocalThemeConfig.current.layout
    var expanded by remember { mutableStateOf(railLayout.navigationRailExpandedByDefault) }
    val width by animateDpAsState(
        targetValue = if (expanded) railLayout.navigationRailCompactExpandedWidthDp.dp else railLayout.navigationRailCompactCollapsedWidthDp.dp,
        animationSpec = tween(220),
        label = "compactRailWidth",
    )
    val scheme = MaterialTheme.colorScheme
    val panelShape = RoundedCornerShape(30.dp)
    val blurStyle = if (hazeState != null) {
        if (blurEnabled) {
            HazeMaterials.ultraThin(containerColor = scheme.surfaceContainer)
        } else {
            NoRailHazeBlurStyle
        }
    } else null

    Box(
        modifier = Modifier
            .fillMaxHeight()
            // El hueco alrededor del panel deja ver el contenido real de detrás.
            .padding(horizontal = 8.dp, vertical = 12.dp),
    ) {
        // Box directo (como el MiniPlayer flotante): un Surface con color
        // transparente por encima del hazeBlur aplanaba el efecto a simple tinte.
        Box(
            modifier = Modifier
                .width(width)
                .fillMaxHeight()
                .clip(panelShape)
                .then(
                    if (hazeState != null && blurStyle != null) {
                        Modifier.hazeBlur(
                            input = HazeInput.Sources(hazeState),
                            style = blurStyle,
                        )
                    } else Modifier
                )
                .then(
                    if (hazeState == null || !blurEnabled) {
                        Modifier.background(scheme.surfaceContainerLow)
                    } else Modifier
                )
                .border(
                    1.dp,
                    scheme.outlineVariant.copy(alpha = 0.35f),
                    panelShape,
                ),
        ) {
            Column(
                modifier = Modifier.fillMaxHeight().padding(horizontal = 10.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                CompactRailItem(
                    icon = Icons.AutoMirrored.Rounded.MenuOpen,
                    label = stringResource(if (expanded) Res.string.nav_collapse else Res.string.nav_expand),
                    selected = false,
                    expanded = expanded,
                    onClick = { expanded = !expanded },
                )

                Spacer(Modifier.height(10.dp))

                CompactRailItem(Icons.Rounded.Home, stringResource(Res.string.nav_home), activeConfig == ScreenConfig.Home, expanded) {
                    rootComponent.switchTab(ScreenConfig.Home)
                }
                CompactRailItem(Icons.Rounded.LibraryMusic, stringResource(Res.string.nav_library), activeConfig == ScreenConfig.Library, expanded) {
                    rootComponent.switchTab(ScreenConfig.Library)
                }
                CompactRailItem(Icons.Rounded.Search, stringResource(Res.string.nav_search), activeConfig == ScreenConfig.Search, expanded) {
                    rootComponent.switchTab(ScreenConfig.Search)
                }

                Spacer(Modifier.weight(1f))

                CompactRailItem(Icons.Rounded.Settings, stringResource(Res.string.nav_settings), activeConfig == ScreenConfig.Settings, expanded) {
                    changeQueueVisible(false)
                    rootComponent.switchTab(ScreenConfig.Settings)
                }
                CompactRailItem(Icons.Rounded.Person, stringResource(Res.string.nav_account), activeConfig == ScreenConfig.Account, expanded) {
                    changeQueueVisible(false)
                    rootComponent.switchTab(ScreenConfig.Account)
                }
            }
        }
    }
}

@Composable
private fun CompactRailItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    expanded: Boolean,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val container = when {
        selected -> if (LocalThemeConfig.current.layout.navigationRailShowIndicator) scheme.surfaceContainerHighest else Color.Transparent
        hovered -> scheme.surfaceContainerHigh
        else -> Color.Transparent
    }
    val content = if (selected) scheme.onSurface else scheme.onSurfaceVariant
    Row(
        modifier = Modifier
            .height(46.dp)
            .then(if (expanded) Modifier.fillMaxWidth() else Modifier.width(46.dp))
            .clip(RoundedCornerShape(50))
            .background(container)
            .selectable(selected = selected, interactionSource = interaction, role = Role.Tab, onClick = onClick)
            .pointerHoverIcon(PointerIcon.Hand)
            .padding(horizontal = if (expanded) 12.dp else 0.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(46.dp), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = label, tint = content, modifier = Modifier.size(LocalThemeConfig.current.layout.navigationRailIconSizeDp.dp))
        }
        if (expanded) {
            Text(label, style = MaterialTheme.typography.labelLarge, color = content, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
