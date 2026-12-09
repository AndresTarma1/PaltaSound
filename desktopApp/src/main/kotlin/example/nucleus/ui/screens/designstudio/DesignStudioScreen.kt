@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package example.nucleus.ui.screens.designstudio

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.automirrored.filled.MenuOpen
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import kotlin.math.sin
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.Canvas
import kotlin.math.roundToInt
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.PointerIcon
import example.nucleus.data.repository.BackgroundStyle
import example.nucleus.data.repository.CornerStyle
import example.nucleus.data.repository.DarkLevel
import example.nucleus.data.repository.MiniPlayerBackgroundStyle
import example.nucleus.data.repository.MiniPlayerDesign
import example.nucleus.data.repository.MiniPlayerStyle
import example.nucleus.data.repository.SeekBarStyle
import example.nucleus.data.repository.IslandStyle
import example.nucleus.data.repository.LibraryViewMode
import example.nucleus.data.repository.NavigationRailStyle
import example.nucleus.data.repository.LayoutMode
import example.nucleus.data.repository.ThemeConfigRepository
import example.nucleus.data.repository.ThemeMode
import example.nucleus.data.repository.ThemePalette
import example.nucleus.data.repository.ThemePaletteStyle
import example.nucleus.data.repository.UserPreferencesRepository
import example.nucleus.data.theme.ThemeConfig
import example.nucleus.data.theme.MiniPlayerPosition
import example.nucleus.data.theme.NavigationRailPosition
import example.nucleus.data.theme.ThemeLayoutConfig
import example.nucleus.generated.resources.Res
import example.nucleus.generated.resources.*
import example.nucleus.ui.components.common.PButton
import example.nucleus.ui.components.common.PButtonIcon
import example.nucleus.ui.components.common.PButtonOutline
import example.nucleus.ui.components.common.PButtonText
import example.nucleus.ui.screens.shared.displayName
import example.nucleus.ui.themes.AppTheme
import example.nucleus.ui.themes.LocalChromeSurface
import example.nucleus.ui.themes.LocalAppBackdrop
import example.nucleus.ui.themes.LocalIsSolidBackground
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

/** Piezas personalizables del preview: al seleccionar una, aparece su inspector. */
private enum class EditorElement { RAIL, MINIPLAYER, PAGE }

