@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package example.nucleus.ui.screens.designstudio

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import example.nucleus.data.repository.CornerStyle
import example.nucleus.data.repository.LayoutMode
import example.nucleus.data.repository.ThemeConfigRepository
import example.nucleus.data.repository.ThemeMode
import example.nucleus.data.repository.ThemePalette
import example.nucleus.data.repository.ThemePaletteStyle
import example.nucleus.data.repository.UserPreferencesRepository
import example.nucleus.data.theme.ThemeConfig
import example.nucleus.generated.resources.Res
import example.nucleus.generated.resources.*
import example.nucleus.ui.components.common.PButton
import example.nucleus.ui.components.common.PButtonOutline
import example.nucleus.ui.components.common.PButtonText
import example.nucleus.ui.screens.shared.displayName
import example.nucleus.ui.themes.AppTheme
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

private enum class EditorCategory(val titleRes: StringResource) {
    COLOR(Res.string.appearance_theme),
    TYPOGRAPHY(Res.string.appearance_typography),
    SHAPES(Res.string.settings_corner_style),
    LAYOUT(Res.string.settings_layout),
    EFFECTS(Res.string.liquid_glass_beta),
}

/**
 * Editor básico de tema: borrador local con deshacer/rehacer y vista previa
 * en vivo. Nada se guarda hasta pulsar Aplicar, que persiste el borrador
 * completo vía [ThemeConfigRepository.update].
 */
