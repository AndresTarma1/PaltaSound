@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package example.nucleus.ui.screens.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DesignServices
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import example.nucleus.data.repository.CornerStyle
import example.nucleus.data.repository.DarkLevel
import example.nucleus.data.repository.SeekBarStyle
import example.nucleus.data.repository.ThemeConfigRepository
import example.nucleus.data.repository.ThemeMode
import example.nucleus.data.repository.ThemePalette
import example.nucleus.data.repository.ThemePaletteStyle
import example.nucleus.data.repository.TintIntensity
import example.nucleus.data.theme.ThemeConfig
import example.nucleus.generated.resources.Res
import example.nucleus.generated.resources.cd_close
import example.nucleus.generated.resources.color_palette
import example.nucleus.generated.resources.custom_color
import example.nucleus.generated.resources.custom_color_hex
import example.nucleus.generated.resources.liquid_glass_blur
import example.nucleus.generated.resources.liquid_glass_opacity
import example.nucleus.generated.resources.liquid_glass_refraction
import example.nucleus.generated.resources.liquid_glass_specular
import example.nucleus.generated.resources.palette_style
import example.nucleus.generated.resources.seek_bar_style
import example.nucleus.generated.resources.settings_corner_style
import example.nucleus.generated.resources.settings_dark_level
import example.nucleus.generated.resources.settings_mode
import example.nucleus.generated.resources.settings_preview
import example.nucleus.generated.resources.settings_sec_glass_fine
import example.nucleus.generated.resources.tab_lyrics
import example.nucleus.generated.resources.theme_creator_apply
import example.nucleus.generated.resources.theme_creator_applied
import example.nucleus.generated.resources.theme_creator_reset
import example.nucleus.generated.resources.theme_creator_save
import example.nucleus.generated.resources.theme_creator_title
import example.nucleus.generated.resources.themes_saved_note
import example.nucleus.themes.ThemeFilesService
import example.nucleus.ui.components.CornerStyleDiagram
import example.nucleus.ui.components.VisualChoiceCard
import example.nucleus.ui.components.common.PButtonIcon
import example.nucleus.ui.components.common.PButtonPill
import example.nucleus.ui.components.formatClock
import example.nucleus.ui.screens.shared.displayName
import example.nucleus.ui.themes.AppShapes
import example.nucleus.utils.LocalSnackbarHostState
import example.nucleus.utils.LocalSnackbarScope
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

/**
 * Creador de temas in-app (equivalente al theme creator web de Sonora):
 * edita el borrador completo del tema por secciones, con una vista previa
 * grande hecha con mockups de los componentes reales. Se abre desde
 * Ajustes > Apariencia > Temas; el borrador nace del tema vigente.
 *
 * Nota: la intensidad de tinte es preferencia del usuario (no viaja en el
 * tema), así que la preview asume tinte completo.
 */
