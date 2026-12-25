@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalComposeUiApi::class)

package example.nucleus.ui.components.player

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import example.nucleus.generated.resources.Res
import example.nucleus.generated.resources.now_playing_show_cover
import example.nucleus.generated.resources.now_playing_show_video
import example.nucleus.generated.resources.now_playing_video_fullscreen
import example.nucleus.generated.resources.song_video_error_title
import example.nucleus.generated.resources.song_video_play
import example.nucleus.generated.resources.song_video_retry
import example.nucleus.player.YouTubePlayerService
import example.nucleus.ui.components.common.PButton
import example.nucleus.ui.components.common.PButtonGlass
import example.nucleus.ui.youtube.YouTubeVideoSurface
import example.nucleus.viewmodels.SongVideoViewModel
import org.jetbrains.compose.resources.stringResource

/**
 * Vídeo integrado dentro de la portada de Now Playing. Reutiliza la misma
 * sesión de SongVideoViewModel y la misma textura D3D11 del overlay fullscreen:
 * al expandir a fullscreen no se vuelve a resolver ni a cargar el vídeo.
 *
 * La portada queda detrás como miniatura mientras carga o si falla; tocar el
 * vídeo alterna play/pausa y el error ofrece reintentar sin salir de la portada.
 */
@Composable
internal fun NowPlayingEmbeddedVideo(
    viewModel: SongVideoViewModel,
    playerService: YouTubePlayerService,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsState()
    val hasError = state.error != null

    Box(modifier = modifier.fillMaxSize()) {
        if (!state.loading && !hasError) {
            YouTubeVideoSurface(
                playerService = playerService,
                visible = true,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { viewModel.togglePlayPause() },
            )
        }

        if (state.loading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.42f)),
                contentAlignment = Alignment.Center,
            ) {
                LoadingIndicator(
                    modifier = Modifier.size(44.dp),
                    color = Color.White,
                )
            }
        }

        if (hasError) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.62f))
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.ErrorOutline,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.size(30.dp),
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(Res.string.song_video_error_title),
                    color = Color.White,
                    style = MaterialTheme.typography.titleSmallEmphasized,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(12.dp))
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

        if (!state.isPlaying && !state.loading && !hasError) {
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.5f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(68.dp)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { viewModel.togglePlayPause() },
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = stringResource(Res.string.song_video_play),
                        tint = Color.White,
                        modifier = Modifier.size(38.dp),
                    )
                }
            }
        }

        if (state.isBuffering && !state.loading && !hasError) {
            LoadingIndicator(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(38.dp),
                color = Color.White,
            )
        }
    }
}

/** Botón discreto en la esquina de la portada para alternar carátula ↔ vídeo. */
@Composable
private fun VideoOverlayButton(
    imageVector: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = Color.Black.copy(alpha = 0.52f),
        contentColor = Color.White,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
        modifier = modifier
            .size(34.dp)
            .pointerHoverIcon(PointerIcon.Hand),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = imageVector,
                contentDescription = contentDescription,
                tint = Color.White,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/** Alterna carátula ↔ vídeo integrado en la portada. */
@Composable
internal fun NowPlayingVideoToggleButton(
    showingVideo: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    VideoOverlayButton(
        imageVector = if (showingVideo) Icons.Rounded.Image else Icons.Rounded.Movie,
        contentDescription = stringResource(
            if (showingVideo) Res.string.now_playing_show_cover
            else Res.string.now_playing_show_video,
        ),
        onClick = onClick,
        modifier = modifier,
    )
}

/** Expande el vídeo de la canción a pantalla completa. */
@Composable
internal fun NowPlayingVideoFullscreenButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    VideoOverlayButton(
        imageVector = Icons.Rounded.Fullscreen,
        contentDescription = stringResource(Res.string.now_playing_video_fullscreen),
        onClick = onClick,
        modifier = modifier,
    )
}
