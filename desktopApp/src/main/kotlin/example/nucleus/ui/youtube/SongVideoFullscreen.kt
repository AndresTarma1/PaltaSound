@file:OptIn(ExperimentalComposeUiApi::class, ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package example.nucleus.ui.youtube

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import example.nucleus.data.repository.SeekBarStyle
import example.nucleus.data.repository.SongVideoWindowMode
import example.nucleus.generated.resources.Res
import example.nucleus.generated.resources.song_video_error_title
import example.nucleus.generated.resources.song_video_exit_video
import example.nucleus.generated.resources.song_video_loading
import example.nucleus.generated.resources.song_video_next
import example.nucleus.generated.resources.song_video_pause
import example.nucleus.generated.resources.song_video_play
import example.nucleus.generated.resources.song_video_previous
import example.nucleus.generated.resources.song_video_retry
import example.nucleus.generated.resources.song_video_window_mode_fullscreen
import example.nucleus.generated.resources.song_video_window_mode_maximized
import example.nucleus.player.YouTubePlayerService
import example.nucleus.ui.components.PlayerSeekBar
import example.nucleus.ui.components.common.PButton
import example.nucleus.ui.components.common.PButtonGlass
import example.nucleus.ui.components.common.PButtonIcon
import example.nucleus.ui.components.common.PButtonIconFilled
import example.nucleus.ui.components.formatClock
import example.nucleus.ui.components.images.MusicPlayerImage
import example.nucleus.ui.components.images.PlaceholderType
import example.nucleus.ui.components.player.LiveBadge
import example.nucleus.ui.components.player.PlayerVolumeVertical
import example.nucleus.ui.components.player.heroCoverElement
import example.nucleus.utils.LocalPlayerViewModel
import example.nucleus.viewmodels.SongVideoViewModel
import example.nucleus.windows.HiddenCursor
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

/**
 * Overlay de vídeo fullscreen de una canción, dentro de la ventana principal.
 *
 * Comparte la escena de vídeo como elemento de transición con la portada de
 * Now Playing mediante [heroCoverElement] (misma clave y duración que el morph
 * MiniPlayer ↔ Now Playing), y reutiliza los controles existentes del
 * reproductor (PlayerSeekBar, PlayerVolumeVertical, PButtonIcon...).
 */
@Composable
fun SongVideoOverlay(
    viewModel: SongVideoViewModel,
    playerService: YouTubePlayerService,
    sharedTransitionScope: SharedTransitionScope?,
    animatedVisibilityScope: AnimatedVisibilityScope,
) {
    val state by viewModel.state.collectAsState()
    val windowMode by viewModel.windowMode.collectAsState()
    val texture by playerService.textureInfo.collectAsState()
    val textureFallback by playerService.textureFallback.collectAsState()
    val videoSize by playerService.videoSize.collectAsState()
    val textureActive = texture != null
    val hasError = state.error != null
    val playerViewModel = LocalPlayerViewModel.current
    val seekBarStyle by playerViewModel.seekBarStyle.collectAsState(SeekBarStyle.WAVY)

    var controlsVisible by remember { mutableStateOf(true) }
    var interactionTick by remember { mutableIntStateOf(0) }
    var interactionBusy by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    val chromeInteractive = controlsVisible || !state.isPlaying || state.loading || hasError || interactionBusy
    val focusRequester = remember { FocusRequester() }

    DisposableEffect(Unit) {
        onDispose {
            HiddenCursor.show()
            viewModel.onOverlayExited()
        }
    }

    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    LaunchedEffect(state.isPlaying, state.loading, hasError, interactionTick, interactionBusy) {
        if (state.isPlaying && !state.loading && !hasError && !interactionBusy) {
            controlsVisible = true
            delay(3_000)
            controlsVisible = false
        } else {
            controlsVisible = true
        }
    }

    // En el fallback HWND el vídeo se come los eventos de ratón; leer la
    // posición real del cursor mantiene el auto-hide funcionando en ambas rutas.
    LaunchedEffect(state.isPlaying) {
        if (!state.isPlaying) return@LaunchedEffect
        var last = HiddenCursor.cursorPosition()
        while (true) {
            delay(150)
            val current = HiddenCursor.cursorPosition()
            if (last != null && current != null &&
                (current.x != last.x || current.y != last.y)
            ) {
                interactionTick++
            }
            last = current
        }
    }

    DisposableEffect(chromeInteractive, state.isPlaying) {
        if (state.isPlaying && !chromeInteractive) HiddenCursor.hide() else HiddenCursor.show()
        onDispose { HiddenCursor.show() }
    }

    val wake = { interactionTick++ }
    val songId = state.songId.orEmpty()
    val volumeBaseScheme = MaterialTheme.colorScheme
    val volumeScheme = remember(volumeBaseScheme) {
        volumeBaseScheme.copy(
            onSurfaceVariant = Color.White,
            secondaryContainer = Color.White.copy(alpha = 0.18f),
            onSecondaryContainer = Color.White,
            error = Color(0xFFFF8A80),
        )
    }

    fun togglePlay() {
        wake()
        viewModel.togglePlayPause()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(focusRequester)
            .focusable()
            .pointerInput(playerService) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        when {
                            event.type == PointerEventType.Press &&
                                event.buttons == PointerButtons(8) -> {
                                viewModel.closeFullscreen()
                            }

                            event.type == PointerEventType.Press ||
                                event.type == PointerEventType.Move -> interactionTick++
                        }
                    }
                }
            },
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val aspect = videoSize
                .takeIf { it.first > 0 && it.second > 0 }
                ?.let { it.first.toFloat() / it.second.toFloat() }
                ?: (16f / 9f)
            val stageWidth = minOf(maxWidth, maxHeight * aspect)
            val stageHeight = stageWidth / aspect

            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(width = stageWidth, height = stageHeight)
                    .heroCoverElement(
                        songId = songId,
                        sharedTransitionScope = sharedTransitionScope,
                        animatedVisibilityScope = animatedVisibilityScope,
                        debugTag = "video",
                    )
                    .clip(RoundedCornerShape(0.dp))
                    .background(Color.Black),
            ) {
                if (!state.loading && !hasError) {
                    YouTubeVideoSurface(
                        playerService = playerService,
                        visible = true,
                        modifier = Modifier.matchParentSize(),
                        contentScale = ContentScale.Fit,
                    )
                    // Clic sobre el vídeo: play/pausa y despierta el chrome.
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) { togglePlay() },
                    )
                }

                // Portada de apoyo: sirve de elemento compartido mientras carga
                // o mientras la textura D3D11 aún no tiene su primer frame.
                if (state.loading || hasError || (!textureActive && !textureFallback)) {
                    MusicPlayerImage(
                        url = state.songThumbnailUrl,
                        contentDescription = state.songTitle,
                        modifier = Modifier.matchParentSize(),
                        placeholderType = PlaceholderType.SONG,
                        contentScale = ContentScale.Crop,
                        isLowRes = false,
                    )
                }

                if (state.loading) {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(Color.Black.copy(alpha = 0.45f)),
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        CircularProgressIndicator(color = Color.White)
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = state.status ?: stringResource(Res.string.song_video_loading),
                            color = Color.White,
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center,
                        )
                    }
                }

                if (hasError) {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(Color.Black.copy(alpha = 0.62f)),
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            text = stringResource(Res.string.song_video_error_title),
                            color = Color.White,
                            style = MaterialTheme.typography.titleLargeEmphasized,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = state.error.orEmpty(),
                            color = Color.White.copy(alpha = 0.78f),
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(16.dp))
                        PButton(
                            onClick = { viewModel.retry() },
                            glass = PButtonGlass.Off,
                            hazeState = null,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color.White,
                                contentColor = Color.Black,
                            ),
                        ) {
                            Text(stringResource(Res.string.song_video_retry))
                        }
                    }
                }

                if (state.isBuffering && !state.loading && !hasError) {
                    CircularProgressIndicator(
                        color = Color.White,
                        modifier = Modifier.align(Alignment.Center),
                    )
                }
            }
        }

        // Barra superior: título/artista, solo cuando el chrome está visible.
        AnimatedVisibility(
            visible = chromeInteractive,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent),
                        ),
                    )
                    .padding(horizontal = 24.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = state.songTitle,
                        color = Color.White,
                        style = MaterialTheme.typography.titleMediumEmphasized,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (state.songArtist.isNotBlank()) {
                        Text(
                            text = state.songArtist,
                            color = Color.White.copy(alpha = 0.72f),
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (state.isLive) LiveBadge()
            }
        }

        // Controles inferiores: barra fina de progreso + fila de acciones,
        // inspirados en la barra de YouTube con los componentes de la app.
        AnimatedVisibility(
            visible = chromeInteractive,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.9f)),
                        ),
                    )
                    .padding(horizontal = 20.dp, vertical = 10.dp),
            ) {
                if (state.isLive) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(24.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        LiveBadge()
                        Spacer(Modifier.weight(1f))
                        Text(
                            text = formatClock(state.positionMs),
                            color = Color.White.copy(alpha = 0.9f),
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                } else {
                    val duration = state.durationMs.coerceAtLeast(0L)
                    val positionFraction = if (duration > 0L) {
                        (state.positionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                    PlayerSeekBar(
                        style = seekBarStyle,
                        value = dragFraction ?: positionFraction,
                        onValueChange = { dragFraction = it },
                        onValueChangeFinished = {
                            val fraction = dragFraction
                            dragFraction = null
                            if (fraction != null && duration > 0L) {
                                viewModel.seekTo((fraction * duration.toFloat()).toLong())
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        isPlaying = state.isPlaying,
                        enabled = duration > 0L && !state.loading && !hasError,
                        activeColor = MaterialTheme.colorScheme.primary,
                        inactiveColor = Color.White.copy(alpha = 0.28f),
                        durationMs = duration,
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    PButtonIconFilled(
                        glass = PButtonGlass.Off,
                        hazeState = null,
                        onClick = { togglePlay() },
                        modifier = Modifier
                            .size(width = 56.dp, height = 44.dp)
                            .pointerHoverIcon(PointerIcon.Hand),
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    ) {
                        Icon(
                            imageVector = if (state.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = stringResource(
                                if (state.isPlaying) Res.string.song_video_pause else Res.string.song_video_play,
                            ),
                            modifier = Modifier.size(26.dp),
                        )
                    }

                    PButtonIcon(
                        glass = PButtonGlass.Off,
                        hazeState = null,
                        onClick = {
                            wake()
                            viewModel.skipPrevious()
                        },
                        modifier = Modifier
                            .size(44.dp)
                            .pointerHoverIcon(PointerIcon.Hand),
                        colors = IconButtonDefaults.iconButtonColors(
                            containerColor = Color.Transparent,
                            contentColor = Color.White,
                        ),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SkipPrevious,
                            contentDescription = stringResource(Res.string.song_video_previous),
                            tint = Color.White,
                            modifier = Modifier.size(26.dp),
                        )
                    }

                    PButtonIcon(
                        glass = PButtonGlass.Off,
                        hazeState = null,
                        onClick = {
                            wake()
                            viewModel.skipNext()
                        },
                        modifier = Modifier
                            .size(44.dp)
                            .pointerHoverIcon(PointerIcon.Hand),
                        colors = IconButtonDefaults.iconButtonColors(
                            containerColor = Color.Transparent,
                            contentColor = Color.White,
                        ),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SkipNext,
                            contentDescription = stringResource(Res.string.song_video_next),
                            tint = Color.White,
                            modifier = Modifier.size(26.dp),
                        )
                    }

                    // Volumen compartido con el reproductor principal (mismo
                    // PlayerVolumeVertical del MiniPlayer/Now Playing).
                    CompositionLocalProvider(LocalContentColor provides Color.White) {
                        MaterialTheme(colorScheme = volumeScheme) {
                            PlayerVolumeVertical(
                                trackHeight = 88.dp,
                                onBusyChange = { interactionBusy = it },
                                liquidGlass = false,
                                hazeState = null,
                            )
                        }
                    }

                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "${formatClock(state.positionMs)} / ${formatClock(state.durationMs)}",
                        color = Color.White.copy(alpha = 0.92f),
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                    )

                    Spacer(Modifier.weight(1f))

                    PButtonIcon(
                        glass = PButtonGlass.Off,
                        hazeState = null,
                        onClick = {
                            wake()
                            viewModel.toggleWindowMode()
                        },
                        modifier = Modifier
                            .size(44.dp)
                            .pointerHoverIcon(PointerIcon.Hand),
                        colors = IconButtonDefaults.iconButtonColors(
                            containerColor = Color.Transparent,
                            contentColor = Color.White,
                        ),
                    ) {
                        Icon(
                            imageVector = if (windowMode == SongVideoWindowMode.FULLSCREEN) {
                                Icons.Filled.FullscreenExit
                            } else {
                                Icons.Filled.Fullscreen
                            },
                            contentDescription = stringResource(
                                if (windowMode == SongVideoWindowMode.FULLSCREEN) {
                                    Res.string.song_video_window_mode_maximized
                                } else {
                                    Res.string.song_video_window_mode_fullscreen
                                },
                            ),
                            tint = Color.White,
                            modifier = Modifier.size(24.dp),
                        )
                    }

                    PButtonIcon(
                        glass = PButtonGlass.Off,
                        hazeState = null,
                        onClick = { viewModel.closeFullscreen() },
                        modifier = Modifier
                            .size(44.dp)
                            .pointerHoverIcon(PointerIcon.Hand),
                        colors = IconButtonDefaults.iconButtonColors(
                            containerColor = Color.Transparent,
                            contentColor = Color.White,
                        ),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.KeyboardArrowDown,
                            contentDescription = stringResource(Res.string.song_video_exit_video),
                            tint = Color.White,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                }
            }
        }
    }
}
