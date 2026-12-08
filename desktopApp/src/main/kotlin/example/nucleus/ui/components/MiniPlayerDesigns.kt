@file:OptIn(ExperimentalSharedTransitionApi::class)

package example.nucleus.ui.components

import example.nucleus.ui.components.common.PButtonIcon
import example.nucleus.ui.components.PlayerSeekBar
import example.nucleus.ui.components.player.PlayerVolumeControl
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.heightIn
import example.nucleus.ui.components.common.PButtonIconFilled

import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import example.nucleus.data.repository.SeekBarStyle
import example.nucleus.models.MediaMetadata
import example.nucleus.player.PlaybackState
import example.nucleus.ui.components.images.MusicPlayerImage
import example.nucleus.ui.components.images.PlaceholderType
import example.nucleus.ui.components.player.LikeToggle
import example.nucleus.ui.components.player.PlayerTransportRow
import example.nucleus.ui.components.player.heroCoverElement
import example.nucleus.ui.themes.songTitle
import example.nucleus.utils.LocalAnimationsEnabled
import example.nucleus.utils.LocalPlayerViewModel
import example.nucleus.viewmodels.PlayerUiState
import example.nucleus.viewmodels.PlayerViewModel
import org.jetbrains.compose.resources.stringResource
import example.nucleus.generated.resources.Res
import example.nucleus.generated.resources.mp_error
import example.nucleus.generated.resources.mp_expand
import example.nucleus.generated.resources.mp_next
import example.nucleus.generated.resources.mp_previous
import example.nucleus.generated.resources.mp_queue

/**
 * Diseño COMPACTO del mini reproductor: una sola fila fina con portada,
 * título, controles esenciales y línea de progreso inferior.
 *
 * Versión pura (sin ViewModel) para poder previsualizarla en Ajustes con
 * datos de ejemplo.
 */
@Composable
internal fun MiniPlayerCompactContent(
    song: MediaMetadata,
    isPlaying: Boolean,
    isLoading: Boolean,
    isError: Boolean,
    errorText: String?,
    progress: Float,
    liked: Boolean,
    onTogglePlay: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onToggleLike: () -> Unit,
    onToggleQueue: () -> Unit,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier,
    interactive: Boolean = true,
    onSeek: ((Float) -> Unit)? = null,
    seekBarStyle: SeekBarStyle = SeekBarStyle.MINIMAL,
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
) {
    val expandModifier = if (interactive) {
        Modifier
            .clickable(onClick = onExpand, role = Role.Button)
            .pointerHoverIcon(PointerIcon.Hand)
    } else {
        Modifier
    }
    var seekPreview by remember { mutableStateOf<Float?>(null) }
    val displayProgress = (seekPreview ?: progress).coerceIn(0f, 1f)
    val seekEnabled = interactive && onSeek != null
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val showPrev = maxWidth > 360.dp
        val showLike = maxWidth > 420.dp
        Column(Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .then(expandModifier)
                        .heroCoverElement(
                            songId = song.id,
                            sharedTransitionScope = sharedTransitionScope,
                            animatedVisibilityScope = animatedVisibilityScope,
                            debugTag = "compact",
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    MusicPlayerImage(
                        url = song.thumbnailUrl,
                        contentDescription = song.title,
                        modifier = Modifier.fillMaxSize(),
                        shape = RoundedCornerShape(12.dp),
                        contentScale = ContentScale.Crop,
                        placeholderType = PlaceholderType.SONG,
                        iconSize = 20.dp,
                        coilSizeOverride = 96,
                    )
                }

                Spacer(Modifier.width(12.dp))

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .then(expandModifier),
                    verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
                ) {
                    Text(
                        text = song.title,
                        style = MaterialTheme.typography.songTitle,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (isError) {
                            errorText ?: ""
                        } else {
                            song.artists.joinToString(", ") { it.name }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isError) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                if (showLike) {
                    if (interactive) {
                        LikeToggle(liked = liked, onToggle = onToggleLike)
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.FavoriteBorder,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Spacer(Modifier.width(2.dp))
                }
                if (showPrev) {
                    CompactIconButton(
                        onClick = onPrevious,
                        imageVector = Icons.Rounded.SkipPrevious,
                        contentDescription = stringResource(Res.string.mp_previous),
                        enabled = interactive,
                    )
                }
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(40.dp).padding(8.dp),
                        strokeWidth = 3.dp,
                    )
                } else {
                    PButtonIconFilled(
                        onClick = { if (interactive) onTogglePlay() },
                        modifier = Modifier
                            .size(44.dp)
                            .then(if (interactive) Modifier.pointerHoverIcon(PointerIcon.Hand) else Modifier),
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
                CompactIconButton(
                    onClick = onNext,
                    imageVector = Icons.Rounded.SkipNext,
                    contentDescription = stringResource(Res.string.mp_next),
                    enabled = interactive,
                )
                CompactIconButton(
                    onClick = onToggleQueue,
                    imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                    contentDescription = stringResource(Res.string.mp_queue),
                    enabled = interactive,
                )
            }
            // Misma barra que el expresivo: sigue el estilo elegido en Ajustes.
            // En vista previa (no interactiva) se pinta estática con ese estilo.
            PlayerSeekBar(
                style = seekBarStyle,
                value = displayProgress,
                onValueChange = { if (seekEnabled) seekPreview = it },
                onValueChangeFinished = {
                    if (seekEnabled) {
                        seekPreview?.let { onSeek?.invoke(it) }
                        seekPreview = null
                    }
                },
                enabled = seekEnabled,
                isPlaying = isPlaying,
            )
        }
    }
}

