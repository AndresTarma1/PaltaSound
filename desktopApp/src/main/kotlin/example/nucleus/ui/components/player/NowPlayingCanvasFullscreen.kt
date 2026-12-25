@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalComposeUiApi::class)

package example.nucleus.ui.components.player

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.layout.*
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import example.nucleus.models.MediaMetadata
import example.nucleus.navigation.ScreenConfig
import example.nucleus.ui.themes.LocalTitleBarOverlayInset
import org.jetbrains.jewel.foundation.modifier.onHover

/**
 * Variante "Canvas fullScreen": la carátula/Canvas ocupa todo el alto del lateral
 * izquierdo (sin tarjeta ni márgenes) y el contenido normal de Now Playing se
 * queda a la derecha. Solo se usa en la vista de portada en layout ancho.
 */
@Composable
internal fun NowPlayingCanvasFullscreenBody(
    song: MediaMetadata,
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

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        // Como en la referencia: cuadrado a toda altura en la izquierda, con un
        // tope del 56% para no comerse el contenido en ventanas casi cuadradas.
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

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(top = topInset),
            ) {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .widthIn(max = controlsMaxWidth)
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    NowPlayingSongDetails(
                        song = song,
                        textAlign = TextAlign.Center,
                        onNavigate = onNavigate,
                        onCollapse = onCollapse,
                        compact = false,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp)
                            .autoHideChrome(autoHide, sink = 12.dp)
                            .onHover { autoHide.chromeHover = it },
                    )
                    controlsBlock()
                }
            }
        }
    }
}