@Composable
internal fun ThemeCreatorDialog(onDismiss: () -> Unit) {
    val repository = koinInject<ThemeConfigRepository>()
    val service = koinInject<ThemeFilesService>()
    val snackbar = LocalSnackbarHostState.current
    val scope = LocalSnackbarScope.current
    var draft by remember { mutableStateOf(repository.config.value.sanitized()) }
    var showSaveDialog by rememberSaveable { mutableStateOf(false) }
    var showSeedDialog by rememberSaveable { mutableStateOf(false) }
    val appliedMessage = stringResource(Res.string.theme_creator_applied)
    val savedMessage = stringResource(Res.string.themes_saved_note)

    fun updateDraft(transform: (ThemeConfig) -> ThemeConfig) {
        draft = transform(draft).sanitized()
    }

    // Tamaño explícito: el diálogo es otra ventana y no hereda las
    // restricciones de la principal.
    val density = LocalDensity.current
    val container = LocalWindowInfo.current.containerSize
    val dialogWidth = with(density) { (container.width * 0.92f).toDp() }.coerceAtLeast(720.dp)
    val dialogHeight = with(density) { (container.height * 0.9f).toDp() }.coerceAtLeast(520.dp)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .width(dialogWidth)
                .height(dialogHeight),
            shape = AppShapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            contentColor = MaterialTheme.colorScheme.onSurface,
            tonalElevation = AlertDialogDefaults.TonalElevation,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                // Barra superior: título + acciones del borrador.
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DesignServices,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp),
                    )
                    Text(
                        text = stringResource(Res.string.theme_creator_title),
                        style = MaterialTheme.typography.titleLargeEmphasized,
                        modifier = Modifier.weight(1f),
                    )
                    PButtonPill(
                        onClick = {
                            scope.launch {
                                service.applyDraft(draft).fold(
                                    onSuccess = { snackbar.showSnackbar(appliedMessage) },
                                    onFailure = { failure ->
                                        failure.message?.let { snackbar.showSnackbar(it) }
                                    },
                                )
                            }
                        },
                        text = stringResource(Res.string.theme_creator_apply),
                    )
                    PButtonPill(
                        onClick = { showSaveDialog = true },
                        text = stringResource(Res.string.theme_creator_save),
                    )
                    PButtonIcon(
                        onClick = { draft = repository.config.value.sanitized() },
                        modifier = Modifier.size(40.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = stringResource(Res.string.theme_creator_reset),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    PButtonIcon(
                        onClick = onDismiss,
                        modifier = Modifier.size(40.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(Res.string.cd_close),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))

                BoxWithConstraints(modifier = Modifier.weight(1f)) {
                    val wide = maxWidth >= 1000.dp
                    if (wide) {
                        Row(modifier = Modifier.fillMaxSize()) {
                            ThemeCreatorEditor(
                                draft = draft,
                                onUpdate = ::updateDraft,
                                onOpenSeedPicker = { showSeedDialog = true },
                                modifier = Modifier
                                    .weight(0.44f)
                                    .fillMaxHeight()
                                    .verticalScroll(rememberScrollState()),
                            )
                            Spacer(Modifier.width(16.dp))
                            Column(
                                modifier = Modifier
                                    .weight(0.56f)
                                    .fillMaxHeight()
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                ThemeCreatorPreviewLabel()
                                ThemeCreatorPreview(config = draft)
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            ThemeCreatorEditor(
                                draft = draft,
                                onUpdate = ::updateDraft,
                                onOpenSeedPicker = { showSeedDialog = true },
                            )
                            ThemeCreatorPreviewLabel()
                            ThemeCreatorPreview(config = draft)
                        }
                    }
                }
            }
        }
    }

    if (showSaveDialog) {
        SaveThemeFileDialog(
            onDismiss = { showSaveDialog = false },
            onSave = { name, author ->
                showSaveDialog = false
                scope.launch {
                    service.saveThemeFile(name, author, draft).fold(
                        onSuccess = { snackbar.showSnackbar(savedMessage) },
                        onFailure = { failure -> failure.message?.let { snackbar.showSnackbar(it) } },
                    )
                }
            },
        )
    }

    if (showSeedDialog) {
        val initial = draft.color.customSeedArgb?.let { Color(it) }
            ?: Color(draft.color.palette.primary)
        CustomColorDialog(
            initial = initial,
            hasCustom = draft.color.customSeedArgb != null,
            onSave = { color ->
                showSeedDialog = false
                updateDraft { current ->
                    current.copy(
                        color = current.color.copy(customSeedArgb = color.toArgb().toLong() and 0xFFFFFFFFL),
                    )
                }
            },
            onReset = {
                showSeedDialog = false
                updateDraft { current ->
                    current.copy(color = current.color.copy(customSeedArgb = null))
                }
            },
            onDismiss = { showSeedDialog = false },
        )
    }
}

