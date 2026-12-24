@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalComposeUiApi::class)

package example.nucleus.ui.components.player

import example.nucleus.ui.components.common.PButtonIcon

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp
import example.nucleus.innertube.models.MediaInfo
import example.nucleus.canvas.CanvasMedia
import example.nucleus.canvas.CanvasRepository
import example.nucleus.generated.resources.*
import example.nucleus.models.MediaMetadata
import example.nucleus.navigation.ScreenConfig
import example.nucleus.player.PlaybackState
import example.nucleus.platform.Platform
import example.nucleus.ui.components.EqualizerDialog
import example.nucleus.ui.components.glass.LocalContentHaze
import example.nucleus.ui.components.glass.LocalLiquidGlass
import example.nucleus.ui.components.player.canvas.CanvasAmbientFrameState
import example.nucleus.ui.components.player.canvas.LocalCanvasAmbientFrame
import example.nucleus.ui.themes.LocalMiniPlayerInset
import example.nucleus.utils.LocalAnimationsEnabled
import example.nucleus.utils.LocalPlayerViewModel
import example.nucleus.ui.themes.LocalTitleBarOverlayInset
import example.nucleus.utils.LocalUserPreferences
import example.nucleus.viewmodels.PlayerUiState
import example.nucleus.viewmodels.SongVideoViewModel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.jewel.foundation.modifier.onHover
import org.koin.compose.koinInject

/**
 * Diseño único, moderno y espacioso para la pantalla Now Playing de Melodist.
 */
