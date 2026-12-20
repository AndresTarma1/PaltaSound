package example.nucleus.ui.screens.settings

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material3.*
import androidx.compose.runtime.*
import com.alorma.compose.settings.ui.SettingsGroup
import com.alorma.compose.settings.ui.expressive.SettingsSwitch
import example.nucleus.data.repository.AppLocale
import example.nucleus.data.repository.TitleBarCenterContent
import example.nucleus.data.repository.YouTubeRegion
import example.nucleus.discord.DiscordRpc
import example.nucleus.generated.resources.Res
import example.nucleus.generated.resources.*
import example.nucleus.ui.screens.shared.displayName
import example.nucleus.viewmodels.ApplicationSettingsViewModel
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ApplicationSettingsGroup() {
    val colors = LocalSettingsColors.current
    val viewModel: ApplicationSettingsViewModel = koinInject()
    val discordRpc: DiscordRpc = koinInject()
    val currentLocale by viewModel.locale.collectAsState()
    val youtubeRegion by viewModel.youtubeRegion.collectAsState()
    val minimizeToTray by viewModel.minimizeToTray.collectAsState()
    val trimMemoryOnTray by viewModel.trimMemoryOnTray.collectAsState()
    val launchAtStartup by viewModel.launchAtStartup.collectAsState()
    val taskbarWidgetEnabled by viewModel.taskbarWidgetEnabled.collectAsState()
    val discordRpcEnabled by viewModel.discordRpcEnabled.collectAsState()
    val titleBarCenter by viewModel.titleBarCenter.collectAsState()
    val discordStatus by discordRpc.status.collectAsState()
    val discordReplyError by discordRpc.lastReplyError.collectAsState()
    // El widget vive en la taskbar de Windows: en Linux la fila no se muestra.
    val showTaskbarWidget = example.nucleus.platform.Platform.isWindows
    val itemCount = if (showTaskbarWidget) 8 else 7

    var showLanguageDropdown by remember { mutableStateOf(false) }
    var showTitleBarDropdown by remember { mutableStateOf(false) }
    SettingsGroup(
        title = {
            Text(
                stringResource(Res.string.settings_sec_language_region),
                style = MaterialTheme.typography.titleMediumEmphasized,
            )
        },
        colors = colors
    ) {
        DropdownSelector(
            label = stringResource(Res.string.language),
            icon = Icons.Rounded.Language,
            currentValue = currentLocale.displayName(),
            expanded = showLanguageDropdown,
            onExpandedChange = { showLanguageDropdown = it },
            segmentedShape = ListItemDefaults.segmentedShapes(index = 0, count = 2),
            options = AppLocale.entries.map { it to it.displayName() },
            isSelected = { it == currentLocale },
            onSelect = { viewModel.setLocale(it); showLanguageDropdown = false }
        )
        SingleChoiceRow(
            label = stringResource(Res.string.youtube_region),
            icon = Icons.Rounded.Public,
            currentValue = youtubeRegion.displayName(),
            segmentedShape = ListItemDefaults.segmentedShapes(index = 1, count = 2),
            options = YouTubeRegion.entries.map { it to it.displayName() },
            isSelected = { it == youtubeRegion },
            onSelect = { viewModel.setYoutubeRegion(it) }
        )
    }
    SettingsGroup(
        title = {
            Text(
                stringResource(Res.string.settings_sec_window),
                style = MaterialTheme.typography.titleMediumEmphasized,
            )
        },
        colors = colors
    ) {
        DropdownSelector(
            label = stringResource(Res.string.title_bar_center),
            icon = Icons.Rounded.Search,
            currentValue = titleBarCenter.displayName(),
            expanded = showTitleBarDropdown,
            onExpandedChange = { showTitleBarDropdown = it },
            segmentedShape = ListItemDefaults.segmentedShapes(index = 0, count = 3),
            options = TitleBarCenterContent.entries.map { it to it.displayName() },
            isSelected = { it == titleBarCenter },
            onSelect = { viewModel.setTitleBarCenter(it); showTitleBarDropdown = false },
        )
        SettingsSwitch(
            icon = { Icon(Icons.Rounded.NotificationsActive, null) },
            title = { Text(stringResource(Res.string.minimize_to_tray)) },
            shapes = ListItemDefaults.segmentedShapes(index = 1, count = 3),
            colors = colors,
            state = minimizeToTray,
            onCheckedChange = { viewModel.setMinimizeToTray(it) }
        )
        SettingsSwitch(
            icon = { Icon(Icons.Rounded.CleaningServices, null) },
            title = { Text(stringResource(Res.string.trim_memory_on_tray)) },
            subtitle = {
                Text(
                    if (minimizeToTray) stringResource(Res.string.trim_memory_on_tray_subtitle)
                    else stringResource(Res.string.trim_memory_requires_tray)
                )
            },
            shapes = ListItemDefaults.segmentedShapes(index = 2, count = 3),
            colors = colors,
            state = trimMemoryOnTray,
            enabled = minimizeToTray,
            onCheckedChange = { viewModel.setTrimMemoryOnTray(it) }
        )
    }
    SettingsGroup(
        title = {
            Text(
                stringResource(Res.string.settings_sec_startup),
                style = MaterialTheme.typography.titleMediumEmphasized,
            )
        },
        colors = colors
    ) {
        SettingsSwitch(
            icon = { Icon(Icons.Rounded.RocketLaunch, null) },
            title = { Text(stringResource(Res.string.launch_at_startup)) },
            subtitle = { Text(stringResource(Res.string.launch_at_startup_subtitle)) },
            shapes = ListItemDefaults.segmentedShapes(index = 0, count = 1),
            colors = colors,
            state = launchAtStartup,
            onCheckedChange = { viewModel.setLaunchAtStartup(it) }
        )
    }
    SettingsGroup(
        title = {
            Text(
                stringResource(Res.string.settings_sec_integrations),
                style = MaterialTheme.typography.titleMediumEmphasized,
            )
        },
        colors = colors
    ) {
        if (showTaskbarWidget) {
            SettingsSwitch(
                icon = { Icon(Icons.Rounded.MusicNote, null) },
                title = { Text(stringResource(Res.string.taskbar_widget)) },
                subtitle = { Text(stringResource(Res.string.taskbar_widget_subtitle)) },
                shapes = ListItemDefaults.segmentedShapes(index = 0, count = 2),
                colors = colors,
                enabled= false,
                state = taskbarWidgetEnabled,
                onCheckedChange = { viewModel.setTaskbarWidgetEnabled(it) }
            )
        }
        // Discord Rich Presence vía IPC local: sin login — al activar, la
        // canción en curso aparece como "YouTube Music" (vía YTMDesktop).
        SettingsSwitch(
            icon = { Icon(Icons.Rounded.Sensors, null) },
            title = { Text(stringResource(Res.string.discord_rpc)) },
            subtitle = {
                val base = stringResource(Res.string.discord_rpc_subtitle)
                val state = when (discordStatus) {
                    DiscordRpc.Status.Connected -> stringResource(Res.string.discord_connected)
                    DiscordRpc.Status.Disconnected -> stringResource(Res.string.discord_not_connected)
                }
                val suffix = discordReplyError?.let { " • $it" } ?: ""
                Text("$base • $state$suffix")
            },
            shapes = ListItemDefaults.segmentedShapes(index = if (showTaskbarWidget) 1 else 0, count = if (showTaskbarWidget) 2 else 1),
            colors = colors,
            state = discordRpcEnabled,
            onCheckedChange = { viewModel.setDiscordRpcEnabled(it) }
        )
    }
}
