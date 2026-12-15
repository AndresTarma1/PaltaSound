package example.nucleus.ui.screens.settings
import example.nucleus.ui.components.common.PButtonToggle

import example.nucleus.ui.components.common.PButton
import example.nucleus.ui.components.common.PButtonText
import example.nucleus.ui.components.common.PButtonIcon
import example.nucleus.ui.components.common.PButtonPill

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.*
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import com.alorma.compose.settings.ui.SettingsGroup
import com.alorma.compose.settings.ui.expressive.SettingsMenuLink
import com.alorma.compose.settings.ui.expressive.SettingsSwitch
import example.nucleus.ui.screens.shared.displayName
import example.nucleus.ui.themes.AppShapes
import example.nucleus.ui.components.glass.GlassAlertDialog
import example.nucleus.ui.components.glass.LocalLiquidGlass
import example.nucleus.ui.components.glass.LocalLiquidGlassCanToggleLive
import example.nucleus.data.repository.*
import example.nucleus.viewmodels.AppearanceSettingsViewModel
import example.nucleus.generated.resources.*
import example.nucleus.ui.components.context.SongMenuAction
import example.nucleus.ui.components.RailStyleDiagram
import example.nucleus.ui.components.VisualChoiceGrid
import example.nucleus.ui.components.label
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import kotlin.math.roundToInt



