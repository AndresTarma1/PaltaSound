package example.nucleus.ui.screens.settings

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.*
import com.alorma.compose.settings.ui.SettingsGroup
import com.alorma.compose.settings.ui.expressive.SettingsSwitch
import example.nucleus.data.AppDirs
import example.nucleus.logging.AppFileLogger
import example.nucleus.generated.resources.Res
import example.nucleus.generated.resources.*
import example.nucleus.ui.helpers.LocalWindowFullscreenTest
import example.nucleus.ui.screens.shared.openFolder
import example.nucleus.viewmodels.AdvancedSettingsViewModel
import example.nucleus.utils.cipher.CipherDeobfuscator
import example.nucleus.utils.cipher.PlayerJsFetcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.getString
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
    val showSongInfoPanel by viewModel.showSongInfoPanel.collectAsState()
    val sabrEnabled by viewModel.sabrEnabled.collectAsState()
    val fullscreenTest = LocalWindowFullscreenTest.current
    val scope = rememberCoroutineScope()
    var refreshingPlayerJs by remember { mutableStateOf(false) }
    var playerJsStatus by remember { mutableStateOf<String?>(null) }
    var playerJsNeedsDownload by remember { mutableStateOf(false) }

    suspend fun refreshPlayerJsStatus() {
        val status = withContext(Dispatchers.IO) { PlayerJsFetcher.checkStatus() }
        when (status) {
            is PlayerJsFetcher.PlayerJsStatus.UpToDate -> {
                playerJsNeedsDownload = false
                playerJsStatus = getString(Res.string.player_js_up_to_date, status.hash.take(8))
            }
            is PlayerJsFetcher.PlayerJsStatus.NeedsDownload -> {
                playerJsNeedsDownload = true
                playerJsStatus = when (status.reason) {
                    PlayerJsFetcher.PlayerJsStatus.DownloadReason.MISSING -> getString(Res.string.player_js_missing)
                    PlayerJsFetcher.PlayerJsStatus.DownloadReason.EXPIRED -> getString(Res.string.player_js_expired)
                    PlayerJsFetcher.PlayerJsStatus.DownloadReason.NEWER_AVAILABLE ->
                        getString(Res.string.player_js_update_available, (status.latestHash ?: "").take(8))
                }
            }
            PlayerJsFetcher.PlayerJsStatus.CheckFailed -> {
                playerJsNeedsDownload = false
                playerJsStatus = getString(Res.string.player_js_failed)
            }
        }
    }

    LaunchedEffect(Unit) { refreshPlayerJsStatus() }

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
    Spacer(Modifier.height(16.dp))
    StorageLimitsCard(viewModel)
    Spacer(Modifier.height(16.dp))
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
    SettingsGroup(
        title = {
            Text(
                stringResource(Res.string.settings_sec_developer),
                style = MaterialTheme.typography.titleMediumEmphasized,
            )
        },
        colors = colors
    ) {
        SettingsSwitch(
            icon = { Icon(Icons.Rounded.Bolt, null) },
            title = { Text(stringResource(Res.string.sabr_streaming)) },
            subtitle = { Text(stringResource(Res.string.sabr_streaming_subtitle)) },
            shapes = ListItemDefaults.segmentedShapes(index = 0, count = 4),
            colors = colors,
            state = sabrEnabled,
            onCheckedChange = { viewModel.setSabrEnabled(it) }
        )
        ActionRow(
            label = stringResource(Res.string.update_player_js),
            icon = Icons.Rounded.Refresh,
            btnLabel = when {
                refreshingPlayerJs -> "…"
                playerJsNeedsDownload -> stringResource(Res.string.btn_download)
                else -> stringResource(Res.string.btn_recheck)
            },
            subtitle = playerJsStatus ?: stringResource(Res.string.player_js_checking),
            segmentedShape = ListItemDefaults.segmentedShapes(index = 1, count = 4),
            onClick = {
                if (refreshingPlayerJs) return@ActionRow
                scope.launch {
                    refreshingPlayerJs = true
                    if (playerJsNeedsDownload) {
                        playerJsStatus = getString(Res.string.player_js_refreshing)
                        val result = withContext(Dispatchers.IO) {
                            PlayerJsFetcher.getPlayerJs(forceRefresh = true)
                        }
                        if (result != null) {
                            CipherDeobfuscator.invalidatePrepared()
                            playerJsNeedsDownload = false
                            playerJsStatus = getString(Res.string.player_js_updated, result.second.take(8))
                        } else {
                            playerJsStatus = getString(Res.string.player_js_failed)
                        }
                    } else {
                        playerJsStatus = getString(Res.string.player_js_checking)
                        refreshPlayerJsStatus()
                    }
                    refreshingPlayerJs = false
                }
            }
        )
        SettingsSwitch(
            icon = { Icon(Icons.Rounded.Info, null) },
            title = { Text(stringResource(Res.string.show_song_info_panel)) },
            subtitle = { Text(stringResource(Res.string.show_song_info_panel_subtitle)) },
            shapes = ListItemDefaults.segmentedShapes(index = 2, count = 4),
            colors = colors,
            state = showSongInfoPanel,
            onCheckedChange = { viewModel.setShowSongInfoPanel(it) }
        )
        fullscreenTest?.let { test ->
            ActionRow(
                label = stringResource(Res.string.fullscreen_test_label),
                icon = Icons.Filled.Fullscreen,
                btnLabel = when {
                    test.isTransitioning -> "…"
                    test.isFullscreen -> stringResource(Res.string.fullscreen_test_exit)
                    else -> stringResource(Res.string.fullscreen_test_enter)
                },
                subtitle = stringResource(Res.string.fullscreen_test_subtitle),
                segmentedShape = ListItemDefaults.segmentedShapes(index = 3, count = 4),
                onClick = test.onToggle,
            )
        }
    }
}