@Composable
private fun EditorElement.label(): String = when (this) {
    EditorElement.RAIL -> stringResource(Res.string.navigation_rail)
    EditorElement.MINIPLAYER -> stringResource(Res.string.design_element_miniplayer)
    EditorElement.PAGE -> stringResource(Res.string.design_element_page)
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
    var userEdited by remember { mutableStateOf(false) }
    LaunchedEffect(savedConfig) {
        if (!userEdited) {
            draft = savedConfig
        }
    }
    val past = remember { mutableStateListOf<ThemeConfig>() }
    val future = remember { mutableStateListOf<ThemeConfig>() }
    var selectedElement by remember { mutableStateOf<EditorElement?>(null) }
    var paletteMenuOpen by remember { mutableStateOf(false) }
    // Valor al empezar a arrastrar un slider: la pila solo registra el
    // gesto completo, no cada tick intermedio.
    var dragStart by remember { mutableStateOf<ThemeConfig?>(null) }

    var rightPanelWidth by remember { mutableStateOf(340.dp) }
    var zoom by remember { mutableFloatStateOf(1f) }

    var previewTab by remember { mutableStateOf(PreviewTab.HOME) }

    fun edit(next: ThemeConfig) {
        if (next == draft) return
        userEdited = true
        past.add(draft)
        future.clear()
        draft = next
    }

    fun editDrag(next: ThemeConfig) {
        userEdited = true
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
        userEdited = false
        draft = repository.config.value
        past.clear()
        future.clear()
        dragStart = null
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Lienzo + inspector en fila: el preview ocupa todo el ancho
        // disponible y el inspector reserva su espacio (sin solapes).
        val element = selectedElement
        Row(
            modifier = Modifier.fillMaxSize().padding(top = 84.dp, bottom = 78.dp, start = 12.dp, end = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            BoxWithConstraints(
                modifier = Modifier.weight(1f).fillMaxHeight().clipToBounds(),
                contentAlignment = Alignment.Center,
            ) {
                // Marco a pantalla completa del area disponible; el zoom
                // escala el contenido alrededor del centro.
                AppTheme(
                    artworkColors = null,
                    userPreferences = koinInject<UserPreferencesRepository>(),
                    config = draft,
                ) {
                    Surface(
                        modifier = Modifier.fillMaxSize().graphicsLayer {
                            scaleX = zoom
                            scaleY = zoom
                        },
                        shape = MaterialTheme.shapes.extraLarge,
                        color = MaterialTheme.colorScheme.background,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                        shadowElevation = 12.dp,
                    ) {
                        PreviewWindow(
                            config = draft,
                            selectedTab = previewTab,
                            onTabSelected = { previewTab = it },
                            selectedElement = selectedElement,
                            onElementSelected = { selectedElement = it },
                            onRailPositionChange = { pos ->
                                edit(draft.copy(layout = draft.layout.copy(navigationRailPosition = pos)))
                            },
                            onMiniPlayerPositionChange = { pos ->
                                edit(draft.copy(components = draft.components.copy(miniPlayerPosition = pos)))
                            },
                        )
                    }
                }
            }
            if (element != null) {
                // Asa de redimensionado entre el preview y el inspector.
                Box(
                    modifier = Modifier.width(14.dp).fillMaxHeight().pointerInput(Unit) {
                        detectHorizontalDragGestures { change, dragAmount ->
                            change.consume()
                            rightPanelWidth = (rightPanelWidth - dragAmount.toDp()).coerceIn(280.dp, 460.dp)
                        }
                    }.pointerHoverIcon(PointerIcon.Hand),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier.width(3.dp).height(48.dp).clip(RoundedCornerShape(50))
                            .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                    )
                }
                // Inspector contextual: solo aparece al seleccionar una pieza
                // del preview (rail, miniplayer o pagina).
                Surface(
                    modifier = Modifier.width(rightPanelWidth).fillMaxHeight(),
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.92f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
                    shadowElevation = 10.dp,
                ) {
                    Column(
                        modifier = Modifier.fillMaxHeight().verticalScroll(rememberScrollState()).padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(20.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                element.label(),
                                style = MaterialTheme.typography.titleLarge,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                            )
                            PButtonIcon(onClick = { selectedElement = null }) {
                                Icon(Icons.Rounded.Close, null)
                            }
                        }
                        EditorInspectorPanel(element = element, draft = draft, edit = ::edit, editDrag = ::editDrag, finishDrag = ::finishDrag)
                    }
                }
            }
        }
        // Toolbar flotante superior.
        Surface(
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 14.dp),
            shape = RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.92f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
            shadowElevation = 10.dp,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                PButtonText(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, null)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(Res.string.back))
                }
                Text(
                    stringResource(Res.string.design_studio),
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                )
                // Globales de la app: modo claro/oscuro y color.
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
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
                Box {
                    PButtonOutline(onClick = { paletteMenuOpen = true }) {
                        Box(
                            modifier = Modifier.size(16.dp).clip(CircleShape)
                                .background(Color(draft.color.palette.primary)),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(draft.color.palette.displayName())
                    }
                    DropdownMenu(
                        expanded = paletteMenuOpen,
                        onDismissRequest = { paletteMenuOpen = false },
                    ) {
                        FlowRow(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            ThemePalette.entries.forEach { palette ->
                                val selected = draft.color.palette == palette
                                Box(
                                    modifier = Modifier.size(36.dp).clip(CircleShape)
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
                                            edit(draft.copy(color = draft.color.copy(palette = palette)))
                                            paletteMenuOpen = false
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (selected) {
                                        Icon(
                                            Icons.Rounded.Check,
                                            null,
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                        }
                        HorizontalDivider()
                        Text(
                            stringResource(Res.string.palette_style),
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                        ThemePaletteStyle.entries.forEach { style ->
                            DropdownMenuItem(
                                text = { Text(style.displayName()) },
                                onClick = {
                                    edit(draft.copy(color = draft.color.copy(paletteStyle = style)))
                                    paletteMenuOpen = false
                                },
                                leadingIcon = {
                                    if (draft.color.paletteStyle == style) {
                                        Icon(Icons.Rounded.Check, null)
                                    }
                                },
                            )
                        }
                        HorizontalDivider()
                        Text(
                            stringResource(Res.string.design_dark_level),
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                        DarkLevel.entries.forEach { level ->
                            DropdownMenuItem(
                                text = { Text(level.displayName()) },
                                onClick = {
                                    edit(draft.copy(color = draft.color.copy(darkLevel = level)))
                                    paletteMenuOpen = false
                                },
                                leadingIcon = {
                                    if (draft.color.darkLevel == level) {
                                        Icon(Icons.Rounded.Check, null)
                                    }
                                },
                            )
                        }
                    }
                }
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
        }

        // Controles flotantes inferiores: zoom y tamaño simulado de ventana.
        Surface(
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp),
            shape = RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.92f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
            shadowElevation = 10.dp,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                PreviewTab.entries.forEach { tab ->
                    PButtonIcon(onClick = { previewTab = tab }) {
                        Icon(
                            tab.icon(),
                            tab.label(),
                            tint = if (previewTab == tab) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                PButtonText(onClick = { zoom = (zoom - 0.1f).coerceAtLeast(0.5f) }) { Text("−") }
                Text("${(zoom * 100).roundToInt()}%", style = MaterialTheme.typography.labelLarge)
                PButtonText(onClick = { zoom = (zoom + 0.1f).coerceAtMost(1.6f) }) { Text("+") }
            }
        }
    }
}

@Composable
private fun EditorInspectorPanel(
    element: EditorElement,
    draft: ThemeConfig,
    edit: (ThemeConfig) -> Unit,
    editDrag: (ThemeConfig) -> Unit,
    finishDrag: () -> Unit,
) {
    when (element) {
        EditorElement.RAIL -> RailInspector(draft, edit, editDrag, finishDrag)
        EditorElement.MINIPLAYER -> MiniPlayerInspector(draft, edit, editDrag, finishDrag)
        EditorElement.PAGE -> PageInspector(draft, edit, editDrag, finishDrag)
    }
}

/**
 * Seccion del inspector: un titulo claro de lo que hace y sus controles
 * agrupados en una sola tarjeta, separados del resto de secciones.
 */
@Composable
private fun InspectorSection(
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            title,
            style = MaterialTheme.typography.titleMediumEmphasized,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.55f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                content()
            }
        }
    }
}
@Composable
private fun RailInspector(
    draft: ThemeConfig,
    edit: (ThemeConfig) -> Unit,
    editDrag: (ThemeConfig) -> Unit,
    finishDrag: () -> Unit,
) {
    val verticalRail = draft.layout.navigationRailPosition == NavigationRailPosition.LEFT ||
        draft.layout.navigationRailPosition == NavigationRailPosition.RIGHT
    Text(
        stringResource(Res.string.design_edge_drag_hint),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    InspectorSection(title = stringResource(Res.string.navigation_rail_style)) {
        VisualChoiceGrid(
            count = NavigationRailStyle.entries.size,
            selectedIndex = NavigationRailStyle.entries.indexOf(draft.layout.navigationRailStyle),
            onSelect = { index ->
                edit(
                    draft.copy(
                        layout = draft.layout.copy(navigationRailStyle = NavigationRailStyle.entries[index]),
                    ),
                )
            },
            label = { NavigationRailStyle.entries[it].displayName() },
        ) { RailStyleDiagram(NavigationRailStyle.entries[it]) }
        if (draft.layout.navigationRailStyle == NavigationRailStyle.FAB) {
            Text(
                stringResource(Res.string.design_rail_fab_note),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    InspectorSection(title = stringResource(Res.string.design_rail_position)) {
        VisualChoiceGrid(
            count = NavigationRailPosition.entries.size,
            selectedIndex = NavigationRailPosition.entries.indexOf(draft.layout.navigationRailPosition),
            onSelect = { index ->
                edit(
                    draft.copy(
                        layout = draft.layout.copy(navigationRailPosition = NavigationRailPosition.entries[index]),
                    ),
                )
            },
            label = { NavigationRailPosition.entries[it].label() },
        ) { RailPositionDiagram(NavigationRailPosition.entries[it]) }
        if (!verticalRail) {
            EditorSliderRow(
                label = stringResource(Res.string.design_rail_height),
                value = draft.layout.navigationRailHeightDp.toFloat(),
                valueRange = 48f..96f,
                format = { "%.0f dp".format(it) },
                onValueChange = { value ->
                    editDrag(
                        draft.copy(
                            layout = draft.layout.copy(navigationRailHeightDp = value.roundToInt()),
                        ),
                    )
                },
                onValueChangeFinished = { finishDrag() },
            )
        }
    }
    if (verticalRail && draft.layout.navigationRailStyle != NavigationRailStyle.FAB) {
        InspectorSection(title = stringResource(Res.string.design_section_size)) {
            when (draft.layout.navigationRailStyle) {
                NavigationRailStyle.DEFAULT -> EditorSliderRow(
                    label = stringResource(Res.string.design_rail_width),
                    value = draft.layout.navigationRailWidthDp.toFloat(),
                    valueRange = 64f..140f,
                    format = { "%.0f dp".format(it) },
                    onValueChange = { value ->
                        editDrag(
                            draft.copy(
                                layout = draft.layout.copy(navigationRailWidthDp = value.roundToInt()),
                            ),
                        )
                    },
                    onValueChangeFinished = { finishDrag() },
                )
                NavigationRailStyle.WIDE -> {
                    EditorSliderRow(
                        label = stringResource(Res.string.design_rail_wide_collapsed),
                        value = draft.layout.navigationRailWideCollapsedWidthDp.toFloat(),
                        valueRange = 64f..140f,
                        format = { "%.0f dp".format(it) },
                        onValueChange = { value ->
                            editDrag(
                                draft.copy(
                                    layout = draft.layout.copy(navigationRailWideCollapsedWidthDp = value.roundToInt()),
                                ),
                            )
                        },
                        onValueChangeFinished = { finishDrag() },
                    )
                    EditorSliderRow(
                        label = stringResource(Res.string.design_rail_wide_expanded),
                        value = draft.layout.navigationRailWideExpandedWidthDp.toFloat(),
                        valueRange = 160f..320f,
                        format = { "%.0f dp".format(it) },
                        onValueChange = { value ->
                            editDrag(
                                draft.copy(
                                    layout = draft.layout.copy(navigationRailWideExpandedWidthDp = value.roundToInt()),
                                ),
                            )
                        },
                        onValueChangeFinished = { finishDrag() },
                    )
                }
                NavigationRailStyle.COMPACT -> {
                    EditorSliderRow(
                        label = stringResource(Res.string.design_rail_compact_collapsed),
                        value = draft.layout.navigationRailCompactCollapsedWidthDp.toFloat(),
                        valueRange = 56f..100f,
                        format = { "%.0f dp".format(it) },
                        onValueChange = { value ->
                            editDrag(
                                draft.copy(
                                    layout = draft.layout.copy(navigationRailCompactCollapsedWidthDp = value.roundToInt()),
                                ),
                            )
                        },
                        onValueChangeFinished = { finishDrag() },
                    )
                    EditorSliderRow(
                        label = stringResource(Res.string.design_rail_compact_expanded),
                        value = draft.layout.navigationRailCompactExpandedWidthDp.toFloat(),
                        valueRange = 160f..300f,
                        format = { "%.0f dp".format(it) },
                        onValueChange = { value ->
                            editDrag(
                                draft.copy(
                                    layout = draft.layout.copy(navigationRailCompactExpandedWidthDp = value.roundToInt()),
                                ),
                            )
                        },
                        onValueChangeFinished = { finishDrag() },
                    )
                }
                NavigationRailStyle.FAB -> {}
            }
        }
    }
    InspectorSection(title = stringResource(Res.string.design_section_icons)) {
        EditorSliderRow(
            label = stringResource(Res.string.design_rail_icon_size),
            value = draft.layout.navigationRailIconSizeDp.toFloat(),
            valueRange = 16f..32f,
            format = { "%.0f dp".format(it) },
            onValueChange = { value ->
                editDrag(
                    draft.copy(
                        layout = draft.layout.copy(navigationRailIconSizeDp = value.roundToInt()),
                    ),
                )
            },
            onValueChangeFinished = { finishDrag() },
        )
        if (verticalRail && draft.layout.navigationRailStyle == NavigationRailStyle.DEFAULT) {
            EditorSwitchRow(
                label = stringResource(Res.string.design_rail_always_label),
                checked = draft.layout.navigationRailAlwaysShowLabel,
                onCheckedChange = { checked ->
                    edit(
                        draft.copy(
                            layout = draft.layout.copy(navigationRailAlwaysShowLabel = checked),
                        ),
                    )
                },
            )
        }
        if (verticalRail && (draft.layout.navigationRailStyle == NavigationRailStyle.WIDE ||
                draft.layout.navigationRailStyle == NavigationRailStyle.COMPACT)
        ) {
            EditorSwitchRow(
                label = stringResource(Res.string.design_rail_expanded_default),
                checked = draft.layout.navigationRailExpandedByDefault,
                onCheckedChange = { checked ->
                    edit(
                        draft.copy(
                            layout = draft.layout.copy(navigationRailExpandedByDefault = checked),
                        ),
                    )
                },
            )
        }
        EditorSwitchRow(
            label = stringResource(Res.string.design_rail_show_indicator),
            checked = draft.layout.navigationRailShowIndicator,
            onCheckedChange = { checked ->
                edit(
                    draft.copy(
                        layout = draft.layout.copy(navigationRailShowIndicator = checked),
                    ),
                )
            },
        )
    }
}
@Composable
private fun MiniPlayerInspector(
    draft: ThemeConfig,
    edit: (ThemeConfig) -> Unit,
    editDrag: (ThemeConfig) -> Unit,
    finishDrag: () -> Unit,
) {
    InspectorSection(title = stringResource(Res.string.design_miniplayer_position)) {
        VisualChoiceGrid(
            count = MiniPlayerPosition.entries.size,
            selectedIndex = MiniPlayerPosition.entries.indexOf(draft.components.miniPlayerPosition),
            onSelect = { index ->
                edit(
                    draft.copy(
                        components = draft.components.copy(miniPlayerPosition = MiniPlayerPosition.entries[index]),
                    ),
                )
            },
            label = { MiniPlayerPosition.entries[it].label() },
        ) { MiniPlayerPositionDiagram(MiniPlayerPosition.entries[it]) }
    }
    InspectorSection(title = stringResource(Res.string.design_miniplayer_style)) {
        VisualChoiceGrid(
            count = MiniPlayerStyle.entries.size,
            selectedIndex = MiniPlayerStyle.entries.indexOf(draft.components.miniPlayerStyle),
            onSelect = { index ->
                edit(
                    draft.copy(
                        components = draft.components.copy(miniPlayerStyle = MiniPlayerStyle.entries[index]),
                    ),
                )
            },
            label = { MiniPlayerStyle.entries[it].displayName() },
        ) { MiniPlayerStyleDiagram(MiniPlayerStyle.entries[it]) }
    }
    InspectorSection(title = stringResource(Res.string.design_miniplayer_design)) {
        VisualChoiceGrid(
            count = MiniPlayerDesign.entries.size,
            columns = 1,
            selectedIndex = MiniPlayerDesign.entries.indexOf(draft.components.miniPlayerDesign),
            onSelect = { index ->
                edit(
                    draft.copy(
                        components = draft.components.copy(miniPlayerDesign = MiniPlayerDesign.entries[index]),
                    ),
                )
            },
            label = { MiniPlayerDesign.entries[it].displayName() },
        ) { MiniPlayerDesignDiagram() }
    }
    InspectorSection(title = stringResource(Res.string.design_miniplayer_bg)) {
        VisualChoiceGrid(
            count = MiniPlayerBackgroundStyle.entries.size,
            selectedIndex = MiniPlayerBackgroundStyle.entries.indexOf(draft.components.miniPlayerBackground),
            onSelect = { index ->
                edit(
                    draft.copy(
                        components = draft.components.copy(miniPlayerBackground = MiniPlayerBackgroundStyle.entries[index]),
                    ),
                )
            },
            label = { MiniPlayerBackgroundStyle.entries[it].displayName() },
        ) { MiniPlayerBackgroundDiagram(MiniPlayerBackgroundStyle.entries[it]) }
    }
    InspectorSection(title = stringResource(Res.string.design_seekbar_style)) {
        VisualChoiceGrid(
            count = SeekBarStyle.entries.size,
            selectedIndex = SeekBarStyle.entries.indexOf(draft.components.seekBarStyle),
            onSelect = { index ->
                edit(
                    draft.copy(
                        components = draft.components.copy(seekBarStyle = SeekBarStyle.entries[index]),
                    ),
                )
            },
            label = { SeekBarStyle.entries[it].displayName() },
        ) {
            Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp)) {
                PreviewSeekBar(SeekBarStyle.entries[it])
            }
        }
    }
    InspectorSection(title = stringResource(Res.string.design_section_nowplaying)) {
        EditorSwitchRow(
            label = stringResource(Res.string.design_nowplaying_autohide),
            checked = draft.components.nowPlayingAutoHide,
            onCheckedChange = { checked ->
                edit(
                    draft.copy(
                        components = draft.components.copy(nowPlayingAutoHide = checked),
                    ),
                )
            },
        )
    }
}
@Composable
private fun PageInspector(
    draft: ThemeConfig,
    edit: (ThemeConfig) -> Unit,
    editDrag: (ThemeConfig) -> Unit,
    finishDrag: () -> Unit,
) {
    InspectorSection(title = stringResource(Res.string.design_section_layout)) {
        VisualChoiceGrid(
            count = LayoutMode.entries.size,
            selectedIndex = LayoutMode.entries.indexOf(draft.layout.layoutMode),
            onSelect = { index ->
                edit(
                    draft.copy(
                        layout = draft.layout.copy(layoutMode = LayoutMode.entries[index]),
                    ),
                )
            },
            label = { LayoutMode.entries[it].displayName() },
        ) { LayoutModeDiagram(LayoutMode.entries[it]) }
    }
    if (draft.layout.layoutMode == LayoutMode.ISLANDS) {
        InspectorSection(title = stringResource(Res.string.design_island_style)) {
            VisualChoiceGrid(
                count = IslandStyle.entries.size,
                selectedIndex = IslandStyle.entries.indexOf(draft.layout.islandStyle),
                onSelect = { index ->
                    edit(
                        draft.copy(
                            layout = draft.layout.copy(islandStyle = IslandStyle.entries[index]),
                        ),
                    )
                },
                label = { IslandStyle.entries[it].displayName() },
            ) { IslandDiagram(IslandStyle.entries[it]) }
        }
    }
    InspectorSection(title = stringResource(Res.string.settings_corner_style)) {
        VisualChoiceGrid(
            count = CornerStyle.entries.size,
            selectedIndex = CornerStyle.entries.indexOf(draft.layout.cornerStyle),
            onSelect = { index ->
                edit(
                    draft.copy(
                        layout = draft.layout.copy(cornerStyle = CornerStyle.entries[index]),
                    ),
                )
            },
            label = { CornerStyle.entries[it].displayName() },
        ) { CornerDiagram(CornerStyle.entries[it]) }
    }
    InspectorSection(title = stringResource(Res.string.design_library_view)) {
        VisualChoiceGrid(
            count = LibraryViewMode.entries.size,
            selectedIndex = LibraryViewMode.entries.indexOf(draft.layout.libraryViewMode),
            onSelect = { index ->
                edit(
                    draft.copy(
                        layout = draft.layout.copy(libraryViewMode = LibraryViewMode.entries[index]),
                    ),
                )
            },
            label = {
                stringResource(
                    if (LibraryViewMode.entries[it] == LibraryViewMode.GRID) {
                        Res.string.design_view_grid
                    } else {
                        Res.string.design_view_list
                    },
                )
            },
        ) { LibraryViewDiagram(LibraryViewMode.entries[it]) }
    }
    InspectorSection(title = stringResource(Res.string.design_app_background)) {
        VisualChoiceGrid(
            count = BackgroundStyle.entries.size,
            selectedIndex = BackgroundStyle.entries.indexOf(draft.surface.appBackground),
            onSelect = { index ->
                edit(
                    draft.copy(
                        surface = draft.surface.copy(appBackground = BackgroundStyle.entries[index]),
                    ),
                )
            },
            label = { BackgroundStyle.entries[it].displayName() },
        ) { BackgroundDiagram(BackgroundStyle.entries[it]) }
    }
    InspectorSection(title = stringResource(Res.string.now_playing_background)) {
        VisualChoiceGrid(
            count = BackgroundStyle.entries.size,
            selectedIndex = BackgroundStyle.entries.indexOf(draft.surface.nowPlayingBackground),
            onSelect = { index ->
                edit(
                    draft.copy(
                        surface = draft.surface.copy(nowPlayingBackground = BackgroundStyle.entries[index]),
                    ),
                )
            },
            label = { BackgroundStyle.entries[it].displayName() },
        ) { BackgroundDiagram(BackgroundStyle.entries[it]) }
    }
    InspectorSection(title = stringResource(Res.string.appearance_typography)) {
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
    InspectorSection(title = stringResource(Res.string.design_section_effects)) {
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
                        effects = draft.effects.copy(liquidGlassRefraction = value),
                    ),
                )
            },
            onValueChangeFinished = { finishDrag() },
        )
    }
}
/** Pestanas simuladas de la ventana de preview (sin red ni video). */
private enum class PreviewTab { HOME, SEARCH, LIBRARY, ACCOUNT, SETTINGS }

@Composable
private fun PreviewTab.label(): String = when (this) {
    PreviewTab.HOME -> stringResource(Res.string.nav_home)
    PreviewTab.SEARCH -> stringResource(Res.string.nav_search)
    PreviewTab.LIBRARY -> stringResource(Res.string.nav_library)
    PreviewTab.ACCOUNT -> stringResource(Res.string.nav_account)
    PreviewTab.SETTINGS -> stringResource(Res.string.nav_settings)
}

private fun PreviewTab.icon(): ImageVector = when (this) {
    PreviewTab.HOME -> Icons.Rounded.Home
    PreviewTab.SEARCH -> Icons.Rounded.Search
    PreviewTab.LIBRARY -> Icons.Rounded.LibraryMusic
    PreviewTab.ACCOUNT -> Icons.Rounded.Person
    PreviewTab.SETTINGS -> Icons.Rounded.Settings
}

@Composable
private fun NavigationRailPosition.label(): String = when (this) {
    NavigationRailPosition.LEFT -> stringResource(Res.string.design_position_left)
    NavigationRailPosition.RIGHT -> stringResource(Res.string.design_position_right)
    NavigationRailPosition.TOP -> stringResource(Res.string.design_position_top)
    NavigationRailPosition.BOTTOM -> stringResource(Res.string.design_position_bottom)
}

@Composable
private fun MiniPlayerPosition.label(): String = when (this) {
    MiniPlayerPosition.LEFT -> stringResource(Res.string.design_position_left)
    MiniPlayerPosition.RIGHT -> stringResource(Res.string.design_position_right)
    MiniPlayerPosition.TOP -> stringResource(Res.string.design_position_top)
    MiniPlayerPosition.BOTTOM -> stringResource(Res.string.design_position_bottom)
}

private val previewMainTabs
 = listOf(PreviewTab.HOME, PreviewTab.SEARCH, PreviewTab.LIBRARY)
private val previewBottomTabs = listOf(PreviewTab.ACCOUNT, PreviewTab.SETTINGS)

private data class PreviewSong(val title: String, val artist: String)

private val previewSongs = listOf(
    PreviewSong("Canción de ejemplo", "Artista de ejemplo"),
    PreviewSong("Tema de muestra", "Banda de muestra"),
    PreviewSong("Melodía de prueba", "Grupo de prueba"),
    PreviewSong("Balada de ejemplo", "Solista de ejemplo"),
    PreviewSong("Ritmo de muestra", "Conjunto de muestra"),
)

/**
 * Ventana simulada del preview: rail segun el borrador anclado al borde
 * elegido (arrastrable hacia cualquier borde), contenido al lado y
 * miniplayer superpuesto, tambien arrastrable a los 4 bordes.
 */
@Composable
private fun PreviewWindow(
    config: ThemeConfig,
    selectedTab: PreviewTab,
    onTabSelected: (PreviewTab) -> Unit,
    selectedElement: EditorElement?,
    onElementSelected: (EditorElement?) -> Unit,
    onRailPositionChange: (NavigationRailPosition) -> Unit,
    onMiniPlayerPositionChange: (MiniPlayerPosition) -> Unit,
) {
    val layout = config.layout
    val railPos = layout.navigationRailPosition
    val railHorizontal = railPos == NavigationRailPosition.TOP || railPos == NavigationRailPosition.BOTTOM
    val islandsPadding = if (layout.layoutMode == LayoutMode.ISLANDS) layout.islandStyle.gapDp.dp else 0.dp
    val squareDivider = layout.layoutMode == LayoutMode.SQUARE && layout.navigationRailStyle != NavigationRailStyle.FAB
    val miniPos = config.components.miniPlayerPosition
    val miniStyle = config.components.miniPlayerStyle
    val miniOnSelect: () -> Unit = {
        onElementSelected(if (selectedElement == EditorElement.MINIPLAYER) null else EditorElement.MINIPLAYER)
    }
    val miniOnPosChange: (MiniPlayerPosition) -> Unit = { pos ->
        onElementSelected(EditorElement.MINIPLAYER)
        onMiniPlayerPositionChange(pos)
    }
    // Reserva espejo del shell real: con miniplayer flotante/integrado en
    // TOP/BOTTOM, la pagina mock arranca fuera de la pill (como el compacto).
    val previewTopPad = when {
        miniStyle == MiniPlayerStyle.BAR || miniPos != MiniPlayerPosition.TOP -> 0.dp
        miniStyle == MiniPlayerStyle.DOCKED -> 78.dp
        miniStyle == MiniPlayerStyle.FLOATING_COMPACT -> 12.dp + 76.dp + 8.dp
        else -> 12.dp + 78.dp + 8.dp
    }
    val previewBottomPad = when {
        miniStyle == MiniPlayerStyle.BAR || miniPos != MiniPlayerPosition.BOTTOM -> 0.dp
        miniStyle == MiniPlayerStyle.DOCKED -> 78.dp
        miniStyle == MiniPlayerStyle.FLOATING_COMPACT -> 12.dp + 76.dp + 8.dp
        else -> 12.dp + 78.dp + 8.dp
    }

    val railAt: @Composable (Modifier) -> Unit = { mod ->
        Box(
            modifier = mod
                .then(
                    if (selectedElement == EditorElement.RAIL) {
                        Modifier.border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(12.dp))
                    } else {
                        Modifier
                    },
                )
                .edgeDraggable(railPos) { target ->
                    onElementSelected(EditorElement.RAIL)
                    onRailPositionChange(target.toRailPosition())
                }
                .clickable { onElementSelected(EditorElement.RAIL) }
                .pointerHoverIcon(PointerIcon.Hand),
        ) {
            when (layout.navigationRailStyle) {
                NavigationRailStyle.FAB -> {
                    if (railHorizontal) {
                        Box(
                            modifier = Modifier.fillMaxWidth()
                                .height(maxOf(layout.navigationRailHeightDp, 76).dp)
                                .background(
                                    if (LocalAppBackdrop.current.active) {
                                        MaterialTheme.colorScheme.background.copy(
                                            alpha = LocalAppBackdrop.current.scrollFraction.coerceIn(0f, 1f),
                                        )
                                    } else {
                                        LocalChromeSurface.current
                                    },
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            PreviewFabPill(layout, selectedTab, { tab ->
                                onTabSelected(tab)
                                onElementSelected(EditorElement.RAIL)
                            }, horizontal = true)
                        }
                    } else {
                        Box(
                            modifier = Modifier.width(layout.navigationRailWidthDp.dp).fillMaxHeight()
                                .background(
                                    if (LocalAppBackdrop.current.active) {
                                        MaterialTheme.colorScheme.background.copy(
                                            alpha = LocalAppBackdrop.current.scrollFraction.coerceIn(0f, 1f),
                                        )
                                    } else {
                                        LocalChromeSurface.current
                                    },
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            PreviewFabPill(layout, selectedTab, { tab ->
                                onTabSelected(tab)
                                onElementSelected(EditorElement.RAIL)
                            }, horizontal = false)
                        }
                    }
                }
                else -> if (railHorizontal) {
                    PreviewRailHorizontal(layout, selectedTab) { tab ->
                        onTabSelected(tab)
                        onElementSelected(EditorElement.RAIL)
                    }
                } else when (layout.navigationRailStyle) {
                    NavigationRailStyle.DEFAULT -> PreviewRailDefault(layout, selectedTab) { tab ->
                        onTabSelected(tab)
                        onElementSelected(EditorElement.RAIL)
                    }
                    NavigationRailStyle.WIDE -> PreviewRailWide(layout, selectedTab) { tab ->
                        onTabSelected(tab)
                        onElementSelected(EditorElement.RAIL)
                    }
                    NavigationRailStyle.COMPACT -> PreviewRailCompact(layout, selectedTab) { tab ->
                        onTabSelected(tab)
                        onElementSelected(EditorElement.RAIL)
                    }
                    NavigationRailStyle.FAB -> {}
                }
            }
        }
    }

    val contentAt: @Composable (Modifier) -> Unit = { mod ->
        Column(
            modifier = mod.padding(
                start = if (railPos == NavigationRailPosition.RIGHT) islandsPadding else 0.dp,
                end = if (railPos == NavigationRailPosition.RIGHT) 0.dp else islandsPadding,
                top = if (railPos == NavigationRailPosition.TOP) islandsPadding else 0.dp,
                bottom = islandsPadding,
            ),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("PaltaSound", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.weight(1f))
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            Icons.Rounded.Search,
                            null,
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            stringResource(Res.string.title_bar_search_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            Box(
                modifier = Modifier.weight(1f).fillMaxWidth()
                    .then(
                        if (selectedElement == EditorElement.PAGE) {
                            Modifier.border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(12.dp))
                        } else {
                            Modifier
                        },
                    )
                    .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) {
                        onElementSelected(EditorElement.PAGE)
                    },
            ) {
                when (selectedTab) {
                    PreviewTab.HOME -> PreviewHomePage(previewTopPad, previewBottomPad)
                    PreviewTab.SEARCH -> PreviewSearchPage(previewTopPad, previewBottomPad)
                    PreviewTab.LIBRARY -> PreviewLibraryPage(layout.libraryViewMode, previewTopPad, previewBottomPad)
                    PreviewTab.ACCOUNT -> PreviewAccountPage(previewTopPad, previewBottomPad)
                    PreviewTab.SETTINGS -> PreviewSettingsPage(previewTopPad, previewBottomPad)
                }
                if (miniStyle != MiniPlayerStyle.BAR) {
                    val docked = miniStyle == MiniPlayerStyle.DOCKED
                    PreviewMiniPlayer(
                        config = config,
                        selected = selectedElement == EditorElement.MINIPLAYER,
                        modifier = Modifier
                            .align(
                                when (miniPos) {
                                    MiniPlayerPosition.TOP -> Alignment.TopCenter
                                    MiniPlayerPosition.BOTTOM -> Alignment.BottomCenter
                                    MiniPlayerPosition.LEFT -> Alignment.CenterStart
                                    MiniPlayerPosition.RIGHT -> Alignment.CenterEnd
                                },
                            )
                            .padding(
                                start = if (docked) 0.dp else 12.dp,
                                end = if (docked) 0.dp else 12.dp,
                                top = if (docked && miniPos == MiniPlayerPosition.TOP) 0.dp else 12.dp,
                                bottom = if (docked && miniPos == MiniPlayerPosition.BOTTOM) 0.dp else 12.dp,
                            ),
                        onSelect = miniOnSelect,
                        onPositionChange = miniOnPosChange,
                    )
                }
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        val shellContent: @Composable (Modifier) -> Unit = { mod ->
            when (railPos) {
                NavigationRailPosition.LEFT -> Row(modifier = mod) {
                    railAt(Modifier)
                    if (squareDivider) {
                        Box(
                            modifier = Modifier.width(1.dp).fillMaxHeight()
                                .background(MaterialTheme.colorScheme.outlineVariant),
                        )
                    }
                    contentAt(Modifier.weight(1f))
                }
                NavigationRailPosition.RIGHT -> Row(modifier = mod) {
                    contentAt(Modifier.weight(1f))
                    if (squareDivider) {
                        Box(
                            modifier = Modifier.width(1.dp).fillMaxHeight()
                                .background(MaterialTheme.colorScheme.outlineVariant),
                        )
                    }
                    railAt(Modifier)
                }
                NavigationRailPosition.TOP -> Column(modifier = mod) {
                    railAt(Modifier)
                    if (squareDivider) {
                        Box(
                            modifier = Modifier.fillMaxWidth().height(1.dp)
                                .background(MaterialTheme.colorScheme.outlineVariant),
                        )
                    }
                    contentAt(Modifier.weight(1f))
                }
                NavigationRailPosition.BOTTOM -> Column(modifier = mod) {
                    contentAt(Modifier.weight(1f))
                    if (squareDivider) {
                        Box(
                            modifier = Modifier.fillMaxWidth().height(1.dp)
                                .background(MaterialTheme.colorScheme.outlineVariant),
                        )
                    }
                    railAt(Modifier)
                }
            }
        }
        if (miniStyle == MiniPlayerStyle.BAR) {
            // Barra fija: ocupa su propia franja del layout (como en la app
            // real, fuera de la fila del rail), nunca encima del rail.
            Box(modifier = Modifier.fillMaxSize()) {
                when (miniPos) {
                    MiniPlayerPosition.BOTTOM -> Column(modifier = Modifier.fillMaxSize()) {
                        shellContent(Modifier.weight(1f))
                        PreviewMiniPlayer(
                            config = config,
                            selected = selectedElement == EditorElement.MINIPLAYER,
                            modifier = Modifier.fillMaxWidth(),
                            onSelect = miniOnSelect,
                            onPositionChange = miniOnPosChange,
                        )
                    }
                    MiniPlayerPosition.TOP -> Column(modifier = Modifier.fillMaxSize()) {
                        PreviewMiniPlayer(
                            config = config,
                            selected = selectedElement == EditorElement.MINIPLAYER,
                            modifier = Modifier.fillMaxWidth(),
                            onSelect = miniOnSelect,
                            onPositionChange = miniOnPosChange,
                        )
                        shellContent(Modifier.weight(1f))
                    }
                    MiniPlayerPosition.LEFT -> Row(modifier = Modifier.fillMaxSize()) {
                        PreviewMiniPlayer(
                            config = config,
                            selected = selectedElement == EditorElement.MINIPLAYER,
                            modifier = Modifier.fillMaxHeight(),
                            onSelect = miniOnSelect,
                            onPositionChange = miniOnPosChange,
                        )
                        shellContent(Modifier.weight(1f))
                    }
                    MiniPlayerPosition.RIGHT -> Row(modifier = Modifier.fillMaxSize()) {
                        shellContent(Modifier.weight(1f))
                        PreviewMiniPlayer(
                            config = config,
                            selected = selectedElement == EditorElement.MINIPLAYER,
                            modifier = Modifier.fillMaxHeight(),
                            onSelect = miniOnSelect,
                            onPositionChange = miniOnPosChange,
                        )
                    }
                }
            }
        } else {
            Box(modifier = Modifier.fillMaxSize()) {
                shellContent(Modifier.fillMaxSize())
            }
        }
    }
}
@Composable
private fun PreviewRailDefault(
    layout: ThemeLayoutConfig,
    selectedTab: PreviewTab,
    onTabSelected: (PreviewTab) -> Unit,
) {
    NavigationRail(
        modifier = Modifier.width(layout.navigationRailWidthDp.dp),
        containerColor = LocalChromeSurface.current,
    ) {
        Spacer(Modifier.height(26.dp))
        previewMainTabs.forEach { tab ->
            NavigationRailItem(
                selected = selectedTab == tab,
                onClick = { onTabSelected(tab) },
                icon = { Icon(tab.icon(), null, modifier = Modifier.size(layout.navigationRailIconSizeDp.dp)) },
                label = { Text(tab.label()) },
                modifier = Modifier.pointerHoverIcon(PointerIcon.Hand),
                alwaysShowLabel = layout.navigationRailAlwaysShowLabel,
                colors = NavigationRailItemDefaults.colors(
                    indicatorColor = if (layout.navigationRailShowIndicator) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        Color.Transparent
                    },
                ),
            )
        }
        Spacer(Modifier.weight(1f))
        previewBottomTabs.forEach { tab ->
            NavigationRailItem(
                selected = selectedTab == tab,
                onClick = { onTabSelected(tab) },
                icon = { Icon(tab.icon(), null, modifier = Modifier.size(layout.navigationRailIconSizeDp.dp)) },
                label = { Text(tab.label()) },
                modifier = Modifier.pointerHoverIcon(PointerIcon.Hand),
                alwaysShowLabel = layout.navigationRailAlwaysShowLabel,
                colors = NavigationRailItemDefaults.colors(
                    indicatorColor = if (layout.navigationRailShowIndicator) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        Color.Transparent
                    },
                ),
            )
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun PreviewRailWide(
    layout: ThemeLayoutConfig,
    selectedTab: PreviewTab,
    onTabSelected: (PreviewTab) -> Unit,
) {
    var expanded by remember(layout.navigationRailExpandedByDefault) {
        mutableStateOf(layout.navigationRailExpandedByDefault)
    }
    val width by animateDpAsState(
        targetValue = if (expanded) layout.navigationRailWideExpandedWidthDp.dp else layout.navigationRailWideCollapsedWidthDp.dp,
        animationSpec = tween(220),
        label = "previewWideRailWidth",
    )
    Surface(
        modifier = Modifier.width(width).fillMaxHeight(),
        color = LocalChromeSurface.current,
    ) {
        Column(
            modifier = Modifier.fillMaxHeight().padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = if (expanded) 12.dp else 0.dp),
                horizontalArrangement = if (expanded) Arrangement.Start else Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PButtonIcon(onClick = { expanded = !expanded }) {
                    Icon(if (expanded) Icons.AutoMirrored.Filled.MenuOpen else Icons.Filled.Menu, null)
                }
            }
            Spacer(Modifier.height(4.dp))
            previewMainTabs.forEach { tab ->
                PreviewWideRailItem(tab, layout, expanded, selectedTab == tab) { onTabSelected(tab) }
            }
            Spacer(Modifier.weight(1f))
            previewBottomTabs.forEach { tab ->
                PreviewWideRailItem(tab, layout, expanded, selectedTab == tab) { onTabSelected(tab) }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun PreviewWideRailItem(
    tab: PreviewTab,
    layout: ThemeLayoutConfig,
    expanded: Boolean,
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
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = if (expanded) 12.dp else 0.dp, vertical = 2.dp)
            .height(52.dp)
            .clip(RoundedCornerShape(50))
            .background(bg)
            .clickable(onClick = onClick)
            .pointerHoverIcon(PointerIcon.Hand)
            .padding(horizontal = if (expanded) 14.dp else 0.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (expanded) Arrangement.Start else Arrangement.Center,
    ) {
        Icon(tab.icon(), tab.label(), tint = content, modifier = Modifier.size(layout.navigationRailIconSizeDp.dp))
        if (expanded) {
            Spacer(Modifier.width(12.dp))
            Text(tab.label(), color = content, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun PreviewRailCompact(
    layout: ThemeLayoutConfig,
    selectedTab: PreviewTab,
    onTabSelected: (PreviewTab) -> Unit,
) {
    var expanded by remember(layout.navigationRailExpandedByDefault) {
        mutableStateOf(layout.navigationRailExpandedByDefault)
    }
    val width by animateDpAsState(
        targetValue = if (expanded) layout.navigationRailCompactExpandedWidthDp.dp else layout.navigationRailCompactCollapsedWidthDp.dp,
        animationSpec = tween(220),
        label = "previewCompactRailWidth",
    )
    Box(
        modifier = Modifier.fillMaxHeight()
            .background(
                if (LocalIsSolidBackground.current) MaterialTheme.colorScheme.background else Color.Transparent
            )
            .padding(horizontal = 8.dp, vertical = 12.dp),
    ) {
        Surface(
            modifier = Modifier.width(width).fillMaxHeight(),
            shape = RoundedCornerShape(30.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
            tonalElevation = 0.dp,
        ) {
            Column(
                modifier = Modifier.fillMaxHeight().padding(horizontal = 10.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                PreviewCompactRailItem(
                    icon = Icons.AutoMirrored.Filled.MenuOpen,
                    label = stringResource(if (expanded) Res.string.nav_collapse else Res.string.nav_expand),
                    selected = false,
                    expanded = expanded,
                    layout = layout,
                    onClick = { expanded = !expanded },
                )
                Spacer(Modifier.height(10.dp))
                previewMainTabs.forEach { tab ->
                    PreviewCompactRailItem(tab.icon(), tab.label(), selectedTab == tab, expanded, layout) { onTabSelected(tab) }
                }
                Spacer(Modifier.weight(1f))
                previewBottomTabs.forEach { tab ->
                    PreviewCompactRailItem(tab.icon(), tab.label(), selectedTab == tab, expanded, layout) { onTabSelected(tab) }
                }
            }
        }
    }
}

@Composable
private fun PreviewCompactRailItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    expanded: Boolean,
    layout: ThemeLayoutConfig,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val bg = if (selected && layout.navigationRailShowIndicator) scheme.surfaceContainerHighest else Color.Transparent
    val content = if (selected) scheme.onSurface else scheme.onSurfaceVariant
    Row(
        modifier = Modifier.height(46.dp)
            .then(if (expanded) Modifier.fillMaxWidth() else Modifier.width(46.dp))
            .clip(RoundedCornerShape(50))
            .background(bg)
            .clickable(onClick = onClick)
            .pointerHoverIcon(PointerIcon.Hand)
            .padding(horizontal = if (expanded) 12.dp else 0.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(46.dp), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = label, tint = content, modifier = Modifier.size(layout.navigationRailIconSizeDp.dp))
        }
        if (expanded) {
            Text(label, style = MaterialTheme.typography.labelLarge, color = content, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun PreviewRailHorizontal(
    layout: ThemeLayoutConfig,
    selectedTab: PreviewTab,
    onTabSelected: (PreviewTab) -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth().height(layout.navigationRailHeightDp.dp),
        color = LocalChromeSurface.current,
    ) {
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            previewMainTabs.forEach { tab ->
                PreviewHorizontalRailItem(tab, layout, selectedTab == tab) { onTabSelected(tab) }
            }
            Spacer(Modifier.weight(1f))
            previewBottomTabs.forEach { tab ->
                PreviewHorizontalRailItem(tab, layout, selectedTab == tab) { onTabSelected(tab) }
            }
        }
    }
}

@Composable
private fun PreviewHorizontalRailItem(
    tab: PreviewTab,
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
            .clickable(onClick = onClick)
            .pointerHoverIcon(PointerIcon.Hand)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(tab.icon(), null, tint = content, modifier = Modifier.size(layout.navigationRailIconSizeDp.dp))
        if (layout.navigationRailAlwaysShowLabel || selected) {
            Text(tab.label(), color = content, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun PreviewFabPill(
    layout: ThemeLayoutConfig,
    selectedTab: PreviewTab,
    onTabSelected: (PreviewTab) -> Unit,
    horizontal: Boolean,
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.95f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
        shadowElevation = 8.dp,
    ) {
        if (horizontal) {
            Row(Modifier.padding(8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                (previewMainTabs + previewBottomTabs).forEach { tab ->
                    PreviewFabItem(tab, layout, selectedTab == tab) { onTabSelected(tab) }
                }
            }
        } else {
            Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                (previewMainTabs + previewBottomTabs).forEach { tab ->
                    PreviewFabItem(tab, layout, selectedTab == tab) { onTabSelected(tab) }
                }
            }
        }
    }
}
@Composable
private fun PreviewFabItem(
    tab: PreviewTab,
    layout: ThemeLayoutConfig,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier.size(52.dp).clip(CircleShape)
            .background(
                if (selected && layout.navigationRailShowIndicator) {
                    MaterialTheme.colorScheme.secondaryContainer
                } else {
                    Color.Transparent
                },
            )
            .clickable(onClick = onClick)
            .pointerHoverIcon(PointerIcon.Hand),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            tab.icon(),
            tab.label(),
            tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(layout.navigationRailIconSizeDp.dp),
        )
    }
}

/**
 * Miniplayer simulado del preview: refleja estilo (barra, flotante,
 * compacto o acoplado), fondo (solido, translucido o cover), seekbar y
 * posicion del borrador. Arrastrable a los 4 bordes.
 */
@Composable
private fun PreviewMiniPlayer(
    config: ThemeConfig,
    selected: Boolean = false,
    onSelect: () -> Unit = {},
    modifier: Modifier = Modifier,
    onPositionChange: (MiniPlayerPosition) -> Unit,
) {
    val components = config.components
    val pos = components.miniPlayerPosition
    val style = components.miniPlayerStyle
    val horizontal = pos == MiniPlayerPosition.TOP || pos == MiniPlayerPosition.BOTTOM
    val compact = style == MiniPlayerStyle.FLOATING_COMPACT
    val floating = style == MiniPlayerStyle.FLOATING || compact
    val scheme = MaterialTheme.colorScheme
    val shape = when (style) {
        MiniPlayerStyle.FLOATING -> RoundedCornerShape(24.dp)
        MiniPlayerStyle.FLOATING_COMPACT -> RoundedCornerShape(50)
        MiniPlayerStyle.BAR, MiniPlayerStyle.DOCKED -> RectangleShape
    }
    val bgBrush = when (components.miniPlayerBackground) {
        MiniPlayerBackgroundStyle.SOLID -> Brush.verticalGradient(
            listOf(scheme.surfaceContainer, scheme.surfaceContainer),
        )
        MiniPlayerBackgroundStyle.TRANSLUCENT -> Brush.verticalGradient(
            listOf(
                scheme.surfaceContainer.copy(alpha = 0.94f),
                scheme.surfaceContainerHigh.copy(alpha = 0.88f),
            ),
        )
        MiniPlayerBackgroundStyle.COVER -> Brush.horizontalGradient(
            listOf(
                scheme.primaryContainer.copy(alpha = 0.92f),
                scheme.secondaryContainer.copy(alpha = 0.88f),
                scheme.tertiaryContainer.copy(alpha = 0.88f),
            ),
        )
    }
    Surface(
        modifier = modifier
            .clickable { onSelect() }
            .edgeDraggable(pos) { onPositionChange(it.toMiniPlayerPosition()) }
            .pointerHoverIcon(PointerIcon.Hand),
        shape = shape,
        color = Color.Transparent,
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
            },
        ),
        shadowElevation = if (floating) 10.dp else 0.dp,
    ) {
        Box(modifier = Modifier.background(bgBrush)) {
            if (horizontal) {
                PreviewMiniPlayerHorizontal(config, compact)
            } else {
                PreviewMiniPlayerVertical(config, compact)
            }
        }
    }
}

@Composable
private fun PreviewMiniPlayerHorizontal(config: ThemeConfig, compact: Boolean) {
    val style = config.components.miniPlayerStyle
    val fullWidth = style == MiniPlayerStyle.BAR || style == MiniPlayerStyle.DOCKED ||
        style == MiniPlayerStyle.FLOATING
    Column(
        modifier = if (fullWidth) Modifier.fillMaxWidth() else Modifier.widthIn(max = 520.dp).fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth()
                .padding(
                    horizontal = if (compact) 10.dp else 12.dp,
                    vertical = if (compact) 7.dp else 12.dp,
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (compact) 10.dp else 12.dp),
        ) {
            Box(
                modifier = Modifier.size(if (compact) 40.dp else 52.dp)
                    .clip(MaterialTheme.shapes.small)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.MusicNote,
                    null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(if (compact) 20.dp else 24.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "Canción de ejemplo",
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "Artista de ejemplo",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!compact) {
                    Spacer(Modifier.height(4.dp))
                    PreviewSeekBar(config.components.seekBarStyle)
                }
            }
            if (!compact) {
                Icon(
                    Icons.Rounded.SkipPrevious,
                    null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp),
                )
            }
            Box(
                modifier = Modifier.size(if (compact) 36.dp else 40.dp).clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.PlayArrow,
                    null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(if (compact) 18.dp else 20.dp),
                )
            }
            Icon(
                Icons.Rounded.SkipNext,
                null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(if (compact) 20.dp else 22.dp),
            )
        }
        if (compact) {
            Box(modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 6.dp)) {
                PreviewSeekBar(config.components.seekBarStyle)
            }
        }
    }
}

@Composable
private fun PreviewMiniPlayerVertical(config: ThemeConfig, compact: Boolean) {
    val style = config.components.miniPlayerStyle
    val fullHeight = style == MiniPlayerStyle.BAR || style == MiniPlayerStyle.DOCKED
    Column(
        modifier = Modifier.width(
            when {
                compact -> 240.dp
                style == MiniPlayerStyle.FLOATING -> 360.dp
                else -> 320.dp
            },
        )
            .then(if (fullHeight) Modifier.fillMaxHeight() else Modifier)
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier.size(if (compact) 56.dp else 84.dp)
                .clip(MaterialTheme.shapes.large)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Rounded.MusicNote,
                null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(if (compact) 28.dp else 40.dp),
            )
        }
        Text(
            "Canción de ejemplo",
            style = MaterialTheme.typography.titleSmall.copy(textAlign = TextAlign.Center),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            "Artista de ejemplo",
            style = MaterialTheme.typography.bodySmall.copy(textAlign = TextAlign.Center),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        PreviewSeekBar(config.components.seekBarStyle)
        if (fullHeight) {
            Spacer(Modifier.weight(1f))
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            if (!compact) {
                Icon(
                    Icons.Rounded.SkipPrevious,
                    null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(24.dp),
                )
            }
            Box(
                modifier = Modifier.size(if (compact) 40.dp else 44.dp).clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.PlayArrow,
                    null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(22.dp),
                )
            }
            Icon(
                Icons.Rounded.SkipNext,
                null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(if (compact) 22.dp else 24.dp),
            )
        }
        if (fullHeight) {
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun PreviewSeekBar(style: SeekBarStyle) {
    val scheme = MaterialTheme.colorScheme
    val progress = 0.4f
    when (style) {
        SeekBarStyle.WAVY -> Canvas(modifier = Modifier.fillMaxWidth().height(14.dp)) {
            val centerY = size.height / 2f
            val stroke = 2.dp.toPx()
            val progressX = size.width * progress
            drawLine(
                color = scheme.surfaceContainerHighest,
                start = Offset(progressX, centerY),
                end = Offset(size.width, centerY),
                strokeWidth = stroke,
            )
            val path = Path()
            val steps = 28
            val amplitude = 4.dp.toPx()
            for (i in 0..steps) {
                val x = progressX * i / steps
                val y = centerY + sin(i.toFloat() / steps * 6.28318f) * amplitude
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path = path, color = scheme.primary, style = Stroke(width = stroke))
        }
        SeekBarStyle.LINEAR -> Box(
            modifier = Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(50))
                .background(scheme.surfaceContainerHighest),
        ) {
            Box(
                modifier = Modifier.fillMaxWidth(progress).fillMaxHeight()
                    .clip(RoundedCornerShape(50))
                    .background(scheme.primary),
            )
        }
        SeekBarStyle.MATERIAL -> BoxWithConstraints(modifier = Modifier.fillMaxWidth().height(20.dp)) {
            Box(
                modifier = Modifier.fillMaxWidth().height(4.dp).align(Alignment.CenterStart)
                    .clip(RoundedCornerShape(50))
                    .background(scheme.surfaceContainerHighest),
            )
            Box(
                modifier = Modifier.fillMaxWidth(progress).height(4.dp).align(Alignment.CenterStart)
                    .clip(RoundedCornerShape(50))
                    .background(scheme.primary),
            )
            Box(
                modifier = Modifier.size(14.dp).clip(CircleShape)
                    .background(scheme.primary)
                    .align(Alignment.CenterStart)
                    .offset(x = maxWidth * progress - 7.dp),
            )
        }
        SeekBarStyle.MINIMAL -> Box(
            modifier = Modifier.fillMaxWidth().height(2.dp).clip(RoundedCornerShape(50))
                .background(scheme.surfaceContainerHighest),
        ) {
            Box(
                modifier = Modifier.fillMaxWidth(progress).fillMaxHeight()
                    .clip(RoundedCornerShape(50))
                    .background(scheme.primary),
            )
        }
    }
}
private enum class DragTarget { LEFT, RIGHT, TOP, BOTTOM }

private fun DragTarget.toRailPosition(): NavigationRailPosition = when (this) {
    DragTarget.LEFT -> NavigationRailPosition.LEFT
    DragTarget.RIGHT -> NavigationRailPosition.RIGHT
    DragTarget.TOP -> NavigationRailPosition.TOP
    DragTarget.BOTTOM -> NavigationRailPosition.BOTTOM
}

private fun DragTarget.toMiniPlayerPosition(): MiniPlayerPosition = when (this) {
    DragTarget.LEFT -> MiniPlayerPosition.LEFT
    DragTarget.RIGHT -> MiniPlayerPosition.RIGHT
    DragTarget.TOP -> MiniPlayerPosition.TOP
    DragTarget.BOTTOM -> MiniPlayerPosition.BOTTOM
}

private fun dragTarget(dx: Float, dy: Float, density: Density): DragTarget? {
    val threshold = 48f * density.density
    val adx = kotlin.math.abs(dx)
    val ady = kotlin.math.abs(dy)
    if (maxOf(adx, ady) < threshold) return null
    return if (ady >= adx) {
        if (dy < 0) DragTarget.TOP else DragTarget.BOTTOM
    } else {
        if (dx < 0) DragTarget.LEFT else DragTarget.RIGHT
    }
}

/**
 * Arrastre hacia un borde: el elemento sigue al puntero y, al soltar,
 * el eje dominante decide el borde destino (si supera el umbral).
 */
@Composable
private fun Modifier.edgeDraggable(resetKey: Any, onDrop: (DragTarget) -> Unit): Modifier {
    var offsetX by remember(resetKey) { mutableFloatStateOf(0f) }
    var offsetY by remember(resetKey) { mutableFloatStateOf(0f) }
    return this
        .graphicsLayer {
            translationX = offsetX
            translationY = offsetY
        }
        .pointerInput(resetKey) {
            detectDragGestures(
                onDragEnd = {
                    val target = dragTarget(offsetX, offsetY, this)
                    offsetX = 0f
                    offsetY = 0f
                    if (target != null) onDrop(target)
                },
                onDragCancel = {
                    offsetX = 0f
                    offsetY = 0f
                },
            ) { change, dragAmount ->
                change.consume()
                offsetX += dragAmount.x
                offsetY += dragAmount.y
            }
        }
}

private fun effectiveRailWidth(layout: ThemeLayoutConfig): Int = when (layout.navigationRailStyle) {
    NavigationRailStyle.DEFAULT -> layout.navigationRailWidthDp
    NavigationRailStyle.WIDE -> layout.navigationRailWideCollapsedWidthDp
    NavigationRailStyle.COMPACT -> layout.navigationRailCompactCollapsedWidthDp
    NavigationRailStyle.FAB -> 0
}
@Composable
private fun PreviewChipsRow() {
    var selected by remember { mutableIntStateOf(0) }
    val labels = listOf(
        stringResource(Res.string.design_preview_all),
        stringResource(Res.string.design_preview_music),
        stringResource(Res.string.design_preview_podcasts),
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        labels.forEachIndexed { index, label ->
            FilterChip(
                selected = selected == index,
                onClick = { selected = index },
                label = { Text(label) },
            )
        }
    }
}

@Composable
private fun PreviewHomePage(topPad: Dp = 0.dp, bottomPad: Dp = 0.dp) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, top = 8.dp + topPad, bottom = 8.dp + bottomPad),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(stringResource(Res.string.nav_home), style = MaterialTheme.typography.headlineSmall)
        PreviewChipsRow()
        Text(stringResource(Res.string.recently_played), style = MaterialTheme.typography.titleMedium)
        previewSongs.take(4).chunked(2).forEach { rowSongs ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                rowSongs.forEach { song -> PreviewSongRow(song, Modifier.weight(1f)) }
            }
        }
        Text(stringResource(Res.string.design_preview_section), style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            previewSongs.drop(1).take(3).forEach { song -> PreviewCard(song, Modifier.weight(1f)) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PButton(onClick = {}) { Text(stringResource(Res.string.btn_save)) }
            PButtonOutline(onClick = {}) { Text(stringResource(Res.string.cancel)) }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun PreviewSearchPage(topPad: Dp = 0.dp, bottomPad: Dp = 0.dp) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, top = 8.dp + topPad, bottom = 8.dp + bottomPad),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(stringResource(Res.string.nav_search), style = MaterialTheme.typography.headlineSmall)
        Surface(
            shape = RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    Icons.Rounded.Search,
                    null,
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    stringResource(Res.string.overlay_search_hint),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        PreviewChipsRow()
        previewSongs.forEach { song ->
            PreviewSongRow(song, Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier.size(40.dp).clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.PlayArrow,
                        null,
                        modifier = Modifier.size(20.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun PreviewLibraryPage(viewMode: LibraryViewMode, topPad: Dp = 0.dp, bottomPad: Dp = 0.dp) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, top = 8.dp + topPad, bottom = 8.dp + bottomPad),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(stringResource(Res.string.nav_library), style = MaterialTheme.typography.headlineSmall)
        Text(
            stringResource(Res.string.library_search_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (viewMode == LibraryViewMode.GRID) {
            previewSongs.chunked(2).forEach { rowSongs ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    rowSongs.forEach { song -> PreviewCard(song, Modifier.weight(1f)) }
                }
            }
        } else {
            previewSongs.forEach { song -> PreviewSongRow(song, Modifier.fillMaxWidth()) }
        }
    }
}

@Composable
private fun PreviewSettingsPage(topPad: Dp = 0.dp, bottomPad: Dp = 0.dp) {
    var animations by remember { mutableStateOf(true) }
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, top = 8.dp + topPad, bottom = 8.dp + bottomPad),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(stringResource(Res.string.nav_settings), style = MaterialTheme.typography.headlineSmall)
        PreviewSettingRow(Icons.Rounded.Palette, stringResource(Res.string.appearance_theme)) {}
        PreviewSettingRow(Icons.Rounded.MusicNote, stringResource(Res.string.section_playback)) {}
        Row(
            modifier = Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(Res.string.animations_enabled), modifier = Modifier.weight(1f))
            Switch(checked = animations, onCheckedChange = { animations = it })
        }
    }
}

@Composable
private fun PreviewSettingRow(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().height(56.dp).clip(MaterialTheme.shapes.large)
            .clickable(onClick = onClick)
            .pointerHoverIcon(PointerIcon.Hand)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(label, modifier = Modifier.weight(1f), maxLines = 1)
        Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun PreviewAccountPage(topPad: Dp = 0.dp, bottomPad: Dp = 0.dp) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, top = 8.dp + topPad, bottom = 8.dp + bottomPad),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(stringResource(Res.string.nav_account), style = MaterialTheme.typography.headlineSmall)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(
                modifier = Modifier.size(72.dp).clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.Person,
                    null,
                    modifier = Modifier.size(36.dp),
                    tint = MaterialTheme.colorScheme.onPrimary,
                )
            }
            Column {
                Text("Usuario de ejemplo", style = MaterialTheme.typography.titleMedium, maxLines = 1)
                Text(
                    "usuario@ejemplo.com",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PButton(onClick = {}) { Text(stringResource(Res.string.btn_save)) }
            PButtonOutline(onClick = {}) { Text(stringResource(Res.string.cancel)) }
        }
    }
}

@Composable
private fun PreviewSongRow(
    song: PreviewSong,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(modifier = modifier.height(64.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier.size(48.dp).clip(MaterialTheme.shapes.small)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.MusicNote, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                song.title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                song.artist,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (trailing != null) trailing()
    }
}

@Composable
private fun PreviewCard(song: PreviewSong, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Box(
            modifier = Modifier.fillMaxWidth().height(118.dp).clip(MaterialTheme.shapes.large)
                .background(MaterialTheme.colorScheme.secondaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Rounded.MusicNote,
                null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(40.dp),
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            song.title,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            song.artist,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun EditorSwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
/** Tarjeta de opcion visual: miniatura de la opcion + etiqueta. */
@Composable
private fun VisualChoiceCard(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    diagram: @Composable () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = if (selected) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
            },
        ),
    ) {
        Column(
            modifier = Modifier.padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier.fillMaxWidth().height(54.dp),
                contentAlignment = Alignment.Center,
            ) {
                diagram()
            }
            Spacer(Modifier.height(6.dp))
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) {
                    MaterialTheme.colorScheme.onSecondaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Rejilla de opciones visuales (2 columnas por defecto). */
@Composable
private fun VisualChoiceGrid(
    count: Int,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    columns: Int = 2,
    label: @Composable (Int) -> String,
    diagram: @Composable (Int) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        (0 until count).chunked(columns).forEach { rowIndices ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                rowIndices.forEach { index ->
                    VisualChoiceCard(
                        label = label(index),
                        selected = index == selectedIndex,
                        modifier = Modifier.weight(1f),
                        onClick = { onSelect(index) },
                    ) {
                        diagram(index)
                    }
                }
                repeat(columns - rowIndices.size) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun DiagramFrame(
    shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(8.dp),
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier.fillMaxSize().clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f), shape),
    ) {
        content()
    }
}

@Composable
private fun DiagramDot(size: Dp = 6.dp) {
    Box(
        modifier = Modifier.size(size).clip(CircleShape)
            .background(MaterialTheme.colorScheme.onSurfaceVariant),
    )
}

@Composable
private fun RailStyleDiagram(style: NavigationRailStyle) {
    val railColor = MaterialTheme.colorScheme.surfaceContainerHigh
    DiagramFrame {
        when (style) {
            NavigationRailStyle.DEFAULT -> Row(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier.width(20.dp).fillMaxHeight().background(railColor)
                        .padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    repeat(3) { DiagramDot() }
                    Spacer(Modifier.weight(1f))
                    DiagramDot()
                }
                Box(modifier = Modifier.weight(1f))
            }
            NavigationRailStyle.WIDE -> Row(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier.width(38.dp).fillMaxHeight().background(railColor)
                        .padding(6.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    DiagramDot(8.dp)
                    repeat(3) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            DiagramDot()
                            Box(
                                modifier = Modifier.weight(1f).height(5.dp).clip(RoundedCornerShape(50))
                                    .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)),
                            )
                        }
                    }
                }
                Box(modifier = Modifier.weight(1f))
            }
            NavigationRailStyle.COMPACT -> Box(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier.align(Alignment.CenterStart).padding(start = 7.dp)
                        .width(18.dp).clip(RoundedCornerShape(50))
                        .background(railColor).padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    repeat(3) { DiagramDot() }
                    Spacer(Modifier.height(14.dp))
                    DiagramDot()
                }
            }
            NavigationRailStyle.FAB -> Box(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier.align(Alignment.BottomStart).padding(7.dp)
                        .width(18.dp).clip(RoundedCornerShape(50))
                        .background(railColor).padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    repeat(3) { DiagramDot() }
                }
            }
        }
    }
}

