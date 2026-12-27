@file:OptIn(
    androidx.compose.animation.ExperimentalSharedTransitionApi::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
)

package example.nucleus.ui.components

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.offset
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import example.nucleus.data.repository.MiniPlayerDesign
import example.nucleus.data.repository.SeekBarStyle
import example.nucleus.generated.resources.Res
import example.nucleus.generated.resources.mp_error
import example.nucleus.generated.resources.mp_expand
import example.nucleus.generated.resources.mp_queue
import example.nucleus.generated.resources.tab_lyrics
import example.nucleus.generated.resources.mp_repeat
import example.nucleus.generated.resources.mp_shuffle
import example.nucleus.generated.resources.mp_previous
import example.nucleus.generated.resources.mp_next
import example.nucleus.generated.resources.tray_pause
import example.nucleus.generated.resources.tray_play
import example.nucleus.models.MediaMetadata
import example.nucleus.navigation.ScreenConfig
import example.nucleus.ui.components.common.PButtonGlass
import example.nucleus.ui.components.common.PButtonIcon
import example.nucleus.ui.components.images.MusicPlayerImage
import example.nucleus.ui.components.images.PlaceholderType
import example.nucleus.ui.components.player.LikeToggle
import example.nucleus.ui.components.player.LiveBadge
import example.nucleus.ui.components.player.LivePulseLine
import example.nucleus.ui.components.player.PlayerIconToggle
import example.nucleus.ui.components.player.PlayerVolumeControl
import example.nucleus.ui.components.player.heroCoverElement
import example.nucleus.ui.themes.AppShapes
import example.nucleus.ui.themes.songTitle
import example.nucleus.viewmodels.PlayerUiState
import example.nucleus.viewmodels.PlayerViewModel
import example.nucleus.viewmodels.RepeatMode
import example.nucleus.viewmodels.SongVideoViewModel
import example.nucleus.player.PlaybackState
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

