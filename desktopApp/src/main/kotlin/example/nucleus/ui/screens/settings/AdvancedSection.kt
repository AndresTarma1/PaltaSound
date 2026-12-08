package example.nucleus.ui.screens.settings

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material3.*
import androidx.compose.runtime.*
import com.alorma.compose.settings.ui.SettingsGroup
import com.alorma.compose.settings.ui.expressive.SettingsSwitch
import example.nucleus.data.AppDirs
import example.nucleus.logging.AppFileLogger
import example.nucleus.generated.resources.Res
import example.nucleus.generated.resources.*
import example.nucleus.ui.screens.shared.openFolder
import example.nucleus.viewmodels.AdvancedSettingsViewModel
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AdvancedSettingsGroup(
    onShowClearDownloadsDialog: () -> Unit,
) {
    val colors = LocalSettingsColors.current
    val viewModel: AdvancedSettingsViewModel = koinInject()
    val cacheImages by viewModel.cacheImages.collectAsState()
    val logToFile by viewModel.logToFile.collectAsState()
    val logVerbose by viewModel.logVerbose.collectAsState()

    LaunchedEffect(logToFile, logVerbose) {
        AppFileLogger.applyPreferences(logToFile = logToFile, verbose = logVerbose)
    }

    SettingsGroup(
        title = {
            Text(
                stringResource(Res.string.settings_sec_cache_data),
                style = MaterialTheme.typography.titleMediumEmphasized,
            )
        },
        colors = colors
    ) {
        SettingsSwitch(
            icon = { Icon(Icons.Rounded.Image, null) },
            title = { Text(stringResource(Res.string.cache_images)) },
            shapes = ListItemDefaults.segmentedShapes(index = 0, count = 3),
            colors = colors,
            state = cacheImages,
            onCheckedChange = { viewModel.setCacheImages(it) }
        )
        ActionRow(
            label = stringResource(Res.string.open_data_folder),
            icon = Icons.Rounded.FolderOpen,
            btnLabel = stringResource(Res.string.btn_open),
            segmentedShape = ListItemDefaults.segmentedShapes(index = 1, count = 3),
            onClick = { openFolder(AppDirs.dataRoot) }
        )
        ActionRow(
            label = stringResource(Res.string.clear_download_cache),
            icon = Icons.Rounded.DeleteSweep,
            btnLabel = stringResource(Res.string.btn_clear),
            segmentedShape = ListItemDefaults.segmentedShapes(index = 2, count = 3),
            isDestructive = true,
            onClick = onShowClearDownloadsDialog
        )
    }
    SettingsGroup(
        title = {
            Text(
                stringResource(Res.string.settings_sec_logs),
                style = MaterialTheme.typography.titleMediumEmphasized,
            )
        },
        colors = colors
    ) {
        SettingsSwitch(
            icon = { Icon(Icons.Rounded.Description, null) },
            title = { Text(stringResource(Res.string.log_to_file)) },
            subtitle = { Text(stringResource(Res.string.log_to_file_subtitle)) },
            shapes = ListItemDefaults.segmentedShapes(index = 0, count = 4),
            colors = colors,
            state = logToFile,
            onCheckedChange = { viewModel.setLogToFile(it) }
        )
        SettingsSwitch(
            icon = { Icon(Icons.Rounded.BugReport, null) },
            title = { Text(stringResource(Res.string.log_verbose)) },
            subtitle = { Text(stringResource(Res.string.log_verbose_subtitle)) },
            shapes = ListItemDefaults.segmentedShapes(index = 1, count = 4),
            colors = colors,
            state = logVerbose,
            enabled = logToFile,
            onCheckedChange = { viewModel.setLogVerbose(it) }
        )
        ActionRow(
            label = stringResource(Res.string.open_logs_folder),
            icon = Icons.Rounded.FolderOpen,
            btnLabel = stringResource(Res.string.btn_open),
            segmentedShape = ListItemDefaults.segmentedShapes(index = 2, count = 4),
            onClick = { openFolder(AppFileLogger.logsDirectory) }
        )
        ActionRow(
            label = stringResource(Res.string.clear_app_logs),
            icon = Icons.Rounded.DeleteSweep,
            btnLabel = stringResource(Res.string.btn_clear),
            segmentedShape = ListItemDefaults.segmentedShapes(index = 3, count = 4),
            isDestructive = true,
            onClick = { AppFileLogger.clearLogs() }
        )
    }
}
