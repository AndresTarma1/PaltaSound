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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import example.nucleus.ui.components.CoilSetup
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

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

    val itemCount = 7
    SettingsGroup(
        title = {
            Text(
                stringResource(Res.string.section_advanced),
                style = MaterialTheme.typography.titleMediumEmphasized,
            )
        },
        colors = colors
    ) {
        SettingsSwitch(
            icon = { Icon(Icons.Rounded.Image, null) },
            title = { Text(stringResource(Res.string.cache_images)) },
            shapes = ListItemDefaults.segmentedShapes(index = 0, count = itemCount),
            colors = colors,
            state = cacheImages,
            onCheckedChange = { viewModel.setCacheImages(it) }
        )
        SettingsSwitch(
            icon = { Icon(Icons.Rounded.Description, null) },
            title = { Text(stringResource(Res.string.log_to_file)) },
            subtitle = { Text(stringResource(Res.string.log_to_file_subtitle)) },
            shapes = ListItemDefaults.segmentedShapes(index = 1, count = itemCount),
            colors = colors,
            state = logToFile,
            onCheckedChange = { viewModel.setLogToFile(it) }
        )
        SettingsSwitch(
            icon = { Icon(Icons.Rounded.BugReport, null) },
            title = { Text(stringResource(Res.string.log_verbose)) },
            subtitle = { Text(stringResource(Res.string.log_verbose_subtitle)) },
            shapes = ListItemDefaults.segmentedShapes(index = 2, count = itemCount),
            colors = colors,
            state = logVerbose,
            enabled = logToFile,
            onCheckedChange = { viewModel.setLogVerbose(it) }
        )
        ActionRow(
            label = stringResource(Res.string.open_logs_folder),
            icon = Icons.Rounded.FolderOpen,
            btnLabel = stringResource(Res.string.btn_open),
            segmentedShape = ListItemDefaults.segmentedShapes(index = 3, count = itemCount),
            onClick = { openFolder(AppFileLogger.logsDirectory) }
        )
        ActionRow(
            label = stringResource(Res.string.clear_app_logs),
            icon = Icons.Rounded.DeleteSweep,
            btnLabel = stringResource(Res.string.btn_clear),
            segmentedShape = ListItemDefaults.segmentedShapes(index = 4, count = itemCount),
            isDestructive = true,
            onClick = { AppFileLogger.clearLogs() }
        )
        ActionRow(
            label = stringResource(Res.string.open_data_folder),
            icon = Icons.Rounded.FolderOpen,
            btnLabel = stringResource(Res.string.btn_open),
            segmentedShape = ListItemDefaults.segmentedShapes(index = 5, count = itemCount),
            onClick = { openFolder(AppDirs.dataRoot) }
        )
        ActionRow(
            label = stringResource(Res.string.clear_download_cache),
            icon = Icons.Rounded.DeleteSweep,
            btnLabel = stringResource(Res.string.btn_clear),
            segmentedShape = ListItemDefaults.segmentedShapes(index = 6, count = itemCount),
            isDestructive = true,
            onClick = onShowClearDownloadsDialog
        )
    }
}

/** Grupo de almacenamiento estilo Metrolist: uso por area, limites de cache y limpieza. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun StorageSettingsGroup() {
    val colors = LocalSettingsColors.current
    val viewModel: AdvancedSettingsViewModel = koinInject()
    val scope = rememberCoroutineScope()
    val imageDiskMb by viewModel.imageDiskCacheMb.collectAsState()
    val imageMemMb by viewModel.imageMemoryCacheMb.collectAsState()
    val apiMb by viewModel.apiDiskCacheMb.collectAsState()
    var usage by remember { mutableStateOf<StorageUsage?>(null) }
    fun refresh() { scope.launch { usage = computeStorageUsage() } }
    LaunchedEffect(Unit) { refresh() }
    val u = usage
    SettingsGroup(
        title = {
            Text(
                stringResource(Res.string.storage_title),
                style = MaterialTheme.typography.titleMediumEmphasized,
            )
        },
        colors = colors,
    ) {
        val calc = stringResource(Res.string.storage_calculating)
        StorageUsageRow(stringResource(Res.string.storage_total), if (u == null) calc else formatBytes(u.totalBytes))
        StorageUsageRow(stringResource(Res.string.storage_images), if (u == null) calc else formatBytes(u.imageCacheBytes))
        StorageUsageRow(
            stringResource(Res.string.storage_songs),
            if (u == null) calc else stringResource(Res.string.storage_songs_count, u.songCount) + " - " + formatBytes(u.songsBytes),
        )
        StorageUsageRow(stringResource(Res.string.storage_database), if (u == null) calc else formatBytes(u.databaseBytes))
        StorageUsageRow(stringResource(Res.string.storage_api_cache), if (u == null) calc else formatBytes(u.apiCacheBytes))
        StorageUsageRow(stringResource(Res.string.storage_logs), if (u == null) calc else formatBytes(u.logsBytes))
        StorageSliderRow(
            label = stringResource(Res.string.storage_image_disk_limit),
            valueLabel = imageDiskMb.toString() + " MB",
            value = imageDiskMb,
            range = 32..512,
            note = stringResource(Res.string.storage_restart_note),
            onChange = { viewModel.setImageDiskCacheMb(it) },
        )
        StorageSliderRow(
            label = stringResource(Res.string.storage_image_memory_limit),
            valueLabel = imageMemMb.toString() + " MB",
            value = imageMemMb,
            range = 4..64,
            note = stringResource(Res.string.storage_restart_note),
            onChange = { viewModel.setImageMemoryCacheMb(it) },
        )
        StorageSliderRow(
            label = stringResource(Res.string.storage_api_limit),
            valueLabel = apiMb.toString() + " MB",
            value = apiMb,
            range = 0..512,
            note = stringResource(Res.string.storage_restart_note),
            onChange = { viewModel.setApiDiskCacheMb(it) },
        )
        ActionRow(
            label = stringResource(Res.string.storage_clear_images),
            icon = Icons.Rounded.DeleteSweep,
            btnLabel = stringResource(Res.string.btn_clear),
            isDestructive = true,
            onClick = { scope.launch { CoilSetup.clearDiskCache(); refresh() } },
        )
    }
}

@Composable
private fun StorageUsageRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
        Text(value, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun StorageSliderRow(
    label: String,
    valueLabel: String,
    value: Int,
    range: IntRange,
    note: String,
    onChange: (Int) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            Text(valueLabel, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Slider(
            value = value.toFloat(),
            onValueChange = { onChange(it.roundToInt().coerceIn(range)) },
            valueRange = range.first.toFloat()..range.last.toFloat(),
            steps = (range.last - range.first - 1).coerceAtLeast(0),
        )
        Text(note, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}