@Composable
private fun CompactIconButton(
    onClick: () -> Unit,
    imageVector: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    PButtonIcon(
        onClick = { if (enabled) onClick() },
        enabled = enabled,
        modifier = modifier
            .size(36.dp)
            .then(if (enabled) Modifier.pointerHoverIcon(PointerIcon.Hand) else Modifier),
    ) {
        Icon(
            imageVector = imageVector,
            contentDescription = contentDescription,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
    }
}

/**
 * Diseño VINILO del mini reproductor: disco circular que gira al reproducir,
 * título + progreso lineal y transporte centrado.
 *
 * Versión pura (sin ViewModel) para poder previsualizarla en Ajustes con
 * datos de ejemplo.
 */
@Composable
internal fun MiniPlayerVinylContent(
    song: MediaMetadata,
    isPlaying: Boolean,
    isLoading: Boolean,
    isError: Boolean,
    errorText: String?,
    progress: Float,
    liked: Boolean,
    onTogglePlay: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onToggleLike: () -> Unit,
    onToggleQueue: () -> Unit,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier,
    interactive: Boolean = true,
    onSeek: ((Float) -> Unit)? = null,
    seekBarStyle: SeekBarStyle = SeekBarStyle.MINIMAL,
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
) {
    val animationsEnabled = LocalAnimationsEnabled.current
    // La transición infinita solo existe mientras suena: en pausa se dispone y
    // la escena queda idle (sin frames de GPU). Antes vivía siempre aunque el
    // ángulo se forzase a 0, manteniendo el render en marcha.
    val angle: Float = if (isPlaying && animationsEnabled) {
        val spin = rememberInfiniteTransition(label = "vinyl")
        spin.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable<Float>(
                animation = tween(durationMillis = 9000, easing = LinearEasing),
            ),
            label = "vinylAngle",
        ).value
    } else {
        0f
    }
    val expandModifier = if (interactive) {
        Modifier
            .clickable(onClick = onExpand, role = Role.Button)
            .pointerHoverIcon(PointerIcon.Hand)
    } else {
        Modifier
    }
    var seekPreview by remember { mutableStateOf<Float?>(null) }
    val displayProgress = (seekPreview ?: progress).coerceIn(0f, 1f)
    val seekEnabled = interactive && onSeek != null
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val showPrev = maxWidth > 360.dp
        val showLike = maxWidth > 460.dp
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Disco de vinilo: base negra que rota, carátula pequeña como
            // etiqueta y agujero central fijo. La carátula va a 96px: a
            // este tamaño el full-res solo añade ruido y memoria.
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .then(expandModifier),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            rotationZ = angle
                        }
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.87f)),
                    contentAlignment = Alignment.Center,
                ) {
                    // Etiqueta central: la carátula hace de label del vinilo.
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .heroCoverElement(
                                songId = song.id,
                                sharedTransitionScope = sharedTransitionScope,
                                animatedVisibilityScope = animatedVisibilityScope,
                                debugTag = "vinyl",
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        MusicPlayerImage(
                            url = song.thumbnailUrl,
                            contentDescription = song.title,
                            modifier = Modifier.fillMaxSize(),
                            shape = CircleShape,
                            contentScale = ContentScale.Crop,
                            placeholderType = PlaceholderType.SONG,
                            iconSize = 20.dp,
                            coilSizeOverride = 96,
                        )
                    }
                }
                // Agujero del eje: fijo, no rota con el disco.
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surface),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(4.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                    )
                }
            }

            Spacer(Modifier.width(14.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
            ) {
                Text(
                    text = song.title,
                    style = MaterialTheme.typography.songTitle,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.then(expandModifier),
                )
                Text(
                    text = if (isError) {
                        errorText ?: ""
                    } else {
                        song.artists.joinToString(", ") { it.name }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isError) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.then(expandModifier),
                )
                // Misma barra que el expresivo: sigue el estilo elegido en Ajustes.
                // En vista previa (no interactiva) se pinta estática con ese estilo.
                PlayerSeekBar(
                    style = seekBarStyle,
                    value = displayProgress,
                    onValueChange = { if (seekEnabled) seekPreview = it },
                    onValueChangeFinished = {
                        if (seekEnabled) {
                            seekPreview?.let { onSeek?.invoke(it) }
                            seekPreview = null
                        }
                    },
                    enabled = seekEnabled,
                    isPlaying = isPlaying,
                )
            }

            Spacer(Modifier.width(8.dp))

            if (showLike) {
                if (interactive) {
                    LikeToggle(liked = liked, onToggle = onToggleLike)
                } else {
                    Icon(
                        imageVector = Icons.Outlined.FavoriteBorder,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            if (showPrev) {
                CompactIconButton(
                    onClick = onPrevious,
                    imageVector = Icons.Rounded.SkipPrevious,
                    contentDescription = stringResource(Res.string.mp_previous),
                    enabled = interactive,
                )
            }
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(44.dp).padding(10.dp),
                    strokeWidth = 3.dp,
                )
            } else {
                PButtonIconFilled(
                    onClick = { if (interactive) onTogglePlay() },
                    modifier = Modifier
                        .size(44.dp)
                        .then(if (interactive) Modifier.pointerHoverIcon(PointerIcon.Hand) else Modifier),
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ),
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
            CompactIconButton(
                onClick = onNext,
                imageVector = Icons.Rounded.SkipNext,
                contentDescription = stringResource(Res.string.mp_next),
                enabled = interactive,
            )
            CompactIconButton(
                onClick = onToggleQueue,
                imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                contentDescription = stringResource(Res.string.mp_queue),
                enabled = interactive,
            )
        }
    }
}

