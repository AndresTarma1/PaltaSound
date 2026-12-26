@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package example.nucleus.ui.screens.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.material.icons.rounded.ExpandLess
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
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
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
import example.nucleus.data.theme.formatThemeColorHex
import example.nucleus.data.theme.parseThemeColorHex
import example.nucleus.ui.themes.applyThemeOverrides
import example.nucleus.generated.resources.Res
import example.nucleus.generated.resources.btn_save
import example.nucleus.generated.resources.cd_close
import example.nucleus.generated.resources.cd_clear
import example.nucleus.generated.resources.color_palette
import example.nucleus.generated.resources.custom_color
import example.nucleus.generated.resources.custom_color_hex
import example.nucleus.generated.resources.liquid_glass_blur
import example.nucleus.generated.resources.liquid_glass_opacity
import example.nucleus.generated.resources.liquid_glass_refraction
import example.nucleus.generated.resources.liquid_glass_specular
import example.nucleus.generated.resources.palette_style
import example.nucleus.generated.resources.reset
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
import example.nucleus.generated.resources.theme_colors_section
import example.nucleus.generated.resources.theme_colors_controls
import example.nucleus.generated.resources.theme_colors_hint
import example.nucleus.generated.resources.theme_colors_page
import example.nucleus.generated.resources.theme_colors_reset_all
import example.nucleus.generated.resources.theme_colors_status
import example.nucleus.generated.resources.theme_colors_surfaces
import example.nucleus.generated.resources.theme_colors_chrome
import example.nucleus.generated.resources.cd_clear
import example.nucleus.themes.ThemeFilesService
import example.nucleus.ui.components.CornerStyleDiagram
import example.nucleus.ui.components.VisualChoiceCard
import example.nucleus.ui.components.common.PButton
import example.nucleus.ui.components.common.PButtonIcon
import example.nucleus.ui.components.common.PButtonPill
import example.nucleus.ui.components.common.PButtonText
import example.nucleus.ui.components.formatClock
import example.nucleus.ui.screens.shared.displayName
import example.nucleus.ui.themes.AppShapes
import example.nucleus.ui.themes.applyThemeOverrides
import example.nucleus.utils.LocalAnimationsEnabled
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
    var expandedToken by rememberSaveable { mutableStateOf<String?>(null) }
    val appliedMessage = stringResource(Res.string.theme_creator_applied)
    val savedMessage = stringResource(Res.string.themes_saved_note)
    val previewScheme = creatorPreviewScheme(draft)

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
                                previewScheme = previewScheme,
                                onUpdate = ::updateDraft,
                                onOpenSeedPicker = { showSeedDialog = true },
                                expandedToken = expandedToken,
                                onExpand = { expandedToken = it },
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
                                ThemeCreatorPreview(scheme = previewScheme, editingToken = expandedToken)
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
                                previewScheme = previewScheme,
                                onUpdate = ::updateDraft,
                                onOpenSeedPicker = { showSeedDialog = true },
                                expandedToken = expandedToken,
                                onExpand = { expandedToken = it },
                            )
                            ThemeCreatorPreviewLabel()
                            ThemeCreatorPreview(scheme = previewScheme, editingToken = expandedToken)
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
    previewScheme: ColorScheme,
    onUpdate: (transform: (ThemeConfig) -> ThemeConfig) -> Unit,
    onOpenSeedPicker: () -> Unit,
    expandedToken: String?,
    onExpand: (String?) -> Unit,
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

        ThemeCreatorColorsSection(
            overrides = draft.color.colorOverrides,
            scheme = previewScheme,
            expandedToken = expandedToken,
            onExpand = onExpand,
            onChange = { key, hex ->
                onUpdate { it.copy(color = it.color.copy(colorOverrides = it.color.colorOverrides + (key to hex))) }
            },
            onClear = { key ->
                onUpdate { it.copy(color = it.color.copy(colorOverrides = it.color.colorOverrides - key)) }
            },
            onResetAll = {
                onUpdate { it.copy(color = it.color.copy(colorOverrides = emptyMap())) }
            },
        )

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
) {    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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

/**
 * Resaltado del token en edición: borde pulsante sobre los componentes de la
 * preview que usan ese color, para que "mover un color" muestre qué pinta.
 */
@Composable
private fun Modifier.tokenGlow(active: Boolean): Modifier {
    if (!active) return this
    val color = MaterialTheme.colorScheme.tertiary
    val animationsEnabled = LocalAnimationsEnabled.current
    val pulse = if (animationsEnabled) {
        val transition = rememberInfiniteTransition(label = "tokenGlow")
        val alpha by transition.animateFloat(
            initialValue = 0.4f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(650), RepeatMode.Reverse),
            label = "tokenGlowAlpha",
        )
        alpha
    } else {
        1f
    }
    return drawWithContent {
        drawContent()
        drawRoundRect(
            color = color.copy(alpha = pulse),
            cornerRadius = CornerRadius(10.dp.toPx()),
            style = Stroke(width = 3.dp.toPx()),
        )
    }
}