@Composable
private fun RailPositionDiagram(position: NavigationRailPosition) {
    val railColor = MaterialTheme.colorScheme.surfaceContainerHigh
    DiagramFrame {
        when (position) {
            NavigationRailPosition.LEFT -> Row(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier.width(16.dp).fillMaxHeight().background(railColor)
                        .padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                ) { repeat(3) { DiagramDot() } }
                Box(modifier = Modifier.weight(1f))
            }
            NavigationRailPosition.RIGHT -> Row(modifier = Modifier.fillMaxSize()) {
                Box(modifier = Modifier.weight(1f))
                Column(
                    modifier = Modifier.width(16.dp).fillMaxHeight().background(railColor)
                        .padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                ) { repeat(3) { DiagramDot() } }
            }
            NavigationRailPosition.TOP -> Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier.fillMaxWidth().height(16.dp).background(railColor)
                        .padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) { repeat(3) { DiagramDot() } }
                Box(modifier = Modifier.weight(1f))
            }
            NavigationRailPosition.BOTTOM -> Column(modifier = Modifier.fillMaxSize()) {
                Box(modifier = Modifier.weight(1f))
                Row(
                    modifier = Modifier.fillMaxWidth().height(16.dp).background(railColor)
                        .padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) { repeat(3) { DiagramDot() } }
            }
        }
    }
}