@Composable
private fun ThemeCreatorPreviewLabel() {
    Text(
        text = stringResource(Res.string.settings_preview),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun ThemeCreatorEditor(
    draft: ThemeConfig,
    onUpdate: (transform: (ThemeConfig) -> ThemeConfig) -> Unit,
    onOpenSeedPicker: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(18.dp)) {
        CreatorSection(title = stringResource(Res.string.settings_mode)) {
            SettingsSegmentedRow(
                options = ThemeMode.entries,
                selected = draft.color.mode,
                label = { it.displayName() },
                onSelect = { mode -> onUpdate { it.copy(color = it.color.copy(mode = mode)) } },
            )
        }

        if (draft.color.mode != ThemeMode.LIGHT) {
            CreatorSection(title = stringResource(Res.string.settings_dark_level)) {
                SettingsSegmentedRow(
                    options = DarkLevel.entries,
                    selected = draft.color.darkLevel,
                    label = { it.displayName() },
                    trailing = { level ->
                        DarkLevelSwatch(
                            level = level,
                            seed = draft.color.customSeedArgb?.let { Color(it) }
                                ?: Color(draft.color.palette.primary),
                            style = draft.color.paletteStyle,
                            tintIntensity = TintIntensity.FULL,
                        )
                    },
                    onSelect = { level -> onUpdate { it.copy(color = it.color.copy(darkLevel = level)) } },
                )
            }
        }

        CreatorSection(title = stringResource(Res.string.color_palette)) {
            PaletteSwatchRow(
                palettes = ThemePalette.entries,
                selectedPalette = draft.color.palette,
                customSeed = draft.color.customSeedArgb?.toInt() ?: 0,
                fallbackColor = Color(draft.color.palette.primary),
                onSelectPalette = { palette ->
                    onUpdate { it.copy(color = it.color.copy(palette = palette, customSeedArgb = null)) }
                },
                onOpenCustom = onOpenSeedPicker,
            )
        }

        CreatorSection(title = stringResource(Res.string.palette_style)) {
            PaletteStyleSwatchRow(
                styles = ThemePaletteStyle.entries,
                selectedStyle = draft.color.paletteStyle,
                seed = draft.color.customSeedArgb?.let { Color(it) }
                    ?: Color(draft.color.palette.primary),
                isDark = when (draft.color.mode) {
                    ThemeMode.DARK -> true
                    ThemeMode.LIGHT -> false
                    else -> isSystemInDarkTheme()
                },
                darkLevel = draft.color.darkLevel,
                tintIntensity = TintIntensity.FULL,
                onSelectStyle = { style ->
                    onUpdate { it.copy(color = it.color.copy(paletteStyle = style)) }
                },
            )
        }

        CreatorSection(title = stringResource(Res.string.custom_color)) {
            ThemeCreatorSeedRow(
                seedArgb = draft.color.customSeedArgb,
                palette = draft.color.palette,
                onOpen = onOpenSeedPicker,
            )
        }

        CreatorSection(title = stringResource(Res.string.settings_corner_style)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CornerStyle.entries.forEach { style ->
                    VisualChoiceCard(
                        label = style.displayName(),
                        selected = style == draft.layout.cornerStyle,
                        modifier = Modifier.width(96.dp),
                        diagramHeight = 44.dp,
                        onClick = { onUpdate { it.copy(layout = it.layout.copy(cornerStyle = style)) } },
                    ) {
                        CornerStyleDiagram(style)
                    }
                }
            }
        }

        CreatorSection(title = stringResource(Res.string.seek_bar_style)) {
            SeekBarStylePickerContent(
                current = draft.components.seekBarStyle,
                onSelect = { style ->
                    onUpdate { it.copy(components = it.components.copy(seekBarStyle = style)) }
                },
            )
        }

        CreatorSection(title = stringResource(Res.string.settings_sec_glass_fine)) {
            val effects = draft.effects
            GlassSliderRow(
                label = stringResource(Res.string.liquid_glass_blur),
                valueLabel = "${effects.liquidGlassBlurDp.roundToInt()} dp",
                value = effects.liquidGlassBlurDp,
                range = 0f..32f,
                steps = 31,
                onChange = { value ->
                    onUpdate { it.copy(effects = it.effects.copy(liquidGlassBlurDp = value)) }
                },
            )
            GlassSliderRow(
                label = stringResource(Res.string.liquid_glass_opacity),
                valueLabel = "${(effects.liquidGlassBaseAlpha * 100).roundToInt()} %",
                value = effects.liquidGlassBaseAlpha,
                range = 0.5f..0.98f,
                steps = 47,
                onChange = { value ->
                    onUpdate { it.copy(effects = it.effects.copy(liquidGlassBaseAlpha = value)) }
                },
            )
            GlassSliderRow(
                label = stringResource(Res.string.liquid_glass_specular),
                valueLabel = "${(effects.liquidGlassSpecular * 100).roundToInt()} %",
                value = effects.liquidGlassSpecular,
                range = 0f..1f,
                steps = 19,
                onChange = { value ->
                    onUpdate { it.copy(effects = it.effects.copy(liquidGlassSpecular = value)) }
                },
            )
            GlassSliderRow(
                label = stringResource(Res.string.liquid_glass_refraction),
                valueLabel = "${(effects.liquidGlassRefraction * 100).roundToInt()} %",
                value = effects.liquidGlassRefraction,
                range = 0f..1f,
                steps = 19,
                onChange = { value ->
                    onUpdate { it.copy(effects = it.effects.copy(liquidGlassRefraction = value)) }
                },
            )
        }
    }
}

