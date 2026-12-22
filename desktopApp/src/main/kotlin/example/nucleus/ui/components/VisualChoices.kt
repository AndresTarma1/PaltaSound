package example.nucleus.ui.components
import example.nucleus.ui.themes.AppShapes

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import example.nucleus.data.theme.MiniPlayerPosition
import example.nucleus.data.theme.NavigationRailPosition
import example.nucleus.generated.resources.Res
import example.nucleus.generated.resources.design_position_bottom
import example.nucleus.generated.resources.design_position_left
import example.nucleus.generated.resources.design_position_right
import example.nucleus.generated.resources.design_position_top
import org.jetbrains.compose.resources.stringResource

/** Tarjeta de opcion visual: miniatura de la opcion + etiqueta. */
@Composable
internal fun VisualChoiceCard(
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
internal fun RailStyleDiagram(style: NavigationRailStyle) {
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
