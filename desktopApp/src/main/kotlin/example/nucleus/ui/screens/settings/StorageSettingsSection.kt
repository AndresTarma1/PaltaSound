package example.nucleus.ui.screens.settings

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import example.nucleus.generated.resources.Res
import example.nucleus.generated.resources.*
import example.nucleus.ui.components.CoilSetup
import example.nucleus.ui.components.common.PButtonOutline
import example.nucleus.ui.components.common.PButtonText
import example.nucleus.ui.components.glass.GlassAlertDialog
import example.nucleus.ui.themes.AppShapes
import example.nucleus.viewmodels.AdvancedSettingsViewModel
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import kotlin.math.roundToInt
private val StorageImageColor = Color(0xFF7DB2FF)
private val StorageSongColor = Color(0xFF9BE38B)
private val StorageDbColor = Color(0xFFFFC978)
private val StorageApiColor = Color(0xFFD2A8FF)
private val StorageLogColor = Color(0xFF9AA4B2)

/** Sección Almacenamiento, inspirada en el Storage de Metrolist: resumen grande,
 *  barra segmentada, desglose con iconos y límites de caché con nota de reinicio. */
@Composable
fun StorageSettingsSection() {
    val viewModel: AdvancedSettingsViewModel = koinInject()
    val scope = rememberCoroutineScope()
    var usage by remember { mutableStateOf<StorageUsage?>(null) }
    var refreshing by remember { mutableStateOf(false) }
    var showClearImagesDialog by remember { mutableStateOf(false) }
    fun refresh() {
        scope.launch {
            refreshing = true
            usage = computeStorageUsage()
            refreshing = false
        }
    }
    LaunchedEffect(Unit) { refresh() }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        StorageHero(usage = usage, refreshing = refreshing, onRefresh = ::refresh)
        StorageBreakdown(usage = usage)
        StorageLimitsCard(viewModel)
        StorageActionsCard(onClearImages = { showClearImagesDialog = true })
    }

    if (showClearImagesDialog) {
        GlassAlertDialog(
            onDismissRequest = { showClearImagesDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            tonalElevation = 0.dp,
            title = { Text(stringResource(Res.string.storage_clear_images)) },
            text = { Text(stringResource(Res.string.storage_clear_images_message)) },
            confirmButton = {
                PButtonText(onClick = {
                    showClearImagesDialog = false
                    scope.launch {
                        CoilSetup.clearDiskCache()
                        refresh()
                    }
                }) {
                    Text(stringResource(Res.string.btn_clear))
                }
            },
            dismissButton = {
                PButtonText(onClick = { showClearImagesDialog = false }) {
                    Text(stringResource(Res.string.cancel))
                }
            },
        )
    }
}

@Composable
private fun StorageHero(usage: StorageUsage?, refreshing: Boolean, onRefresh: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val total = usage?.totalBytes ?: 0L
    val imageFraction by animateFloatAsState(
        if (total > 0) usage!!.imageCacheBytes.toFloat() / total else 0f,
        tween(600), label = "storageImages",
    )
    val songFraction by animateFloatAsState(
        if (total > 0) usage!!.songsBytes.toFloat() / total else 0f,
        tween(600), label = "storageSongs",
    )
    val dbFraction by animateFloatAsState(
        if (total > 0) usage!!.databaseBytes.toFloat() / total else 0f,
        tween(600), label = "storageDb",
    )
    val apiFraction by animateFloatAsState(
        if (total > 0) usage!!.apiCacheBytes.toFloat() / total else 0f,
        tween(600), label = "storageApi",
    )
    val logFraction by animateFloatAsState(
        if (total > 0) usage!!.logsBytes.toFloat() / total else 0f,
        tween(600), label = "storageLogs",
    )

    Surface(
        modifier = Modifier.fillMaxWidth().border(1.dp, scheme.outlineVariant.copy(alpha = 0.35f), AppShapes.extraLarge),
        shape = AppShapes.extraLarge,
        color = scheme.surfaceContainerLow,
    ) {
        Column(modifier = Modifier.padding(24.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(shape = CircleShape, color = scheme.primary.copy(alpha = 0.16f)) {
                        Icon(Icons.Rounded.Storage, null, tint = scheme.primary, modifier = Modifier.padding(10.dp).size(22.dp))
                    }
                    Text(stringResource(Res.string.storage_used), style = MaterialTheme.typography.titleMediumEmphasized)
                }
                IconButton(onClick = onRefresh, enabled = !refreshing) {
                    Icon(Icons.Rounded.Refresh, stringResource(Res.string.storage_refresh), tint = scheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(8.dp))
            AnimatedContent(targetState = usage, label = "storageTotal") { value ->
                Text(
                    text = if (value == null) stringResource(Res.string.storage_calculating) else formatBytes(value.totalBytes),
                    style = MaterialTheme.typography.displayLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurface,
                )
            }
            Spacer(Modifier.height(18.dp))
            Row(
                modifier = Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(50)).background(scheme.surfaceContainerHighest),
            ) {
                StorageSegment(imageFraction, StorageImageColor)
                StorageSegment(songFraction, StorageSongColor)
                StorageSegment(dbFraction, StorageDbColor)
                StorageSegment(apiFraction, StorageApiColor)
                StorageSegment(logFraction, StorageLogColor)
            }
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                StorageLegendDot(StorageImageColor, stringResource(Res.string.storage_images))
                StorageLegendDot(StorageSongColor, stringResource(Res.string.storage_songs))
                StorageLegendDot(StorageDbColor, stringResource(Res.string.storage_database))
                StorageLegendDot(StorageApiColor, stringResource(Res.string.storage_api_cache))
                StorageLegendDot(StorageLogColor, stringResource(Res.string.storage_logs))
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.StorageSegment(fraction: Float, color: Color) {
    if (fraction <= 0f) return
    Box(Modifier.weight(fraction.coerceAtLeast(0.001f)).fillMaxHeight().background(color))
}

@Composable
private fun StorageLegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(color))
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun StorageBreakdown(usage: StorageUsage?) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth().border(1.dp, scheme.outlineVariant.copy(alpha = 0.35f), AppShapes.extraLarge),
        shape = AppShapes.extraLarge,
        color = scheme.surfaceContainerLow,
    ) {
        Column(modifier = Modifier.padding(vertical = 10.dp)) {
            Text(
                stringResource(Res.string.storage_breakdown),
                style = MaterialTheme.typography.titleMediumEmphasized,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            )
            AnimatedVisibility(visible = usage != null, enter = fadeIn(tween(400)), exit = fadeOut(tween(150))) {
                Column {
                    StorageBreakdownRow(Icons.Rounded.Image, stringResource(Res.string.storage_images), stringResource(Res.string.storage_images_subtitle), usage?.imageCacheBytes?.let(::formatBytes) ?: "—", StorageImageColor)
                    StorageBreakdownRow(Icons.Rounded.MusicNote, stringResource(Res.string.storage_songs), stringResource(Res.string.storage_songs_subtitle) + (usage?.let { " · " + it.songCount + " " + stringResource(Res.string.storage_files_count) } ?: ""), usage?.let { formatBytes(it.songsBytes) } ?: "—", StorageSongColor)
                    StorageBreakdownRow(Icons.Rounded.Storage, stringResource(Res.string.storage_database), stringResource(Res.string.storage_database_subtitle), usage?.let { formatBytes(it.databaseBytes) } ?: "—", StorageDbColor)
                    StorageBreakdownRow(Icons.Rounded.Cloud, stringResource(Res.string.storage_api_cache), stringResource(Res.string.storage_api_subtitle), usage?.let { formatBytes(it.apiCacheBytes) } ?: "—", StorageApiColor)
                    StorageBreakdownRow(Icons.Rounded.Description, stringResource(Res.string.storage_logs), stringResource(Res.string.storage_logs_subtitle), usage?.let { formatBytes(it.logsBytes) } ?: "—", StorageLogColor)
                }
            }
        }
    }
}

