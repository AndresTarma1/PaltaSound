@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package example.nucleus.ui.screens.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DesignServices
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.alorma.compose.settings.ui.SettingsGroup
import example.nucleus.data.repository.ThemeMode
import example.nucleus.data.repository.TintIntensity
import example.nucleus.data.theme.ThemeColorConfig
import example.nucleus.generated.resources.Res
import example.nucleus.generated.resources.btn_save
import example.nucleus.generated.resources.cancel
import example.nucleus.generated.resources.settings_tab_themes
import example.nucleus.generated.resources.theme_delete_message
import example.nucleus.generated.resources.theme_delete_title
import example.nucleus.generated.resources.theme_save_author
import example.nucleus.generated.resources.theme_save_name
import example.nucleus.generated.resources.theme_save_title
import example.nucleus.generated.resources.themes_active_badge
import example.nucleus.generated.resources.themes_apply
import example.nucleus.generated.resources.themes_delete
import example.nucleus.generated.resources.themes_empty
import example.nucleus.generated.resources.themes_files_hint
import example.nucleus.generated.resources.themes_files_title
import example.nucleus.generated.resources.themes_import
import example.nucleus.generated.resources.themes_imported
import example.nucleus.generated.resources.themes_open_folder
import example.nucleus.generated.resources.themes_remove
import example.nucleus.generated.resources.themes_saved_note
import example.nucleus.generated.resources.themes_save_current
import example.nucleus.generated.resources.theme_creator_open
import example.nucleus.platform.AppPaths
import example.nucleus.themes.ThemeFileGroup
import example.nucleus.themes.ThemeFilesService
import example.nucleus.themes.ThemeVariant
import example.nucleus.ui.components.common.PButton
import example.nucleus.ui.components.common.PButtonIcon
import example.nucleus.ui.components.common.PButtonText
import example.nucleus.ui.components.common.PButtonPill
import example.nucleus.ui.components.glass.GlassAlertDialog
import example.nucleus.ui.themes.AppShapes
import example.nucleus.ui.themes.applyThemeOverrides
import example.nucleus.utils.LocalSnackbarHostState
import example.nucleus.utils.LocalSnackbarScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import java.io.File

/**
 * Pestaña "Temas" de Apariencia: cada archivo JSON de la carpeta de temas es
 * un tema completo (sobre `paltasound.theme`), con hot-reload al editar el
 * archivo activo, variantes por subcarpeta, y guardar/importar/borrar.
 */
