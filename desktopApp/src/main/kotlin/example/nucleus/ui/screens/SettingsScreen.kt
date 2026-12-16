package example.nucleus.ui.screens

import example.nucleus.ui.components.common.PButtonIcon
import androidx.compose.material.icons.rounded.Groups

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import example.nucleus.ui.components.layout.AppScreenContentHorizontal
import example.nucleus.ui.components.layout.AppVerticalScrollbar
import example.nucleus.ui.components.layout.appScrollContentPadding
import example.nucleus.ui.screens.settings.*
import example.nucleus.ui.themes.AppShapes
import example.nucleus.ui.themes.LocalContentEndInset
import example.nucleus.ui.themes.LocalContentStartInset
import example.nucleus.ui.themes.LocalMiniPlayerTopInset
import example.nucleus.ui.themes.expressiveFadeTween
import example.nucleus.utils.LocalAnimationsEnabled
import example.nucleus.generated.resources.*
import org.jetbrains.compose.resources.stringResource

private enum class SettingsCategory(
    val icon: ImageVector,
    val titleRes: org.jetbrains.compose.resources.StringResource,
    val descRes: org.jetbrains.compose.resources.StringResource,
) {
    APPEARANCE(
        Icons.Rounded.Palette,
        Res.string.section_appearance,
        Res.string.section_appearance_subtitle
    ),
    NAVIGATION(
        Icons.Rounded.Dashboard,
        Res.string.settings_category_navigation,
        Res.string.settings_category_navigation_subtitle
    ),
    ACCESSIBILITY(
        Icons.Rounded.Accessibility,
        Res.string.section_accessibility,
        Res.string.section_accessibility_subtitle
    ),
    AUDIO(Icons.Rounded.GraphicEq, Res.string.section_audio, Res.string.section_audio_subtitle),
    PLAYBACK(
        Icons.Rounded.PlayCircle,
        Res.string.section_playback,
        Res.string.section_playback_subtitle
    ),
    LIBRARY(
        Icons.Rounded.LibraryMusic,
        Res.string.section_library,
        Res.string.section_library_subtitle
    ),
    LISTEN_TOGETHER(
        Icons.Rounded.Groups,
        Res.string.section_listen_together,
        Res.string.section_listen_together_subtitle
    ),
    SYSTEM(Icons.Rounded.Settings, Res.string.section_system, Res.string.section_system_subtitle),
    ABOUT(Icons.Rounded.Info, Res.string.section_about, Res.string.section_about_subtitle),
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SettingsScreen(onNavigate: (example.nucleus.navigation.ScreenConfig) -> Unit = {}) {
    var activeDialog by remember { mutableStateOf<SettingsDialog?>(null) }
    // Sin selección solo se ve la lista; al elegir aparece el detalle.
    var selected by remember { mutableStateOf<SettingsCategory?>(SettingsCategory.APPEARANCE) }

    CompositionLocalProvider(LocalSettingsColors provides rememberSettingsListItemColors()) {
        val contentStartInset = LocalContentStartInset.current
        val contentEndInset = LocalContentEndInset.current
        CompositionLocalProvider(LocalContentEndInset provides 0.dp) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = contentStartInset, end = contentEndInset),
        ) {
            if (maxWidth < 900.dp) {
                NarrowSettingsLayout(
                    selected = selected,
                    onSelect = { selected = it },
                    onBack = { selected = null },
                    onDialog = { activeDialog = it },
                    onNavigate = onNavigate,
                )
            } else {
                WideSettingsLayout(
                    selected = selected,
                    onSelect = { selected = it },
                    onDialog = { activeDialog = it },
                    onNavigate = onNavigate,
                )
            }
        }
        }

        SettingsDialogsHost(
            dialog = activeDialog,
            onDismiss = { activeDialog = null },
        )
    }
}

/**
 * Transición al cambiar de categoría de Ajustes.
 *
 * [AnimatedContent] trae `fadeIn togetherWith fadeOut` por defecto, así que quitar el
 * `transitionSpec` no elimina la animación: hay que pasar una explícita que respete
 * la preferencia. Compartida por el layout ancho y el estrecho, que no deben divergir.
 */
@OptIn(ExperimentalAnimationApi::class)
private fun settingsCategoryTransition(animationsEnabled: Boolean): ContentTransform =
    if (animationsEnabled) {
        fadeIn(expressiveFadeTween()) togetherWith fadeOut(expressiveFadeTween())
    } else {
        EnterTransition.None togetherWith ExitTransition.None
    }