// ------------------------------------------------------------------ preview

/** Esquema de preview del borrador (mismo pipeline que el tema real). */
@Composable
internal fun creatorPreviewScheme(config: ThemeConfig): ColorScheme {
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
        ).applyThemeOverrides(config.color.colorOverrides)
    }
}

/** Color del esquema que respalda cada token de override. */
private fun ColorScheme.tokenColor(key: String): Color = when (key) {
    "background" -> background
    "on_background" -> onBackground
    "surface" -> surface
    "surface_dim" -> surfaceDim
    "surface_bright" -> surfaceBright
    "surface_container_lowest" -> surfaceContainerLowest
    "surface_container_low" -> surfaceContainerLow
    "surface_container" -> surfaceContainer
    "surface_container_high" -> surfaceContainerHigh
    "surface_container_highest" -> surfaceContainerHighest
    "surface_variant" -> surfaceVariant
    "on_surface" -> onSurface
    "on_surface_variant" -> onSurfaceVariant
    "inverse_surface" -> inverseSurface
    "inverse_on_surface" -> inverseOnSurface
    "inverse_primary" -> inversePrimary
    "outline" -> outline
    "outline_variant" -> outlineVariant
    "scrim" -> scrim
    "primary" -> primary
    "on_primary" -> onPrimary
    "primary_container" -> primaryContainer
    "on_primary_container" -> onPrimaryContainer
    "secondary" -> secondary
    "on_secondary" -> onSecondary
    "secondary_container" -> secondaryContainer
    "on_secondary_container" -> onSecondaryContainer
    "tertiary" -> tertiary
    "on_tertiary" -> onTertiary
    "tertiary_container" -> tertiaryContainer
    "on_tertiary_container" -> onTertiaryContainer
    "error" -> error
    "on_error" -> onError
    "error_container" -> errorContainer
    "on_error_container" -> onErrorContainer
    "chrome_surface" -> surfaceContainer
    else -> background
}

/** Grupos de tokens del modo experto, al estilo del creator de Sonora. */
private val themeColorTokenGroups = listOf(
    Triple(
        Res.string.theme_colors_page,
        "page_and_text",
        listOf(
            "background", "on_background", "surface_variant", "on_surface_variant",
            "outline", "outline_variant",
        ),
    ),
    Triple(
        Res.string.theme_colors_controls,
        "controls",
        listOf(
            "primary", "on_primary", "primary_container", "on_primary_container",
            "secondary", "on_secondary", "secondary_container", "on_secondary_container",
            "tertiary", "on_tertiary", "tertiary_container", "on_tertiary_container",
        ),
    ),
    Triple(
        Res.string.theme_colors_surfaces,
        "surfaces",
        listOf(
            "surface", "surface_container_lowest", "surface_container_low",
            "surface_container", "surface_container_high", "surface_container_highest",
            "inverse_surface", "inverse_on_surface",
        ),
    ),
    Triple(
        Res.string.theme_colors_chrome,
        "chrome",
        listOf("chrome_surface", "scrim"),
    ),
    Triple(
        Res.string.theme_colors_status,
        "status",
        listOf("error", "on_error", "error_container", "on_error_container"),
    ),
)

/**
 * Sección "Colores" del modo experto: cada token muestra el color que saldría
 * del esquema y, si hay override, el hex puesto a mano. Al pulsar se despliega
 * el editor inline debajo de la fila (presets + RGB + hex), con los cambios
 * aplicándose en vivo sobre el borrador y toda la preview.
 */