@Composable
fun NowPlayingLayout(
    state: PlayerUiState,
    song: MediaMetadata,
    onCollapse: () -> Unit,
    onNavigate: ((ScreenConfig) -> Unit)? = null,
    selectedTab: NowPlayingTab = NowPlayingTab.QUEUE,
    onTabSelected: (NowPlayingTab) -> Unit = {},
    lyrics: String? = null,
    mediaInfo: MediaInfo? = null,
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
) {
    val scope = rememberCoroutineScope()
    var showMenu by remember { mutableStateOf(false) }
    var showEqualizer by remember { mutableStateOf(false) }
    val preferencesRepo = LocalUserPreferences.current
    val equalizerBands by preferencesRepo.equalizerBands.collectAsState(initial = List(5) { 0f })
    val canvasRepository: CanvasRepository = koinInject()
    val canvasEnabled by remember(preferencesRepo) { preferencesRepo.canvasEnabled }.collectAsState(initial = false)
    val animationsEnabled = LocalAnimationsEnabled.current
    // Solo se resuelve con el ajuste Canvas activado y animaciones permitidas; si se apaga,
    // se cancela la búsqueda y el vídeo se libera para volver a la carátula estática.
    val canvasActive = canvasEnabled && animationsEnabled
    val canvasMedia by produceState<CanvasMedia?>(initialValue = null, key1 = song.id, key2 = canvasActive) {
        value = null
        if (canvasActive) {
            value = canvasRepository.resolve(song)
        }
    }
    val canvasPlaying = state.playbackState == PlaybackState.PLAYING
    val songVideoEnabled by remember(preferencesRepo) { preferencesRepo.songVideoEnabled }
        .collectAsState(initial = true)
    val songVideoViewModel: SongVideoViewModel = koinInject()
    val videoEmbedded by remember(songVideoViewModel) { songVideoViewModel.embedded }
        .collectAsState(initial = false)
    val videoIsPlaying by remember(songVideoViewModel) {
        songVideoViewModel.state.map { it.isPlaying }.distinctUntilChanged()
    }.collectAsState(initial = false)
    val onOpenVideoFullscreen: (() -> Unit)? = if (
        Platform.isWindows && song.isVideoSong && !song.isLive && songVideoEnabled
    ) {
        { songVideoViewModel.openFullscreen(song) }
    } else {
        null
    }
    val coverGeometry = remember { ImmersiveCoverGeometry() }

    val initialBottomInset = LocalMiniPlayerInset.current
    val initialTopInset = LocalTitleBarOverlayInset.current
    val bottomInset = remember { initialBottomInset }
    val topInset = remember { initialTopInset }
    val queueCount = state.queue.size

    // Auto-hide del cromo (barra, progreso, transporte, volumen, colapso)
    val autoHideEnabled by preferencesRepo.nowPlayingAutoHide.collectAsState(initial = true)
    val providedAutoHide = LocalNowPlayingAutoHide.current
    val ownAutoHide = remember { NowPlayingAutoHide() }
    val autoHide = providedAutoHide ?: ownAutoHide
    NowPlayingAutoHideDriver(
        autoHide = autoHide,
        enabled = autoHideEnabled,
        extraBusy = { showMenu || showEqualizer },
    )

    val playerViewModel = LocalPlayerViewModel.current
    var wheelAccumulator by remember { mutableFloatStateOf(0f) }
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        autoHide.resetForEntry()
        autoHide.hidden.snapTo(0f)
        // El foco raíz recibe los atajos aunque no se haya pulsado nada: Espacio
        // play/pausa, flechas ±5 s / volumen, M silencio, L letras, Q cola y V vídeo.
        runCatching { focusRequester.requestFocus() }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .focusRequester(focusRequester)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown ||
                    event.isCtrlPressed || event.isAltPressed || event.isMetaPressed
                ) {
                    return@onPreviewKeyEvent false
                }
                val handled = when (event.key) {
                    Key.Spacebar -> {
                        if (videoEmbedded) songVideoViewModel.togglePlayPause()
                        else playerViewModel.togglePlayPause()
                        true
                    }
                    Key.DirectionLeft -> {
                        if (videoEmbedded) {
                            songVideoViewModel.seekRelative(-5_000L)
                        } else {
                            val progress = playerViewModel.progressState.value
                            playerViewModel.seekTo((progress.positionMs - 5_000L).coerceAtLeast(0L))
                        }
                        true
                    }
                    Key.DirectionRight -> {
                        if (videoEmbedded) {
                            songVideoViewModel.seekRelative(5_000L)
                        } else {
                            val progress = playerViewModel.progressState.value
                            val upper = if (progress.durationMs > 0L) progress.durationMs else Long.MAX_VALUE
                            playerViewModel.seekTo((progress.positionMs + 5_000L).coerceAtMost(upper))
                        }
                        true
                    }
                    Key.DirectionUp -> {
                        if (videoEmbedded) {
                            songVideoViewModel.nudgeVolume(5)
                        } else {
                            playerViewModel.setVolume((playerViewModel.volume.value + 5).coerceIn(0, 100))
                        }
                        true
                    }
                    Key.DirectionDown -> {
                        if (videoEmbedded) {
                            songVideoViewModel.nudgeVolume(-5)
                        } else {
                            playerViewModel.setVolume((playerViewModel.volume.value - 5).coerceIn(0, 100))
                        }
                        true
                    }
                    Key.M -> {
                        if (videoEmbedded) songVideoViewModel.toggleMute()
                        else playerViewModel.toggleMute()
                        true
                    }
                    Key.L -> {
                        onTabSelected(
                            if (selectedTab == NowPlayingTab.LYRICS) NowPlayingTab.COVER else NowPlayingTab.LYRICS,
                        )
                        true
                    }
                    Key.Q -> {
                        onTabSelected(
                            if (selectedTab == NowPlayingTab.QUEUE) NowPlayingTab.COVER else NowPlayingTab.QUEUE,
                        )
                        true
                    }
                    Key.V -> {
                        val openVideo = onOpenVideoFullscreen
                        if (openVideo != null) {
                            openVideo()
                            true
                        } else {
                            false
                        }
                    }
                    else -> false
                }
                if (handled) {
                    autoHide.wakeFromIntent()
                }
                handled
            }
            .onPointerEvent(PointerEventType.Move) { event ->
                event.changes.firstOrNull()?.let { autoHide.onPointerMoved(it.position) }
            }
            .onPointerEvent(PointerEventType.Press) {
                autoHide.wakeFromIntent()
                autoHide.pointerDown = true
            }
            .onPointerEvent(PointerEventType.Release) {
                autoHide.pointerDown = false
                autoHide.wakeFromIntent()
            }
            .onPointerEvent(PointerEventType.Exit) {
                // El release puede caer fuera de la ventana (popup encima):
                // no quedarse con el botón "abajo" y el cromo visible para siempre.
                autoHide.pointerDown = false
            }
            .onPointerEvent(PointerEventType.Scroll) { event ->
                autoHide.wakeFromIntent()
                if (event.keyboardModifiers.isCtrlPressed) {
                    val delta = event.changes.firstOrNull()?.scrollDelta?.y ?: 0f
                    if (delta != 0f) {
                        wheelAccumulator += delta
                        if (kotlin.math.abs(wheelAccumulator) >= 1f) {
                            val notches = wheelAccumulator.toInt()
                            wheelAccumulator -= notches
                            val nextVolume =
                                (playerViewModel.volume.value - notches * 5).coerceIn(0, 100)
                            playerViewModel.setVolume(nextVolume)
                        }
                        event.changes.forEach { it.consume() }
                    }
                }
            },
    ) {
        // Ancho minimo para poner portada y panel en paralelo. 740dp es el breakpoint `Wide`
        // de Sonora: por debajo, el panel ocupa toda la pantalla y la portada sale del layout.
        val isCompact = maxWidth < 740.dp || maxHeight < 400.dp
        val canvasAmbientFrame = remember { CanvasAmbientFrameState() }

        CompositionLocalProvider(LocalCanvasAmbientFrame provides canvasAmbientFrame) {
        // Fondo ambiental animado detras de toda  la base del tema con resplandores de la paleta a la deriva
        NowPlayingAmbientBackground(
            isPlaying = if (videoEmbedded) videoIsPlaying else state.playbackState == PlaybackState.PLAYING,
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = topInset, bottom = bottomInset),
        ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { coverGeometry.bodyBounds = it.boundsInRoot() },
        ) {
            // En compacto las pestañas no ocupan la barra: flotan sobre el contenido, de
            // modo que aquí solo queda el menú y el ecualizador.
            if (isCompact) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .padding(end = 8.dp)
                        .autoHideChrome(autoHide, sink = (-14).dp)
                        .onHover { autoHide.topBarHover = it },
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    NowPlayingTopActions(
                        showMenu = showMenu,
                        onMenuToggle = { showMenu = it },
                        onOpenEqualizer = { showEqualizer = true },
                        onOpenVideoFullscreen = onOpenVideoFullscreen,
                    )
                }
            } else {
                NowPlayingTopBar(
                    showMenu = showMenu,
                    onMenuToggle = { showMenu = it },
                    onOpenEqualizer = { showEqualizer = true },
                    onOpenVideoFullscreen = onOpenVideoFullscreen,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 8.dp)
                        .autoHideChrome(autoHide, sink = (-14).dp)
                        .onHover { autoHide.topBarHover = it },
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                SpaciousNowPlayingBody(
                    state = state,
                    song = song,
                    lyrics = lyrics,
                    mediaInfo = mediaInfo,
                    selectedTab = selectedTab,
                    onNavigate = onNavigate,
                    onCollapse = onCollapse,
                    compact = isCompact,
                    sharedTransitionScope = sharedTransitionScope,
                    animatedVisibilityScope = animatedVisibilityScope,
                    autoHide = autoHide,
                    canvasUrl = canvasMedia?.url,
                    canvasPlaying = canvasPlaying,
                    coverGeometry = coverGeometry,
                )

                // Pestañas minimalistas flotando abajo a la derecha, junto al
                // botón de colapsar (en compacto, sobre el chrome inferior).
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = if (isCompact) 12.dp else 60.dp, bottom = if (isCompact) 12.dp else 10.dp)
                        .autoHideChrome(autoHide, sink = 18.dp)
                        .onHover { autoHide.chromeHover = it },
                ) {
                    NowPlayingIconTabs(
                        selectedTab = selectedTab,
                        onTabSelected = onTabSelected,
                        queueCount = queueCount,
                        showLabels = false,
                    )
                }

                // Colapsar (volver) — solo en el layout ancho; en compacto va al final de la
                // fila de transporte. El mini player está oculto en Now Playing.
                if (!isCompact) {
                    val collapseGlass = LocalLiquidGlass.current
                    val collapseHaze = LocalContentHaze.current
                    PButtonIcon(
                        hazeState = collapseHaze,
                        onClick = onCollapse,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 12.dp, bottom = 8.dp)
                            .size(40.dp)
                            .autoHideChrome(autoHide, sink = 16.dp)
                            .onHover { autoHide.chromeHover = it }
                            .pointerHoverIcon(PointerIcon.Hand),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ExpandMore,
                            contentDescription = stringResource(Res.string.mp_collapse),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(26.dp),
                        )
                    }
                }
            }
        }
        }
        }
    }

    if (showEqualizer) {
        EqualizerDialog(
            bands = equalizerBands,
            onBandsChange = { scope.launch { preferencesRepo.setEqualizerBands(it) } },
            onDismiss = { showEqualizer = false },
        )
    }
}