@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AppearanceSettingsGroup() {
    val colors = LocalSettingsColors.current
    val viewModel: AppearanceSettingsViewModel = koinInject()
    val themeConfigRepository: ThemeConfigRepository = koinInject()
    val themeConfig by themeConfigRepository.config.collectAsState()
    val shellScope = rememberCoroutineScope()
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
    val appBackgroundStyle by viewModel.appBackgroundStyle.collectAsState()
    val liquidGlassEnabled by viewModel.liquidGlassEnabled.collectAsState()
    val blurEffectEnabled by viewModel.blurEffectEnabled.collectAsState()
    val canToggleLiquidGlassLive = LocalLiquidGlassCanToggleLive.current
    var showCustomColor by remember { mutableStateOf(false) }
    var showGlassRestartNotice by remember { mutableStateOf(false) }

    val glass = LocalLiquidGlass.current
    val layout by viewModel.layoutMode.collectAsState()
    val scale by viewModel.uiScale.collectAsState()
    val animations by viewModel.animationsEnabled.collectAsState()
    val horizontalScrollMode by viewModel.horizontalScrollMode.collectAsState()
    val tintIntensity by viewModel.tintIntensity.collectAsState()
    val uiDensity by viewModel.uiDensity.collectAsState()
    val railAutoHide by viewModel.navigationRailAutoHide.collectAsState()
    val railTranslucent by viewModel.navigationRailTranslucent.collectAsState()


    var showThemeDropdown by remember { mutableStateOf(false) }
    var showDarkLevelDropdown by remember { mutableStateOf(false) }
    var showLayoutDropdown by remember { mutableStateOf(false) }
    var showCornerStyleDropdown by remember { mutableStateOf(false) }
    var showHorizontalScrollDropdown by remember { mutableStateOf(false) }
    var showTintIntensityDropdown by remember { mutableStateOf(false) }
    var showUiDensityDropdown by remember { mutableStateOf(false) }
    var showAppBackgroundDropdown by remember { mutableStateOf(false) }
    SettingsGroup(
        title = {
            Text(
                stringResource(Res.string.theme),
                style = MaterialTheme.typography.titleMediumEmphasized,
            )
        },
        colors = colors,
    ) {
        DropdownSelector(
            label = stringResource(Res.string.theme),
            icon = Icons.Rounded.DarkMode,
            currentValue = themeMode.displayName(),
            expanded = showThemeDropdown,
            onExpandedChange = { showThemeDropdown = it },
            segmentedShape = ListItemDefaults.segmentedShapes(index = 0, count = 2),
            options = ThemeMode.entries.map { it to it.displayName() },
            isSelected = { it == themeMode },
            onSelect = { viewModel.setThemeMode(it); showThemeDropdown = false },
        )
        DropdownSelector(
            label = stringResource(Res.string.settings_dark_level),
            icon = Icons.Rounded.Contrast,
            currentValue = darkLevel.displayName(),
            expanded = showDarkLevelDropdown,
            onExpandedChange = { showDarkLevelDropdown = it },
            segmentedShape = ListItemDefaults.segmentedShapes(index = 1, count = 2),
            options = DarkLevel.entries.map { it to it.displayName() },
            isSelected = { it == darkLevel },
            onSelect = { viewModel.setDarkLevel(it); showDarkLevelDropdown = false },
        )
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
        SingleChoiceRow(
            label = stringResource(Res.string.color_palette),
            icon = Icons.Rounded.Palette,
            currentValue = if (customSeed != 0) {
                "#" + "%06X".format(0xFFFFFF and customSeed)
            } else {
                themePalette.displayName()
            },
            segmentedShape = ListItemDefaults.segmentedShapes(index = 0, count = 6),
            options = ThemePalette.entries.map { it to it.displayName() },
            isSelected = { it == themePalette },
            onSelect = { viewModel.setThemePalette(it) },
            swatchFor = { Color(it.primary) },
            enabled = customSeed == 0 && !systemAccentColorEnabled,
        )
        SingleChoiceRow(
            label = stringResource(Res.string.palette_style),
            icon = Icons.Rounded.Style,
            currentValue = themePaletteStyle.displayName(),
            segmentedShape = ListItemDefaults.segmentedShapes(index = 1, count = 6),
            options = ThemePaletteStyle.entries.map { it to it.displayName() },
            isSelected = { it == themePaletteStyle },
            onSelect = { viewModel.setThemePaletteStyle(it) },
            enabled = !systemAccentColorEnabled,
        )
        // Color libre: abre el picker (presets + RGB + hex). Si hay custom,
        // manda sobre la paleta de arriba.
        CustomColorRow(
            currentSeed = customSeed,
            fallbackColor = Color(themePalette.primary),
            segmentedShape = ListItemDefaults.segmentedShapes(index = 2, count = 6),
            enabled = !systemAccentColorEnabled,
            onOpen = { showCustomColor = true },
        )
        val dynamicRowEnabled = !systemAccentColorEnabled
        Box(
            modifier = if (dynamicRowEnabled) Modifier else Modifier.alpha(0.55f),
        ) {
            SettingsSwitch(
                icon = { Icon(Icons.Rounded.ColorLens, null) },
                title = { Text(stringResource(Res.string.dynamic_colors)) },
                shapes = ListItemDefaults.segmentedShapes(index = 3, count = 6),
                // Conserva la tarjeta al deshabilitarse: el color disabled nativo
                // se confunde con el fondo y la fila parece transparente.
                colors = if (dynamicRowEnabled) colors else colors.copy(
                    disabledContainerColor = colors.containerColor,
                    disabledContentColor = colors.contentColor,
                    disabledLeadingContentColor = colors.leadingContentColor,
                    disabledTrailingContentColor = colors.trailingContentColor,
                    disabledOverlineContentColor = colors.overlineContentColor,
                    disabledSupportingContentColor = colors.supportingContentColor,
                ),
                state = dynamicColor,
                enabled = dynamicRowEnabled,
                onCheckedChange = { viewModel.setDynamicColorFromArtwork(it) }
            )
        }
        SettingsSwitch(
            icon = { Icon(Icons.Rounded.Palette, null) },
            title = { Text(stringResource(Res.string.system_accent_color)) },
            subtitle = { Text(stringResource(Res.string.system_accent_color_subtitle)) },
            shapes = ListItemDefaults.segmentedShapes(index = 4, count = 6),
            colors = colors,
            state = systemAccentColorEnabled,
            enabled = systemAccentSupported,
            onCheckedChange = { viewModel.setUseSystemAccentColor(it) }
        )
        DropdownSelector(
            label = stringResource(Res.string.tint_intensity),
            icon = Icons.Rounded.Colorize,
            currentValue = tintIntensity.displayName(),
            expanded = showTintIntensityDropdown,
            onExpandedChange = { showTintIntensityDropdown = it },
            segmentedShape = ListItemDefaults.segmentedShapes(index = 5, count = 6),
            options = TintIntensity.entries.map { it to it.displayName() },
            isSelected = { it == tintIntensity },
            onSelect = { viewModel.setTintIntensity(it); showTintIntensityDropdown = false },
        )
    }
    SettingsGroup(
        title = {
            Text(
                stringResource(Res.string.settings_sec_layout_corners),
                style = MaterialTheme.typography.titleMediumEmphasized,
            )
        },
        colors = colors,
    ) {
        DropdownSelector(
            label = stringResource(Res.string.settings_layout),
            icon = Icons.Rounded.Dashboard,
            currentValue = layoutMode.displayName(),
            expanded = showLayoutDropdown,
            onExpandedChange = { showLayoutDropdown = it },
            segmentedShape = ListItemDefaults.segmentedShapes(index = 0, count = 4),
            options = listOf(LayoutMode.ATTACHED, LayoutMode.SQUARE).map { it to it.displayName() },
            isSelected = { it == layoutMode },
            onSelect = { viewModel.setLayoutMode(it); showLayoutDropdown = false },
        )
        DropdownSelector(
            label = stringResource(Res.string.settings_corner_style),
            icon = Icons.Rounded.RoundedCorner,
            currentValue = cornerStyle.displayName(),
            expanded = showCornerStyleDropdown,
            onExpandedChange = { showCornerStyleDropdown = it },
            segmentedShape = ListItemDefaults.segmentedShapes(index = 1, count = 4),
            options = CornerStyle.entries.map { it to it.displayName() },
            isSelected = { it == cornerStyle },
            onSelect = { viewModel.setCornerStyle(it); showCornerStyleDropdown = false },
        )
        DropdownSelector(
            label = stringResource(Res.string.horizontal_scroll_mode),
            icon = Icons.Rounded.SwapHoriz,
            currentValue = horizontalScrollMode.displayName(),
            expanded = showHorizontalScrollDropdown,
            onExpandedChange = { showHorizontalScrollDropdown = it },
            segmentedShape = ListItemDefaults.segmentedShapes(index = 2, count = 4),
            options = HorizontalScrollMode.entries.map { it to it.displayName() },
            isSelected = { it == horizontalScrollMode },
            onSelect = { viewModel.setHorizontalScrollMode(it); showHorizontalScrollDropdown = false },
        )
        DropdownSelector(
            label = stringResource(Res.string.ui_density),
            icon = Icons.Rounded.DensitySmall,
            currentValue = uiDensity.displayName(),
            expanded = showUiDensityDropdown,
            onExpandedChange = { showUiDensityDropdown = it },
            segmentedShape = ListItemDefaults.segmentedShapes(index = 3, count = 4),
            options = UiDensity.entries.map { it to it.displayName() },
            isSelected = { it == uiDensity },
            onSelect = { viewModel.setUiDensity(it); showUiDensityDropdown = false },
        )
    }
    SettingsGroup(
        title = {
            Text(
                stringResource(Res.string.design_app_background),
                style = MaterialTheme.typography.titleMediumEmphasized,
            )
        },
        colors = colors,
    ) {
        DropdownSelector(
            label = stringResource(Res.string.app_background_style),
            icon = Icons.Rounded.Wallpaper,
            currentValue = if (liquidGlassEnabled) {
                stringResource(Res.string.background_locked_by_glass)
            } else {
                appBackgroundStyle.displayName()
            },
            expanded = showAppBackgroundDropdown,
            onExpandedChange = { showAppBackgroundDropdown = it },
            segmentedShape = ListItemDefaults.segmentedShapes(index = 0, count = 1),
            options = BackgroundStyle.entries.map { it to it.displayName() },
            isSelected = { it == appBackgroundStyle },
            onSelect = { viewModel.setAppBackgroundStyle(it); showAppBackgroundDropdown = false },
            enabled = !liquidGlassEnabled,
        )
    }
    SettingsGroup(
        title = {
            Text(
                stringResource(Res.string.navigation_rail),
                style = MaterialTheme.typography.titleMediumEmphasized,
            )
        },
        colors = colors,
    ) {
        // Temporal: las posiciones del rail (fijo a la izquierda) y del
        // miniplayer (fijo abajo) están ocultas; solo se elige el estilo.
        val railStyleOptions = NavigationRailStyle.entries
        Text(
            stringResource(Res.string.navigation_rail_style),
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.padding(top = 4.dp, bottom = 10.dp),
        )
        VisualChoiceGrid(
            count = railStyleOptions.size,
            selectedIndex = railStyleOptions.indexOf(themeConfig.layout.navigationRailStyle),
            onSelect = { index ->
                shellScope.launch {
                    themeConfigRepository.update { cfg ->
                        cfg.copy(layout = cfg.layout.copy(navigationRailStyle = railStyleOptions[index]))
                    }
                }
            },
            label = { railStyleOptions[it].displayName() },
        ) { RailStyleDiagram(railStyleOptions[it]) }
        if (themeConfig.layout.navigationRailStyle == NavigationRailStyle.FAB) {
            Text(
                stringResource(Res.string.design_rail_fab_note),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        SettingsSwitch(
            icon = { Icon(Icons.Rounded.Label, null) },
            title = { Text(stringResource(Res.string.settings_rail_labels)) },
            shapes = ListItemDefaults.segmentedShapes(index = 0, count = 4),
            colors = colors,
            state = themeConfig.layout.navigationRailAlwaysShowLabel,
            onCheckedChange = { enabled ->
                shellScope.launch {
                    themeConfigRepository.update { cfg ->
                        cfg.copy(layout = cfg.layout.copy(navigationRailAlwaysShowLabel = enabled))
                    }
                }
            },
        )
        SettingsSwitch(
            icon = { Icon(Icons.Rounded.CheckCircle, null) },
            title = { Text(stringResource(Res.string.settings_rail_indicator)) },
            shapes = ListItemDefaults.segmentedShapes(index = 1, count = 4),
            colors = colors,
            state = themeConfig.layout.navigationRailShowIndicator,
            onCheckedChange = { enabled ->
                shellScope.launch {
                    themeConfigRepository.update { cfg ->
                        cfg.copy(layout = cfg.layout.copy(navigationRailShowIndicator = enabled))
                    }
                }
            },
        )
        SettingsSwitch(
            icon = { Icon(Icons.Rounded.VisibilityOff, null) },
            title = { Text(stringResource(Res.string.settings_rail_autohide)) },
            subtitle = { Text(stringResource(Res.string.settings_rail_autohide_subtitle)) },
            shapes = ListItemDefaults.segmentedShapes(index = 2, count = 4),
            colors = colors,
            state = railAutoHide,
            onCheckedChange = { viewModel.setNavigationRailAutoHide(it) },
        )
        SettingsSwitch(
            icon = { Icon(Icons.Rounded.BlurOn, null) },
            title = { Text(stringResource(Res.string.settings_rail_translucent)) },
            subtitle = { Text(stringResource(Res.string.settings_rail_translucent_subtitle)) },
            shapes = ListItemDefaults.segmentedShapes(index = 3, count = 4),
            colors = colors,
            state = railTranslucent,
            onCheckedChange = { viewModel.setNavigationRailTranslucent(it) },
        )
    }
    HomeCustomizationSettingsGroup()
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
            shapes = ListItemDefaults.segmentedShapes(index = 0, count = 2),
            colors = colors,
            state = liquidGlassEnabled,
            onCheckedChange = { enabled ->
                // El cristal solo rinde sobre fondo solido: al activarlo se fija
                // y el selector de fondo queda bloqueado (ver DropdownSelector).
                if (enabled) viewModel.setAppBackgroundStyle(BackgroundStyle.SOLID_COLOR)
                viewModel.setLiquidGlassEnabled(enabled)
                // Haze Glass compila sus shaders en el primer frame que dibuja
                // cristal. Si este proceso arranco en material, activarlo en
                // caliente congelaria la ventana: se aplica al reiniciar.
                if (enabled && !canToggleLiquidGlassLive) {
                    showGlassRestartNotice = true
                }
            }
        )
        SettingsSwitch(
            icon = { Icon(Icons.Rounded.BlurCircular, null) },
            title = { Text(stringResource(Res.string.blur_effect)) },
            subtitle = { Text(stringResource(Res.string.blur_effect_subtitle)) },
            shapes = ListItemDefaults.segmentedShapes(index = 1, count = 2),
            colors = colors,
            state = blurEffectEnabled,
            onCheckedChange = { viewModel.setBlurEffectEnabled(it) }
        )
    }
    if (liquidGlassEnabled) {
        LiquidGlassSettings()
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
    segmentedShape: ListItemShapes,
    enabled: Boolean = true,
    onOpen: () -> Unit,
) {
    val colors = LocalSettingsColors.current
    val current = if (currentSeed != 0) Color(currentSeed) else fallbackColor
    Box(modifier = if (enabled) Modifier else Modifier.alpha(0.55f)) {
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
        shapes = segmentedShape,
        colors = colors,
        action = {
            PButtonIcon(onClick = onOpen, enabled = enabled) {
                Icon(Icons.Rounded.ChevronRight, null)
            }
        },
        onClick = { if (enabled) onOpen() },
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
                            .clickable { push(c) },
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


