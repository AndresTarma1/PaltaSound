package example.nucleus.ui.screens.settings

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.FormatSize
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.*
import androidx.compose.runtime.*
import com.alorma.compose.settings.ui.SettingsGroup
import com.alorma.compose.settings.ui.expressive.SettingsSwitch
import example.nucleus.generated.resources.Res
import example.nucleus.generated.resources.*
import example.nucleus.viewmodels.NowPlayingSettingsViewModel
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import example.nucleus.ui.screens.shared.displayName
import example.nucleus.data.repository.SongVideoQuality
import example.nucleus.data.repository.SongVideoWindowMode
import kotlin.math.roundToInt
import example.nucleus.lyrics.LyricLine
import example.nucleus.lyrics.LyricsSource
import example.nucleus.ui.components.player.SyncedLyricsView
import example.nucleus.ui.themes.AppShapes
import kotlinx.coroutines.delay
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex

/**
 * Pasos de los selectores de letra. Mismo recorrido que `ui::MIN/MAX_LYRICS_SCALE` de Sonora
 * (0.6..2.0), con el 1.0 —el tamaño de referencia— en medio para que se vuelva a él rápido.
 */
private val LYRICS_SCALE_OPTIONS = listOf(0.6f, 0.75f, 0.85f, 1f, 1.15f, 1.35f, 1.6f, 2f)

/** Interlineado: de compacto a muy aireado, con 1.25 (`ui::LEADING`) en el medio. */
private val LYRICS_SPACING_OPTIONS = listOf(1f, 1.1f, 1.25f, 1.4f, 1.6f, 1.8f, 2f)

