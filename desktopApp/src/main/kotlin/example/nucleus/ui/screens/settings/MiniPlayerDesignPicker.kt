package example.nucleus.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selectableGroup
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import example.nucleus.data.repository.MiniPlayerDesign
import example.nucleus.ui.screens.shared.displayName
import example.nucleus.ui.themes.AppShapes

/** Schematic of the real cover/transport/details order, not a second implementation of playback. */
@Composable
internal fun MiniPlayerDesignPicker(
    selected: MiniPlayerDesign,
    onSelect: (MiniPlayerDesign) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
            .semantics { selectableGroup() }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        MiniPlayerDesign.entries.forEach { design ->
            val active = design == selected
            val label = design.displayName()
            Column(
                modifier = Modifier.width(190.dp)
                    .semantics { this.selected = active }
                    .clip(AppShapes.large)
                    .clickable(role = Role.RadioButton, onClickLabel = label) { onSelect(design) },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier.fillMaxWidth().height(96.dp)
                        .border(
                            if (active) 2.dp else 1.dp,
                            if (active) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outlineVariant,
                            AppShapes.large,
                        ).padding(7.dp),
                ) {
                    val scheme = MaterialTheme.colorScheme
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        repeat(4) {
                            Box(Modifier.size(width = 34.dp, height = 65.dp)
                                .clip(AppShapes.small).background(scheme.surfaceContainerHighest))
                        }
                    }
                    Row(
                        modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(36.dp)
                            .clip(AppShapes.extraLarge)
                            .background(scheme.surfaceContainer)
                            .border(1.dp, scheme.outlineVariant, AppShapes.extraLarge)
                            .padding(horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        when (design) {
                            MiniPlayerDesign.EXPRESSIVE -> {
                                PreviewArtwork()
                                PreviewInfo(width = 34, progress = false)
                                PreviewTransport(progress = true)
                            }
                            MiniPlayerDesign.CENTERED -> {
                                PreviewArtwork()
                                PreviewTransport()
                                PreviewInfo(width = 42, progress = true)
                            }
                            MiniPlayerDesign.MINIMAL -> {
                                PreviewTransport()
                                PreviewArtwork()
                                PreviewInfo(width = 42, progress = true)
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        repeat(3) { PreviewDot(scheme.onSurfaceVariant) }
                    }
                }
                Spacer(Modifier.height(7.dp))
                Text(
                    label,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (active) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun PreviewArtwork() {
    Box(Modifier.size(17.dp).clip(AppShapes.small).background(MaterialTheme.colorScheme.primary))
}

@Composable
private fun PreviewTransport(progress: Boolean = false) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Row(horizontalArrangement = Arrangement.spacedBy(1.dp), verticalAlignment = Alignment.CenterVertically) {
            val color = MaterialTheme.colorScheme.onSurfaceVariant
            repeat(5) { index -> PreviewDot(if (index == 2) MaterialTheme.colorScheme.primary else color) }
        }
        if (progress) PreviewProgress(35)
    }
}

@Composable
private fun PreviewInfo(width: Int, progress: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width((width - 9).dp).height(3.dp)
                .background(MaterialTheme.colorScheme.onSurface, AppShapes.small))
            PreviewDot(MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Box(Modifier.width((width - 10).dp).height(2.dp)
            .background(MaterialTheme.colorScheme.onSurfaceVariant, AppShapes.small))
        if (progress) PreviewProgress(width)
    }
}

@Composable
private fun PreviewProgress(width: Int) {
    Row {
        Box(Modifier.width((width / 3).dp).height(2.dp).background(MaterialTheme.colorScheme.primary))
        Box(Modifier.width((width - width / 3).dp).height(2.dp)
            .background(MaterialTheme.colorScheme.outlineVariant))
    }
}

@Composable
private fun PreviewDot(color: androidx.compose.ui.graphics.Color) {
    Box(Modifier.size(6.dp).clip(AppShapes.extraLarge).background(color))
}