/** Ancho de la columna de secciones en el layout ancho. */
private val SettingsListPaneWidth = 320.dp

@Composable
private fun WideSettingsLayout(
    selected: SettingsCategory?,
    onSelect: (SettingsCategory?) -> Unit,
    onDialog: (SettingsDialog?) -> Unit,
    onNavigate: (example.nucleus.navigation.ScreenConfig) -> Unit = {},
) {
    val animationsEnabled = LocalAnimationsEnabled.current
    Row(modifier = Modifier.fillMaxSize()) {
        SettingsSectionList(
            selected = selected,
            onSelect = onSelect,
            modifier = Modifier
                .width(SettingsListPaneWidth)
                .fillMaxHeight(),
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
        ) {
            AnimatedContent(
                targetState = selected,
                transitionSpec = { settingsCategoryTransition(animationsEnabled) },
                label = "settings_detail",
            ) { cat ->
                if (cat != null) {
                    SettingsCategoryDetail(category = cat, onDialog = onDialog, onNavigate = onNavigate)
                } else {
                    SettingsEmptyState()
                }
            }
        }
    }
}

@Composable
private fun NarrowSettingsLayout(
    selected: SettingsCategory?,
    onSelect: (SettingsCategory?) -> Unit,
    onBack: () -> Unit,
    onDialog: (SettingsDialog?) -> Unit,
    onNavigate: (example.nucleus.navigation.ScreenConfig) -> Unit = {},
) {
    val animationsEnabled = LocalAnimationsEnabled.current
    AnimatedContent(
        targetState = selected,
        transitionSpec = { settingsCategoryTransition(animationsEnabled) },
        label = "settings_narrow",
        modifier = Modifier.fillMaxSize(),
    ) { cat ->
        if (cat == null) {
            SettingsSectionList(
                selected = null,
                onSelect = onSelect,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PButtonIcon(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(Res.string.back),
                        )
                    }
                    Text(
                        text = stringResource(cat.titleRes),
                        style = MaterialTheme.typography.titleLargeEmphasized,
                    )
                }
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    SettingsCategoryDetail(category = cat, onDialog = onDialog, onNavigate = onNavigate)
                }
            }
        }
    }
}

/**
 * Lista de secciones como en Metrolist: segmentos conectados (20dp fuera,
 * 5dp dentro, con morph al presionar) sobre `surfaceContainer`; la activa
 * va en `secondaryContainer` animado y título en semibold.
 */
@Composable
private fun SettingsSectionList(
    selected: SettingsCategory?,
    onSelect: (SettingsCategory?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scrollState = rememberScrollState()
    val density = LocalDensity.current
    var contentHeight by remember { mutableStateOf(0.dp) }
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val trackHeight = (contentHeight - 44.dp)
            .coerceIn(0.dp, (maxHeight - 44.dp).coerceAtLeast(0.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(scrollState)
                .onSizeChanged { contentHeight = with(density) { it.height.toDp() } }
                .padding(
                    start = AppScreenContentHorizontal,
                    end = AppScreenContentHorizontal,
                    top = 20.dp + LocalMiniPlayerTopInset.current,
                    bottom = 24.dp,
                ),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            SettingsCategory.entries.forEachIndexed { index, cat ->
                SettingsSectionRow(
                    cat = cat,
                    isSelected = cat == selected,
                    first = index == 0,
                    last = index == SettingsCategory.entries.lastIndex,
                    onClick = { onSelect(cat) },
                )
            }
        }
        if (trackHeight > 0.dp) {
            AppVerticalScrollbar(
                state = scrollState,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 20.dp + LocalMiniPlayerTopInset.current, end = 10.dp)
                    .height(trackHeight),
            )
        }
    }
}