@Composable
private fun MiniPlayerPositionDiagram(position: MiniPlayerPosition) {
    val barColor = MaterialTheme.colorScheme.primaryContainer
    DiagramFrame {
        Box(modifier = Modifier.fillMaxSize()) {
            when (position) {
                MiniPlayerPosition.BOTTOM -> Box(
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(14.dp)
                        .background(barColor),
                )
                MiniPlayerPosition.TOP -> Box(
                    modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth().height(14.dp)
                        .background(barColor),
                )
                MiniPlayerPosition.LEFT -> Box(
                    modifier = Modifier.align(Alignment.CenterStart).fillMaxHeight().width(16.dp)
                        .background(barColor),
                )
                MiniPlayerPosition.RIGHT -> Box(
                    modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(16.dp)
                        .background(barColor),
                )
            }
        }
    }
}

@Composable
private fun MiniPlayerStyleDiagram(style: MiniPlayerStyle) {
    val scheme = MaterialTheme.colorScheme
    DiagramFrame {
        Box(modifier = Modifier.fillMaxSize()) {
            when (style) {
                MiniPlayerStyle.BAR -> Box(
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(16.dp)
                        .background(scheme.primaryContainer),
                )
                MiniPlayerStyle.DOCKED -> Column(
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
                ) {
                    Box(
                        modifier = Modifier.fillMaxWidth().height(1.dp)
                            .background(scheme.outlineVariant),
                    )
                    Box(
                        modifier = Modifier.fillMaxWidth().height(15.dp)
                            .background(scheme.surfaceContainerHighest),
                    )
                }
                MiniPlayerStyle.FLOATING -> Box(
                    modifier = Modifier.align(Alignment.BottomCenter)
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                        .fillMaxWidth().height(20.dp).clip(RoundedCornerShape(6.dp))
                        .background(scheme.primaryContainer),
                )
                MiniPlayerStyle.FLOATING_COMPACT -> Box(
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp)
                        .width(64.dp).height(13.dp).clip(RoundedCornerShape(50))
                        .background(scheme.primaryContainer),
                )
            }
        }
    }
}

