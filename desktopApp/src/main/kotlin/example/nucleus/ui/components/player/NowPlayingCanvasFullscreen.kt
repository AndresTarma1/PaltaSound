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
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import example.nucleus.innertube.models.MediaInfo
import example.nucleus.models.MediaMetadata
import example.nucleus.navigation.ScreenConfig
import example.nucleus.ui.components.images.MusicPlayerImage
import example.nucleus.ui.components.images.PlaceholderType
import example.nucleus.ui.themes.LocalTitleBarOverlayInset
import example.nucleus.viewmodels.PlayerUiState
import org.jetbrains.jewel.foundation.modifier.onHover

/**
 * Variante "Canvas fullScreen": el Canvas/carátula ocupa toda la pantalla.
 * Al ser 1:1 se centra a toda altura y los laterales son una copia desenfocada
 * y oscurecida de la portada (estilo reproductor de vídeo). Sobre el Canvas se
 * superponen los controles centrados; los demás tabs muestran su contenido
 * normal a la derecha.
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

    // Fondo estático: laterales desenfocados de la portada, sin ambiente animado.
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(background),
    ) {
        MusicPlayerImage(
            url = song.thumbnailUrl,
            contentDescription = null,
            modifier = Modifier
                .matchParentSize()
                .graphicsLayer {
                    scaleX = 1.22f
                    scaleY = 1.22f
                }
                .blur(56.dp, BlurredEdgeTreatment.Rectangle),
            placeholderType = PlaceholderType.SONG,
            contentScale = ContentScale.Crop,
            coilSizeOverride = 128,
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(background.copy(alpha = 0.42f)),
        )

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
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
                            debugTag = "np-canvas-fullscreen",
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

            if (!hasPanel) {
                // Velo suave para leer los controles sobre el Canvas; se va con el chrome.
                Box(
                    modifier = Modifier
                        .matchParentSize()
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
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .fillMaxHeight()
                        .fillMaxWidth(0.44f)
                        .background(
                            Brush.horizontalGradient(
                                0f to Color.Transparent,
                                0.08f to background.copy(alpha = 0.85f),
                                0.20f to background,
                                1f to background,
                            ),
                        ),
                ) {
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val startPad = (maxWidth * 0.14f).coerceIn(16.dp, 96.dp)
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(start = startPad, end = 16.dp, top = topInset),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .padding(top = 8.dp, bottom = 8.dp),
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
