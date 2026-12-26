package example.nucleus.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.unit.dp
import com.alorma.compose.settings.ui.SettingsGroup
import com.alorma.compose.settings.ui.expressive.SettingsMenuLink
import com.alorma.compose.settings.ui.expressive.SettingsSwitch
import dev.nucleusframework.systemcolor.systemAccentColor
import example.nucleus.data.repository.*
import example.nucleus.generated.resources.*
import example.nucleus.ui.components.CornerStyleDiagram
import example.nucleus.ui.components.VisualChoiceCard
import example.nucleus.ui.components.artwork.LocalArtworkColors
import example.nucleus.ui.components.common.PButton
import example.nucleus.ui.components.common.PButtonText
import example.nucleus.ui.components.common.PButtonIcon
import example.nucleus.ui.components.glass.GlassAlertDialog
import example.nucleus.ui.components.glass.LocalLiquidGlassCanToggleLive
import example.nucleus.ui.screens.shared.displayName
import example.nucleus.ui.themes.AppShapes
import example.nucleus.viewmodels.AppearanceSettingsViewModel
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

private enum class AppearanceTab {
    THEME_COLOR,
    LAYOUT,
    EFFECTS,
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AppearanceSettingsGroup() {
    val colors = LocalSettingsColors.current
    val viewModel: AppearanceSettingsViewModel = koinInject()
    val themeMode by viewModel.themeMode.collectAsState()
    val darkLevel by viewModel.darkLevel.collectAsState()
    val layoutMode by viewModel.layoutMode.collectAsState()
    val cornerStyle by viewModel.cornerStyle.collectAsState()
    val themePalette by viewModel.themePalette.collectAsState()
    val themePaletteStyle by viewModel.themePaletteStyle.collectAsState()
    val customSeed by viewModel.customSeedColor.collectAsState()
    val dynamicColor by viewModel.dynamicColorFromArtwork.collectAsState()
    val systemAccentColorEnabled by viewModel.useSystemAccentColor.collectAsState()
    val systemAccentSupported = remember { dev.nucleusframework.systemcolor.isSystemAccentColorSupported() }
    val liquidGlassEnabled by viewModel.liquidGlassEnabled.collectAsState()
    val canToggleLiquidGlassLive = LocalLiquidGlassCanToggleLive.current
    var showCustomColor by remember { mutableStateOf(false) }
    var showGlassRestartNotice by remember { mutableStateOf(false) }

    val horizontalScrollMode by viewModel.horizontalScrollMode.collectAsState()
    val tintIntensity by viewModel.tintIntensity.collectAsState()
    val uiDensity by viewModel.uiDensity.collectAsState()

    var showPaletteStyleDropdown by remember { mutableStateOf(false) }
    var appearanceTab by remember { mutableStateOf(AppearanceTab.THEME_COLOR) }
    SettingsTabBar(
        tabs = listOf(
            AppearanceTab.THEME_COLOR to stringResource(Res.string.settings_tab_theme_color),
            AppearanceTab.LAYOUT to stringResource(Res.string.settings_tab_layout),
            AppearanceTab.EFFECTS to stringResource(Res.string.settings_tab_effects),
        ),
        selected = appearanceTab,
        onSelect = { appearanceTab = it },
    )
    when (appearanceTab) {
        AppearanceTab.THEME_COLOR -> {
            val osAccent = systemAccentColor()
            val artworkColors = LocalArtworkColors.current
            val isDarkTheme = when (themeMode) {
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
                else -> isSystemInDarkTheme()
            }
            val colorSource = colorSourceOf(systemAccentColorEnabled, dynamicColor)
            val previewSeed = previewSeedColor(
                source = colorSource,
                systemAccent = if (systemAccentSupported) osAccent else null,
                artworkColors = artworkColors,
                customSeed = customSeed,
                palette = themePalette,
            )
            val previewScheme = remember(previewSeed, themePaletteStyle, isDarkTheme, darkLevel, tintIntensity) {
                previewColorScheme(
                    seedColor = previewSeed,
                    style = themePaletteStyle,
                    isDark = isDarkTheme,
                    darkLevel = darkLevel,
                    tintIntensity = tintIntensity,
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                // Vista previa en vivo: usa el mismo pipeline que el tema real.
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(Res.string.settings_preview),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                    ThemePreviewCard(scheme = previewScheme)
                }

                SettingsGroup(
                    title = {
                        Text(
                            stringResource(Res.string.theme),
                            style = MaterialTheme.typography.titleMediumEmphasized,
                        )
                    },
                    colors = colors,
                ) {
                    SettingsSubLabel(stringResource(Res.string.settings_mode))
                    SettingsSegmentedRow(
                        options = ThemeMode.entries,
                        selected = themeMode,
                        label = { it.displayName() },
                        leading = { mode ->
                            Icon(
                                imageVector = when (mode) {
                                    ThemeMode.SYSTEM -> Icons.Rounded.BrightnessAuto
                                    ThemeMode.DARK -> Icons.Rounded.DarkMode
                                    ThemeMode.LIGHT -> Icons.Rounded.LightMode
                                },
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                        onSelect = viewModel::setThemeMode,
                    )
                    if (themeMode != ThemeMode.LIGHT) {
                        SettingsSubLabel(stringResource(Res.string.settings_dark_level))
                        SettingsSegmentedRow(
                            options = DarkLevel.entries,
                            selected = darkLevel,
                            label = { it.displayName() },
                            trailing = { level ->
                                DarkLevelSwatch(
                                    level = level,
                                    seed = previewSeed,
                                    style = themePaletteStyle,
                                    tintIntensity = tintIntensity,
                                )
                            },
                            onSelect = viewModel::setDarkLevel,
                        )
                    }
                }

                SettingsGroup(
                    title = {
                        Text(
                            stringResource(Res.string.settings_sec_color),
                            style = MaterialTheme.typography.titleMediumEmphasized,
                        )
                    },
                    colors = colors,
                ) {
                    SettingsSubLabel(stringResource(Res.string.settings_color_source))
                    SettingsSegmentedRow(
                        options = ColorSource.entries,
                        selected = colorSource,
                        label = { it.displayName() },
                        leading = { source ->
                            Icon(
                                imageVector = source.icon(),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                        enabled = { it != ColorSource.SYSTEM || systemAccentSupported },
                        onSelect = { source ->
                            when (source) {
                                ColorSource.SYSTEM -> {
                                    viewModel.setUseSystemAccentColor(true)
                                    viewModel.setDynamicColorFromArtwork(false)
                                }
                                ColorSource.ARTWORK -> {
                                    viewModel.setUseSystemAccentColor(false)
                                    viewModel.setDynamicColorFromArtwork(true)
                                }
                                ColorSource.PALETTE -> {
                                    viewModel.setUseSystemAccentColor(false)
                                    viewModel.setDynamicColorFromArtwork(false)
                                }
                            }
                        },
                    )
                    Text(
                        text = colorSource.subtitle(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 6.dp),
                    )

                    if (colorSource == ColorSource.PALETTE) {
                        SettingsSubLabel(
                            stringResource(Res.string.color_palette),
                            modifier = Modifier.padding(top = 10.dp),
                        )
                        PaletteSwatchRow(
                            palettes = ThemePalette.entries,
                            selectedPalette = themePalette,
                            customSeed = customSeed,
                            fallbackColor = Color(themePalette.primary),
                            onSelectPalette = { palette ->
                                viewModel.setThemePalette(palette)
                                // Elegir una paleta manda: si había color propio activo, se libera.
                                if (customSeed != 0) viewModel.clearCustomSeedColor()
                            },
                            onOpenCustom = { showCustomColor = true },
                        )
                        DropdownSelector(
                            label = stringResource(Res.string.palette_style),
                            icon = Icons.Rounded.Style,
                            currentValue = themePaletteStyle.displayName(),
                            expanded = showPaletteStyleDropdown,
                            onExpandedChange = { showPaletteStyleDropdown = it },
                            options = ThemePaletteStyle.entries.map { it to it.displayName() },
                            isSelected = { it == themePaletteStyle },
                            onSelect = { viewModel.setThemePaletteStyle(it); showPaletteStyleDropdown = false },
                        )
                        CustomColorRow(
                            currentSeed = customSeed,
                            fallbackColor = Color(themePalette.primary),
                            onOpen = { showCustomColor = true },
                        )
                    }

                    SettingsSubLabel(
                        stringResource(Res.string.tint_intensity),
                        modifier = Modifier.padding(top = 10.dp),
                    )
                    SettingsSegmentedRow(
                        options = TintIntensity.entries,
                        selected = tintIntensity,
                        label = { it.displayName() },
                        onSelect = viewModel::setTintIntensity,
                    )
                }
            }
        }
        AppearanceTab.LAYOUT -> {
            SettingsGroup(
                title = {
                    Text(
                        stringResource(Res.string.settings_sec_layout_corners),
                        style = MaterialTheme.typography.titleMediumEmphasized,
                    )
                },
                colors = colors,
            ) {
                SettingsSubLabel(stringResource(Res.string.settings_layout))
                SettingsSegmentedRow(
                    options = listOf(LayoutMode.ATTACHED, LayoutMode.SQUARE),
                    selected = layoutMode,
                    label = { it.displayName() },
                    onSelect = viewModel::setLayoutMode,
                )
                SettingsSubLabel(stringResource(Res.string.settings_corner_style))
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CornerStyle.entries.forEach { style ->
                        VisualChoiceCard(
                            label = style.displayName(),
                            selected = style == cornerStyle,
                            modifier = Modifier
                                .width(96.dp)
                                .pointerHoverIcon(PointerIcon.Hand),
                            diagramHeight = 44.dp,
                            onClick = { viewModel.setCornerStyle(style) },
                        ) {
                            CornerStyleDiagram(style)
                        }
                    }
                }
                SettingsSubLabel(stringResource(Res.string.horizontal_scroll_mode))
                SettingsSegmentedRow(
                    options = HorizontalScrollMode.entries,
                    selected = horizontalScrollMode,
                    label = { it.displayName() },
                    onSelect = viewModel::setHorizontalScrollMode,
                )
                SettingsSubLabel(stringResource(Res.string.ui_density))
                SettingsSegmentedRow(
                    options = UiDensity.entries,
                    selected = uiDensity,
                    label = { it.displayName() },
                    onSelect = viewModel::setUiDensity,
                )
            }
        }
        AppearanceTab.EFFECTS -> {
            SettingsGroup(
                title = {
                    Text(
                        stringResource(Res.string.design_section_effects),
                        style = MaterialTheme.typography.titleMediumEmphasized,
                    )
                },
                colors = colors,
            ) {
                SettingsSwitch(
                    icon = { Icon(Icons.Rounded.BlurOn, null) },
                    title = { Text(stringResource(Res.string.liquid_glass_beta)) },
                    subtitle = {
                        Text(
                            if (liquidGlassEnabled && !canToggleLiquidGlassLive) {
                                stringResource(Res.string.liquid_glass_restart_required)
                            } else {
                                stringResource(Res.string.liquid_glass_beta_subtitle)
                            }
                        )
                    },
                    shapes = ListItemDefaults.segmentedShapes(index = 0, count = 1),
                    colors = colors,
                    state = liquidGlassEnabled,
                    onCheckedChange = { enabled ->
                        viewModel.setLiquidGlassEnabled(enabled)
                        // Haze Glass compila sus shaders en el primer frame que dibuja
                        // cristal. Si este proceso arranco en material, activarlo en
                        // caliente congelaria la ventana: se aplica al reiniciar.
                        if (enabled && !canToggleLiquidGlassLive) {
                            showGlassRestartNotice = true
                        }
                    }
                )
            }
            if (liquidGlassEnabled) {
                LiquidGlassSettings()
            }
        }
    }
    if (showCustomColor) {
        val initial = if (customSeed != 0) Color(customSeed) else Color(themePalette.primary)
        CustomColorDialog(
            initial = initial,
            hasCustom = customSeed != 0,
            onSave = { viewModel.setCustomSeedColor(it.toArgb()); showCustomColor = false },
            onReset = { viewModel.clearCustomSeedColor() },
            onDismiss = { showCustomColor = false },
        )
    }

    if (showGlassRestartNotice) {
        GlassAlertDialog(
            onDismissRequest = { showGlassRestartNotice = false },
            title = { Text(stringResource(Res.string.liquid_glass_restart_title)) },
            text = { Text(stringResource(Res.string.liquid_glass_restart_message)) },
            confirmButton = {
                PButtonText(onClick = { showGlassRestartNotice = false }) {
                    Text(stringResource(Res.string.liquid_glass_restart_confirm))
                }
            },
        )
    }
}

/** Fila del color libre: muestra el custom o el de la paleta, abre el picker. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun CustomColorRow(
    currentSeed: Int,
    fallbackColor: Color,
    onOpen: () -> Unit,
) {
    val colors = LocalSettingsColors.current
    val current = if (currentSeed != 0) Color(currentSeed) else fallbackColor
    Box(modifier = Modifier) {
        SettingsMenuLink(
            icon = {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(current)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
                )
            },
            title = { Text(stringResource(Res.string.custom_color)) },
            subtitle = {
                Text(
                    if (currentSeed != 0) "#" + "%06X".format(0xFFFFFF and currentSeed)
                    else stringResource(Res.string.palette_default)
                )
            },
            colors = colors,
            action = {
                PButtonIcon(onClick = onOpen) {
                    Icon(Icons.Rounded.ChevronRight, null)
                }
            },
            onClick = onOpen,
        )
    }
}

/** Picker: presets + sliders RGB + hex. Los presets aplican al acto; RGB/hex con Guardar. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun CustomColorDialog(
    initial: Color,
    hasCustom: Boolean,
    onSave: (Color) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    var draft by remember { mutableStateOf(initial) }
    var hex by remember { mutableStateOf("#" + "%06X".format(0xFFFFFF and initial.toArgb())) }
    var r by remember { mutableFloatStateOf(((initial.toArgb() shr 16) and 0xFF).toFloat()) }
    var g by remember { mutableFloatStateOf(((initial.toArgb() shr 8) and 0xFF).toFloat()) }
    var b by remember { mutableFloatStateOf((initial.toArgb() and 0xFF).toFloat()) }

    fun push(c: Color) {
        draft = c
        val argb = c.toArgb()
        r = ((argb shr 16) and 0xFF).toFloat()
        g = ((argb shr 8) and 0xFF).toFloat()
        b = (argb and 0xFF).toFloat()
        hex = "#" + "%06X".format(0xFFFFFF and argb)
    }

    ResponsiveSettingsDialog(
        onDismiss = onDismiss,
        icon = Icons.Rounded.Palette,
        title = stringResource(Res.string.custom_color),
    ) {
        // Preview
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .clip(AppShapes.large)
                .background(draft),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "#" + "%06X".format(0xFFFFFF and draft.toArgb()),
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
            )
        }
        Spacer(Modifier.height(12.dp))
        // Presets como punto de partida
        Text(
            stringResource(Res.string.color_palette),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        ThemePalette.entries.chunked(5).forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                row.forEach { preset ->
                    val c = Color(preset.primary)
                    val selected = draft.toArgb() == c.toArgb()
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(c)
                            .border(
                                width = if (selected) 3.dp else 1.dp,
                                color = if (selected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outlineVariant,
                                shape = CircleShape,
                            )
                            .clickable { push(c) }
                            .pointerHoverIcon(PointerIcon.Hand),
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
        }
        // RGB
        @Composable
        fun ChannelRow(label: String, value: Float, tint: Color, onChange: (Float) -> Unit) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.width(20.dp),
                )
                Slider(
                    value = value,
                    onValueChange = {
                        onChange(it)
                        push(Color(red = r.toInt(), green = g.toInt(), blue = b.toInt()))
                    },
                    valueRange = 0f..255f,
                    modifier = Modifier.weight(1f),
                    colors = SliderDefaults.colors(thumbColor = tint, activeTrackColor = tint),
                )
                Text(
                    value.toInt().toString(),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.width(36.dp),
                )
            }
        }
        ChannelRow("R", r, Color(0xFFE53935)) { r = it }
        ChannelRow("G", g, Color(0xFF43A047)) { g = it }
        ChannelRow("B", b, Color(0xFF1E88E5)) { b = it }
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = hex,
            onValueChange = {
                hex = it
                parseHexColor(it)?.let { push(it) }
            },
            label = { Text(stringResource(Res.string.custom_color_hex)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
        ) {
            if (hasCustom) {
                PButtonText(onClick = onReset) { Text(stringResource(Res.string.reset)) }
            }
            PButton(onClick = { onSave(draft) }) { Text(stringResource(Res.string.btn_save)) }
        }
    }
}

private fun parseHexColor(text: String): Color? {
    val clean = text.trim().removePrefix("#").removePrefix("0x")
    if (clean.length != 6 && clean.length != 8) return null
    val value = clean.toLongOrNull(16) ?: return null
    val argb = if (clean.length == 6) (0xFF000000L or value).toInt() else value.toInt()
    return Color(argb)
}
