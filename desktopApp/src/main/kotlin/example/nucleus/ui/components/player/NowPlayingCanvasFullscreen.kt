@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalComposeUiApi::class)

package example.nucleus.ui.components.player

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import example.nucleus.innertube.models.MediaInfo
import example.nucleus.models.MediaMetadata
import example.nucleus.navigation.ScreenConfig
import example.nucleus.ui.themes.LocalTitleBarOverlayInset
import example.nucleus.viewmodels.PlayerUiState
import org.jetbrains.jewel.foundation.modifier.onHover

/**
 * Variante "Canvas fullScreen":
 * - Portada: Canvas 1:1 centrado a toda altura, con desvanecido en ambos lados
 *   hacia el fondo y los controles superpuestos en el centro (estilo vídeo).
 * - Letras/Cola/Info: el Canvas pasa al lateral izquierdo y se desvanece por la
 *   derecha; el contenido normal queda a la derecha.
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
                // Portada: Canvas 1:1 centrado a toda altura, desvanecido por ambos lados.
                val side = minOf(maxHeight, maxWidth).coerceAtLeast(1.dp)
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(side)
                        .zIndex(1f),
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
                        leftFadeColor = background,
                        rightFadeColor = background,
                    )
                }
                // Velo suave para leer los controles sobre el Canvas; se va con el chrome.
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(side)
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    Color.Black.copy(alpha = 0.42f),
                                    Color.Black.copy(alpha = 0.16f),
                                    Color.Transparent,
                                ),
                            ),
                        )
                        .autoHideChrome(autoHide, sink = 0.dp),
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
                            rightFadeColor = background,
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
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