/**
 * Envoltorios con estado real para usar dentro del MiniPlayer.
 */
@Composable
internal fun MiniPlayerCompactLive(
    song: MediaMetadata,
    state: PlayerUiState,
    isError: Boolean,
    onNowPlaying: () -> Unit,
    onToggleQueue: () -> Unit,
    playerViewModel: PlayerViewModel,
    modifier: Modifier = Modifier,
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
) {
    val progress by playerViewModel.progressState.collectAsState()
    val fraction = if (progress.durationMs > 0) {
        (progress.positionMs.toFloat() / progress.durationMs).coerceIn(0f, 1f)
    } else {
        0f
    }
    val seekBarStyle by playerViewModel.seekBarStyle.collectAsState(SeekBarStyle.WAVY)
    MiniPlayerCompactContent(
        song = song,
        isPlaying = state.playbackState == PlaybackState.PLAYING,
        isLoading = state.playbackState == PlaybackState.LOADING ||
            state.playbackState == PlaybackState.BUFFERING,
        isError = isError,
        errorText = state.error ?: stringResource(Res.string.mp_error),
        progress = fraction,
        liked = song.liked,
        onTogglePlay = { playerViewModel.togglePlayPause() },
        onPrevious = { playerViewModel.previous() },
        onNext = { playerViewModel.next() },
        onToggleLike = { playerViewModel.toggleLike() },
        onToggleQueue = onToggleQueue,
        onExpand = onNowPlaying,
        modifier = modifier,
        interactive = true,
        onSeek = { frac ->
            val duration = progress.durationMs
            if (duration > 0) playerViewModel.seekTo((frac * duration).toLong())
        },
        seekBarStyle = seekBarStyle,
        sharedTransitionScope = sharedTransitionScope,
        animatedVisibilityScope = animatedVisibilityScope,
    )
}

