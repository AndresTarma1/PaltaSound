@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package example.nucleus.ui.screens.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlexBox
import androidx.compose.foundation.layout.FlexDirection
import androidx.compose.foundation.layout.FlexWrap
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.materialkolor.dynamicColorScheme
import example.nucleus.data.repository.DarkLevel
import example.nucleus.data.repository.ThemePalette
import example.nucleus.data.repository.ThemePaletteStyle
import example.nucleus.data.repository.TintIntensity
import example.nucleus.generated.resources.Res
import example.nucleus.generated.resources.color_source_artwork
import example.nucleus.generated.resources.color_source_artwork_subtitle
import example.nucleus.generated.resources.color_source_palette
import example.nucleus.generated.resources.color_source_palette_subtitle
import example.nucleus.generated.resources.color_source_system
import example.nucleus.generated.resources.custom_color
import example.nucleus.generated.resources.preview_artist
import example.nucleus.generated.resources.preview_song_title
import example.nucleus.generated.resources.system_accent_color_subtitle
import example.nucleus.ui.components.VisualChoiceCard
import example.nucleus.ui.components.artwork.ArtworkColors
import example.nucleus.ui.screens.shared.displayName
import example.nucleus.ui.themes.AppShapes
import example.nucleus.ui.themes.applyTintIntensity
import example.nucleus.ui.themes.darkened
import example.nucleus.ui.themes.toMaterial
import org.jetbrains.compose.resources.stringResource

/**
 * Utilidades de la pestaña "Tema y color": origen del color, selector
 * segmentado, fila de paletas con muestras y tarjeta de vista previa.
 *
 * La vista previa usa el MISMO pipeline que el tema real (seed + PaletteStyle +
 * nivel de negro + intensidad de tinte), así que lo que se ve aquí es lo que
 * se verá en la app al confirmar cada opción.
 */

/** Origen del seed de color, derivado de los dos interruptores existentes. */
internal enum class ColorSource { SYSTEM, ARTWORK, PALETTE }

@Composable
internal fun ColorSource.displayName(): String = when (this) {
    ColorSource.SYSTEM -> stringResource(Res.string.color_source_system)
    ColorSource.ARTWORK -> stringResource(Res.string.color_source_artwork)
    ColorSource.PALETTE -> stringResource(Res.string.color_source_palette)
}

@Composable
internal fun ColorSource.icon(): androidx.compose.ui.graphics.vector.ImageVector = when (this) {
    ColorSource.SYSTEM -> Icons.Rounded.Computer
    ColorSource.ARTWORK -> Icons.Rounded.Image
    ColorSource.PALETTE -> Icons.Rounded.Palette
}

@Composable
internal fun ColorSource.subtitle(): String = when (this) {
    ColorSource.SYSTEM -> stringResource(Res.string.system_accent_color_subtitle)
    ColorSource.ARTWORK -> stringResource(Res.string.color_source_artwork_subtitle)
    ColorSource.PALETTE -> stringResource(Res.string.color_source_palette_subtitle)
}

/** Deriva el origen actual de los dos interruptores (mantiene la persistencia). */
internal fun colorSourceOf(
    systemAccentEnabled: Boolean,
    dynamicFromArtwork: Boolean,
): ColorSource = when {
    systemAccentEnabled -> ColorSource.SYSTEM
    dynamicFromArtwork -> ColorSource.ARTWORK
    else -> ColorSource.PALETTE
}

/**
 * Esquema de vista previa: mismo pipeline que el tema real. Se usa para la
 * tarjeta de preview y para las muestras del nivel de negro.
 */
internal fun previewColorScheme(
    seedColor: Color,
    style: ThemePaletteStyle,
    isDark: Boolean,
    darkLevel: DarkLevel,
    tintIntensity: TintIntensity,
): ColorScheme {
    var scheme = dynamicColorScheme(seedColor = seedColor, isDark = isDark, style = style.toMaterial())
    if (isDark) scheme = scheme.darkened(darkLevel, seedColor)
    return scheme.applyTintIntensity(tintIntensity)
}