@Composable
fun DesignStudioScreen(
    onBack: () -> Unit,
    repository: ThemeConfigRepository = koinInject<ThemeConfigRepository>(),
) {
    val scope = rememberCoroutineScope()
    val savedConfig by repository.config.collectAsState()
    var draft by remember { mutableStateOf(repository.config.value) }
    val past = remember { mutableStateListOf<ThemeConfig>() }
    val future = remember { mutableStateListOf<ThemeConfig>() }
    var category by remember { mutableStateOf(EditorCategory.COLOR) }
    // Valor al empezar a arrastrar un slider: la pila solo registra el
    // gesto completo, no cada tick intermedio.
    var dragStart by remember { mutableStateOf<ThemeConfig?>(null) }

    fun edit(next: ThemeConfig) {
        if (next == draft) return
        past.add(draft)
        future.clear()
        draft = next
    }

    fun editDrag(next: ThemeConfig) {
        if (dragStart == null) dragStart = draft
        draft = next
    }

    fun finishDrag() {
        val start = dragStart
        dragStart = null
        if (start != null && start != draft) {
            past.add(start)
            future.clear()
        }
    }

    fun undo() {
        if (past.isEmpty()) return
        future.add(draft)
        draft = past.removeAt(past.lastIndex)
    }

    fun redo() {
        if (future.isEmpty()) return
        past.add(draft)
        draft = future.removeAt(future.lastIndex)
    }

    fun discard() {
        draft = repository.config.value
        past.clear()
        future.clear()
        dragStart = null
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Barra de acciones del editor
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PButtonText(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, null)
                Spacer(Modifier.width(6.dp))
                Text(stringResource(Res.string.back))
            }
            Text(
                stringResource(Res.string.design_studio),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f),
                maxLines = 1,
            )
            PButtonOutline(onClick = { undo() }, enabled = past.isNotEmpty()) {
                Text(stringResource(Res.string.design_undo))
            }
            PButtonOutline(onClick = { redo() }, enabled = future.isNotEmpty()) {
                Text(stringResource(Res.string.design_redo))
            }
            PButtonOutline(onClick = { edit(ThemeConfig.Defaults) }) {
                Text(stringResource(Res.string.reset))
            }
            PButtonOutline(onClick = { discard() }, enabled = draft != savedConfig) {
                Text(stringResource(Res.string.design_discard))
            }
            PButton(
                onClick = {
                    val snapshot = draft
                    scope.launch { repository.update { snapshot } }
                },
                enabled = draft != savedConfig,
            ) {
                Text(stringResource(Res.string.design_apply))
            }
        }

        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Izquierda: categorías
            Column(
                modifier = Modifier
                    .width(200.dp)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                EditorCategory.entries.forEach { cat ->
                    ChoiceRow(
                        label = stringResource(cat.titleRes),
                        selected = category == cat,
                        onClick = { category = cat },
                    )
                }
            }

            // Centro: vista previa con el borrador aplicado
            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                AppTheme(
                    artworkColors = null,
                    userPreferences = koinInject<UserPreferencesRepository>(),
                    config = draft,
                ) {
                    PreviewSurface()
                }
            }

            // Derecha: inspector de la categoría activa
            Column(
                modifier = Modifier
                    .width(320.dp)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                when (category) {
                    EditorCategory.COLOR -> {
                        Text(
                            stringResource(Res.string.theme),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ThemeMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = draft.color.mode == mode,
                                    onClick = {
                                        edit(draft.copy(color = draft.color.copy(mode = mode)))
                                    },
                                    label = { Text(mode.displayName()) },
                                )
                            }
                        }
                        Text(
                            stringResource(Res.string.color_palette),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            ThemePalette.entries.forEach { palette ->
                                val selected = draft.color.palette == palette
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(Color(palette.primary))
                                        .border(
                                            width = if (selected) 3.dp else 1.dp,
                                            color = if (selected) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.outlineVariant
                                            },
                                            shape = CircleShape,
                                        )
                                        .clickable {
                                            edit(
                                                draft.copy(
                                                    color = draft.color.copy(palette = palette),
                                                ),
                                            )
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (selected) {
                                        Icon(
                                            Icons.Rounded.Check,
                                            null,
                                            tint = Color.White,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                }
                            }
                        }
                        Text(
                            stringResource(Res.string.palette_style),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        ThemePaletteStyle.entries.forEach { style ->
                            ChoiceRow(
                                label = style.displayName(),
                                selected = draft.color.paletteStyle == style,
                                onClick = {
                                    edit(
                                        draft.copy(
                                            color = draft.color.copy(paletteStyle = style),
                                        ),
                                    )
                                },
                            )
                        }
                    }

                    EditorCategory.TYPOGRAPHY -> {
                        Text(
                            stringResource(Res.string.appearance_typography),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        EditorSliderRow(
                            label = stringResource(Res.string.ui_scale),
                            value = draft.typography.uiScale,
                            valueRange = 0.7f..2f,
                            format = { "%.2f".format(it) },
                            onValueChange = { value ->
                                editDrag(
                                    draft.copy(
                                        typography = draft.typography.copy(uiScale = value),
                                    ),
                                )
                            },
                            onValueChangeFinished = { finishDrag() },
                        )
                        EditorSliderRow(
                            label = stringResource(Res.string.design_text_scale),
                            value = draft.typography.textScale,
                            valueRange = 0.85f..1.3f,
                            format = { "%.2f".format(it) },
                            onValueChange = { value ->
                                editDrag(
                                    draft.copy(
                                        typography = draft.typography.copy(textScale = value),
                                    ),
                                )
                            },
                            onValueChangeFinished = { finishDrag() },
                        )
                    }

                    EditorCategory.SHAPES -> {
                        Text(
                            stringResource(Res.string.settings_corner_style),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        CornerStyle.entries.forEach { style ->
                            ChoiceRow(
                                label = style.displayName(),
                                selected = draft.layout.cornerStyle == style,
                                onClick = {
                                    edit(
                                        draft.copy(
                                            layout = draft.layout.copy(cornerStyle = style),
                                        ),
                                    )
                                },
                            )
                        }
                    }

                    EditorCategory.LAYOUT -> {
                        Text(
                            stringResource(Res.string.settings_layout),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        LayoutMode.entries.forEach { mode ->
                            ChoiceRow(
                                label = mode.displayName(),
                                selected = draft.layout.layoutMode == mode,
                                onClick = {
                                    edit(
                                        draft.copy(
                                            layout = draft.layout.copy(layoutMode = mode),
                                        ),
                                    )
                                },
                            )
                        }
                    }

                    EditorCategory.EFFECTS -> {
                        Text(
                            stringResource(Res.string.liquid_glass_beta),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                stringResource(Res.string.liquid_glass_beta),
                                modifier = Modifier.weight(1f),
                            )
                            Switch(
                                checked = draft.effects.liquidGlassEnabled,
                                onCheckedChange = { enabled ->
                                    edit(
                                        draft.copy(
                                            effects = draft.effects.copy(
                                                liquidGlassEnabled = enabled,
                                            ),
                                        ),
                                    )
                                },
                            )
                        }
                        EditorSliderRow(
                            label = stringResource(Res.string.liquid_glass_blur),
                            value = draft.effects.liquidGlassBlurDp,
                            valueRange = 0f..32f,
                            format = { "%.1f dp".format(it) },
                            onValueChange = { value ->
                                editDrag(
                                    draft.copy(
                                        effects = draft.effects.copy(
                                            liquidGlassBlurDp = value,
                                        ),
                                    ),
                                )
                            },
                            onValueChangeFinished = { finishDrag() },
                        )
                        EditorSliderRow(
                            label = stringResource(Res.string.liquid_glass_opacity),
                            value = draft.effects.liquidGlassBaseAlpha,
                            valueRange = 0.3f..0.98f,
                            format = { "%.2f".format(it) },
                            onValueChange = { value ->
                                editDrag(
                                    draft.copy(
                                        effects = draft.effects.copy(
                                            liquidGlassBaseAlpha = value,
                                        ),
                                    ),
                                )
                            },
                            onValueChangeFinished = { finishDrag() },
                        )
                        EditorSliderRow(
                            label = stringResource(Res.string.liquid_glass_specular),
                            value = draft.effects.liquidGlassSpecular,
                            valueRange = 0f..1f,
                            format = { "%.2f".format(it) },
                            onValueChange = { value ->
                                editDrag(
                                    draft.copy(
                                        effects = draft.effects.copy(
                                            liquidGlassSpecular = value,
                                        ),
                                    ),
                                )
                            },
                            onValueChangeFinished = { finishDrag() },
                        )
                        EditorSliderRow(
                            label = stringResource(Res.string.liquid_glass_refraction),
                            value = draft.effects.liquidGlassRefraction,
                            valueRange = 0f..1f,
                            format = { "%.2f".format(it) },
                            onValueChange = { value ->
                                editDrag(
                                    draft.copy(
                                        effects = draft.effects.copy(
                                            liquidGlassRefraction = value,
                                        ),
                                    ),
                                )
                            },
                            onValueChangeFinished = { finishDrag() },
                        )
                    }
                }
            }
        }
    }
}

