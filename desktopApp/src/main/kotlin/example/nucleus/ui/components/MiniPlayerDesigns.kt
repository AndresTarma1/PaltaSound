@file:OptIn(ExperimentalSharedTransitionApi::class)

package example.nucleus.ui.components
import example.nucleus.ui.themes.AppShapes

import example.nucleus.ui.components.common.PButtonIcon
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.text.style.TextAlign
import example.nucleus.ui.components.player.PlayerVolumeControl
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.Mic

import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import example.nucleus.data.repository.SeekBarStyle
import example.nucleus.models.MediaMetadata
import example.nucleus.navigation.ScreenConfig
import example.nucleus.player.PlaybackState
import example.nucleus.ui.components.images.MusicPlayerImage
import example.nucleus.ui.components.images.PlaceholderType
import example.nucleus.ui.components.player.LiveBadge
import example.nucleus.ui.components.player.LivePulseLine
import example.nucleus.ui.components.player.heroCoverElement
import example.nucleus.viewmodels.PlayerUiState
import example.nucleus.viewmodels.PlayerViewModel
import org.jetbrains.compose.resources.stringResource
import example.nucleus.generated.resources.Res
import example.nucleus.generated.resources.mp_error
import example.nucleus.generated.resources.mp_expand
import example.nucleus.generated.resources.mp_queue
import example.nucleus.generated.resources.tab_lyrics
import example.nucleus.generated.resources.mp_next
import example.nucleus.generated.resources.mp_previous
import example.nucleus.generated.resources.mp_repeat
import example.nucleus.generated.resources.mp_shuffle
import example.nucleus.generated.resources.tray_pause
import example.nucleus.generated.resources.tray_play