@Composable
internal fun MiniPlayerVinylLive(
    song: MediaMetadata,
    state: PlayerUiState,
    isError: Boolean,
    onNowPlaying: () -> Unit,
    onToggleQueue: () -> Unit,
    playerViewModel: PlayerViewModel,
    modifier: Modifier = Modifier,
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
) {
    val progress by playerViewModel.progressState.collectAsState()
    val fraction = if (progress.durationMs > 0) {
        (progress.positionMs.toFloat() / progress.durationMs).coerceIn(0f, 1f)
    } else {
        0f
    }
    val seekBarStyle by playerViewModel.seekBarStyle.collectAsState(SeekBarStyle.WAVY)
    MiniPlayerVinylContent(
        song = song,
        isPlaying = state.playbackState == PlaybackState.PLAYING,
        isLoading = state.playbackState == PlaybackState.LOADING ||
            state.playbackState == PlaybackState.BUFFERING,
        isError = isError,
        errorText = state.error ?: stringResource(Res.string.mp_error),
        progress = fraction,
        liked = song.liked,
        onTogglePlay = { playerViewModel.togglePlayPause() },
        onPrevious = { playerViewModel.previous() },
        onNext = { playerViewModel.next() },
        onToggleLike = { playerViewModel.toggleLike() },
        onToggleQueue = onToggleQueue,
        onExpand = onNowPlaying,
        modifier = modifier,
        interactive = true,
        onSeek = { frac ->
            val duration = progress.durationMs
            if (duration > 0) playerViewModel.seekTo((frac * duration).toLong())
        },
        seekBarStyle = seekBarStyle,
        sharedTransitionScope = sharedTransitionScope,
        animatedVisibilityScope = animatedVisibilityScope,
    )
}

/** Canción de ejemplo para las vistas previas de Ajustes. */
internal val MiniPlayerPreviewSong = MediaMetadata(
    id = "preview",
    title = "Canción de ejemplo",
    artists = listOf(MediaMetadata.Artist(id = null, name = "Artista de ejemplo")),
    duration = 187000,
    thumbnailUrl = null,
)

/** Contenido del estilo Flotante + Compacto: barra con portada, título, transporte, seek y acciones. */
@Composable
internal fun MiniPlayerFloatingCompactLive(
    song: MediaMetadata,
    state: PlayerUiState,
    isError: Boolean,
    onNowPlaying: () -> Unit,
    onToggleQueue: () -> Unit,
    playerViewModel: PlayerViewModel,
    modifier: Modifier = Modifier,
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
) {
    val progress by playerViewModel.progressState.collectAsState()
    val seekBarStyle by playerViewModel.seekBarStyle.collectAsState(SeekBarStyle.WAVY)
    val fraction = if (progress.durationMs > 0) {
        (progress.positionMs.toFloat() / progress.durationMs).coerceIn(0f, 1f)
    } else 0f
    MiniPlayerFloatingCompactContent(
        song = song,
        isPlaying = state.playbackState == PlaybackState.PLAYING,
        isError = isError,
        errorText = state.error ?: stringResource(Res.string.mp_error),
        progress = fraction,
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
        onExpand = onNowPlaying,
        onSeek = { frac -> if (progress.durationMs > 0) playerViewModel.seekTo((frac * progress.durationMs).toLong()) },
        modifier = modifier,
        sharedTransitionScope = sharedTransitionScope,
        animatedVisibilityScope = animatedVisibilityScope,
    )
}

