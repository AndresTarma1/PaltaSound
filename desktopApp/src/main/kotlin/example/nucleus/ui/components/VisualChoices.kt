package example.nucleus.ui.components
import example.nucleus.ui.themes.AppShapes

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import example.nucleus.data.repository.NavigationRailStyle
import example.nucleus.data.repository.CornerStyle
import example.nucleus.data.theme.MiniPlayerPosition
import example.nucleus.data.theme.NavigationRailPosition
import example.nucleus.generated.resources.Res
import example.nucleus.generated.resources.design_position_bottom
import example.nucleus.generated.resources.design_position_left
import example.nucleus.generated.resources.design_position_right
import example.nucleus.generated.resources.design_position_top
import example.nucleus.ui.themes.AppShapeScale
import org.jetbrains.compose.resources.stringResource

/** Tarjeta de opcion visual: miniatura de la opcion + etiqueta. */
@Composable
internal fun VisualChoiceCard(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    diagramHeight: Dp = 54.dp,
    outlineSelection: Boolean = false,
    onClick: () -> Unit,
    diagram: @Composable () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = if (selected && !outlineSelection) {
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
                modifier = Modifier.fillMaxWidth().height(diagramHeight),
                contentAlignment = Alignment.Center,
            ) {
                diagram()
            }
            Spacer(Modifier.height(6.dp))
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected && !outlineSelection) {
                    MaterialTheme.colorScheme.onSecondaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            )
        }
    }
}