@Composable
private fun StorageBreakdownRow(icon: ImageVector, title: String, subtitle: String, value: String, accent: Color) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Surface(shape = CircleShape, color = accent.copy(alpha = 0.18f), modifier = Modifier.size(40.dp)) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = accent, modifier = Modifier.size(20.dp))
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1)
        }
        Text(value, style = MaterialTheme.typography.titleSmallEmphasized, color = scheme.onSurface)
    }
}

@Composable
private fun StorageLimitsCard(viewModel: AdvancedSettingsViewModel) {
    val scheme = MaterialTheme.colorScheme
    val imageDiskMb by viewModel.imageDiskCacheMb.collectAsState()
    val imageMemMb by viewModel.imageMemoryCacheMb.collectAsState()
    val apiMb by viewModel.apiDiskCacheMb.collectAsState()
    val restartNote = stringResource(Res.string.storage_restart_note)
    Surface(
        modifier = Modifier.fillMaxWidth().border(1.dp, scheme.outlineVariant.copy(alpha = 0.35f), AppShapes.extraLarge),
        shape = AppShapes.extraLarge,
        color = scheme.surfaceContainerLow,
    ) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(shape = CircleShape, color = scheme.secondaryContainer) {
                    Icon(Icons.Rounded.Storage, null, tint = scheme.onSecondaryContainer, modifier = Modifier.padding(9.dp).size(20.dp))
                }
                Column {
                    Text(stringResource(Res.string.storage_limits), style = MaterialTheme.typography.titleMediumEmphasized)
                    Text(stringResource(Res.string.storage_limits_subtitle), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(10.dp))
            StorageLimitSlider(
                label = stringResource(Res.string.storage_image_disk_limit),
                value = imageDiskMb,
                range = 120..512,
                note = restartNote,
                accent = StorageImageColor,
                onChange = viewModel::setImageDiskCacheMb,
            )
            StorageLimitSlider(
                label = stringResource(Res.string.storage_image_memory_limit),
                value = imageMemMb,
                range = 16..64,
                note = restartNote,
                accent = StorageApiColor,
                onChange = viewModel::setImageMemoryCacheMb,
            )
            StorageLimitSlider(
                label = stringResource(Res.string.storage_api_limit),
                value = apiMb,
                range = 25..512,
                note = restartNote,
                accent = StorageDbColor,
                onChange = viewModel::setApiDiskCacheMb,
            )
        }
    }
}

@Composable
private fun StorageLimitSlider(
    label: String,
    value: Int,
    range: IntRange,
    note: String,
    accent: Color,
    onChange: (Int) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            Surface(shape = RoundedCornerShape(50), color = accent.copy(alpha = 0.16f)) {
                Text(
                    "$value MB",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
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

@Composable
private fun StorageActionsCard(onClearImages: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth().border(1.dp, scheme.outlineVariant.copy(alpha = 0.35f), AppShapes.extraLarge),
        shape = AppShapes.extraLarge,
        color = scheme.surfaceContainerLow,
    ) {
        Row(
            modifier = Modifier.padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Icon(Icons.Rounded.DeleteSweep, null, tint = scheme.onSurfaceVariant)
            Column(modifier = Modifier.weight(1f)) {
                Text(stringResource(Res.string.storage_clear_images), style = MaterialTheme.typography.bodyLarge)
                Text(stringResource(Res.string.storage_images_subtitle), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
            }
            PButtonOutline(onClick = onClearImages) {
                Text(stringResource(Res.string.btn_clear))
            }
        }
    }
}