/** Seed efectivo según el origen elegido (mismas reglas de precedencia que AppTheme). */
internal fun previewSeedColor(
    source: ColorSource,
    systemAccent: Color?,
    artworkColors: ArtworkColors,
    customSeed: Int,
    palette: ThemePalette,
): Color = when {
    source == ColorSource.SYSTEM && systemAccent != null -> systemAccent
    source == ColorSource.ARTWORK && artworkColors.resolved -> artworkColors.vibrant
    customSeed != 0 -> Color(customSeed)
    else -> Color(palette.primary)
}

/**
 * Selector segmentado con FlexBox + ToggleButtons conectados (el mismo patrón
 * que la barra de pestañas), con icono y contenido extra opcional por opción.
 */
@Composable
internal fun <T> SettingsSegmentedRow(
    options: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    label: @Composable (T) -> String = { it.toString() },
    leading: (@Composable (T) -> Unit)? = null,
    trailing: (@Composable (T) -> Unit)? = null,
    enabled: (T) -> Boolean = { true },
) {
    FlexBox(
        modifier = modifier,
        config = {
            direction(FlexDirection.Row)
            wrap(FlexWrap.Wrap)
            columnGap(ButtonGroupDefaults.ConnectedSpaceBetween)
            rowGap(4.dp)
        },
    ) {
        options.forEachIndexed { index, option ->
            ToggleButton(
                checked = option == selected,
                onCheckedChange = { if (enabled(option)) onSelect(option) },
                shapes = connectedSegmentShape(index, options.size),
                enabled = enabled(option),
                contentPadding = PaddingValues(horizontal = 12.dp),
                modifier = Modifier
                    .height(40.dp)
                    .semantics { role = Role.RadioButton }
                    .pointerHoverIcon(PointerIcon.Hand),
            ) {
                leading?.invoke(option)
                trailing?.invoke(option)
                Text(
                    text = label(option),
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                )
            }
        }
    }
}

/** Etiqueta de sub-sección dentro de un SettingsGroup (patrón de Navegación). */
@Composable
internal fun SettingsSubLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        modifier = modifier.padding(top = 4.dp, bottom = 10.dp),
    )
}

/**
 * Tarjeta de vista previa del esquema: una fila de canción con contenedor
 * primario, play pill, contenedores secundario/terciario y una mini barra de
 * progreso. Todo se pinta con el esquema de preview, no con el tema actual.
 */
@Composable
internal fun ThemePreviewCard(
    scheme: ColorScheme,
    modifier: Modifier = Modifier,
) {
    val previewTitle = stringResource(Res.string.preview_song_title)
    val previewArtist = stringResource(Res.string.preview_artist)
    MaterialTheme(colorScheme = scheme) {
        Surface(
            modifier = modifier.fillMaxWidth(),
            shape = AppShapes.large,
            color = MaterialTheme.colorScheme.background,
            tonalElevation = 0.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(AppShapes.small)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = previewTitle,
                            style = MaterialTheme.typography.titleSmallEmphasized,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = previewArtist,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(width = 46.dp, height = 34.dp)
                            .clip(AppShapes.control)
                            .background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.secondaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shuffle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.tertiaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Favorite,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(6.dp)
                            .clip(AppShapes.control)
                            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f)),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.55f)
                                .height(6.dp)
                                .background(MaterialTheme.colorScheme.primary),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Fila de paletas como tarjetas de muestra (primario + secundario) y la
 * tarjeta de color personalizado al final. Sustituye al diálogo de opciones.
 */