@Composable
private fun CreatorSection(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmallEmphasized,
            color = MaterialTheme.colorScheme.onSurface,
        )
        content()
    }
}

/** Fila del color semilla: muestra el hex vigente y abre el picker. */
@Composable
private fun ThemeCreatorSeedRow(
    seedArgb: Long?,
    palette: ThemePalette,
    onOpen: () -> Unit,
) {
    val current = seedArgb?.let { Color(it) } ?: Color(palette.primary)
    Surface(
        onClick = onOpen,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(current)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(Res.string.custom_color),
                    style = MaterialTheme.typography.bodyLarge,
                )
                Text(
                    text = seedArgb?.let { "#" + "%06X".format(0xFFFFFF and it.toInt()) }
                        ?: stringResource(Res.string.custom_color_hex),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            PButtonIcon(onClick = onOpen) {
                Icon(Icons.Rounded.DesignServices, contentDescription = null, modifier = Modifier.size(20.dp))
            }
        }
    }
}

// ------------------------------------------------------------------ preview

/** Esquema de preview del borrador (mismo pipeline que el tema real). */
@Composable
private fun creatorPreviewScheme(config: ThemeConfig): ColorScheme {
    val isDark = when (config.color.mode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        else -> isSystemInDarkTheme()
    }
    return remember(config, isDark) {
        val seed = config.color.customSeedArgb?.let { Color(it) }
            ?: Color(config.color.palette.primary)
        previewColorScheme(
            seedColor = seed,
            style = config.color.paletteStyle,
            isDark = isDark,
            darkLevel = config.color.darkLevel,
            tintIntensity = TintIntensity.FULL,
        )
    }
}

/**
 * Vista previa grande del creador: rail + página + mini player + letras,
 * todos pintados con el esquema del borrador vía MaterialTheme anidado.
 */
@Composable
internal fun ThemeCreatorPreview(
    config: ThemeConfig,
    modifier: Modifier = Modifier,
) {
    val scheme = creatorPreviewScheme(config)
    MaterialTheme(colorScheme = scheme) {
        Surface(
            modifier = modifier.fillMaxWidth(),
            shape = AppShapes.extraLarge,
            color = MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.onSurface,
            tonalElevation = 0.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(240.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    CreatorRail(modifier = Modifier.width(56.dp).fillMaxHeight())
                    CreatorPage(modifier = Modifier.weight(1f).fillMaxHeight())
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CreatorMiniPlayer(modifier = Modifier.weight(1.2f))
                    CreatorLyrics(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun CreatorRail(modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .clip(AppShapes.large)
            .background(scheme.surfaceContainerLow)
            .border(1.dp, scheme.outlineVariant.copy(alpha = 0.5f), AppShapes.large)
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            repeat(3) {
                Box(Modifier.size(5.dp).clip(CircleShape).background(scheme.onSurfaceVariant))
            }
        }
        Spacer(Modifier.height(4.dp))
        CreatorRailItem(icon = Icons.Rounded.MusicNote, selected = true)
        CreatorRailItem(icon = Icons.Rounded.Favorite, selected = false)
        CreatorRailItem(icon = Icons.Rounded.Shuffle, selected = false)
        Spacer(Modifier.weight(1f))
        Box(Modifier.size(10.dp).clip(CircleShape).background(scheme.primary))
    }
}

@Composable
private fun CreatorRailItem(icon: androidx.compose.ui.graphics.vector.ImageVector, selected: Boolean) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(AppShapes.control)
            .background(if (selected) scheme.primaryContainer else Color.Transparent)
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun CreatorPage(modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .clip(AppShapes.large)
            .background(scheme.surfaceContainerLowest)
            .border(1.dp, scheme.outlineVariant.copy(alpha = 0.4f), AppShapes.large)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(Res.string.settings_preview),
                style = MaterialTheme.typography.titleMediumEmphasized,
                color = scheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Box(Modifier.size(8.dp).clip(CircleShape).background(scheme.onSurfaceVariant))
            Spacer(Modifier.width(6.dp))
            Box(Modifier.size(8.dp).clip(CircleShape).background(scheme.onSurfaceVariant))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            CreatorChip(label = "Pop", selected = true)
            CreatorChip(label = "Rock", selected = false)
            CreatorChip(label = "Indie", selected = false)
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(
                scheme.primaryContainer,
                scheme.secondaryContainer,
                scheme.tertiaryContainer,
            ).forEach { color ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .aspectRatio(1.6f)
                        .clip(AppShapes.medium)
                        .background(color),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = scheme.onSurface.copy(alpha = 0.6f),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            repeat(3) { index ->
                CreatorSongRow(active = index == 0)
            }
        }
    }
}

@Composable
private fun CreatorChip(label: String, selected: Boolean) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = AppShapes.control,
        color = if (selected) scheme.secondaryContainer else scheme.surfaceContainerHigh,
        contentColor = if (selected) scheme.onSecondaryContainer else scheme.onSurfaceVariant,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}

@Composable
private fun CreatorSongRow(active: Boolean) {
    val scheme = MaterialTheme.colorScheme
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(AppShapes.small)
                .background(if (active) scheme.primaryContainer else scheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = if (active) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp),
            )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(if (active) 0.55f else 0.7f)
                    .height(6.dp)
                    .clip(AppShapes.extraSmall)
                    .background(if (active) scheme.primary else scheme.onSurface.copy(alpha = 0.8f)),
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.45f)
                    .height(5.dp)
                    .clip(AppShapes.extraSmall)
                    .background(scheme.onSurfaceVariant.copy(alpha = 0.8f)),
            )
        }
        Icon(
            imageVector = Icons.Rounded.Favorite,
            contentDescription = null,
            tint = scheme.tertiary,
            modifier = Modifier.size(14.dp),
        )
    }
}

