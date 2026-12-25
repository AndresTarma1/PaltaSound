@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalComposeUiApi::class)

package example.nucleus.ui.components.player

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import example.nucleus.innertube.models.MediaInfo
import example.nucleus.models.MediaMetadata
import example.nucleus.navigation.ScreenConfig
import example.nucleus.platform.Platform
import example.nucleus.ui.components.artwork.LocalArtworkColors
import example.nucleus.ui.themes.LocalTitleBarOverlayInset
import example.nucleus.utils.LocalUserPreferences
import example.nucleus.viewmodels.PlayerUiState
import example.nucleus.viewmodels.SongVideoViewModel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import org.jetbrains.jewel.foundation.modifier.onHover
import org.koin.compose.koinInject

/**
 * Variante "Canvas fullScreen":
 * - Portada: Canvas 1:1 centrado a toda altura con un halo que se desvanece
 *   hacia fuera de sus bordes y los controles superpuestos en el centro. Con
 *   vídeo integrado, el vídeo ocupa toda la ventana.
 * - Letras/Cola/Info: el Canvas (o vídeo) queda en el lateral izquierdo y su
 *   borde derecho se desvanece hacia fuera; el contenido normal va a la derecha.
 * El fondo es estático, sin repetir el Canvas ni usar el ambiente animado.
 */
