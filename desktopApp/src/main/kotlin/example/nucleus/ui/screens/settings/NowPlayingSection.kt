package example.nucleus.ui.screens.settings

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.FormatSize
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
import example.nucleus.data.repository.LyricsAnimationStyle
import example.nucleus.data.repository.SongVideoQuality
import example.nucleus.data.repository.SongVideoWindowMode
import kotlin.math.roundToInt
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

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
    val songVideoEnabled by viewModel.songVideoEnabled.collectAsState()
    val songVideoWindowMode by viewModel.songVideoWindowMode.collectAsState()
    val songVideoQuality by viewModel.songVideoQuality.collectAsState()

    val lyricsTextSize by viewModel.lyricsTextSize.collectAsState()
    val lyricsLineSpacing by viewModel.lyricsLineSpacing.collectAsState()
    val lyricsAnimationStyle by viewModel.lyricsAnimationStyle.collectAsState()
    val lyricsRomanize by viewModel.lyricsRomanize.collectAsState()
    val lyricsOffsetMs by viewModel.lyricsOffsetMs.collectAsState()
    val queuePersistenceEnabled by viewModel.queuePersistenceEnabled.collectAsState()

    var showAnimationDropdown by remember { mutableStateOf(false) }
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
            shapes = ListItemDefaults.segmentedShapes(index = 0, count = 1),
            colors = colors,
            state = canvasEnabled,
            onCheckedChange = { viewModel.setCanvasEnabled(it) },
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
        SingleChoiceRow(
            label = stringResource(Res.string.song_video_window_mode),
            icon = Icons.Rounded.Fullscreen,
            currentValue = stringResource(
                when (songVideoWindowMode) {
                    SongVideoWindowMode.FULLSCREEN -> Res.string.song_video_window_mode_fullscreen
                    SongVideoWindowMode.MAXIMIZED -> Res.string.song_video_window_mode_maximized
                },
            ),
            segmentedShape = ListItemDefaults.segmentedShapes(index = 1, count = 3),
            options = listOf(
                SongVideoWindowMode.FULLSCREEN to stringResource(Res.string.song_video_window_mode_fullscreen),
                SongVideoWindowMode.MAXIMIZED to stringResource(Res.string.song_video_window_mode_maximized),
            ),
            isSelected = { it == songVideoWindowMode },
            onSelect = { viewModel.setSongVideoWindowMode(it) },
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
        SingleChoiceRow(
            label = stringResource(Res.string.now_playing_auto_hide_delay),
            icon = Icons.Rounded.Timer,
            currentValue = autoHideDelaySeconds.toString() + " s",
            segmentedShape = ListItemDefaults.segmentedShapes(index = 1, count = 2),
            options = listOf(1, 2, 3, 5).map { it to (it.toString() + " s") },
            isSelected = { it == autoHideDelaySeconds },
            onSelect = { viewModel.setNowPlayingAutoHideDelaySeconds(it) },
            enabled = autoHideEnabled,
        )
    }
    SettingsGroup(
        title = {
            Text(
                stringResource(Res.string.lyrics_preview_title),
                style = MaterialTheme.typography.titleMediumEmphasized,
            )
        },
        colors = colors,
    ) {
        LyricsPreview(
            textScale = lyricsTextSize,
            lineSpacing = lyricsLineSpacing,
        )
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
        DropdownSelector(
            label = stringResource(Res.string.lyrics_animation_style),
            icon = Icons.Rounded.AutoAwesome,
            currentValue = lyricsAnimationStyle.displayName(),
            expanded = showAnimationDropdown,
            onExpandedChange = { showAnimationDropdown = it },
            segmentedShape = ListItemDefaults.segmentedShapes(index = 0, count = 5),
            options = LyricsAnimationStyle.entries.map { it to it.displayName() },
            isSelected = { it == lyricsAnimationStyle },
            onSelect = { viewModel.setLyricsAnimationStyle(it); showAnimationDropdown = false },
        )
        // El tamano y el interlineado son multiplicadores (ver Sonora): el
        // tamano real sale de la ventana, un sp fijo se descuadraba.
        SingleChoiceRow(
            label = stringResource(Res.string.lyrics_text_size),
            icon = Icons.Rounded.FormatSize,
            currentValue = formatLyricsScale(lyricsTextSize),
            segmentedShape = ListItemDefaults.segmentedShapes(index = 1, count = 5),
            options = LYRICS_SCALE_OPTIONS.map { it to formatLyricsScale(it) },
            isSelected = { it == lyricsTextSize },
            onSelect = { viewModel.setLyricsTextSize(it) },
        )
        SingleChoiceRow(
            label = stringResource(Res.string.lyrics_line_spacing),
            icon = Icons.Rounded.TextFields,
            currentValue = formatLyricsScale(lyricsLineSpacing),
            segmentedShape = ListItemDefaults.segmentedShapes(index = 2, count = 5),
            options = LYRICS_SPACING_OPTIONS.map { it to formatLyricsScale(it) },
            isSelected = { it == lyricsLineSpacing },
            onSelect = { viewModel.setLyricsLineSpacing(it) },
        )
        SettingsSwitch(
            icon = { Icon(Icons.Rounded.Translate, null) },
            title = { Text(stringResource(Res.string.lyrics_romanize)) },
            subtitle = { Text(stringResource(Res.string.lyrics_romanize_subtitle)) },
            shapes = ListItemDefaults.segmentedShapes(index = 3, count = 5),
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
            segmentedShape = ListItemDefaults.segmentedShapes(index = 4, count = 5),
            options = offsetOptions.map { it to stringResource(Res.string.lyrics_offset_value, it) },
            isSelected = { it == lyricsOffsetMs },
            onSelect = { viewModel.setLyricsOffsetMs(it) },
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

@Composable
private fun LyricsPreview(
    textScale: Float,
    lineSpacing: Float,
) {
    val scheme = MaterialTheme.colorScheme
    val fontSize = (22f * textScale.coerceIn(0.6f, 2f)).sp
    val lineHeight = (fontSize.value * lineSpacing.coerceIn(1f, 2f)).sp
    val lines = listOf(
        stringResource(Res.string.lyrics_preview_line_1),
        stringResource(Res.string.lyrics_preview_line_2),
        stringResource(Res.string.lyrics_preview_line_3),
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.extraLarge)
            .background(scheme.surfaceContainerHigh)
            .padding(20.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            lines.forEachIndexed { index, line ->
                val active = index == 1
                Text(
                    text = line,
                    fontSize = fontSize,
                    lineHeight = lineHeight,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (active) {
                        scheme.onSurface
                    } else {
                        scheme.onSurfaceVariant.copy(alpha = 0.55f)
                    },
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
