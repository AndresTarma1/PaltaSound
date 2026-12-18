@file:OptIn(ExperimentalComposeUiApi::class, ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package example.nucleus.ui.youtube

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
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
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.rememberWindowState
import dev.nucleusframework.application.DecoratedWindow
import dev.nucleusframework.application.LocalNucleusWindow
import dev.nucleusframework.application.NucleusApplicationScope
import dev.nucleusframework.window.WindowBackground
import example.nucleus.generated.resources.Res
import example.nucleus.generated.resources.song_video_close
import example.nucleus.generated.resources.song_video_error_title
import example.nucleus.generated.resources.song_video_exit_fullscreen
import example.nucleus.generated.resources.song_video_loading
import example.nucleus.generated.resources.song_video_mute
import example.nucleus.generated.resources.song_video_next
import example.nucleus.generated.resources.song_video_pause
import example.nucleus.generated.resources.song_video_play
import example.nucleus.generated.resources.song_video_previous
import example.nucleus.generated.resources.song_video_retry
import example.nucleus.generated.resources.song_video_unmute
import example.nucleus.player.YouTubePlayerService
import example.nucleus.ui.components.common.PButtonGlass
import example.nucleus.ui.components.common.PButtonIcon
import example.nucleus.ui.components.images.MusicPlayerImage
import example.nucleus.ui.components.images.PlaceholderType
import example.nucleus.ui.components.formatClock
import example.nucleus.ui.components.player.LiveBadge
import example.nucleus.ui.themes.LocalDimens
import example.nucleus.viewmodels.SongVideoViewModel
import example.nucleus.windows.HiddenCursor
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

private val TopBarHeight = 64.dp
private val BottomBarHeight = 128.dp

/**
 * Ventana borderless a pantalla completa para el vídeo de la canción actual.
 *
 * Sigue el mismo patrón que la ventana fullscreen del modo YouTube: la ventana
 * principal no cambia de tamaño ni de layout; esta segunda ventana oculta se
 * muestra en el monitor actual con el placement Fullscreen y comparte la
 * textura D3D11 de libmpv (con fallback HWND en Windows).
 */
@Composable
fun SongVideoFullscreenWindow(
    scope: NucleusApplicationScope,
    viewModel: SongVideoViewModel,
    playerService: YouTubePlayerService,
    visible: Boolean,
) {
    val mainWindow = LocalNucleusWindow.current
    val windowState = rememberWindowState(
        size = DpSize(1280.dp, 720.dp),
        position = WindowPosition(0.dp, 0.dp),
    )
    var shown by remember { mutableStateOf(false) }
    var focused by remember { mutableStateOf(false) }

    LaunchedEffect(visible) {
        if (visible) {
            // Colocarla en el monitor de la ventana principal antes de pedir
            // el fullscreen nativo. Todo ocurre con la ventana oculta.
            windowState.placement = WindowPlacement.Floating
            mainWindow.boundsOnScreen()?.let { bounds ->
                windowState.position = WindowPosition(bounds.x.dp, bounds.y.dp)
            }
            delay(32)
            windowState.placement = WindowPlacement.Fullscreen
            delay(80)
            focused = true
            shown = true
        } else {
            shown = false
            focused = false
            mainWindow.requestFocus()
        }
    }

    scope.DecoratedWindow(
        onCloseRequest = { viewModel.closeFullscreen() },
        state = windowState,
        visible = shown,
        title = "",
        undecorated = true,
        resizable = false,
        minimizable = false,
        maximizable = false,
        alwaysOnTop = shown && focused,
        hiddenFromDock = true,
        onPreviewKeyEvent = { event ->
            if (event.type == KeyEventType.KeyDown) {
                when (event.key) {
                    Key.Escape, Key.Back -> {
                        viewModel.closeFullscreen()
                        true
                    }

                    Key.Spacebar -> {
                        viewModel.togglePlayPause()
                        true
                    }

                    Key.DirectionLeft -> {
                        viewModel.seekRelative(-5_000L)
                        true
                    }

                    Key.DirectionRight -> {
                        viewModel.seekRelative(5_000L)
                        true
                    }

                    Key.DirectionUp -> {
                        viewModel.nudgeVolume(5)
                        true
                    }

                    Key.DirectionDown -> {
                        viewModel.nudgeVolume(-5)
                        true
                    }

                    Key.M -> {
                        viewModel.toggleMute()
                        true
                    }

                    Key.F -> {
                        viewModel.closeFullscreen()
                        true
                    }

                    else -> false
                }
            } else {
                false
            }
        },
    ) {
        WindowBackground(Color.Black)
        val fullscreenWindow = LocalNucleusWindow.current
        LaunchedEffect(fullscreenWindow) {
            fullscreenWindow.focusFlow.collect { fsFocused -> focused = fsFocused }
        }
        LaunchedEffect(shown) {
            if (shown) fullscreenWindow.requestFocus()
        }
        if (shown) {
            SongVideoPlayerContent(viewModel = viewModel, playerService = playerService)
        }
    }
}

@Composable
private fun SongVideoPlayerContent(
    viewModel: SongVideoViewModel,
    playerService: YouTubePlayerService,
) {
    val state by viewModel.state.collectAsState()
    val texture by playerService.textureInfo.collectAsState()
    val textureActive = texture != null
    val hasError = state.error != null
    var controlsVisible by remember { mutableStateOf(true) }
    var interactionTick by remember { mutableIntStateOf(0) }
    val chromeInteractive = controlsVisible || !state.isPlaying || state.loading || hasError

    LaunchedEffect(state.isPlaying, state.loading, hasError, interactionTick) {
        if (state.isPlaying && !state.loading && !hasError) {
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

    var dragPositionMs by remember { mutableStateOf<Float?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(playerService) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        when {
                            event.type == PointerEventType.Press && event.buttons == PointerButtons(8) ->
                                interactionTick++
                            event.type == PointerEventType.Move -> interactionTick++
                        }
                    }
                }
            },
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    top = if (textureActive) 0.dp else TopBarHeight,
                    bottom = if (textureActive) 0.dp else BottomBarHeight,
                ),
        ) {
            YouTubeVideoSurface(
                playerService = playerService,
                visible = !state.loading && !hasError,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(0.dp)),
                contentScale = ContentScale.Fit,
            )
            if (!state.loading && !hasError) {
                // Clic sobre el vídeo: play/pausa y despierta el chrome.
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {
                            interactionTick++
                            viewModel.togglePlayPause()
                        },
                )
            }
        }

        // Cargando / resolviendo el vídeo
        if (state.loading) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                CircularProgressIndicator(color = Color.White)
                Spacer(Modifier.height(14.dp))
                Text(
                    text = state.status ?: stringResource(Res.string.song_video_loading),
                    color = Color.White,
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                )
            }
        }

        // Error de resolución/reproducción
        if (hasError) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 32.dp),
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
                    color = Color.White.copy(alpha = 0.75f),
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(18.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(
                        onClick = { viewModel.retry() },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White,
                            contentColor = Color.Black,
                        ),
                    ) {
                        Text(stringResource(Res.string.song_video_retry))
                    }
                    TextButton(
                        onClick = { viewModel.closeFullscreen() },
                        colors = ButtonDefaults.textButtonColors(contentColor = Color.White),
                    ) {
                        Text(stringResource(Res.string.song_video_close))
                    }
                }
            }
        }

        // Buffering tras la carga inicial (solo visible en la textura, el HWND tapa Compose)
        if (textureActive && state.isBuffering && !state.loading && !hasError) {
            CircularProgressIndicator(
                color = Color.White,
                modifier = Modifier.align(Alignment.Center),
            )
        }

        // Botón central de play/pausa (en la ruta HWND los controles van abajo)
        if (textureActive && chromeInteractive && !state.loading && !hasError) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(76.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.Black.copy(alpha = 0.55f))
                    .clickable {
                        interactionTick++
                        viewModel.togglePlayPause()
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (state.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = stringResource(
                        if (state.isPlaying) Res.string.song_video_pause else Res.string.song_video_play,
                    ),
                    tint = Color.White,
                    modifier = Modifier.size(40.dp),
                )
            }
        }

        // Barra superior: metadatos de la canción + salir
        AnimatedVisibility(
            visible = chromeInteractive,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(TopBarHeight)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Black.copy(alpha = 0.78f), Color.Transparent),
                        ),
                    )
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MusicPlayerImage(
                    url = state.songThumbnailUrl,
                    contentDescription = state.songTitle,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(LocalDimens.current.surfaceCorner)),
                    placeholderType = PlaceholderType.SONG,
                    contentScale = ContentScale.Crop,
                    isLowRes = true,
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
                PButtonIcon(
                    glass = PButtonGlass.Off,
                    onClick = { viewModel.closeFullscreen() },
                    modifier = Modifier
                        .size(44.dp)
                        .pointerHoverIcon(PointerIcon.Hand),
                ) {
                    Icon(
                        imageVector = Icons.Filled.FullscreenExit,
                        contentDescription = stringResource(Res.string.song_video_exit_fullscreen),
                        tint = Color.White,
                    )
                }
            }
        }

        // Controles inferiores: progreso, transporte, volumen y salir
        AnimatedVisibility(
            visible = chromeInteractive && !state.loading && !hasError,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(BottomBarHeight)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.88f)),
                        ),
                    )
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.Bottom,
            ) {
                if (state.isLive) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        LiveBadge()
                        Spacer(Modifier.weight(1f))
                        Text(
                            text = formatClock(state.positionMs),
                            color = Color.White.copy(alpha = 0.85f),
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        val duration = state.durationMs.coerceAtLeast(0L)
                        val displayPosition = dragPositionMs?.toLong() ?: state.positionMs
                        Text(
                            text = formatClock(displayPosition),
                            color = Color.White.copy(alpha = 0.85f),
                            style = MaterialTheme.typography.labelSmall,
                        )
                        Slider(
                            value = (dragPositionMs ?: state.positionMs.toFloat())
                                .coerceIn(0f, duration.toFloat().coerceAtLeast(1f)),
                            onValueChange = { dragPositionMs = it },
                            onValueChangeFinished = {
                                dragPositionMs?.let { viewModel.seekTo(it.toLong()) }
                                dragPositionMs = null
                            },
                            valueRange = 0f..duration.toFloat().coerceAtLeast(1f),
                            enabled = duration > 0L,
                            modifier = Modifier.weight(1f),
                            colors = SliderDefaults.colors(
                                thumbColor = Color.White,
                                activeTrackColor = Color.White,
                                inactiveTrackColor = Color.White.copy(alpha = 0.3f),
                                disabledThumbColor = Color.White.copy(alpha = 0.5f),
                                disabledActiveTrackColor = Color.White.copy(alpha = 0.4f),
                                disabledInactiveTrackColor = Color.White.copy(alpha = 0.2f),
                            ),
                        )
                        Text(
                            text = formatClock(duration),
                            color = Color.White.copy(alpha = 0.85f),
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    PButtonIcon(
                        glass = PButtonGlass.Off,
                        onClick = { viewModel.skipPrevious() },
                        modifier = Modifier
                            .size(44.dp)
                            .pointerHoverIcon(PointerIcon.Hand),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SkipPrevious,
                            contentDescription = stringResource(Res.string.song_video_previous),
                            tint = Color.White,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Color.White)
                            .clickable {
                                interactionTick++
                                viewModel.togglePlayPause()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (state.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = stringResource(
                                if (state.isPlaying) Res.string.song_video_pause else Res.string.song_video_play,
                            ),
                            tint = Color.Black,
                            modifier = Modifier.size(30.dp),
                        )
                    }
                    PButtonIcon(
                        glass = PButtonGlass.Off,
                        onClick = { viewModel.skipNext() },
                        modifier = Modifier
                            .size(44.dp)
                            .pointerHoverIcon(PointerIcon.Hand),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SkipNext,
                            contentDescription = stringResource(Res.string.song_video_next),
                            tint = Color.White,
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    val muted = state.isMuted || state.volume == 0
                    PButtonIcon(
                        glass = PButtonGlass.Off,
                        onClick = { viewModel.toggleMute() },
                        modifier = Modifier
                            .size(44.dp)
                            .pointerHoverIcon(PointerIcon.Hand),
                    ) {
                        Icon(
                            imageVector = if (muted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = stringResource(
                                if (muted) Res.string.song_video_unmute else Res.string.song_video_mute,
                            ),
                            tint = Color.White,
                        )
                    }
                    Slider(
                        value = state.volume.toFloat().coerceIn(0f, 100f),
                        onValueChange = { viewModel.setVolume(it.roundToInt()) },
                        valueRange = 0f..100f,
                        modifier = Modifier.width(120.dp),
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = Color.White,
                            inactiveTrackColor = Color.White.copy(alpha = 0.3f),
                        ),
                    )
                    Spacer(Modifier.width(6.dp))
                    PButtonIcon(
                        glass = PButtonGlass.Off,
                        onClick = { viewModel.closeFullscreen() },
                        modifier = Modifier
                            .size(44.dp)
                            .pointerHoverIcon(PointerIcon.Hand),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.FullscreenExit,
                            contentDescription = stringResource(Res.string.song_video_exit_fullscreen),
                            tint = Color.White,
                        )
                    }
                }
            }
        }
    }
}
