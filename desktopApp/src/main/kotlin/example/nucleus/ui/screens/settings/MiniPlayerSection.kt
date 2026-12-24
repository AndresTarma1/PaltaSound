package example.nucleus.ui.screens.settings

import example.nucleus.ui.components.common.PButtonIcon

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import example.nucleus.ui.components.menu.AppMenu
import androidx.compose.ui.Modifier
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.alorma.compose.settings.ui.SettingsGroup
import com.alorma.compose.settings.ui.expressive.SettingsMenuLink
import example.nucleus.data.repository.MiniPlayerBackgroundStyle
import example.nucleus.data.repository.MiniPlayerStyle
import example.nucleus.generated.resources.Res
import example.nucleus.generated.resources.*
import example.nucleus.ui.screens.shared.displayName
import example.nucleus.viewmodels.MiniPlayerSettingsViewModel
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject


@Composable
fun MiniPlayerSettingsGroup() {
    val colors = LocalSettingsColors.current
    val viewModel: MiniPlayerSettingsViewModel = koinInject()
    val miniPlayerStyle by viewModel.miniPlayerStyle.collectAsState()
    val miniPlayerDesign by viewModel.miniPlayerDesign.collectAsState()
    val miniPlayerBackgroundStyle by viewModel.miniPlayerBackgroundStyle.collectAsState()
    val seekBarStyle by viewModel.seekBarStyle.collectAsState()

    var showMiniPlayerStyleDropdown by remember { mutableStateOf(false) }
    var showMiniPlayerBgStyleDropdown by remember { mutableStateOf(false) }
    var showSeekBarStyleDropdown by remember { mutableStateOf(false) }
    val styleItemCount = if (miniPlayerStyle != MiniPlayerStyle.BAR) 2 else 1

    SettingsGroup(
        title = {
            Text(
                stringResource(Res.string.mini_player_style),
                style = MaterialTheme.typography.titleMediumEmphasized,
            )
        },
        colors = colors,
    ) {
        DropdownSelector(
            label = stringResource(Res.string.mini_player_style),
            icon = Icons.Rounded.Album,
            currentValue = miniPlayerStyle.displayName(),
            expanded = showMiniPlayerStyleDropdown,
            onExpandedChange = { showMiniPlayerStyleDropdown = it },
            segmentedShape = ListItemDefaults.segmentedShapes(index = 0, count = styleItemCount),
            options = MiniPlayerStyle.entries.map { it to it.displayName() },
            isSelected = { it == miniPlayerStyle },
            onSelect = { viewModel.setMiniPlayerStyle(it); showMiniPlayerStyleDropdown = false },
        )
        if (miniPlayerStyle != MiniPlayerStyle.BAR) {
            DropdownSelector(
                label = stringResource(Res.string.mini_player_background_style),
                icon = Icons.Rounded.BlurOn,
                currentValue = miniPlayerBackgroundStyle.displayName(),
                expanded = showMiniPlayerBgStyleDropdown,
                onExpandedChange = { showMiniPlayerBgStyleDropdown = it },
                segmentedShape = ListItemDefaults.segmentedShapes(index = 1, count = styleItemCount),
                options = MiniPlayerBackgroundStyle.entries.map { it to it.displayName() },
                isSelected = { it == miniPlayerBackgroundStyle },
                onSelect = { viewModel.setMiniPlayerBackgroundStyle(it); showMiniPlayerBgStyleDropdown = false },
            )
        }
    }
    if (miniPlayerStyle != MiniPlayerStyle.FLOATING_COMPACT) {
        SettingsGroup(
            title = {
                Text(
                    stringResource(Res.string.mini_player_design),
                    style = MaterialTheme.typography.titleMediumEmphasized,
                )
            },
            colors = colors,
        ) {
            MiniPlayerDesignPicker(
                selected = miniPlayerDesign,
                onSelect = viewModel::setMiniPlayerDesign,
            )
        }
    }
    SettingsGroup(
        title = {
            Text(
                stringResource(Res.string.seek_bar_style),
                style = MaterialTheme.typography.titleMediumEmphasized,
            )
        },
        colors = colors,
    ) {
        Box {
            SettingsMenuLink(
                icon = { Icon(Icons.AutoMirrored.Rounded.ShowChart, null) },
                shapes = ListItemDefaults.segmentedShapes(index = 0, count = 1),
                title = { Text(stringResource(Res.string.seek_bar_style)) },
                subtitle = { Text(seekBarStyle.displayName()) },
                colors = colors,
                action = {
                    PButtonIcon(onClick = { showSeekBarStyleDropdown = !showSeekBarStyleDropdown }) {
                        Icon(Icons.Rounded.ChevronRight, null)
                        AppMenu(
                            expanded = showSeekBarStyleDropdown,
                            onDismissRequest = { showSeekBarStyleDropdown = false },
                            grouped = false,
                            offset = DpOffset(x = 16.dp, y = 0.dp),
                        ) {
                            Box(Modifier.width(320.dp).padding(8.dp)) {
                                SeekBarStylePickerContent(
                                    current = seekBarStyle,
                                    onSelect = {
                                        viewModel.setSeekBarStyle(it)
                                        showSeekBarStyleDropdown = false
                                    },
                                )
                            }
                        }
                    }
                },
                onClick = { showSeekBarStyleDropdown = !showSeekBarStyleDropdown }
            )
        }
    }
}
/**
 * Tarjeta de selección de diseño con vista previa en vivo (no interactiva:
 * un velo transparente consume los toques y pulsar selecciona).
 *
 * Jerarquía tonal M3 (como la referencia): la tarjeta va en
 * [surfaceContainerHigh] igual que las demás filas de ajustes, y el pozo de
 * preview usa [surfaceContainer], el fondo propio del chrome del MiniPlayer
 * en modo sólido. Así el diseño se ve sobre su fondo real, no sobre el de ajustes.
 */