@Composable
internal fun TransparentPanel(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier.fillMaxSize(),
    ) {
        content()
    }
}

/**
 * Cuerpo principal del reproductor a pantalla completa, con la misma estructura que
 * Sonora (`fullscreen.rs:1015-1223`):
 *
 * - **Portada** ([NowPlayingTab.COVER]): la carátula manda, sin panel. En escritorio se
 *   centra con los metadatos debajo; en vertical, arriba y con el chrome abajo.
 * - **Con panel** (letra o cola): en ancho suficiente la portada se queda a la izquierda y
 *   el panel ocupa la derecha; si no cabe, el panel ocupa toda la pantalla y la carátula
 *   desaparece del layout sustituida por la fila compacta de arriba (Sonora llama a esto
 *   `staged`/`split`).
 */
@Composable
private fun SpaciousNowPlayingBody(
    state: PlayerUiState,
    song: MediaMetadata,
    lyrics: String?,
    mediaInfo: MediaInfo?,
    selectedTab: NowPlayingTab,
    onNavigate: ((ScreenConfig) -> Unit)?,
    onCollapse: () -> Unit,
    compact: Boolean,
    sharedTransitionScope: SharedTransitionScope?,
    animatedVisibilityScope: AnimatedVisibilityScope?,
    autoHide: NowPlayingAutoHide,
    canvasUrl: String?,
    canvasPlaying: Boolean,
    coverGeometry: ImmersiveCoverGeometry,
) {
    if (compact) {
        NowPlayingCompactBody(
            state = state,
            song = song,
            lyrics = lyrics,
            mediaInfo = mediaInfo,
            selectedTab = selectedTab,
            onNavigate = onNavigate,
            onCollapse = onCollapse,
            sharedTransitionScope = sharedTransitionScope,
            animatedVisibilityScope = animatedVisibilityScope,
            autoHide = autoHide,
            canvasUrl = canvasUrl,
            canvasPlaying = canvasPlaying,
            coverGeometry = coverGeometry,
        )
    } else {
        NowPlayingWideBody(
            state = state,
            song = song,
            lyrics = lyrics,
            mediaInfo = mediaInfo,
            selectedTab = selectedTab,
            onNavigate = onNavigate,
            onCollapse = onCollapse,
            sharedTransitionScope = sharedTransitionScope,
            animatedVisibilityScope = animatedVisibilityScope,
            autoHide = autoHide,
            canvasUrl = canvasUrl,
            canvasPlaying = canvasPlaying,
            coverGeometry = coverGeometry,
        )
    }
}