/** Rejilla de opciones visuales (2 columnas por defecto). */
@Composable
internal fun VisualChoiceGrid(
    count: Int,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    columns: Int = 2,
    diagramHeight: Dp = 54.dp,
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
                        diagramHeight = diagramHeight,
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
internal fun DiagramFrame(
    shape: androidx.compose.ui.graphics.Shape = AppShapes.small,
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
internal fun DiagramDot(size: Dp = 6.dp) {
    Box(
        modifier = Modifier.size(size).clip(CircleShape)
            .background(MaterialTheme.colorScheme.onSurfaceVariant),
    )
}

@Composable
internal fun RailStyleDiagram(
    style: NavigationRailStyle,
    expanded: Boolean = false,
    showLabels: Boolean = false,
    showIndicator: Boolean = true,
) {
    val scheme = MaterialTheme.colorScheme
    // A tiny app canvas gives the rail a scale and context. The four silhouettes
    // stay distinguishable even when the user's current rail options are identical.
    val wide = style == NavigationRailStyle.WIDE
    val pill = style == NavigationRailStyle.COMPACT || style == NavigationRailStyle.FAB
    val railWidth = if (wide) 42.dp else 24.dp
    val railShape = if (pill) AppShapes.extraLarge else AppShapes.small
    val railHeight = if (style == NavigationRailStyle.FAB) 86.dp else 120.dp
    Box(
        modifier = Modifier.fillMaxSize().clip(AppShapes.small)
            .background(scheme.surfaceContainerLowest),
    ) {
        Row(
            modifier = Modifier.fillMaxSize().padding(6.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.width(railWidth).height(railHeight)
                    .clip(railShape)
                    .background(scheme.surfaceContainerHigh)
                    .padding(horizontal = 3.dp, vertical = 7.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                if (style != NavigationRailStyle.DEFAULT && style != NavigationRailStyle.FAB) {
                    RailPreviewItem(selected = false, expanded = wide, showIndicator = false)
                    Spacer(Modifier.height(3.dp))
                }
                RailPreviewItem(selected = true, expanded = wide,
                    showIndicator = showIndicator || style == NavigationRailStyle.FAB,
                    showLabels = wide || (expanded && showLabels))
                RailPreviewItem(selected = false, expanded = wide, showIndicator = false, showLabels = wide)
                RailPreviewItem(selected = false, expanded = wide, showIndicator = false, showLabels = wide)
                if (style != NavigationRailStyle.FAB) Spacer(Modifier.weight(1f))
                RailPreviewItem(selected = false, expanded = wide, showIndicator = false, showLabels = wide)
            }
            Column(
                modifier = Modifier.weight(1f).fillMaxHeight().padding(top = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(Modifier.fillMaxWidth(0.8f).height(5.dp).clip(AppShapes.small)
                    .background(scheme.onSurfaceVariant.copy(alpha = 0.45f)))
                Box(Modifier.fillMaxWidth().height(30.dp).clip(AppShapes.small)
                    .background(scheme.surfaceContainer))
                repeat(2) {
                    Box(Modifier.fillMaxWidth(if (it == 0) 0.9f else 0.65f).height(4.dp)
                        .clip(AppShapes.small)
                        .background(scheme.onSurfaceVariant.copy(alpha = 0.25f)))
                }
            }
        }
    }
}

@Composable
private fun RailPreviewItem(
    selected: Boolean,
    expanded: Boolean,
    showIndicator: Boolean,
    showLabels: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth().height(12.dp)
            .clip(AppShapes.large)
            .background(if (selected && showIndicator) scheme.primaryContainer else androidx.compose.ui.graphics.Color.Transparent)
            .padding(horizontal = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Box(Modifier.size(5.dp).clip(CircleShape)
            .background(if (selected) scheme.primary else scheme.onSurfaceVariant))
        if (expanded && showLabels) {
            Box(Modifier.weight(1f).height(2.dp).clip(AppShapes.small)
                .background(if (selected) scheme.primary else scheme.onSurfaceVariant.copy(alpha = 0.7f)))
        }
    }
}

/**
 * Miniatura del estilo de esquinas: una tarjeta (extraLarge), un bloque y dos
 * chips usan la escala real de ese [style], así que el antes/después se ve de
 * un vistazo en SOFT/ROUNDED/SHARP/RECTANGULAR.
 */
@Composable
internal fun CornerStyleDiagram(style: CornerStyle) {
    val scheme = MaterialTheme.colorScheme
    val shapes = AppShapeScale.forCornerStyle(style)
    DiagramFrame {
        Box(modifier = Modifier.fillMaxSize().padding(7.dp)) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(shapes.extraLarge)
                    .background(scheme.surfaceContainer)
                    .border(1.dp, scheme.outlineVariant.copy(alpha = 0.5f), shapes.extraLarge)
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(Modifier.size(16.dp).clip(shapes.small).background(scheme.primaryContainer))
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Box(Modifier.fillMaxWidth(0.7f).height(4.dp).clip(shapes.extraSmall)
                            .background(scheme.onSurfaceVariant.copy(alpha = 0.45f)))
                        Box(Modifier.fillMaxWidth(0.45f).height(3.dp).clip(shapes.extraSmall)
                            .background(scheme.onSurfaceVariant.copy(alpha = 0.3f)))
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.weight(1f).height(12.dp).clip(shapes.small).background(scheme.primaryContainer))
                    Box(Modifier.weight(1f).height(12.dp).clip(shapes.small).background(scheme.secondaryContainer))
                }
            }
        }
    }
}

@Composable
internal fun RailPositionDiagram(position: NavigationRailPosition) {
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
internal fun MiniPlayerPositionDiagram(position: MiniPlayerPosition) {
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
internal fun NavigationRailPosition.label(): String = when (this) {
    NavigationRailPosition.LEFT -> stringResource(Res.string.design_position_left)
    NavigationRailPosition.RIGHT -> stringResource(Res.string.design_position_right)
    NavigationRailPosition.TOP -> stringResource(Res.string.design_position_top)
    NavigationRailPosition.BOTTOM -> stringResource(Res.string.design_position_bottom)
}

@Composable
internal fun MiniPlayerPosition.label(): String = when (this) {
    MiniPlayerPosition.LEFT -> stringResource(Res.string.design_position_left)
    MiniPlayerPosition.RIGHT -> stringResource(Res.string.design_position_right)
    MiniPlayerPosition.TOP -> stringResource(Res.string.design_position_top)
    MiniPlayerPosition.BOTTOM -> stringResource(Res.string.design_position_bottom)
}
