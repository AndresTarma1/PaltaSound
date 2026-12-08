@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package example.nucleus.ui.screens.settings

import example.nucleus.ui.components.common.PButtonText
import example.nucleus.ui.components.common.PButtonIcon

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.alorma.compose.settings.ui.SettingsGroup
import com.alorma.compose.settings.ui.expressive.SettingsMenuLink
import example.nucleus.data.repository.SeekBarStyle
import example.nucleus.data.repository.ThemePalette
import example.nucleus.ui.components.PlayerSeekBar
import example.nucleus.ui.components.glass.GlassDropdownMenu
import example.nucleus.ui.components.glass.GlassDialogSurface
import example.nucleus.ui.screens.shared.displayName
import example.nucleus.ui.themes.AppShapes
import example.nucleus.ui.themes.systemFontFamily
import example.nucleus.ui.themes.systemFontNames
import example.nucleus.generated.resources.*
import example.nucleus.viewmodels.AccountManagerViewModel
import example.nucleus.viewmodels.AccountState
import example.nucleus.viewmodels.AppViewModel
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

/** Paleta de colores compartida por todas las secciones de Ajustes. */
val LocalSettingsColors = staticCompositionLocalOf<ListItemColors> {
    error("LocalSettingsColors no proporcionado")
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun rememberSettingsListItemColors(): ListItemColors {
    val scheme = MaterialTheme.colorScheme
    // Contenedor activo sólido (sin alpha): el tinte al 55% sobre surface hacía
    // que onPrimaryContainer quedara oscuro/apagado y el subtítulo ilegible.
    val selectedContainer = scheme.secondaryContainer
    val onSelected = scheme.onSecondaryContainer
    val selectedAccent = scheme.secondary

    return ListItemDefaults.segmentedColors(
        // Estado base: tarjetas separadas como en la referencia (M3 Settings).
        containerColor = scheme.surfaceContainerHigh,
        contentColor = scheme.onSurface,
        leadingContentColor = scheme.onSurfaceVariant,
        trailingContentColor = scheme.onSurfaceVariant,
        overlineContentColor = scheme.onSurfaceVariant,
        supportingContentColor = scheme.onSurfaceVariant,

        // Activo / checked: mismo fondo que en reposo. El estado lo comunica el
        // propio switch/chip, no un cambio de color de la fila entera.
        selectedContainerColor = scheme.surfaceContainerHigh,
        selectedContentColor = scheme.onSurface,
        selectedLeadingContentColor = scheme.onSurfaceVariant,
        selectedTrailingContentColor = scheme.onSurfaceVariant,
        selectedOverlineContentColor = scheme.onSurfaceVariant,
        selectedSupportingContentColor = scheme.onSurfaceVariant,

        // Dragged — tertiary, distinto del seleccionado
        draggedContainerColor = scheme.tertiaryContainer,
        draggedContentColor = scheme.onTertiaryContainer,
        draggedLeadingContentColor = scheme.tertiary,
        draggedTrailingContentColor = scheme.tertiary,
        draggedOverlineContentColor = scheme.onTertiaryContainer,
        draggedSupportingContentColor = scheme.onTertiaryContainer,

        // Deshabilitado — contenedor opaco; texto al 38% (estándar M3)
        disabledContainerColor = scheme.surfaceContainerLow,
        disabledContentColor = scheme.onSurface.copy(alpha = 0.38f),
        disabledLeadingContentColor = scheme.onSurface.copy(alpha = 0.38f),
        disabledTrailingContentColor = scheme.onSurface.copy(alpha = 0.38f),
        disabledOverlineContentColor = scheme.onSurface.copy(alpha = 0.38f),
        disabledSupportingContentColor = scheme.onSurface.copy(alpha = 0.38f),
    )
}

/**
 * Fila de opción única (guía M3 Settings → "Multiple choices"): muestra el
 * valor actual como estado en el subtítulo y abre un diálogo con radio
 * buttons, uno por opción. Sustituye a los menús desplegables.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun <T> DropdownSelector(
    label: String,
    icon: ImageVector,
    currentValue: String,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    options: List<Pair<T, String>>,
    segmentedShape: ListItemShapes = ListItemDefaults.shapes(),
    isSelected: (T) -> Boolean,
    onSelect: (T) -> Unit,
    paletteItem: Boolean = false,
    enabled: Boolean = true,
) {
    val colors = LocalSettingsColors.current
    Box(
        modifier = Modifier.then(
            if (enabled) Modifier else Modifier.alpha(0.55f),
        ),
    ) {
        SettingsMenuLink(
            icon = { Icon(icon, null) },
            title = { Text(label) },
            subtitle = { Text(currentValue) },
            shapes = segmentedShape,
            colors = colors,
            action = {
                PButtonIcon(
                    onClick = { onExpandedChange(!expanded) },
                    enabled = enabled,
                ) {
                    Icon(Icons.Rounded.ChevronRight, null)
                    GlassDropdownMenu(
                        expanded = expanded && enabled,
                        onDismissRequest = { onExpandedChange(false) },
                        offset = DpOffset(x = 16.dp, y = 0.dp),
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        tonalElevation = 0.dp,
                        shadowElevation = 8.dp,
                    ) {
                        options.forEach { (value, displayName) ->
                            DropdownMenuItem(
                                text = { Text(displayName) },
                                onClick = {
                                    onSelect(value)
                                    onExpandedChange(false)
                                },
                                leadingIcon = {
                                    if (paletteItem && value is ThemePalette) {
                                        Box(
                                            modifier = Modifier
                                                .size(20.dp)
                                                .clip(AppShapes.extraSmall)
                                                .background(Color(value.primary))
                                        )
                                    } else if (isSelected(value)) {
                                        Icon(
                                            Icons.Rounded.Check, null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            )
                        }
                    }
                }
            },
            onClick = { if (enabled) onExpandedChange(!expanded) }
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun <T> SingleChoiceRow(
    label: String,
    icon: ImageVector,
    currentValue: String,
    segmentedShape: ListItemShapes = ListItemDefaults.shapes(),
    options: List<Pair<T, String>>,
    isSelected: (T) -> Boolean,
    onSelect: (T) -> Unit,
    /** Punto de color junto a la opción (p. ej. paletas). Null = sin punto. */
    swatchFor: ((T) -> Color?)? = null,
    enabled: Boolean = true,
) {
    val colors = LocalSettingsColors.current
    var showDialog by remember { mutableStateOf(false) }
    Box(
        modifier = Modifier.then(
            if (enabled) Modifier else Modifier.alpha(0.55f),
        ),
    ) {
        SettingsMenuLink(
            icon = { Icon(icon, null) },
            title = { Text(label) },
            subtitle = { Text(currentValue) },
            shapes = segmentedShape,
            colors = colors,
            action = {
                PButtonIcon(
                    onClick = { if (enabled) showDialog = true },
                    enabled = enabled,
                ) {
                    Icon(Icons.Rounded.ChevronRight, null)
                }
            },
            onClick = { if (enabled) showDialog = true }
        )
    }
    if (showDialog && enabled) {
        ResponsiveSettingsDialog(
            onDismiss = { showDialog = false },
            icon = icon,
            title = label,
        ) {
            options.forEach { (value, displayName) ->
                val selected = isSelected(value)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(AppShapes.large)
                        .clickable {
                            onSelect(value)
                            showDialog = false
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    RadioButton(selected = selected, onClick = null)
                    swatchFor?.invoke(value)?.let { swatch ->
                        Box(
                            modifier = Modifier
                                .size(20.dp)
                                .clip(CircleShape)
                                .background(swatch)
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
                        )
                    }
                    Text(
                        text = displayName,
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (selected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SystemFontSelector(
    selectedFont: String,
    onSelect: (String) -> Unit,
    segmentedShape: ListItemShapes = ListItemDefaults.shapes(),
) {
    val colors = LocalSettingsColors.current
    val systemFonts = remember { systemFontNames() }
    val currentLabel = selectedFont.ifBlank {
        stringResource(Res.string.font_system_default)
    }
    var expanded by remember { mutableStateOf(false) }

    Box {
        SettingsMenuLink(
            icon = { Icon(Icons.Rounded.FontDownload, null) },
            title = { Text(stringResource(Res.string.font)) },
            subtitle = { Text(currentLabel) },
            shapes = segmentedShape,
            colors = colors,
            action = {
                PButtonIcon(onClick = { expanded = !expanded }) {
                    Icon(Icons.Rounded.ChevronRight, null)
                    GlassDropdownMenu(
                        expanded = expanded,
                        onDismissRequest = { expanded = false },
                        offset = DpOffset(x = 16.dp, y = 0.dp),
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        tonalElevation = 0.dp,
                        shadowElevation = 8.dp,
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(Res.string.font_system_default)) },
                            onClick = { onSelect(""); expanded = false },
                            leadingIcon = {
                                if (selectedFont.isBlank()) {
                                    Icon(
                                        Icons.Rounded.Check, null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            },
                        )
                        HorizontalDivider()
                        Column(
                            modifier = Modifier
                                .heightIn(max = 360.dp)
                                .verticalScroll(rememberScrollState()),
                        ) {
                            systemFonts.forEach { name ->
                                DropdownMenuItem(
                                    text = { Text(name, fontFamily = systemFontFamily(name)) },
                                    onClick = { onSelect(name); expanded = false },
                                    leadingIcon = {
                                        if (name == selectedFont) {
                                            Icon(
                                                Icons.Rounded.Check, null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(20.dp),
                                            )
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            },
            onClick = { expanded = !expanded }
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ActionRow(
    label: String,
    icon: ImageVector,
    btnLabel: String,
    subtitle: String? = null,
    segmentedShape: ListItemShapes = ListItemDefaults.shapes(),
    isDestructive: Boolean = false,
    onClick: () -> Unit,
) {
    val colors = LocalSettingsColors.current
    SettingsMenuLink(
        icon = { Icon(icon, null, tint = if (isDestructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface) },
        title = { Text(label) },
        subtitle = subtitle?.let { { Text(it) } },
        shapes = segmentedShape,
        colors = colors,
        action = {
            PButtonText(onClick = onClick) {
                Text(btnLabel)
            }
        },
        onClick = onClick
    )
}

@Composable
internal fun AboutCard() {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = AppShapes.xLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Row(
            modifier = Modifier.padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Image(
                painter = painterResource(Res.drawable.PaltaSound),
                contentDescription = null,
                modifier = Modifier
                    .size(64.dp)
                    .clip(AppShapes.large),
                contentScale = ContentScale.Crop,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(Res.string.about_title),
                    style = MaterialTheme.typography.titleLargeEmphasized,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(Res.string.about_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Surface(
                shape = AppShapes.extraLarge,
                color = MaterialTheme.colorScheme.primaryContainer,
                tonalElevation = 1.dp,
            ) {
                Text(
                    text = stringResource(Res.string.version_prefix) + AppViewModel.CURRENT_VERSION,
                    style = MaterialTheme.typography.labelLargeEmphasized,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }
        }
    }
}

@Composable
internal fun SeekBarStylePickerContent(
    current: SeekBarStyle,
    onSelect: (SeekBarStyle) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        SeekBarStyle.entries.forEach { style ->
            val selected = style == current
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(AppShapes.large)
                    .border(
                        width = if (selected) 2.dp else 1.dp,
                        color = if (selected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                        shape = AppShapes.large
                    )
                    .clickable { onSelect(style) }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        style.displayName(),
                        style = MaterialTheme.typography.titleSmallEmphasized,
                        color = if (selected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurface
                    )
                    Icon(
                        if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                        null,
                        tint = if (selected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.size(20.dp)
                    )
                }
                PlayerSeekBar(
                    style = style,
                    value = 0.42f,
                    onValueChange = {},
                    onValueChangeFinished = {},
                    modifier = Modifier.fillMaxWidth(),
                    isPlaying = true,
                    enabled = false,
                )
            }
        }
    }
}

@Composable
internal fun ResponsiveSettingsDialog(
    onDismiss: () -> Unit,
    icon: ImageVector,
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        BoxWithConstraints {
            val maxWidth = maxWidth
            val maxHeight = maxHeight
            val dialogWidth = (maxWidth * 0.9f).coerceAtMost(480.dp)
            val maxDialogHeight = maxHeight * 0.85f

            GlassDialogSurface(
                modifier = Modifier
                    .width(dialogWidth)
                    .heightIn(max = maxDialogHeight),
                shape = MaterialTheme.shapes.extraLarge,
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                tonalElevation = 0.dp,
            ) {
                Column(modifier = Modifier.height(IntrinsicSize.Min)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
                            Text(title, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
                        }
                        PButtonIcon(onClick = onDismiss) {
                            Icon(Icons.Rounded.Close, stringResource(Res.string.close_label))
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp, vertical = 12.dp),
                        content = content,
                    )
                }
            }
        }
    }
}


/**
 * Acceso a la cuenta desde Ajustes -> Biblioteca: la pantalla Cuenta ya no es
 * una pestana propia de la navegacion principal, pero sigue siendo su propia
 * ruta (se apila sobre Ajustes y Escape vuelve aqui).
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AccountSettingsGroup(onOpenAccount: () -> Unit) {
    val colors = LocalSettingsColors.current
    val accountViewModel: AccountManagerViewModel = koinInject()
    val accountState by accountViewModel.uiState.collectAsState()

    val status = when (val state = accountState) {
        is AccountState.LoggedIn -> state.accountInfo.name
        AccountState.Loading -> stringResource(Res.string.account_loading)
        AccountState.CookieExpired -> stringResource(Res.string.account_cookie_expired)
        AccountState.NotLoggedIn -> stringResource(Res.string.account_not_logged_in)
        is AccountState.Error -> state.message
    }

    SettingsGroup(
        title = {
            Text(
                stringResource(Res.string.account_title),
                style = MaterialTheme.typography.titleMediumEmphasized,
            )
        },
        colors = colors,
    ) {
        SettingsMenuLink(
            icon = { Icon(Icons.Rounded.Person, null) },
            title = { Text(stringResource(Res.string.nav_account)) },
            subtitle = { Text(status) },
            shapes = ListItemDefaults.segmentedShapes(index = 0, count = 1),
            colors = colors,
            onClick = onOpenAccount,
        )
    }
}