@Composable
internal fun ThemeFilesSettings() {
    val colors = LocalSettingsColors.current
    val service = koinInject<ThemeFilesService>()
    val snackbar = LocalSnackbarHostState.current
    val scope = LocalSnackbarScope.current
    val groups by service.groups.collectAsState()
    val activePath by service.activeThemeFile.collectAsState(initial = null)
    val activeVariantName by service.activeThemeVariant.collectAsState(initial = null)
    val reloadError by service.error.collectAsState()
    var showSaveDialog by remember { mutableStateOf(false) }
    var showCreator by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<ThemeVariant?>(null) }
    val importDialogTitle = stringResource(Res.string.themes_import)
    val importedMessage = stringResource(Res.string.themes_imported)
    val savedMessage = stringResource(Res.string.themes_saved_note)

    fun report(result: Result<*>, successMessage: String? = null) {
        scope.launch {
            result.fold(
                onSuccess = { successMessage?.let { snackbar.showSnackbar(it) } },
                onFailure = { failure ->
                    failure.message?.let { snackbar.showSnackbar(it) }
                },
            )
        }
    }

    SettingsGroup(
        title = {
            Text(
                stringResource(Res.string.themes_files_title),
                style = MaterialTheme.typography.titleMediumEmphasized,
            )
        },
        colors = colors,
    ) {
        Text(
            text = stringResource(
                Res.string.themes_files_hint,
                File(AppPaths.themesDir).absolutePath,
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
        )
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PButtonPill(
                onClick = { showCreator = true },
                text = stringResource(Res.string.theme_creator_open),
                leadingIcon = Icons.Rounded.DesignServices,
            )
            PButtonPill(
                onClick = { showSaveDialog = true },
                text = stringResource(Res.string.themes_save_current),
                leadingIcon = Icons.Rounded.Save,
            )
            PButtonPill(
                onClick = {
                    scope.launch {
                        service.importThemeFile(importDialogTitle).fold(
                            onSuccess = { imported ->
                                if (imported != null) {
                                    snackbar.showSnackbar(importedMessage)
                                }
                            },
                            onFailure = { failure ->
                                failure.message?.let { snackbar.showSnackbar(it) }
                            },
                        )
                    }
                },
                text = stringResource(Res.string.themes_import),
                leadingIcon = Icons.Rounded.FileOpen,
            )
            PButtonPill(
                onClick = { service.openThemesFolder() },
                text = stringResource(Res.string.themes_open_folder),
                leadingIcon = Icons.Rounded.FolderOpen,
            )
        }
        reloadError?.let { message ->
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
        Column(
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (groups.isEmpty()) {
                Text(
                    text = stringResource(Res.string.themes_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            groups.forEach { group ->
                ThemeFileGroupCard(
                    group = group,
                    activePath = activePath,
                    activeVariantName = activeVariantName,
                    onApply = { variant, variantName ->
                        scope.launch {
                            service.applyVariant(variant.relativePath, variantName).fold(
                                onSuccess = {},
                                onFailure = { failure ->
                                    failure.message?.let { snackbar.showSnackbar(it) }
                                },
                            )
                        }
                    },
                    onRemove = { scope.launch { report(service.clearActive()) } },
                    onDelete = { deleteTarget = it },
                )
            }
        }
    }

    if (showCreator) {
        ThemeCreatorDialog(onDismiss = { showCreator = false })
    }

    if (showSaveDialog) {
        SaveThemeFileDialog(
            onDismiss = { showSaveDialog = false },
            onSave = { name, author ->
                showSaveDialog = false
                scope.launch {
                    service.saveCurrentTheme(name, author).fold(
                        onSuccess = { snackbar.showSnackbar(savedMessage) },
                        onFailure = { failure -> failure.message?.let { snackbar.showSnackbar(it) } },
                    )
                }
            },
        )
    }

    deleteTarget?.let { variant ->
        GlassAlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text(stringResource(Res.string.theme_delete_title)) },
            text = { Text(stringResource(Res.string.theme_delete_message, variant.name)) },
            confirmButton = {
                PButtonText(onClick = {
                    deleteTarget = null
                    scope.launch { report(service.deleteVariant(variant.relativePath)) }
                }) {
                    Text(stringResource(Res.string.themes_delete))
                }
            },
            dismissButton = {
                PButtonText(onClick = { deleteTarget = null }) {
                    Text(stringResource(Res.string.cancel))
                }
            },
        )
    }
}

@Composable
private fun ThemeFileGroupCard(
    group: ThemeFileGroup,
    activePath: String?,
    activeVariantName: String?,
    onApply: (ThemeVariant, String?) -> Unit,
    onRemove: () -> Unit,
    onDelete: (ThemeVariant) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (group.variants.size > 1) {
            Text(
                text = group.displayName,
                style = MaterialTheme.typography.titleSmallEmphasized,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        group.variants.forEach { variant ->
            ThemeVariantCard(
                variant = variant,
                isActive = variant.relativePath == activePath,
                activeVariantName = activeVariantName,
                onApply = { variantName -> onApply(variant, variantName) },
                onRemove = onRemove,
                onDelete = { onDelete(variant) },
            )
        }
    }
}

@Composable
private fun ThemeVariantCard(
    variant: ThemeVariant,
    isActive: Boolean,
    activeVariantName: String?,
    onApply: (String?) -> Unit,
    onRemove: () -> Unit,
    onDelete: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    // Variante seleccionada: la activa si este archivo lo es; si no, la primera.
    val selectedVariantName = if (isActive && activeVariantName in variant.variants) {
        activeVariantName
    } else {
        variant.variants.keys.firstOrNull()
    }
    val selectedColor = selectedVariantName?.let { variant.variants[it] } ?: variant.config.color
    Surface(
        onClick = { onApply(selectedVariantName) },
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = if (isActive) scheme.secondaryContainer else scheme.surfaceContainerHigh,
        contentColor = if (isActive) scheme.onSecondaryContainer else scheme.onSurface,
        border = BorderStroke(
            width = if (isActive) 2.dp else 1.dp,
            color = if (isActive) scheme.primary else scheme.outlineVariant.copy(alpha = 0.5f),
        ),
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ThemeFileMiniPreview(
                scheme = selectedColor.previewScheme(),
                modifier = Modifier.width(210.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = variant.name,
                        style = MaterialTheme.typography.titleSmallEmphasized,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (isActive) {
                        Surface(
                            shape = AppShapes.control,
                            color = MaterialTheme.colorScheme.primaryContainer,
                        ) {
                            Text(
                                text = stringResource(Res.string.themes_active_badge),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
                if (variant.author.isNotBlank()) {
                    Text(
                        text = variant.author,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = variant.fileName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (variant.variants.isNotEmpty()) {
                    // Chips de variante: clic = aplicar esa variante al instante.
                    Row(
                        modifier = Modifier.padding(top = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        variant.variants.forEach { (variantName, _) ->
                            val selected = variantName == selectedVariantName
                            Surface(
                                onClick = { onApply(variantName) },
                                shape = AppShapes.control,
                                color = if (selected) {
                                    if (isActive) {
                                        scheme.primary
                                    } else {
                                        scheme.primaryContainer
                                    }
                                } else {
                                    if (isActive) {
                                        scheme.secondaryContainer
                                    } else {
                                        scheme.surfaceContainerHighest
                                    }
                                },
                                contentColor = if (selected) {
                                    if (isActive) scheme.onPrimary else scheme.onPrimaryContainer
                                } else {
                                    if (isActive) scheme.onSecondaryContainer else scheme.onSurface
                                },
                            ) {
                                Text(
                                    text = variantName,
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                                )
                            }
                        }
                    }
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                PButtonPill(
                    onClick = if (isActive) onRemove else { { onApply(selectedVariantName) } },
                    text = stringResource(if (isActive) Res.string.themes_remove else Res.string.themes_apply),
                )
                PButtonIcon(
                    onClick = onDelete,
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = stringResource(Res.string.themes_delete),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

/** Esquema de preview de una sección de color: seed + estilo + nivel de negro. */
@Composable
private fun ThemeColorConfig.previewScheme(): ColorScheme {
    val systemDark = isSystemInDarkTheme()
    val isDark = when (mode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        else -> systemDark
    }
    return remember(this, isDark) {
        val seed = customSeedArgb?.let { Color(it) } ?: Color(palette.primary)
        previewColorScheme(
            seedColor = seed,
            style = paletteStyle,
            isDark = isDark,
            darkLevel = darkLevel,
            tintIntensity = TintIntensity.FULL,
        ).applyThemeOverrides(colorOverrides)
    }
}

/** Miniatura del tema: fila de canción con contenedores y acentos del esquema. */
@Composable
private fun ThemeFileMiniPreview(
    scheme: ColorScheme,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = scheme.background,
        tonalElevation = 0.dp,
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.6f)),
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(AppShapes.small)
                        .background(scheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = scheme.onPrimaryContainer,
                        modifier = Modifier.size(14.dp),
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.8f)
                            .height(5.dp)
                            .clip(AppShapes.extraSmall)
                            .background(scheme.onSurface.copy(alpha = 0.85f)),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.55f)
                            .height(4.dp)
                            .clip(AppShapes.extraSmall)
                            .background(scheme.onSurfaceVariant.copy(alpha = 0.85f)),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(width = 34.dp, height = 24.dp)
                        .clip(AppShapes.control)
                        .background(scheme.primary),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = scheme.onPrimary,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(AppShapes.control)
                        .background(scheme.secondaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shuffle,
                        contentDescription = null,
                        tint = scheme.onSecondaryContainer,
                        modifier = Modifier.size(10.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(AppShapes.control)
                        .background(scheme.tertiaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Favorite,
                        contentDescription = null,
                        tint = scheme.onTertiaryContainer,
                        modifier = Modifier.size(10.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(4.dp)
                        .clip(AppShapes.control)
                        .background(scheme.onSurface.copy(alpha = 0.16f)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.55f)
                            .height(4.dp)
                            .background(scheme.primary),
                    )
                }
            }
        }
    }
}

@Composable
internal fun SaveThemeFileDialog(
    onDismiss: () -> Unit,
    onSave: (name: String, author: String) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var author by remember { mutableStateOf("") }
    ResponsiveSettingsDialog(
        onDismiss = onDismiss,
        icon = Icons.Rounded.Palette,
        title = stringResource(Res.string.theme_save_title),
    ) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text(stringResource(Res.string.theme_save_name)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = author,
            onValueChange = { author = it },
            label = { Text(stringResource(Res.string.theme_save_author)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
        ) {
            PButtonText(onClick = onDismiss) { Text(stringResource(Res.string.cancel)) }
            PButton(
                onClick = { onSave(name, author) },
                enabled = name.isNotBlank(),
            ) { Text(stringResource(Res.string.btn_save)) }
        }
    }
}