@Composable
internal fun NowPlayingCanvasFullscreenBody(
    state: PlayerUiState,
    song: MediaMetadata,
    lyrics: String?,
    mediaInfo: MediaInfo?,
    selectedTab: NowPlayingTab,
    onNavigate: ((ScreenConfig) -> Unit)?,
    onCollapse: () -> Unit,
    sharedTransitionScope: SharedTransitionScope?,
    animatedVisibilityScope: AnimatedVisibilityScope?,
    autoHide: NowPlayingAutoHide,
    canvasUrl: String?,
    canvasPlaying: Boolean,
) {
    val topInset = LocalTitleBarOverlayInset.current
    val controlsMaxWidth = 430.dp
    val background = MaterialTheme.colorScheme.background
    val hasPanel = selectedTab.hasPanel
    val artworkColors = LocalArtworkColors.current
    val glowColor = if (artworkColors.resolved) {
        lerp(background, artworkColors.dominant, 0.55f)
    } else {
        background
    }
    val videoViewModel: SongVideoViewModel = koinInject()
    val embedded by remember(videoViewModel) { videoViewModel.embedded }.collectAsState(initial = false)
    val embeddedSongId by remember(videoViewModel) {
        videoViewModel.state.map { it.songId }.distinctUntilChanged()
    }.collectAsState(initial = null)
    val preferences = LocalUserPreferences.current
    val songVideoEnabled by remember(preferences) { preferences.songVideoEnabled }
        .collectAsState(initial = true)
    val videoActive = Platform.isWindows && song.isVideoSong && !song.isLive &&
        songVideoEnabled && embedded && embeddedSongId == song.id

    val controlsBlock: @Composable () -> Unit = {
        Column(
            modifier = Modifier
                .widthIn(max = controlsMaxWidth)
                .fillMaxWidth()
                .autoHideChrome(autoHide, sink = 18.dp)
                .onHover { autoHide.chromeHover = it },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            PlayerProgressRow()
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                PlayerTransportRow()
                Spacer(Modifier.width(4.dp))
                PlayerVolumeVertical(
                    trackHeight = 88.dp,
                    onBusyChange = { autoHide.volumePopup = it },
                )
            }
        }
    }

    val details: @Composable (Modifier) -> Unit = { modifier ->
        NowPlayingSongDetails(
            song = song,
            textAlign = TextAlign.Center,
            onNavigate = onNavigate,
            onCollapse = onCollapse,
            compact = hasPanel,
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp)
                .autoHideChrome(autoHide, sink = 12.dp)
                .onHover { autoHide.chromeHover = it },
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(background),
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            if (!hasPanel) {
                // Portada: el vídeo 16:9 ocupa toda la ventana; el Canvas 1:1 se
                // centra a toda altura y el desvanecido sale hacia afuera de sus bordes.
                val side = minOf(maxHeight, maxWidth).coerceAtLeast(1.dp)
                if (!videoActive) {
                    val maxWidthV = maxWidth.value.coerceAtLeast(1f)
                    val sideV = side.value.coerceAtLeast(1f)
                    val edge = ((maxWidthV - sideV) / 2f / maxWidthV).coerceIn(0f, 0.5f)
                    val fade = 0.12f
                    val fadeStops = if (edge > 0.001f) {
                        arrayOf(
                            0f to background,
                            (edge - fade).coerceAtLeast(0f) to background,
                            edge to glowColor,
                            1f - edge to glowColor,
                            (1f - edge + fade).coerceAtMost(1f) to background,
                            1f to background,
                        )
                    } else {
                        arrayOf(0f to background, 1f to background)
                    }
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(Brush.horizontalGradient(*fadeStops)),
                    )
                }
                Box(
                    modifier = (if (videoActive) {
                        Modifier.fillMaxSize()
                    } else {
                        Modifier
                            .align(Alignment.Center)
                            .size(side)
                    }).zIndex(1f),
                ) {
                    NowPlayingCover(
                        url = song.thumbnailUrl,
                        title = song.title,
                        coverSize = side,
                        modifier = Modifier
                            .fillMaxSize()
                            .heroCoverElement(
                                song.id,
                                sharedTransitionScope,
                                animatedVisibilityScope,
                                debugTag = "np-canvas-fullscreen-cover",
                            ),
                        showShadow = false,
                        showReflection = false,
                        autoHide = autoHide,
                        canvasUrl = canvasUrl,
                        canvasPlaying = canvasPlaying,
                        coverModifier = Modifier,
                        videoSong = song,
                        coverShape = RectangleShape,
                    )
                }
                // Velo suave para leer los controles sobre el Canvas; se va con el chrome.
                Box(
                    modifier = (if (videoActive) {
                        Modifier.matchParentSize()
                    } else {
                        Modifier
                            .align(Alignment.Center)
                            .size(side)
                    }).background(
                        Brush.radialGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.42f),
                                Color.Black.copy(alpha = 0.16f),
                                Color.Transparent,
                            ),
                        ),
                    ).autoHideChrome(autoHide, sink = 0.dp),
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .widthIn(max = controlsMaxWidth)
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    details(Modifier)
                    controlsBlock()
                }
            } else {
                // Letras/Cola/Info: Canvas a la izquierda desvaneciéndose a la derecha.
                val leftWidth = minOf(maxHeight, maxWidth * 0.56f).coerceAtLeast(1.dp)
                Row(modifier = Modifier.fillMaxSize()) {
                    Box(
                        modifier = Modifier
                            .width(leftWidth)
                            .fillMaxHeight()
                            .zIndex(1f),
                    ) {
                        NowPlayingCover(
                            url = song.thumbnailUrl,
                            title = song.title,
                            coverSize = leftWidth,
                            modifier = Modifier
                                .fillMaxSize()
                                .heroCoverElement(
                                    song.id,
                                    sharedTransitionScope,
                                    animatedVisibilityScope,
                                    debugTag = "np-canvas-fullscreen-panel",
                                ),
                            showShadow = false,
                            showReflection = false,
                            autoHide = autoHide,
                            canvasUrl = canvasUrl,
                            canvasPlaying = canvasPlaying,
                            coverModifier = Modifier,
                            videoSong = song,
                            coverShape = RectangleShape,
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .background(
                                Brush.horizontalGradient(
                                    0f to glowColor,
                                    0.14f to background,
                                    1f to background,
                                ),
                            )
                            .padding(top = topInset),
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .padding(start = 24.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
                            ) {
                                NowPlayingTabContent(
                                    tab = selectedTab,
                                    song = song,
                                    state = state,
                                    lyrics = lyrics,
                                    mediaInfo = mediaInfo,
                                    lyricsTextStyle = MaterialTheme.typography.headlineMedium,
                                    onNavigate = onNavigate,
                                )
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .autoHideCollapse(autoHide)
                                    .padding(bottom = 64.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                details(Modifier.widthIn(max = controlsMaxWidth))
                                controlsBlock()
                            }
                        }
                    }
                }
            }
        }
    }
}