@Composable
private fun MiniPlayerDesignDiagram() {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier.size(22.dp).clip(RoundedCornerShape(6.dp))
                .background(MaterialTheme.colorScheme.primaryContainer),
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(
                modifier = Modifier.fillMaxWidth(0.7f).height(6.dp).clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.onSurfaceVariant),
            )
            Box(
                modifier = Modifier.fillMaxWidth(0.45f).height(5.dp).clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)),
            )
        }
        Box(
            modifier = Modifier.size(20.dp).clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary),
        )
    }
}

@Composable
private fun LayoutModeDiagram(mode: LayoutMode) {
    val scheme = MaterialTheme.colorScheme
    when (mode) {
        LayoutMode.ISLANDS -> DiagramFrame {
            Box(modifier = Modifier.fillMaxSize().padding(9.dp)) {
                Box(
                    modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp))
                        .background(scheme.surfaceContainerHigh),
                )
            }
        }
        LayoutMode.ATTACHED -> DiagramFrame {
            Row(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier.width(18.dp).fillMaxHeight()
                        .background(scheme.surfaceContainerHigh),
                )
                Box(modifier = Modifier.weight(1f))
            }
        }
        LayoutMode.SQUARE -> DiagramFrame(shape = RectangleShape) {
            Row(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier.width(18.dp).fillMaxHeight()
                        .background(scheme.surfaceContainerHigh),
                )
                Box(
                    modifier = Modifier.width(1.dp).fillMaxHeight()
                        .background(scheme.outlineVariant),
                )
                Box(modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun IslandDiagram(style: IslandStyle) {
    DiagramFrame {
        Box(modifier = Modifier.fillMaxSize().padding(style.gapDp.dp)) {
            Box(
                modifier = Modifier.fillMaxSize()
                    .clip(RoundedCornerShape(style.cornerDp.dp.coerceAtMost(18.dp)))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            )
        }
    }
}

@Composable
private fun CornerDiagram(style: CornerStyle) {
    Box(
        modifier = Modifier.size(44.dp)
            .clip(RoundedCornerShape((style.scale * 18f).dp))
            .background(MaterialTheme.colorScheme.primaryContainer)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape((style.scale * 18f).dp)),
    )
}

@Composable
private fun LibraryViewDiagram(mode: LibraryViewMode) {
    val scheme = MaterialTheme.colorScheme
    if (mode == LibraryViewMode.GRID) {
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            repeat(2) {
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    repeat(2) {
                        Box(
                            modifier = Modifier.size(20.dp).clip(RoundedCornerShape(5.dp))
                                .background(scheme.surfaceContainerHighest),
                        )
                    }
                }
            }
        }
    } else {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(3) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier.size(13.dp).clip(RoundedCornerShape(4.dp))
                            .background(scheme.surfaceContainerHighest),
                    )
                    Box(
                        modifier = Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(50))
                            .background(scheme.onSurfaceVariant.copy(alpha = 0.55f)),
                    )
                }
            }
        }
    }
}