@Composable
internal fun MiniPlayerFloatingCompactContent(
    song: MediaMetadata,
    isPlaying: Boolean,
    isError: Boolean,
    errorText: String?,
    progress: Float,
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
    onExpand: () -> Unit,
    onSeek: ((Float) -> Unit)? = null,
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
        val compact = maxWidth < 700.dp
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            MusicPlayerImage(
                url = song.thumbnailUrl,
                contentDescription = song.title,
                modifier = Modifier.size(48.dp).clip(RoundedCornerShape(10.dp)).then(expandModifier).heroCoverElement(
                    songId = song.id,
                    sharedTransitionScope = sharedTransitionScope,
                    animatedVisibilityScope = animatedVisibilityScope,
                ),
                shape = RoundedCornerShape(10.dp),
                contentScale = ContentScale.Crop,
                placeholderType = PlaceholderType.SONG,
                iconSize = 20.dp,
            )
            Column(modifier = Modifier.widthIn(min = 140.dp, max = 250.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(song.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    PButtonIcon(
                        onClick = onToggleLike,
                        imageVector = if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = null,
                        contentTint = if (liked) scheme.primary else scheme.onSurfaceVariant,
                        size = 26.dp,
                        iconSize = 15.dp,
                    )
                }
                Text(
                    if (isError) errorText ?: "" else song.artists.joinToString { it.name },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isError) scheme.error else scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Column(modifier = Modifier.weight(1f).padding(horizontal = if (compact) 2.dp else 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    PButtonIcon(onClick = onToggleShuffle, imageVector = Icons.Rounded.Shuffle, contentDescription = null, contentTint = if (isShuffled) scheme.primary else scheme.onSurfaceVariant, size = 32.dp, iconSize = 18.dp)
                    PButtonIcon(onClick = onPrevious, imageVector = Icons.Rounded.SkipPrevious, contentDescription = null, contentTint = scheme.onSurface, size = 34.dp, iconSize = 22.dp)
                    PButtonIcon(onClick = onTogglePlay, imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, contentDescription = null, contentTint = scheme.onSurface, size = 38.dp, iconSize = 24.dp)
                    PButtonIcon(onClick = onNext, imageVector = Icons.Rounded.SkipNext, contentDescription = null, contentTint = scheme.onSurface, size = 34.dp, iconSize = 22.dp)
                    PButtonIcon(onClick = onToggleRepeat, imageVector = if (repeatMode == example.nucleus.viewmodels.RepeatMode.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat, contentDescription = null, contentTint = if (repeatMode != example.nucleus.viewmodels.RepeatMode.OFF) scheme.primary else scheme.onSurfaceVariant, size = 32.dp, iconSize = 18.dp)
                }
                if (onSeek != null) {
                    PlayerSeekBar(
                        style = seekBarStyle,
                        value = localProgress,
                        onValueChange = { dragging = true; localProgress = it },
                        onValueChangeFinished = { dragging = false; onSeek(localProgress) },
                        modifier = Modifier.fillMaxWidth(),
                        activeColor = scheme.primary,
                        inactiveColor = scheme.onSurface.copy(alpha = 0.16f),
                    )
                }
            }
            if (!compact) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    PButtonIcon(onClick = onToggleQueue, imageVector = Icons.AutoMirrored.Filled.QueueMusic, contentDescription = stringResource(Res.string.mp_queue), contentTint = scheme.onSurfaceVariant, size = 36.dp, iconSize = 20.dp)
                    PlayerVolumeControl(modifier = Modifier.size(36.dp))
                    PButtonIcon(onClick = onExpand, imageVector = Icons.Rounded.ExpandLess, contentDescription = stringResource(Res.string.mp_expand), contentTint = scheme.onSurfaceVariant, size = 36.dp, iconSize = 20.dp)
                }
            }
        }
    }
}