@Composable
private fun SettingsSectionRow(
    cat: SettingsCategory,
    isSelected: Boolean,
    first: Boolean,
    last: Boolean,
    onClick: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val topRadius by animateDpAsState(
        targetValue = if (first || pressed) 20.dp else 5.dp,
        label = "sectionTop",
    )
    val bottomRadius by animateDpAsState(
        targetValue = if (last || pressed) 20.dp else 5.dp,
        label = "sectionBottom",
    )
    val containerColor by animateColorAsState(
        targetValue = when {
            pressed -> colorScheme.surfaceContainerHighest
            isSelected -> colorScheme.secondaryContainer
            else -> colorScheme.surfaceContainer
        },
        label = "sectionContainer",
    )
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(
            topStart = topRadius,
            topEnd = topRadius,
            bottomStart = bottomRadius,
            bottomEnd = bottomRadius,
        ),
        color = containerColor,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        interactionSource = interactionSource,
        modifier = Modifier.fillMaxWidth().heightIn(min = 72.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(36.dp)
                    .clip(AppShapes.medium)
                    .background(if (isSelected) colorScheme.primary.copy(alpha = 0.16f) else colorScheme.surfaceContainerHigh),
            ) {
                Icon(
                    cat.icon, null,
                    tint = if (isSelected) colorScheme.primary else colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp),
                )
            }
            Spacer(Modifier.width(16.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    stringResource(cat.titleRes),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    stringResource(cat.descRes),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun SettingsCategoryHeader(category: SettingsCategory) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Surface(
            shape = AppShapes.large,
            color = scheme.primaryContainer,
            contentColor = scheme.onPrimaryContainer,
            tonalElevation = 0.dp,
            shadowElevation = 0.dp,
        ) {
            Box(modifier = Modifier.size(46.dp), contentAlignment = Alignment.Center) {
                Icon(category.icon, null, modifier = Modifier.size(24.dp))
            }
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                stringResource(category.titleRes),
                style = MaterialTheme.typography.titleLargeEmphasized,
                color = scheme.onSurface,
            )
            Text(
                stringResource(category.descRes),
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SettingsEmptyState() {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(32.dp),
        ) {
            Icon(
                Icons.Rounded.Settings, null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.size(48.dp),
            )
            Text(
                stringResource(Res.string.settings_select_section),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SettingsCategoryDetail(
    category: SettingsCategory,
    onDialog: (SettingsDialog?) -> Unit,
    onNavigate: (example.nucleus.navigation.ScreenConfig) -> Unit = {},
    contentTopPadding: Dp = 20.dp,
) {
    val listState = rememberLazyListState()

    Box(modifier = Modifier.fillMaxSize()) {
        // Panel del contenido de la sección (surfaceContainerLow): las filas
        // van en High y la seleccionada en secondaryContainer, como en la
        // referencia. La guía pide no estirar los ajustes a todo el ancho:
        // columna centrada de 760dp como máximo (el scrollbar queda al borde).
        Surface(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxHeight()
                .fillMaxWidth()
                .padding(top = 14.dp, bottom = 14.dp)
                .widthIn(max = 760.dp),
            shape = AppShapes.large,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            tonalElevation = 0.dp,
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = appScrollContentPadding(
                    start = AppScreenContentHorizontal + 4.dp,
                    end = AppScreenContentHorizontal,
                    top = contentTopPadding,
                    bottom = 24.dp,
                    includeRailInset = false,
                ),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                item(key = "settings_header") {
                    SettingsCategoryHeader(category)
                }
                // Contenido desacoplado por categoría — solo se compone la activa
                when (category) {
                    SettingsCategory.APPEARANCE -> item {
                        AppearanceSettingsGroup()
                    }

                    SettingsCategory.NAVIGATION -> item {
                        NavigationSettingsGroup()
                    }

                    SettingsCategory.ACCESSIBILITY -> item {
                        AccessibilitySettingsGroup()
                    }

                    SettingsCategory.AUDIO -> item {
                        AudioSettingsGroupTabbed(onOpenEqualizer = { onDialog(SettingsDialog.EQUALIZER) })
                    }

                    SettingsCategory.PLAYBACK -> item {
                        PlaybackSettingsGroup(
                            onOpenSeekBarStyleDialog = { onDialog(SettingsDialog.SEEK_BAR_STYLE) },
                        )
                    }

                    SettingsCategory.LIBRARY -> item {
                        LibrarySettingsGroup(
                            onOpenAccount = { onNavigate(example.nucleus.navigation.ScreenConfig.Account) },
                            onShowYtmSyncWarning = { onDialog(SettingsDialog.YTM_SYNC_WARNING) },
                        )
                    }

                    SettingsCategory.LISTEN_TOGETHER -> item {
                        ListenTogetherSettingsGroup()
                    }

                    SettingsCategory.SYSTEM -> item {
                        SystemSettingsGroup(
                            onShowClearDownloadsDialog = { onDialog(SettingsDialog.CLEAR_DOWNLOADS) },
                        )
                    }

                    SettingsCategory.ABOUT -> {
                        item {
                            AboutCard()
                        }
                        item { SupportSettingsGroup() }
                    }
                }
            }
        }

        AppVerticalScrollbar(
            state = listState,
            modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight(),
        )
    }
}