@Composable
private fun BackgroundDiagram(style: BackgroundStyle) {
    val scheme = MaterialTheme.colorScheme
    val brush = when (style) {
        BackgroundStyle.SOLID_COLOR -> Brush.verticalGradient(
            listOf(scheme.surfaceContainerHighest, scheme.surfaceContainerHighest),
        )
        BackgroundStyle.GRADIENT -> Brush.verticalGradient(
            listOf(scheme.primaryContainer, scheme.secondaryContainer),
        )
        BackgroundStyle.BLURRED_COVER -> Brush.horizontalGradient(
            listOf(scheme.primaryContainer, scheme.secondaryContainer, scheme.tertiaryContainer),
        )
    }
    Box(
        modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(8.dp)).background(brush),
    )
}

@Composable
private fun MiniPlayerBackgroundDiagram(bg: MiniPlayerBackgroundStyle) {
    val scheme = MaterialTheme.colorScheme
    Box(modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 6.dp)) {
        Box(
            modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(8.dp))
                .background(scheme.surfaceContainerHighest),
        )
        Box(
            modifier = Modifier.fillMaxSize().padding(5.dp).clip(RoundedCornerShape(6.dp))
                .background(
                    when (bg) {
                        MiniPlayerBackgroundStyle.SOLID -> Brush.verticalGradient(
                            listOf(scheme.surfaceContainerHigh, scheme.surfaceContainerHigh),
                        )
                        MiniPlayerBackgroundStyle.TRANSLUCENT -> Brush.verticalGradient(
                            listOf(
                                scheme.surfaceContainer.copy(alpha = 0.55f),
                                scheme.surfaceContainerHigh.copy(alpha = 0.4f),
                            ),
                        )
                        MiniPlayerBackgroundStyle.COVER -> Brush.horizontalGradient(
                            listOf(scheme.primaryContainer, scheme.secondaryContainer, scheme.tertiaryContainer),
                        )
                    },
                ),
        )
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