@Composable
internal fun PaletteSwatchRow(
    palettes: List<ThemePalette>,
    selectedPalette: ThemePalette,
    customSeed: Int,
    fallbackColor: Color,
    enabled: Boolean = true,
    onSelectPalette: (ThemePalette) -> Unit,
    onOpenCustom: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        palettes.forEach { palette ->
            VisualChoiceCard(
                label = palette.displayName(),
                selected = palette == selectedPalette && customSeed == 0,
                modifier = Modifier
                    .width(92.dp)
                    .then(if (!enabled) Modifier.alpha(0.55f) else Modifier),
                diagramHeight = 40.dp,
                onClick = { if (enabled) onSelectPalette(palette) },
            ) {
                PaletteSwatchDiagram(palette)
            }
        }
        VisualChoiceCard(
            label = stringResource(Res.string.custom_color),
            selected = customSeed != 0,
            modifier = Modifier
                .width(92.dp)
                .then(if (!enabled) Modifier.alpha(0.55f) else Modifier),
            diagramHeight = 40.dp,
            onClick = { if (enabled) onOpenCustom() },
        ) {
            CustomSeedSwatch(
                color = if (customSeed != 0) Color(customSeed) else fallbackColor,
                hasCustom = customSeed != 0,
            )
        }
    }
}

/**
 * Fila de estilos de paleta con su propia muestra: cuatro puntos del esquema
 * generado con el seed actual y ese estilo (primario, secundario, terciario y
 * superficie), así que el antes/después de cada estilo se ve de un vistazo.
 */
@Composable
internal fun PaletteStyleSwatchRow(
    styles: List<ThemePaletteStyle>,
    selectedStyle: ThemePaletteStyle,
    seed: Color,
    isDark: Boolean,
    darkLevel: DarkLevel,
    tintIntensity: TintIntensity,
    onSelectStyle: (ThemePaletteStyle) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        styles.forEach { style ->
            VisualChoiceCard(
                label = style.displayName(),
                selected = style == selectedStyle,
                modifier = Modifier
                    .width(92.dp)
                    .pointerHoverIcon(PointerIcon.Hand),
                diagramHeight = 40.dp,
                onClick = { onSelectStyle(style) },
            ) {
                PaletteStyleSwatchDiagram(
                    style = style,
                    seed = seed,
                    isDark = isDark,
                    darkLevel = darkLevel,
                    tintIntensity = tintIntensity,
                )
            }
        }
    }
}

@Composable
private fun PaletteStyleSwatchDiagram(
    style: ThemePaletteStyle,
    seed: Color,
    isDark: Boolean,
    darkLevel: DarkLevel,
    tintIntensity: TintIntensity,
) {
    val scheme = remember(style, seed, isDark, darkLevel, tintIntensity) {
        previewColorScheme(
            seedColor = seed,
            style = style,
            isDark = isDark,
            darkLevel = darkLevel,
            tintIntensity = tintIntensity,
        )
    }
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf(
                scheme.primary,
                scheme.secondaryContainer,
                scheme.tertiaryContainer,
                scheme.surfaceContainer,
            ).forEach { color ->
                Box(
                    modifier = Modifier
                        .size(14.dp)
                        .clip(AppShapes.small)
                        .background(color)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f), AppShapes.small),
                )
            }
        }
    }
}

@Composable
private fun PaletteSwatchDiagram(palette: ThemePalette) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(Color(palette.primary))
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
            )
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .offset(x = (-9).dp)
                    .clip(CircleShape)
                    .background(Color(palette.secondary))
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
            )
        }
    }
}

@Composable
private fun CustomSeedSwatch(color: Color, hasCustom: Boolean) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .size(26.dp)
                .clip(CircleShape)
                .background(color)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (!hasCustom) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.92f),
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

/** Muestra del nivel de negro: superficie contenedora + acento primario. */
@Composable
internal fun DarkLevelSwatch(
    level: DarkLevel,
    seed: Color,
    style: ThemePaletteStyle,
    tintIntensity: TintIntensity,
) {
    val scheme = remember(level, seed, style, tintIntensity) {
        previewColorScheme(
            seedColor = seed,
            style = style,
            isDark = true,
            darkLevel = level,
            tintIntensity = tintIntensity,
        )
    }
    Box(
        modifier = Modifier
            .size(width = 30.dp, height = 18.dp)
            .clip(AppShapes.extraSmall)
            .background(scheme.surfaceContainer)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f), AppShapes.extraSmall),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .width(12.dp)
                .height(4.dp)
                .clip(AppShapes.extraSmall)
                .background(scheme.primary),
        )
    }
}