/** `×1.25`, no `1.25 sp`: son multiplicadores, y sp mentiria sobre lo que hace el ajuste. */
private fun formatLyricsScale(scale: Float): String =
    "×" + ((scale * 100f).roundToInt() / 100f).toString()

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun NowPlayingSettingsGroup() {
    val colors = LocalSettingsColors.current
    val viewModel: NowPlayingSettingsViewModel = koinInject()
    val highResCover by viewModel.highResCoverArt.collectAsState()
    val imagesEnabled by viewModel.imagesEnabled.collectAsState()
    val autoHideEnabled by viewModel.nowPlayingAutoHide.collectAsState()
    val autoHideDelaySeconds by viewModel.nowPlayingAutoHideDelaySeconds.collectAsState()
    val canvasEnabled by viewModel.canvasEnabled.collectAsState()
    val canvasFullscreen by viewModel.canvasFullscreen.collectAsState()
    val songVideoEnabled by viewModel.songVideoEnabled.collectAsState()
    val songVideoWindowMode by viewModel.songVideoWindowMode.collectAsState()
    val songVideoQuality by viewModel.songVideoQuality.collectAsState()

    val queuePersistenceEnabled by viewModel.queuePersistenceEnabled.collectAsState()
    var showSongVideoWindowModeDropdown by remember { mutableStateOf(false) }
    var showAutoHideDelayDropdown by remember { mutableStateOf(false) }

    SettingsGroup(
        title = {
            Text(
                stringResource(Res.string.settings_sec_image),
                style = MaterialTheme.typography.titleMediumEmphasized,
            )
        },
        colors = colors,
    ) {
        SettingsSwitch(
            icon = { Icon(Icons.Rounded.HighQuality, null) },
            title = { Text(stringResource(Res.string.high_res_artwork)) },
            subtitle = { Text(stringResource(Res.string.high_res_artwork_subtitle)) },
            shapes = ListItemDefaults.segmentedShapes(index = 0, count = 2),
            colors = colors,
            state = highResCover,
            onCheckedChange = { viewModel.setHighResCoverArt(it) }
        )
        SettingsSwitch(
            icon = { Icon(Icons.Rounded.Image, null) },
            title = { Text(stringResource(Res.string.show_images)) },
            subtitle = { Text(stringResource(Res.string.show_images_subtitle)) },
            shapes = ListItemDefaults.segmentedShapes(index = 1, count = 2),
            colors = colors,
            state = imagesEnabled,
            onCheckedChange = { viewModel.setImagesEnabled(it) }
        )
    }
    SettingsGroup(
        title = {
            Text(
                stringResource(Res.string.settings_sec_cover),
                style = MaterialTheme.typography.titleMediumEmphasized,
            )
        },
        colors = colors,
    ) {
        SettingsSwitch(
            icon = { Icon(Icons.Rounded.Movie, null) },
            title = { Text(stringResource(Res.string.now_playing_canvas)) },
            subtitle = { Text(stringResource(Res.string.now_playing_canvas_subtitle)) },
            shapes = ListItemDefaults.segmentedShapes(index = 0, count = 2),
            colors = colors,
            state = canvasEnabled,
            onCheckedChange = { viewModel.setCanvasEnabled(it) },
        )
        SettingsSwitch(
            icon = { Icon(Icons.Rounded.Fullscreen, null) },
            title = { Text(stringResource(Res.string.now_playing_canvas_fullscreen)) },
            subtitle = { Text(stringResource(Res.string.now_playing_canvas_fullscreen_subtitle)) },
            shapes = ListItemDefaults.segmentedShapes(index = 1, count = 2),
            colors = colors,
            state = canvasFullscreen,
            onCheckedChange = { viewModel.setCanvasFullscreen(it) },
        )
    }
    SettingsGroup(
        title = {
            Text(
                stringResource(Res.string.settings_sec_video),
                style = MaterialTheme.typography.titleMediumEmphasized,
            )
        },
        colors = colors,
    ) {
        SettingsSwitch(
            icon = { Icon(Icons.Rounded.Fullscreen, null) },
            title = { Text(stringResource(Res.string.song_video_enabled)) },
            subtitle = { Text(stringResource(Res.string.song_video_enabled_subtitle)) },
            shapes = ListItemDefaults.segmentedShapes(index = 0, count = 3),
            colors = colors,
            state = songVideoEnabled,
            onCheckedChange = { viewModel.setSongVideoEnabled(it) },
        )
        DropdownSelector(
            label = stringResource(Res.string.song_video_window_mode),
            icon = Icons.Rounded.Fullscreen,
            currentValue = stringResource(
                when (songVideoWindowMode) {
                    SongVideoWindowMode.FULLSCREEN -> Res.string.song_video_window_mode_fullscreen
                    SongVideoWindowMode.MAXIMIZED -> Res.string.song_video_window_mode_maximized
                },
            ),
            expanded = showSongVideoWindowModeDropdown,
            onExpandedChange = { showSongVideoWindowModeDropdown = it },
            segmentedShape = ListItemDefaults.segmentedShapes(index = 1, count = 3),
            options = listOf(
                SongVideoWindowMode.FULLSCREEN to stringResource(Res.string.song_video_window_mode_fullscreen),
                SongVideoWindowMode.MAXIMIZED to stringResource(Res.string.song_video_window_mode_maximized),
            ),
            isSelected = { it == songVideoWindowMode },
            onSelect = { viewModel.setSongVideoWindowMode(it); showSongVideoWindowModeDropdown = false },
        )
        SingleChoiceRow(
            label = stringResource(Res.string.song_video_quality),
            icon = Icons.Rounded.HighQuality,
            currentValue = songVideoQuality.displayName(),
            segmentedShape = ListItemDefaults.segmentedShapes(index = 2, count = 3),
            options = SongVideoQuality.entries.map { it to it.displayName() },
            isSelected = { it == songVideoQuality },
            onSelect = { viewModel.setSongVideoQuality(it) },
        )
    }
    SettingsGroup(
        title = {
            Text(
                stringResource(Res.string.settings_sec_controls),
                style = MaterialTheme.typography.titleMediumEmphasized,
            )
        },
        colors = colors,
    ) {
        SettingsSwitch(
            icon = { Icon(Icons.Rounded.Visibility, null) },
            title = { Text(stringResource(Res.string.now_playing_auto_hide)) },
            subtitle = { Text(stringResource(Res.string.now_playing_auto_hide_subtitle)) },
            shapes = ListItemDefaults.segmentedShapes(index = 0, count = 2),
            colors = colors,
            state = autoHideEnabled,
            onCheckedChange = { viewModel.setNowPlayingAutoHide(it) }
        )
        DropdownSelector(
            label = stringResource(Res.string.now_playing_auto_hide_delay),
            icon = Icons.Rounded.Timer,
            currentValue = autoHideDelaySeconds.toString() + " s",
            expanded = showAutoHideDelayDropdown,
            onExpandedChange = { showAutoHideDelayDropdown = it },
            segmentedShape = ListItemDefaults.segmentedShapes(index = 1, count = 2),
            options = listOf(1, 2, 3, 5).map { it to (it.toString() + " s") },
            isSelected = { it == autoHideDelaySeconds },
            onSelect = { viewModel.setNowPlayingAutoHideDelaySeconds(it); showAutoHideDelayDropdown = false },
            enabled = autoHideEnabled,
        )
    }
    SettingsGroup(
        title = {
            Text(
                stringResource(Res.string.settings_sec_queue),
                style = MaterialTheme.typography.titleMediumEmphasized,
            )
        },
        colors = colors,
    ) {
        SettingsSwitch(
            icon = { Icon(Icons.Rounded.Save, null) },
            title = { Text(stringResource(Res.string.queue_persistence)) },
            subtitle = { Text(stringResource(Res.string.queue_persistence_subtitle)) },
            shapes = ListItemDefaults.segmentedShapes(index = 0, count = 1),
            colors = colors,
            state = queuePersistenceEnabled,
            onCheckedChange = { viewModel.setQueuePersistenceEnabled(it) }
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun LyricsSettingsGroup() {
    val colors = LocalSettingsColors.current
    val viewModel: NowPlayingSettingsViewModel = koinInject()
    val lyricsTextSize by viewModel.lyricsTextSize.collectAsState()
    val lyricsLineSpacing by viewModel.lyricsLineSpacing.collectAsState()
    val karaokeEnabled by viewModel.lyricsKaraokeEnabled.collectAsState()
    val blurEnabled by viewModel.lyricsBlurEnabled.collectAsState()
    val lyricsRomanize by viewModel.lyricsRomanize.collectAsState()
    val lyricsOffsetMs by viewModel.lyricsOffsetMs.collectAsState()
    val providerSettings by viewModel.lyricsProviderSettings.collectAsState()

    SettingsGroup(
        title = {
            Text(
                stringResource(Res.string.lyrics_preview_title),
                style = MaterialTheme.typography.titleMediumEmphasized,
            )
        },
        colors = colors,
    ) {
        AnimatedLyricsPreview()
    }
    SettingsGroup(
        title = {
            Text(
                stringResource(Res.string.settings_sec_lyrics),
                style = MaterialTheme.typography.titleMediumEmphasized,
            )
        },
        colors = colors,
    ) {
        SettingsSwitch(
            icon = { Icon(Icons.Rounded.Mic, null) },
            title = { Text(stringResource(Res.string.lyrics_karaoke_enabled)) },
            shapes = ListItemDefaults.segmentedShapes(index = 0, count = 6),
            colors = colors,
            state = karaokeEnabled,
            onCheckedChange = { viewModel.setLyricsKaraokeEnabled(it) },
        )
        SettingsSwitch(
            icon = { Icon(Icons.Rounded.BlurOn, null) },
            title = { Text(stringResource(Res.string.lyrics_blur_enabled)) },
            shapes = ListItemDefaults.segmentedShapes(index = 1, count = 6),
            colors = colors,
            state = blurEnabled,
            onCheckedChange = { viewModel.setLyricsBlurEnabled(it) },
        )
        SingleChoiceRow(
            label = stringResource(Res.string.lyrics_text_size),
            icon = Icons.Rounded.FormatSize,
            currentValue = formatLyricsScale(lyricsTextSize),
            segmentedShape = ListItemDefaults.segmentedShapes(index = 2, count = 6),
            options = LYRICS_SCALE_OPTIONS.map { it to formatLyricsScale(it) },
            isSelected = { it == lyricsTextSize },
            onSelect = { viewModel.setLyricsTextSize(it) },
        )
        SingleChoiceRow(
            label = stringResource(Res.string.lyrics_line_spacing),
            icon = Icons.Rounded.TextFields,
            currentValue = formatLyricsScale(lyricsLineSpacing),
            segmentedShape = ListItemDefaults.segmentedShapes(index = 3, count = 6),
            options = LYRICS_SPACING_OPTIONS.map { it to formatLyricsScale(it) },
            isSelected = { it == lyricsLineSpacing },
            onSelect = { viewModel.setLyricsLineSpacing(it) },
        )
        SettingsSwitch(
            icon = { Icon(Icons.Rounded.Translate, null) },
            title = { Text(stringResource(Res.string.lyrics_romanize)) },
            subtitle = { Text(stringResource(Res.string.lyrics_romanize_subtitle)) },
            shapes = ListItemDefaults.segmentedShapes(index = 4, count = 6),
            colors = colors,
            state = lyricsRomanize,
            onCheckedChange = { viewModel.setLyricsRomanize(it) }
        )
        val offsetOptions = listOf(
            -2000, -1500, -1000, -500, -250, 0, 250, 500, 1000, 1500, 2000
        )
        SingleChoiceRow(
            label = stringResource(Res.string.lyrics_offset_settings),
            icon = Icons.Rounded.Timer,
            currentValue = stringResource(Res.string.lyrics_offset_value, lyricsOffsetMs),
            segmentedShape = ListItemDefaults.segmentedShapes(index = 5, count = 6),
            options = offsetOptions.map { it to stringResource(Res.string.lyrics_offset_value, it) },
            isSelected = { it == lyricsOffsetMs },
            onSelect = { viewModel.setLyricsOffsetMs(it) },
        )
    }
    SettingsGroup(
        title = {
            Text(
                stringResource(Res.string.lyrics_sources_title),
                style = MaterialTheme.typography.titleMediumEmphasized,
            )
        },
        colors = colors,
    ) {
        SettingsSwitch(
            icon = { Icon(Icons.AutoMirrored.Rounded.Sort, null) },
            title = { Text(stringResource(Res.string.lyrics_word_synced_first)) },
            subtitle = { Text(stringResource(Res.string.lyrics_word_synced_first_subtitle)) },
            shapes = ListItemDefaults.shapes(),
            colors = colors,
            state = providerSettings.wordSyncedFirst,
            onCheckedChange = { viewModel.setLyricsWordSyncedFirst(it) },
        )
        Text(
            text = stringResource(Res.string.lyrics_sources_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 6.dp),
        )
        LyricsSourcesList(
            order = providerSettings.order,
            enabled = providerSettings.enabled,
            onToggle = viewModel::setLyricsProviderEnabled,
            onReorder = viewModel::setLyricsProviderOrder,
        )
        Spacer(Modifier.height(6.dp))
    }
}

@Composable
private fun LyricsSourcesList(
    order: List<LyricsSource>,
    enabled: Set<LyricsSource>,
    onToggle: (LyricsSource, Boolean) -> Unit,
    onReorder: (List<LyricsSource>) -> Unit,
) {
    var localOrder by remember { mutableStateOf(order) }
    var dragging by remember { mutableStateOf<LyricsSource?>(null) }
    var dragOffsetPx by remember { mutableFloatStateOf(0f) }
    val latestSavedOrder by rememberUpdatedState(order)
    val currentOrder by rememberUpdatedState(localOrder)
    LaunchedEffect(order) {
        if (dragging == null && order != localOrder) localOrder = order
    }
    val rowHeight = 58.dp
    val rowHeightPx = with(LocalDensity.current) { rowHeight.toPx() }

    Column(modifier = Modifier.fillMaxWidth()) {
        localOrder.forEachIndexed { index, source ->
            key(source) {
                val isEnabled = source in enabled
                val isDragging = dragging == source
                val name = lyricsSourceName(source)
                val dragLabel = stringResource(Res.string.lyrics_source_reorder, name)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp)
                        .height(rowHeight)
                        .zIndex(if (isDragging) 1f else 0f)
                        .graphicsLayer { translationY = if (isDragging) dragOffsetPx else 0f }
                        .clip(AppShapes.medium)
                        .background(
                            if (isDragging) MaterialTheme.colorScheme.surfaceContainerHighest
                            else Color.Transparent,
                        )
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(AppShapes.small)
                            .pointerHoverIcon(PointerIcon.Hand)
                            .pointerInput(source) {
                                detectDragGestures(
                                    onDragStart = {
                                        dragging = source
                                        dragOffsetPx = 0f
                                    },
                                    onDragCancel = {
                                        dragging = null
                                        dragOffsetPx = 0f
                                    },
                                    onDragEnd = {
                                        dragging = null
                                        dragOffsetPx = 0f
                                        val next = currentOrder
                                        if (next != latestSavedOrder) onReorder(next)
                                    },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        dragOffsetPx += dragAmount.y
                                        val from = currentOrder.indexOf(source)
                                        if (from < 0) return@detectDragGestures
                                        val shift = (dragOffsetPx / rowHeightPx).roundToInt()
                                        val target = (from + shift).coerceIn(0, currentOrder.lastIndex)
                                        if (target != from) {
                                            val next = currentOrder.toMutableList()
                                            next.removeAt(from)
                                            next.add(target, source)
                                            localOrder = next
                                            dragOffsetPx -= (target - from) * rowHeightPx
                                        }
                                    },
                                )
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DragIndicator,
                            contentDescription = dragLabel,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Text(
                        text = (index + 1).toString(),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.width(18.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = name,
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (isEnabled) MaterialTheme.colorScheme.onSurface
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = lyricsSourceSubtitle(source),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Switch(
                        checked = isEnabled,
                        onCheckedChange = { onToggle(source, it) },
                    )
                }
            }
        }
    }
}

@Composable
private fun lyricsSourceName(source: LyricsSource): String = stringResource(
    when (source) {
        LyricsSource.BETTER_LYRICS -> Res.string.lyrics_provider_betterlyrics
        LyricsSource.PORTATO -> Res.string.lyrics_provider_portato
        LyricsSource.LRC_RED -> Res.string.lyrics_provider_lrcred
        LyricsSource.UNISON -> Res.string.lyrics_provider_unison
        LyricsSource.LRCLIB -> Res.string.lyrics_provider_lrclib
        LyricsSource.KUGOU -> Res.string.lyrics_provider_kugou
        LyricsSource.YOUTUBE -> Res.string.lyrics_provider_youtube
        LyricsSource.NETEASE -> Res.string.lyrics_provider_netease
        LyricsSource.GENIUS -> Res.string.lyrics_provider_genius
    },
)

@Composable
private fun lyricsSourceSubtitle(source: LyricsSource): String = stringResource(
    when (source) {
        LyricsSource.BETTER_LYRICS -> Res.string.lyrics_provider_betterlyrics_subtitle
        LyricsSource.PORTATO -> Res.string.lyrics_provider_portato_subtitle
        LyricsSource.LRC_RED -> Res.string.lyrics_provider_lrcred_subtitle
        LyricsSource.UNISON -> Res.string.lyrics_provider_unison_subtitle
        LyricsSource.LRCLIB -> Res.string.lyrics_provider_lrclib_subtitle
        LyricsSource.KUGOU -> Res.string.lyrics_provider_kugou_subtitle
        LyricsSource.YOUTUBE -> Res.string.lyrics_provider_youtube_subtitle
        LyricsSource.NETEASE -> Res.string.lyrics_provider_netease_subtitle
        LyricsSource.GENIUS -> Res.string.lyrics_provider_genius_subtitle
    },
)

@Composable
private fun AnimatedLyricsPreview() {
    val line1 = stringResource(Res.string.lyrics_preview_line_1)
    val line2 = stringResource(Res.string.lyrics_preview_line_2)
    val line3 = stringResource(Res.string.lyrics_preview_line_3)
    val line4 = stringResource(Res.string.lyrics_preview_line_4)
    val line5 = stringResource(Res.string.lyrics_preview_line_5)
    val line6 = stringResource(Res.string.lyrics_preview_line_6)
    val lines = remember(line1, line2, line3, line4, line5, line6) {
        listOf(
            LyricLine(0L, line1),
            LyricLine(4_000L, line2),
            LyricLine(8_000L, line3),
            LyricLine(12_000L, line4),
            LyricLine(16_000L, line5),
            LyricLine(20_000L, line6),
        )
    }
    var positionMs by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(50L)
            positionMs += 50L
            if (positionMs > 24_000L) positionMs = 0L
        }
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(280.dp)
            .clip(MaterialTheme.shapes.extraLarge)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(16.dp),
    ) {
        SyncedLyricsView(
            lines = lines,
            positionMs = positionMs,
            onSeek = { positionMs = it },
            modifier = Modifier.fillMaxSize(),
            isPlaying = true,
            songEndMs = 24_000L,
        )
    }
}
