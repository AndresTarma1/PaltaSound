package example.nucleus.ui.screens.settings

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Label
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.alorma.compose.settings.ui.SettingsGroup
import com.alorma.compose.settings.ui.expressive.SettingsSwitch
import example.nucleus.data.repository.NavigationRailStyle
import example.nucleus.data.repository.ThemeConfigRepository
import example.nucleus.generated.resources.Res
import example.nucleus.generated.resources.design_rail_fab_note
import example.nucleus.generated.resources.navigation_rail
import example.nucleus.generated.resources.navigation_rail_style
import example.nucleus.generated.resources.settings_rail_autohide
import example.nucleus.generated.resources.settings_rail_autohide_subtitle
import example.nucleus.generated.resources.settings_rail_indicator
import example.nucleus.generated.resources.settings_rail_labels
import example.nucleus.generated.resources.settings_rail_translucent
import example.nucleus.generated.resources.settings_rail_translucent_subtitle
import example.nucleus.generated.resources.settings_sec_home
import example.nucleus.generated.resources.settings_tab_navigation
import example.nucleus.ui.components.RailStyleDiagram
import example.nucleus.ui.components.VisualChoiceGrid
import example.nucleus.ui.screens.shared.displayName
import example.nucleus.viewmodels.AppearanceSettingsViewModel
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

private enum class NavigationSettingsTab {
    RAIL,
    HOME,
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun NavigationSettingsGroup() {
    val colors = LocalSettingsColors.current
    val viewModel: AppearanceSettingsViewModel = koinInject()
    val themeConfigRepository: ThemeConfigRepository = koinInject()
    val themeConfig by themeConfigRepository.config.collectAsState()
    val shellScope = rememberCoroutineScope()
    val railAutoHide by viewModel.navigationRailAutoHide.collectAsState()
    val railTranslucent by viewModel.navigationRailTranslucent.collectAsState()
    var tab by remember { mutableStateOf(NavigationSettingsTab.RAIL) }

    SettingsTabBar(
        tabs = listOf(
            NavigationSettingsTab.RAIL to stringResource(Res.string.settings_tab_navigation),
            NavigationSettingsTab.HOME to stringResource(Res.string.settings_sec_home),
        ),
        selected = tab,
        onSelect = { tab = it },
    )

    when (tab) {
        NavigationSettingsTab.RAIL -> {
            SettingsGroup(
                title = {
                    Text(
                        stringResource(Res.string.navigation_rail),
                        style = MaterialTheme.typography.titleMediumEmphasized,
                    )
                },
                colors = colors,
            ) {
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
        }
        NavigationSettingsTab.HOME -> {
            HomeCustomizationSettingsGroup()
        }
    }
}