/** Distinct internal layouts for bar, floating and docked hosts; floating + compact keeps its own layout. */
@Composable
internal fun MiniPlayerAlternativeRow(
    design: MiniPlayerDesign,
    song: MediaMetadata,
    state: PlayerUiState,
    isError: Boolean,
    isOnNowPlaying: Boolean,
    isQueueVisible: Boolean,
    isLyricsVisible: Boolean,
    onNowPlaying: () -> Unit,
    onToggleQueue: () -> Unit,
    onToggleLyrics: () -> Unit,
    onNavigate: ((ScreenConfig) -> Unit)?,
    playerViewModel: PlayerViewModel,
    sharedTransitionScope: SharedTransitionScope?,
    sharedVisibilityScope: AnimatedVisibilityScope?,
    liquidGlass: Boolean,
    hazeState: HazeState?,
) {
    Row(
        modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (design == MiniPlayerDesign.CENTERED) {
            AlternativeArtwork(song, onNowPlaying, sharedTransitionScope, sharedVisibilityScope)
        }
        // The artwork precedes transport only in the centered design.
        MiniPlayerPlainTransport(state, song, playerViewModel, liquidGlass, hazeState)
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (design == MiniPlayerDesign.MINIMAL) {
                AlternativeArtwork(song, onNowPlaying, sharedTransitionScope, sharedVisibilityScope)
            }
            Column(
                modifier = Modifier.weight(1f).widthIn(max = 460.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = if (design == MiniPlayerDesign.CENTERED) Arrangement.Center else Arrangement.Start,
                ) {
                    Column(
                        modifier = Modifier.weight(1f, fill = false),
                        horizontalAlignment = if (design == MiniPlayerDesign.CENTERED) Alignment.CenterHorizontally else Alignment.Start,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (song.isLive) LiveBadge(compact = true)
                            Text(
                                miniPlayerTitleText(song, onNavigate),
                                style = if (design == MiniPlayerDesign.MINIMAL) MaterialTheme.typography.titleMediumEmphasized
                                else MaterialTheme.typography.songTitle,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            miniPlayerSubtitleText(
                                song = song,
                                isError = isError,
                                errorText = state.error ?: stringResource(Res.string.mp_error),
                                onNavigate = onNavigate,
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    LikeToggle(
                        liked = song.liked,
                        onToggle = playerViewModel::toggleLike,
                        modifier = Modifier,
                        liquidGlass = liquidGlass,
                        hazeState = hazeState,
                    )
                }
                MiniPlayerSlimProgress(song, playerViewModel)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            PlayerIconToggle(
                hazeState = hazeState,
                glass = if (liquidGlass) PButtonGlass.On else PButtonGlass.Off,
                selected = isLyricsVisible,
                onClick = onToggleLyrics,
                imageVector = Icons.Rounded.Mic,
                contentDescription = stringResource(Res.string.tab_lyrics),
                size = 36.dp,
                iconSize = 20.dp,
            )
            PlayerIconToggle(
                hazeState = hazeState,
                glass = if (liquidGlass) PButtonGlass.On else PButtonGlass.Off,
                selected = isQueueVisible,
                onClick = onToggleQueue,
                imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                contentDescription = stringResource(Res.string.mp_queue),
                size = 36.dp,
                iconSize = 20.dp,
            )
            PlayerVolumeControl(playerViewModel = playerViewModel, liquidGlass = liquidGlass, hazeState = hazeState)
            PlayerIconToggle(
                hazeState = hazeState,
                glass = if (liquidGlass) PButtonGlass.On else PButtonGlass.Off,
                selected = isOnNowPlaying,
                onClick = onNowPlaying,
                imageVector = Icons.Rounded.Fullscreen,
                contentDescription = stringResource(Res.string.mp_expand),
                size = 36.dp,
                iconSize = 20.dp,
            )
        }
    }
}

@Composable
private fun MiniPlayerPlainTransport(
    state: PlayerUiState,
    song: MediaMetadata,
    playerViewModel: PlayerViewModel,
    liquidGlass: Boolean,
    hazeState: HazeState?,
) {
    val videoViewModel: SongVideoViewModel = koinInject()
    val embedded by remember(videoViewModel) { videoViewModel.embedded }.collectAsState(false)
    val videoState by remember(videoViewModel) {
        videoViewModel.state.map { Triple(it.songId, it.isPlaying, it.loading || it.isBuffering) }
            .distinctUntilChanged()
    }.collectAsState(Triple(null, false, false))
    val videoActive = embedded && videoState.first == song.id
    val isPlaying = if (videoActive) videoState.second else state.playbackState == PlaybackState.PLAYING
    val loading = if (videoActive) videoState.third else state.playbackState == PlaybackState.LOADING ||
        state.playbackState == PlaybackState.BUFFERING
    val glass = if (liquidGlass) PButtonGlass.On else PButtonGlass.Off
    val color = MaterialTheme.colorScheme.onSurface
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        PlayerIconToggle(
            hazeState = hazeState, glass = glass, selected = state.isShuffled,
            onClick = playerViewModel::toggleShuffle, imageVector = Icons.Rounded.Shuffle,
            contentDescription = stringResource(Res.string.mp_shuffle), size = 36.dp, iconSize = 20.dp,
        )
        PButtonIcon(onClick = { if (videoActive) videoViewModel.skipPrevious() else playerViewModel.previous() },
            glass = glass, hazeState = hazeState, modifier = Modifier.size(40.dp)) {
            Icon(Icons.Rounded.SkipPrevious, contentDescription = stringResource(Res.string.mp_previous),
                tint = color, modifier = Modifier.size(22.dp))
        }
        PButtonIcon(
            onClick = { if (videoActive) videoViewModel.togglePlayPause() else playerViewModel.togglePlayPause() },
            enabled = !loading, glass = glass, hazeState = hazeState, modifier = Modifier.size(40.dp),
        ) {
            if (loading) LoadingIndicator(Modifier.size(22.dp))
            else Icon(if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = stringResource(if (isPlaying) Res.string.tray_pause else Res.string.tray_play),
                tint = color, modifier = Modifier.size(24.dp))
        }
        PButtonIcon(onClick = { if (videoActive) videoViewModel.skipNext() else playerViewModel.next() },
            glass = glass, hazeState = hazeState, modifier = Modifier.size(40.dp)) {
            Icon(Icons.Rounded.SkipNext, contentDescription = stringResource(Res.string.mp_next),
                tint = color, modifier = Modifier.size(22.dp))
        }
        PlayerIconToggle(
            hazeState = hazeState, glass = glass, selected = state.repeatMode != RepeatMode.OFF,
            onClick = playerViewModel::toggleRepeat,
            imageVector = if (state.repeatMode == RepeatMode.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
            contentDescription = stringResource(Res.string.mp_repeat), size = 36.dp, iconSize = 20.dp,
        )
    }
}

@Composable
private fun AlternativeArtwork(
    song: MediaMetadata,
    onNowPlaying: () -> Unit,
    sharedTransitionScope: SharedTransitionScope?,
    sharedVisibilityScope: AnimatedVisibilityScope?,
) {
    MusicPlayerImage(
        url = song.thumbnailUrl,
        contentDescription = song.title,
        modifier = Modifier
            .heroCoverElement(song.id, sharedTransitionScope, sharedVisibilityScope, debugTag = "mini-alt")
            .size(44.dp)
            .clip(AppShapes.small)
            .clickable(role = Role.Button, onClick = onNowPlaying)
            .pointerHoverIcon(PointerIcon.Hand),
        shape = AppShapes.small,
        contentScale = ContentScale.Crop,
        placeholderType = PlaceholderType.SONG,
    )
}

/** Compact seek, without duplicate time labels, but with the same video-aware seeking as the main controls. */
@Composable
private fun MiniPlayerSlimProgress(song: MediaMetadata, playerViewModel: PlayerViewModel) {
    val progress by playerViewModel.progressState.collectAsState()
    val seekBarStyle by playerViewModel.seekBarStyle.collectAsState(SeekBarStyle.WAVY)
    val videoViewModel: SongVideoViewModel = koinInject()
    val embedded by remember(videoViewModel) { videoViewModel.embedded }.collectAsState(false)
    val videoProgress by remember(videoViewModel) {
        videoViewModel.state.map { Triple(it.songId, it.positionMs, it.durationMs) }.distinctUntilChanged()
    }.collectAsState(Triple(null, 0L, 0L))
    val isVideo = embedded && videoProgress.first == song.id
    val duration = if (isVideo) videoProgress.third else progress.durationMs
    val position = if (isVideo) videoProgress.second else progress.positionMs
    var dragging by remember(song.id) { mutableStateOf(false) }
    var localValue by remember(song.id) { mutableFloatStateOf(0f) }
    LaunchedEffect(position, duration) {
        if (!dragging) localValue = if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
    }
    if (song.isLive && !isVideo) {
        LivePulseLine(modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
    } else {
        PlayerSeekBar(
            style = seekBarStyle,
            value = localValue,
            onValueChange = { localValue = it; dragging = true },
            onValueChangeFinished = {
                if (duration > 0) {
                    val target = (localValue * duration).toLong()
                    if (isVideo) videoViewModel.seekTo(target) else playerViewModel.seekTo(target)
                }
                dragging = false
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = duration > 0,
            bufferedFraction = if (!isVideo && duration > 0)
                (progress.bufferedUntilMs.toFloat() / duration).coerceIn(0f, 1f) else 0f,
            durationMs = duration,
        )
    }
}