@Composable
private fun ThemeCreatorColorsSection(
    overrides: Map<String, String>,
    scheme: ColorScheme,
    expandedToken: String?,
    onExpand: (String?) -> Unit,
    onChange: (key: String, hex: String) -> Unit,
    onClear: (String) -> Unit,
    onResetAll: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(Res.string.theme_colors_section),
                style = MaterialTheme.typography.titleSmallEmphasized,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            if (overrides.isNotEmpty()) {
                PButtonPill(
                    onClick = onResetAll,
                    text = stringResource(Res.string.theme_colors_reset_all),
                )
            }
        }
        Text(
            text = stringResource(Res.string.theme_colors_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        themeColorTokenGroups.forEach { (titleRes, _, tokens) ->
            Text(
                text = stringResource(titleRes),
                style = MaterialTheme.typography.labelLargeEmphasized,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                tokens.forEach { key ->
                    val expanded = key == expandedToken
                    ThemeTokenRow(
                        key = key,
                        value = scheme.tokenColor(key),
                        overrideHex = overrides[key],
                        expanded = expanded,
                        onToggle = { onExpand(if (expanded) null else key) },
                        onClear = { onClear(key) },
                    )
                    if (expanded) {
                        ThemeTokenEditor(
                            key = key,
                            schemeColor = scheme.tokenColor(key),
                            overrideHex = overrides[key],
                            onChange = onChange,
                            onClear = { onClear(key) },
                            onCollapse = { onExpand(null) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ThemeTokenRow(
    key: String,
    value: Color,
    overrideHex: String?,
    expanded: Boolean,
    onToggle: () -> Unit,
    onClear: () -> Unit,
) {
    Surface(
        onClick = onToggle,
        shape = MaterialTheme.shapes.large,
        color = if (expanded) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        contentColor = if (expanded) {
            MaterialTheme.colorScheme.onSecondaryContainer
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(value)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = key,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = overrideHex ?: "auto",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (overrideHex != null) {
                        if (expanded) {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        } else {
                            MaterialTheme.colorScheme.primary
                        }
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
            if (overrideHex != null) {
                PButtonIcon(onClick = onClear, modifier = Modifier.size(32.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(Res.string.cd_clear),
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            PButtonIcon(onClick = onToggle, modifier = Modifier.size(32.dp)) {
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.DesignServices,
                    contentDescription = key,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

/**
 * Editor inline del token (desplegado bajo su fila): presets + RGB + hex con
 * los cambios aplicándose en vivo sobre el borrador. "Restablecer" vuelve al
 * color del esquema (quita el override) y "Listo" colapsa conservándolo.
 */
@Composable
private fun ThemeTokenEditor(
    key: String,
    schemeColor: Color,
    overrideHex: String?,
    onChange: (key: String, hex: String) -> Unit,
    onClear: () -> Unit,
    onCollapse: () -> Unit,
) {
    var draftColor by remember(key) {
        mutableStateOf(overrideHex?.let { parseThemeColorHex(it)?.let(::Color) } ?: schemeColor)
    }
    var r by remember(key) { mutableFloatStateOf(((draftColor.toArgb() shr 16) and 0xFF).toFloat()) }
    var g by remember(key) { mutableFloatStateOf(((draftColor.toArgb() shr 8) and 0xFF).toFloat()) }
    var b by remember(key) { mutableFloatStateOf((draftColor.toArgb() and 0xFF).toFloat()) }
    var hex by remember(key) {
        mutableStateOf(formatThemeColorHex(draftColor.toArgb().toLong() and 0xFFFFFFFFL))
    }

    fun push(c: Color) {
        draftColor = c
        val argb = c.toArgb()
        r = ((argb shr 16) and 0xFF).toFloat()
        g = ((argb shr 8) and 0xFF).toFloat()
        b = (argb and 0xFF).toFloat()
        hex = formatThemeColorHex(argb.toLong() and 0xFFFFFFFFL)
        onChange(key, hex)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .border(
                1.dp,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                MaterialTheme.shapes.large,
            )
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Presets como punto de partida (los de la paleta).
        ThemePalette.entries.chunked(5).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { preset ->
                    val c = Color(preset.primary)
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(c)
                            .border(
                                width = if (draftColor == c) 3.dp else 1.dp,
                                color = if (draftColor == c) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant
                                },
                                shape = CircleShape,
                            )
                            .clickable { push(c) },
                    )
                }
            }
        }
        ThemeTokenChannelRow("R", r, Color(0xFFE53935)) { value ->
            r = value
            push(Color(red = r.toInt(), green = g.toInt(), blue = b.toInt()))
        }
        ThemeTokenChannelRow("G", g, Color(0xFF43A047)) { value ->
            g = value
            push(Color(red = r.toInt(), green = g.toInt(), blue = b.toInt()))
        }
        ThemeTokenChannelRow("B", b, Color(0xFF1E88E5)) { value ->
            b = value
            push(Color(red = r.toInt(), green = g.toInt(), blue = b.toInt()))
        }
        OutlinedTextField(
            value = hex,
            onValueChange = {
                hex = it
                parseThemeColorHex(it)?.let { argb -> push(Color(argb)) }
            },
            label = { Text(stringResource(Res.string.custom_color_hex)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
        ) {
            PButtonText(onClick = {
                onClear()
                draftColor = schemeColor
                val argb = schemeColor.toArgb()
                r = ((argb shr 16) and 0xFF).toFloat()
                g = ((argb shr 8) and 0xFF).toFloat()
                b = (argb and 0xFF).toFloat()
                hex = formatThemeColorHex(argb.toLong() and 0xFFFFFFFFL)
            }) {
                Text(stringResource(Res.string.reset))
            }
            PButton(onClick = onCollapse) {
                Text(stringResource(Res.string.btn_save))
            }
        }
    }
}

@Composable
private fun ThemeTokenChannelRow(
    label: String,
    value: Float,
    tint: Color,
    onChange: (Float) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(20.dp),
        )
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = 0f..255f,
            modifier = Modifier.weight(1f),
            colors = SliderDefaults.colors(thumbColor = tint, activeTrackColor = tint),
        )
        Text(
            text = value.toInt().toString(),
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.width(36.dp),
        )
    }
}

/**
 * Vista previa grande del creador: rail + página + mini player + letras,
 * todos pintados con el esquema del borrador vía MaterialTheme anidado.
 */
@Composable
internal fun ThemeCreatorPreview(
    scheme: ColorScheme,
    editingToken: String? = null,
    modifier: Modifier = Modifier,
) {
    val glow = remember(editingToken) {
        { token: String -> token == editingToken }
    }
    MaterialTheme(colorScheme = scheme) {
        Surface(
            modifier = modifier
                .fillMaxWidth()
                .tokenGlow(glow("background")),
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
                    CreatorRail(glow = glow, modifier = Modifier.width(56.dp).fillMaxHeight())
                    CreatorPage(glow = glow, modifier = Modifier.weight(1f).fillMaxHeight())
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CreatorMiniPlayer(glow = glow, modifier = Modifier.weight(1.2f))
                    CreatorLyrics(glow = glow, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun CreatorRail(glow: (String) -> Boolean, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .tokenGlow(glow("chrome_surface"))
            .clip(AppShapes.large)
            .background(scheme.surfaceContainerLow)
            .border(1.dp, scheme.outlineVariant.copy(alpha = 0.5f), AppShapes.large)
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            repeat(3) {
                Box(
                    Modifier
                        .size(5.dp)
                        .tokenGlow(glow("on_surface_variant"))
                        .clip(CircleShape)
                        .background(scheme.onSurfaceVariant),
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        CreatorRailItem(icon = Icons.Rounded.MusicNote, glow = glow, selected = true)
        CreatorRailItem(icon = Icons.Rounded.Favorite, glow = glow, selected = false)
        CreatorRailItem(icon = Icons.Rounded.Shuffle, glow = glow, selected = false)
        Spacer(Modifier.weight(1f))
        Box(
            Modifier
                .size(10.dp)
                .tokenGlow(glow("primary"))
                .clip(CircleShape)
                .background(scheme.primary),
        )
    }
}

@Composable
private fun CreatorRailItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    glow: (String) -> Boolean,
    selected: Boolean,
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .tokenGlow(glow("primary_container"))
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
private fun CreatorPage(glow: (String) -> Boolean, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .tokenGlow(glow("background"))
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
            Box(
                Modifier
                    .size(8.dp)
                    .tokenGlow(glow("on_surface_variant"))
                    .clip(CircleShape)
                    .background(scheme.onSurfaceVariant),
            )
            Spacer(Modifier.width(6.dp))
            Box(
                Modifier
                    .size(8.dp)
                    .tokenGlow(glow("on_surface_variant"))
                    .clip(CircleShape)
                    .background(scheme.onSurfaceVariant),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            CreatorChip(label = "Pop", glow = glow, selected = true)
            CreatorChip(label = "Rock", glow = glow, selected = false)
            CreatorChip(label = "Indie", glow = glow, selected = false)
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(
                "primary_container",
                "secondary_container",
                "tertiary_container",
            ).zip(
                listOf(
                    scheme.primaryContainer,
                    scheme.secondaryContainer,
                    scheme.tertiaryContainer,
                ),
            ).forEach { (token, color) ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .aspectRatio(1.6f)
                        .tokenGlow(glow(token))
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
                CreatorSongRow(glow = glow, active = index == 0)
            }
        }
    }
}

@Composable
private fun CreatorChip(label: String, glow: (String) -> Boolean, selected: Boolean) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = AppShapes.control,
        color = if (selected) scheme.primaryContainer else scheme.secondaryContainer,
        contentColor = if (selected) scheme.onPrimaryContainer else scheme.onSecondaryContainer,
        modifier = Modifier.tokenGlow(glow(if (selected) "primary_container" else "secondary_container")),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}

@Composable
private fun CreatorSongRow(glow: (String) -> Boolean, active: Boolean) {
    val scheme = MaterialTheme.colorScheme
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .tokenGlow(glow("primary_container"))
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
                    .tokenGlow(glow(if (active) "primary" else "on_surface"))
                    .clip(AppShapes.extraSmall)
                    .background(if (active) scheme.primary else scheme.onSurface.copy(alpha = 0.8f)),
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.45f)
                    .height(5.dp)
                    .tokenGlow(glow("on_surface_variant"))
                    .clip(AppShapes.extraSmall)
                    .background(scheme.onSurfaceVariant.copy(alpha = 0.8f)),
            )
        }
        Icon(
            imageVector = Icons.Rounded.Favorite,
            contentDescription = null,
            tint = scheme.tertiary,
            modifier = Modifier
                .size(14.dp)
                .tokenGlow(glow("tertiary")),
        )
    }
}

@Composable
private fun CreatorMiniPlayer(glow: (String) -> Boolean, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .tokenGlow(glow("chrome_surface"))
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
                .tokenGlow(glow("primary_container"))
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
                    .tokenGlow(glow("on_surface"))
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
                            .tokenGlow(glow("primary"))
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
            modifier = Modifier
                .size(16.dp)
                .tokenGlow(glow("on_surface_variant")),
        )
        Icon(
            imageVector = Icons.Rounded.SkipPrevious,
            contentDescription = null,
            tint = scheme.onSurface,
            modifier = Modifier
                .size(20.dp)
                .tokenGlow(glow("on_surface")),
        )
        Box(
            modifier = Modifier
                .size(width = 44.dp, height = 32.dp)
                .tokenGlow(glow("primary"))
                .clip(AppShapes.control)
                .background(scheme.primary),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Pause,
                contentDescription = null,
                tint = scheme.onPrimary,
                modifier = Modifier
                    .size(16.dp)
                    .tokenGlow(glow("on_primary")),
            )
        }
        Icon(
            imageVector = Icons.Rounded.SkipNext,
            contentDescription = null,
            tint = scheme.onSurface,
            modifier = Modifier
                .size(20.dp)
                .tokenGlow(glow("on_surface")),
        )
    }
}

@Composable
private fun CreatorLyrics(glow: (String) -> Boolean, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .tokenGlow(glow("surface_container_low"))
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
                    .tokenGlow(glow(if (index == 2) "primary" else "on_surface_variant"))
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