@Composable
private fun CreatorMiniPlayer(modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .clip(AppShapes.large)
            .background(scheme.surfaceContainer)
            .border(1.dp, scheme.outlineVariant.copy(alpha = 0.5f), AppShapes.large)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(AppShapes.small)
                .background(scheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = scheme.onPrimaryContainer,
                modifier = Modifier.size(18.dp),
            )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.85f)
                    .height(6.dp)
                    .clip(AppShapes.extraSmall)
                    .background(scheme.onSurface.copy(alpha = 0.85f)),
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = formatClock(42_000L),
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(4.dp)
                        .clip(AppShapes.control)
                        .background(scheme.onSurface.copy(alpha = 0.16f)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.4f)
                            .height(4.dp)
                            .background(scheme.primary),
                    )
                }
                Text(
                    text = formatClock(214_000L),
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                )
            }
        }
        Icon(
            imageVector = Icons.Rounded.Shuffle,
            contentDescription = null,
            tint = scheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp),
        )
        Icon(
            imageVector = Icons.Rounded.SkipPrevious,
            contentDescription = null,
            tint = scheme.onSurface,
            modifier = Modifier.size(20.dp),
        )
        Box(
            modifier = Modifier
                .size(width = 44.dp, height = 32.dp)
                .clip(AppShapes.control)
                .background(scheme.primary),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Pause,
                contentDescription = null,
                tint = scheme.onPrimary,
                modifier = Modifier.size(16.dp),
            )
        }
        Icon(
            imageVector = Icons.Rounded.SkipNext,
            contentDescription = null,
            tint = scheme.onSurface,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun CreatorLyrics(modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .clip(AppShapes.large)
            .background(scheme.surfaceContainerLow)
            .border(1.dp, scheme.outlineVariant.copy(alpha = 0.5f), AppShapes.large)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(Res.string.tab_lyrics),
            style = MaterialTheme.typography.titleSmallEmphasized,
            color = scheme.onSurface,
        )
        listOf(0.9f, 0.75f, 0.95f, 0.6f, 0.8f).forEachIndexed { index, widthFraction ->
            Box(
                modifier = Modifier
                    .fillMaxWidth(widthFraction)
                    .height(if (index == 2) 10.dp else 8.dp)
                    .clip(AppShapes.extraSmall)
                    .background(
                        if (index == 2) {
                            scheme.primary
                        } else {
                            scheme.onSurfaceVariant.copy(alpha = 0.55f)
                        },
                    ),
            )
        }
    }
}