/** Superficie de ejemplo de la vista previa: datos estáticos, sin red ni vídeo. */
@Composable
private fun PreviewSurface() {
    var previewSwitch by remember { mutableStateOf(true) }
    var previewProgress by remember { mutableFloatStateOf(0.4f) }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                stringResource(Res.string.now_playing),
                style = MaterialTheme.typography.titleLarge,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.MusicNote,
                        null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Canción de ejemplo",
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                    )
                    Text(
                        "Artista de ejemplo",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PButton(onClick = {}) {
                    Text(stringResource(Res.string.btn_save))
                }
                PButtonOutline(onClick = {}) {
                    Text(stringResource(Res.string.cancel))
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = true,
                    onClick = {},
                    label = { Text(stringResource(Res.string.color_palette)) },
                )
                FilterChip(
                    selected = false,
                    onClick = {},
                    label = { Text(stringResource(Res.string.theme)) },
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(Res.string.animations_enabled),
                    modifier = Modifier.weight(1f),
                )
                Switch(
                    checked = previewSwitch,
                    onCheckedChange = { previewSwitch = it },
                )
            }
            Slider(
                value = previewProgress,
                onValueChange = { previewProgress = it },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun ChoiceRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        color = if (selected) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, modifier = Modifier.weight(1f), maxLines = 1)
            if (selected) {
                Icon(Icons.Rounded.Check, null, modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
private fun EditorSliderRow(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    format: (Float) -> String,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, modifier = Modifier.weight(1f), maxLines = 1)
            Text(
                format(value),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Slider(
            value = value.coerceIn(valueRange),
            onValueChange = onValueChange,
            onValueChangeFinished = onValueChangeFinished,
            valueRange = valueRange,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
