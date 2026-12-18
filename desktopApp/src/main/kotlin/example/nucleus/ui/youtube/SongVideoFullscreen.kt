@file:OptIn(ExperimentalComposeUiApi::class, ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package example.nucleus.ui.youtube

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.runtime.rememberUpdatedState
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
import example.nucleus.data.repository.SongVideoQuality
import example.nucleus.data.repository.SongVideoWindowMode
import example.nucleus.generated.resources.Res
import example.nucleus.generated.resources.song_video_error_title
import example.nucleus.generated.resources.song_video_exit_video
import example.nucleus.generated.resources.song_video_loading
import example.nucleus.generated.resources.song_video_next
import example.nucleus.generated.resources.song_video_pause
import example.nucleus.generated.resources.song_video_play
import example.nucleus.generated.resources.song_video_previous
import example.nucleus.generated.resources.song_video_quality
import example.nucleus.generated.resources.song_video_retry
import example.nucleus.generated.resources.song_video_window_mode_fullscreen
import example.nucleus.generated.resources.song_video_window_mode_maximized
import example.nucleus.player.YouTubePlayerService
import example.nucleus.ui.components.PlayerSeekBar
import example.nucleus.ui.components.common.PButton
import example.nucleus.ui.components.common.PButtonGlass
import example.nucleus.ui.components.common.PButtonIconFilled
import example.nucleus.ui.components.common.PButtonIconTonal
import example.nucleus.ui.components.common.PButtonText
import example.nucleus.ui.components.formatClock
import example.nucleus.ui.components.images.MusicPlayerImage
import example.nucleus.ui.components.images.PlaceholderType
import example.nucleus.ui.components.menu.AppMenu
import example.nucleus.ui.components.player.LiveBadge
import example.nucleus.ui.components.player.PlayerVolumeVertical
import example.nucleus.ui.components.player.heroCoverElement
import example.nucleus.ui.screens.shared.displayName
import example.nucleus.ui.screens.shared.shortLabel
import example.nucleus.ui.themes.LocalDimens
import example.nucleus.ui.themes.expressiveFadeTween
import example.nucleus.ui.themes.expressiveLayoutTween
import example.nucleus.utils.LocalAnimationsEnabled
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
 * reproductor (PlayerSeekBar, PlayerVolumeVertical, PButtonIconTonal...).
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
    val quality by viewModel.quality.collectAsState()
    val texture by playerService.textureInfo.collectAsState()
    val textureFallback by playerService.textureFallback.collectAsState()
    val videoSize by playerService.videoSize.collectAsState()
    val textureActive = texture != null
    val hasError = state.error != null
    val animationsEnabled = LocalAnimationsEnabled.current
    val playerViewModel = LocalPlayerViewModel.current
    val seekBarStyle by playerViewModel.seekBarStyle.collectAsState(SeekBarStyle.WAVY)

    var controlsVisible by remember { mutableStateOf(true) }
    var interactionTick by remember { mutableIntStateOf(0) }
    var interactionBusy by remember { mutableStateOf(false) }
    var showQualityMenu by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    val chromePinned = hasError || interactionBusy || showQualityMenu
    val chromeInteractive = controlsVisible || chromePinned
    val focusRequester = remember { FocusRequester() }

    DisposableEffect(Unit) {
        onDispose {
            HiddenCursor.show()
            viewModel.onOverlayExited()
        }
    }

    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    // Auto-hide del chrome cuando el mouse deja de moverse: se ocultan la barra
    // superior, los controles y el cursor; cualquier movimiento real los revive.
    LaunchedEffect(hasError, interactionTick, interactionBusy, showQualityMenu, state.loading) {
        if (chromePinned) {
            controlsVisible = true
            return@LaunchedEffect
        }
        controlsVisible = true
        delay(2_500)
        controlsVisible = false
    }

    // Posición real del cursor en pantalla. Se compara con el último punto conocido
    // para ignorar los movimientos sintéticos que Windows reenvía al cambiar el
    // cursor (WM_SETCURSOR), que antes despertaban el chrome en bucle y no dejaban
    // que llegara a ocultarse. También cubre el fallback HWND, que se come los
    // eventos de ratón de Compose, y refresca HiddenCursor.hide() en cada tick.
    val chromeInteractiveNow by rememberUpdatedState(chromeInteractive)
    val hasErrorNow by rememberUpdatedState(hasError)
    LaunchedEffect(Unit) {
        var lastPosition: HiddenCursor.Point? = null
        while (true) {
            val realPosition = HiddenCursor.cursorPosition()
            if (realPosition != null) {
                val previous = lastPosition
                if (previous == null) {
                    lastPosition = realPosition
                } else if (kotlin.math.abs(realPosition.x - previous.x) > 2 ||
                    kotlin.math.abs(realPosition.y - previous.y) > 2
                ) {
                    lastPosition = realPosition
                    interactionTick++
                }
            }
            if (!chromeInteractiveNow && !hasErrorNow) {
                HiddenCursor.hide()
            }
            delay(100)
        }
    }

    DisposableEffect(chromeInteractive, hasError) {
        if (!chromeInteractive && !hasError) HiddenCursor.hide() else HiddenCursor.show()
        onDispose { HiddenCursor.show() }
    }

    val wake = {
        interactionTick++
        HiddenCursor.show()
    }
    val songId = state.songId.orEmpty()
    val qualityShortLabel = quality.shortLabel()
    val volumeBaseScheme = MaterialTheme.colorScheme
    val volumeScheme = remember(volumeBaseScheme) {
        volumeBaseScheme.copy(
            onSurfaceVariant = Color.White,
            secondaryContainer = Color.White.copy(alpha = 0.12f),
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

                            event.type == PointerEventType.Press -> {
                                interactionTick++
                                HiddenCursor.show()
                            }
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
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) { togglePlay() },
                    )
                }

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
                            .background(Color.Black.copy(alpha = 0.48f)),
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        LoadingIndicator(
                            modifier = Modifier.size(46.dp),
                            color = Color.White,
                        )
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
                            .background(Color.Black.copy(alpha = 0.66f)),
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.size(36.dp),
                        )
                        Spacer(Modifier.height(8.dp))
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
                    LoadingIndicator(
                        modifier = Modifier.align(Alignment.Center).size(44.dp),
                        color = Color.White,
                    )
                }
            }
        }

        // Botón central expresivo cuando está pausado.
        AnimatedVisibility(
            visible = !state.isPlaying && !state.loading && !hasError && chromeInteractive,
            enter = if (animationsEnabled) {
                fadeIn(expressiveFadeTween()) + scaleIn(initialScale = 0.82f)
            } else EnterTransition.None,
            exit = if (animationsEnabled) {
                fadeOut(expressiveFadeTween()) + scaleOut(targetScale = 0.82f)
            } else ExitTransition.None,
            modifier = Modifier.align(Alignment.Center),
        ) {
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)),
                shadowElevation = 10.dp,
                modifier = Modifier
                    .size(84.dp)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable { togglePlay() },
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = stringResource(Res.string.song_video_play),
                        tint = Color.White,
                        modifier = Modifier.size(44.dp),
                    )
                }
            }
        }

        // Barra superior expresiva: portada + título/artista.
        AnimatedVisibility(
            visible = chromeInteractive,
            enter = if (animationsEnabled) {
                fadeIn(expressiveFadeTween()) +
                    slideInVertically(animationSpec = expressiveLayoutTween()) { -it / 3 }
            } else EnterTransition.None,
            exit = if (animationsEnabled) {
                fadeOut(expressiveFadeTween()) +
                    slideOutVertically(animationSpec = expressiveLayoutTween()) { -it / 3 }
            } else ExitTransition.None,
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Black.copy(alpha = 0.74f), Color.Transparent),
                        ),
                    )
                    .padding(horizontal = 22.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MusicPlayerImage(
                    url = state.songThumbnailUrl,
                    contentDescription = state.songTitle,
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(LocalDimens.current.surfaceCorner)),
                    placeholderType = PlaceholderType.SONG,
                    contentScale = ContentScale.Crop,
                    isLowRes = false,
                )
                Spacer(Modifier.width(12.dp))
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

        // Dock inferior flotante Material 3 Expressive: seek bar arriba y fila
        // de acciones con play pill, transporte, volumen, tiempo, calidad y modo.
        AnimatedVisibility(
            visible = chromeInteractive,
            enter = if (animationsEnabled) {
                fadeIn(expressiveFadeTween()) +
                    slideInVertically(animationSpec = expressiveLayoutTween()) { it / 3 }
            } else EnterTransition.None,
            exit = if (animationsEnabled) {
                fadeOut(expressiveFadeTween()) +
                    slideOutVertically(animationSpec = expressiveLayoutTween()) { it / 3 }
            } else ExitTransition.None,
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f)),
                        ),
                    )
                    .padding(horizontal = 22.dp, vertical = 10.dp),
            ) {
                        if (state.isLive) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(26.dp)
                                    .padding(horizontal = 4.dp),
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
                                inactiveColor = Color.White.copy(alpha = 0.26f),
                                bufferedColor = Color.White.copy(alpha = 0.55f),
                                bufferedFraction = if (duration > 0L) {
                                    (state.bufferedUntilMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
                                } else {
                                    0f
                                },
                                durationMs = duration,
                            )
                        }

                        Spacer(Modifier.height(2.dp))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            PButtonIconFilled(
                                glass = PButtonGlass.Off,
                                hazeState = null,
                                onClick = { togglePlay() },
                                modifier = Modifier
                                    .size(width = 60.dp, height = 48.dp)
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
                                    modifier = Modifier.size(28.dp),
                                )
                            }

                            PButtonIconTonal(
                                glass = PButtonGlass.Off,
                                hazeState = null,
                                onClick = {
                                    wake()
                                    viewModel.skipPrevious()
                                },
                                modifier = Modifier
                                    .size(42.dp)
                                    .pointerHoverIcon(PointerIcon.Hand),
                                colors = IconButtonDefaults.filledTonalIconButtonColors(
                                    containerColor = Color.White.copy(alpha = 0.09f),
                                    contentColor = Color.White,
                                ),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.SkipPrevious,
                                    contentDescription = stringResource(Res.string.song_video_previous),
                                    modifier = Modifier.size(24.dp),
                                )
                            }

                            PButtonIconTonal(
                                glass = PButtonGlass.Off,
                                hazeState = null,
                                onClick = {
                                    wake()
                                    viewModel.skipNext()
                                },
                                modifier = Modifier
                                    .size(42.dp)
                                    .pointerHoverIcon(PointerIcon.Hand),
                                colors = IconButtonDefaults.filledTonalIconButtonColors(
                                    containerColor = Color.White.copy(alpha = 0.09f),
                                    contentColor = Color.White,
                                ),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.SkipNext,
                                    contentDescription = stringResource(Res.string.song_video_next),
                                    modifier = Modifier.size(24.dp),
                                )
                            }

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

                            Text(
                                text = formatClock(state.positionMs) +
                                    " / " + formatClock(state.durationMs),
                                color = Color.White.copy(alpha = 0.92f),
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                            )

                            Spacer(Modifier.weight(1f))

                            Box {
                                PButtonText(
                                    glass = PButtonGlass.Off,
                                    hazeState = null,
                                    onClick = {
                                        wake()
                                        showQualityMenu = true
                                    },
                                    modifier = Modifier
                                        .height(40.dp)
                                        .pointerHoverIcon(PointerIcon.Hand),
                                    colors = ButtonDefaults.textButtonColors(contentColor = Color.White),
                                    contentPadding = PaddingValues(horizontal = 10.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Settings,
                                        contentDescription = stringResource(Res.string.song_video_quality),
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = qualityShortLabel,
                                        style = MaterialTheme.typography.labelLargeEmphasized,
                                    )
                                }
                                AppMenu(
                                    expanded = showQualityMenu,
                                    onDismissRequest = { showQualityMenu = false },
                                    grouped = false,
                                ) {
                                    SongVideoQuality.entries.forEach { option ->
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    option.displayName(),
                                                    style = MaterialTheme.typography.labelLargeEmphasized,
                                                )
                                            },
                                            onClick = {
                                                wake()
                                                viewModel.setQuality(option)
                                                showQualityMenu = false
                                            },
                                            trailingIcon = {
                                                if (option == quality) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Check,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.size(18.dp),
                                                    )
                                                }
                                            },
                                        )
                                    }
                                }
                            }

                            PButtonIconTonal(
                                glass = PButtonGlass.Off,
                                hazeState = null,
                                onClick = {
                                    wake()
                                    viewModel.toggleWindowMode()
                                },
                                modifier = Modifier
                                    .size(42.dp)
                                    .pointerHoverIcon(PointerIcon.Hand),
                                colors = IconButtonDefaults.filledTonalIconButtonColors(
                                    containerColor = Color.White.copy(alpha = 0.09f),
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
                                    modifier = Modifier.size(22.dp),
                                )
                            }

                            PButtonIconTonal(
                                glass = PButtonGlass.Off,
                                hazeState = null,
                                onClick = { viewModel.closeFullscreen() },
                                modifier = Modifier
                                    .size(42.dp)
                                    .pointerHoverIcon(PointerIcon.Hand),
                                colors = IconButtonDefaults.filledTonalIconButtonColors(
                                    containerColor = Color.White.copy(alpha = 0.09f),
                                    contentColor = Color.White,
                                ),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.KeyboardArrowDown,
                                    contentDescription = stringResource(Res.string.song_video_exit_video),
                                    modifier = Modifier.size(26.dp),
                                )
                            }
                        }
            }
        }
    }
}