/** Contenido del estilo Flotante + Compacto: barra con portada, título, transporte, seek y acciones. */
@Composable
internal fun MiniPlayerFloatingCompactLive(
    song: MediaMetadata,
    state: PlayerUiState,
    isError: Boolean,
    onNowPlaying: () -> Unit,
    onToggleQueue: () -> Unit,
    onToggleLyrics: () -> Unit,
    isLyricsVisible: Boolean,
    playerViewModel: PlayerViewModel,
    onNavigate: ((ScreenConfig) -> Unit)? = null,
    modifier: Modifier = Modifier,
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
) {
    val progress by playerViewModel.progressState.collectAsState()
    val seekBarStyle by playerViewModel.seekBarStyle.collectAsState(SeekBarStyle.WAVY)
    val fraction = if (progress.durationMs > 0) {
        (progress.positionMs.toFloat() / progress.durationMs).coerceIn(0f, 1f)
    } else 0f
    val bufferedFraction = if (progress.durationMs > 0) {
        (progress.bufferedUntilMs.toFloat() / progress.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f
    MiniPlayerFloatingCompactContent(
        song = song,
        isPlaying = state.playbackState == PlaybackState.PLAYING,
        isLoading = state.playbackState == PlaybackState.LOADING,
        isError = isError,
        errorText = state.error ?: stringResource(Res.string.mp_error),
        progress = fraction,
        durationMs = progress.durationMs,
        bufferedFraction = bufferedFraction,
        seekBarStyle = seekBarStyle,
        liked = song.liked,
        isShuffled = state.isShuffled,
        repeatMode = state.repeatMode,
        onTogglePlay = { playerViewModel.togglePlayPause() },
        onPrevious = { playerViewModel.previous() },
        onNext = { playerViewModel.next() },
        onToggleShuffle = { playerViewModel.toggleShuffle() },
        onToggleRepeat = { playerViewModel.toggleRepeat() },
        onToggleLike = { playerViewModel.toggleLike() },
        onToggleQueue = onToggleQueue,
        onToggleLyrics = onToggleLyrics,
        isLyricsVisible = isLyricsVisible,
        onExpand = onNowPlaying,
        onSeek = { frac -> if (progress.durationMs > 0) playerViewModel.seekTo((frac * progress.durationMs).toLong()) },
        onNavigate = onNavigate,
        modifier = modifier,
        sharedTransitionScope = sharedTransitionScope,
        animatedVisibilityScope = animatedVisibilityScope,
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun MiniPlayerFloatingCompactContent(
    song: MediaMetadata,
    isPlaying: Boolean,
    isLoading: Boolean,
    isError: Boolean,
    errorText: String?,
    progress: Float,
    durationMs: Long = 0L,
    bufferedFraction: Float = 0f,
    seekBarStyle: SeekBarStyle = SeekBarStyle.WAVY,
    liked: Boolean,
    isShuffled: Boolean,
    repeatMode: example.nucleus.viewmodels.RepeatMode,
    onTogglePlay: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onToggleShuffle: () -> Unit,
    onToggleRepeat: () -> Unit,
    onToggleLike: () -> Unit,
    onToggleQueue: () -> Unit,
    onToggleLyrics: () -> Unit,
    isLyricsVisible: Boolean,
    onExpand: () -> Unit,
    onSeek: ((Float) -> Unit)? = null,
    onNavigate: ((ScreenConfig) -> Unit)? = null,
    modifier: Modifier = Modifier,
    interactive: Boolean = true,
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
) {
    var dragging by remember { mutableStateOf(false) }
    var localProgress by remember { mutableStateOf(progress) }
    LaunchedEffect(progress) { if (!dragging) localProgress = progress }
    val scheme = MaterialTheme.colorScheme
    val expandModifier = if (interactive) Modifier.clickable(onClick = onExpand, role = Role.Button).pointerHoverIcon(PointerIcon.Hand) else Modifier
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val compact = maxWidth < 680.dp
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Zona izquierda (mismo peso que la derecha para que el centro quede centrado).
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MusicPlayerImage(
                    url = song.thumbnailUrl,
                    contentDescription = song.title,
                    modifier = Modifier.size(40.dp).clip(AppShapes.small).then(expandModifier).heroCoverElement(
                        songId = song.id,
                        sharedTransitionScope = sharedTransitionScope,
                        animatedVisibilityScope = animatedVisibilityScope,
                    ),
                    shape = AppShapes.small,
                    contentScale = ContentScale.Crop,
                    placeholderType = PlaceholderType.SONG,
                    iconSize = 18.dp,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (song.isLive) LiveBadge(compact = true)
                        Text(miniPlayerTitleText(song, onNavigate), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                        PButtonIcon(
                            onClick = onToggleLike,
                            imageVector = if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = null,
                            contentTint = if (liked) scheme.primary else scheme.onSurfaceVariant,
                            size = 24.dp,
                            iconSize = 14.dp,
                        )
                    }
                    Text(
                        miniPlayerSubtitleText(
                            song = song,
                            isError = isError,
                            errorText = errorText,
                            onNavigate = onNavigate,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isError) scheme.error else scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // Centro real: ancho fijo para que transporte y seek no se desplacen.
            Column(
                modifier = Modifier.width(if (compact) 300.dp else 380.dp).padding(horizontal = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    PButtonIcon(onClick = onToggleShuffle, imageVector = Icons.Rounded.Shuffle, contentDescription = stringResource(Res.string.mp_shuffle), contentTint = if (isShuffled) scheme.primary else scheme.onSurfaceVariant, size = 36.dp, iconSize = 16.dp)
                    PButtonIcon(onClick = onPrevious, imageVector = Icons.Rounded.SkipPrevious, contentDescription = stringResource(Res.string.mp_previous), contentTint = scheme.onSurface, size = 40.dp, iconSize = 20.dp)

                    if(isLoading){
                        LoadingIndicator(Modifier.size(24.dp))
                    }else{
                        PButtonIcon(onClick = onTogglePlay, imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, contentDescription = stringResource(if (isPlaying) Res.string.tray_pause else Res.string.tray_play), contentTint = scheme.onPrimary, containerColor = scheme.primary, fallbackContainer = scheme.primary, size = 44.dp, iconSize = 22.dp)
                    }
                    PButtonIcon(onClick = onNext, imageVector = Icons.Rounded.SkipNext, contentDescription = stringResource(Res.string.mp_next), contentTint = scheme.onSurface, size = 40.dp, iconSize = 20.dp)
                    PButtonIcon(onClick = onToggleRepeat, imageVector = if (repeatMode == example.nucleus.viewmodels.RepeatMode.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat, contentDescription = stringResource(Res.string.mp_repeat), contentTint = if (repeatMode != example.nucleus.viewmodels.RepeatMode.OFF) scheme.primary else scheme.onSurfaceVariant, size = 36.dp, iconSize = 16.dp)
                }
                if (song.isLive) {
                    LivePulseLine(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).height(3.dp))
                } else if (onSeek != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = formatClock((progress * durationMs).toLong()),
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                            modifier = Modifier.widthIn(min = 30.dp),
                        )
                        PlayerSeekBar(
                            style = seekBarStyle,
                            value = localProgress,
                            onValueChange = { dragging = true; localProgress = it },
                            onValueChangeFinished = { dragging = false; onSeek(localProgress) },
                            modifier = Modifier.weight(1f),
                            activeColor = scheme.primary,
                            inactiveColor = scheme.onSurface.copy(alpha = 0.16f),
                            bufferedFraction = bufferedFraction,
                            durationMs = durationMs,
                        )
                        Text(
                            text = formatClock(durationMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                            textAlign = TextAlign.End,
                            modifier = Modifier.widthIn(min = 30.dp),
                        )
                    }
                }
            }

            // Zona derecha, mismo peso que la izquierda.
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp, Alignment.End),
            ) {
                if (!compact) {
                    PButtonIcon(onClick = onToggleLyrics, imageVector = Icons.Rounded.Mic, contentDescription = stringResource(Res.string.tab_lyrics), contentTint = if (isLyricsVisible) scheme.primary else scheme.onSurfaceVariant, size = 32.dp, iconSize = 18.dp)
                    PButtonIcon(onClick = onToggleQueue, imageVector = Icons.AutoMirrored.Filled.QueueMusic, contentDescription = stringResource(Res.string.mp_queue), contentTint = scheme.onSurfaceVariant, size = 32.dp, iconSize = 18.dp)
                    PlayerVolumeControl(modifier = Modifier.size(32.dp))
                    PButtonIcon(onClick = onExpand, imageVector = Icons.Rounded.ExpandLess, contentDescription = stringResource(Res.string.mp_expand), contentTint = scheme.onSurfaceVariant, size = 32.dp, iconSize = 18.dp)
                }
            }
        }
    }
}
