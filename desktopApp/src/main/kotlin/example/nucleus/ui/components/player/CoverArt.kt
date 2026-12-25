@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package example.nucleus.ui.components.player

import example.nucleus.ui.themes.expressiveLayoutTween

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.zIndex
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import example.nucleus.models.MediaMetadata
import example.nucleus.platform.Platform
import example.nucleus.player.YouTubePlayerService
import example.nucleus.ui.components.images.MusicPlayerImage
import example.nucleus.ui.components.player.canvas.CanvasVideoSurface
import example.nucleus.ui.components.images.PlaceholderType
import example.nucleus.ui.themes.AppShapes
import example.nucleus.ui.themes.expressiveEasing
import example.nucleus.utils.LocalAnimationsEnabled
import example.nucleus.utils.LocalUserPreferences
import example.nucleus.viewmodels.SongVideoViewModel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import org.koin.compose.koinInject
import kotlin.math.roundToInt

@Composable
fun CoverArt(
    url: String?,
    title: String,
    modifier: Modifier = Modifier,
    showShadow: Boolean = false,
    canvasUrl: String? = null,
    canvasPlaying: Boolean = false,
    animateArtworkChange: Boolean = false,
    videoActive: Boolean = false,
    videoContent: (@Composable BoxScope.() -> Unit)? = null,
    overlayContent: (@Composable BoxScope.() -> Unit)? = null,
    decodeSizePx: Int? = null,
    shape: Shape = AppShapes.small,
    rightFadeColor: Color? = null,
    leftFadeColor: Color? = null,
) {
    val animationsEnabled = LocalAnimationsEnabled.current

    Surface(
        modifier = modifier
            .aspectRatio(1f)
            .then(
                if (showShadow) {
                    Modifier.shadow(elevation = 18.dp, shape = AppShapes.small, clip = false)
                } else {
                    Modifier
                },
            ),
        shape = shape,
        tonalElevation = 3.dp,
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (animateArtworkChange) {
                Crossfade(
                    targetState = url,
                    animationSpec = if (animationsEnabled) {
                        expressiveLayoutTween()
                    } else {
                        snap()
                    },
                    label = "cover_art_crossfade",
                    modifier = Modifier.fillMaxSize(),
                ) { targetUrl ->
                    MusicPlayerImage(
                        url = targetUrl,
                        contentDescription = title,
                        modifier = Modifier.fillMaxSize(),
                        placeholderType = PlaceholderType.SONG,
                        contentScale = ContentScale.Crop,
                        coilSizeOverride = decodeSizePx,
                    )
                }
            } else {
                MusicPlayerImage(
                    url = url,
                    contentDescription = title,
                    modifier = Modifier
                        .fillMaxSize(),
                    placeholderType = PlaceholderType.SONG,
                    contentScale = ContentScale.Crop,
                    coilSizeOverride = decodeSizePx,
                )
            }
            if (!videoActive && !canvasUrl.isNullOrBlank()) {
                CanvasVideoSurface(
                    url = canvasUrl,
                    playing = canvasPlaying,
                    modifier = Modifier.matchParentSize(),
                    contentScale = ContentScale.Crop,
                )
            }
            if (videoActive && videoContent != null) {
                videoContent()
            }
            // Funde los bordes de la carátula hacia el halo de fuera para que no
            // quede una línea dura en el borde del Canvas.
            if (leftFadeColor != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .fillMaxHeight()
                        .fillMaxWidth(0.22f)
                        .background(
                            Brush.horizontalGradient(
                                0f to leftFadeColor,
                                1f to Color.Transparent,
                            ),
                        ),
                )
            }
            if (rightFadeColor != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .fillMaxHeight()
                        .fillMaxWidth(0.22f)
                        .background(
                            Brush.horizontalGradient(
                                0f to Color.Transparent,
                                1f to rightFadeColor,
                            ),
                        ),
                )
            }
            overlayContent?.invoke(this)
        }
    }
}

/**
 * Carátula grande de Now Playing con decoración opcional: sombra y un reflejo
 * invertido y difuminado debajo. La sombra/reflejo no forman parte del elemento
 * compartido; el shared bounds sigue en la carátula real.
 */
@Composable
internal fun NowPlayingCover(
    url: String?,
    title: String,
    coverSize: Dp,
    modifier: Modifier = Modifier,
    showShadow: Boolean = false,
    showReflection: Boolean = false,
    autoHide: NowPlayingAutoHide? = null,
    canvasUrl: String? = null,
    canvasPlaying: Boolean = false,
    coverModifier: Modifier = Modifier,
    videoSong: MediaMetadata? = null,
    coverShape: Shape = AppShapes.small,
    rightFadeColor: Color? = null,
    leftFadeColor: Color? = null,
) {
    val videoViewModel: SongVideoViewModel = koinInject()
    val videoPlayerService: YouTubePlayerService = koinInject()
    val preferences = LocalUserPreferences.current
    val songVideoEnabled by remember(preferences) {
        preferences.songVideoEnabled
    }.collectAsState(initial = true)
    val embedded by videoViewModel.embedded.collectAsState()
    val density = LocalDensity.current
    // Decode at the real display size (with headroom for scaling) so the large
    // Now Playing cover is not limited to the 384 px thumbnail/list budget.
    val artworkDecodeSize = remember(coverSize, density) {
        (with(density) { coverSize.toPx() } * 1.1f).roundToInt().coerceIn(512, 2048)
    }
    val videoSongId by remember(videoViewModel) {
        videoViewModel.state.map { it.songId }.distinctUntilChanged()
    }.collectAsState(initial = null)
    val videoTarget = videoSong?.takeIf {
        Platform.isWindows && it.isVideoSong && !it.isLive
    }?.takeIf { songVideoEnabled }
    val embeddedActive = videoTarget != null && embedded && videoSongId == videoTarget.id
    val coverVideoOverlay: (@Composable BoxScope.() -> Unit)? =
        if (videoTarget != null) {
            {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    NowPlayingVideoToggleButton(
                        showingVideo = embeddedActive,
                        onClick = {
                            if (embeddedActive) {
                                videoViewModel.closeEmbedded()
                            } else {
                                videoViewModel.toggleEmbedded(videoTarget)
                            }
                        },
                    )
                    NowPlayingVideoFullscreenButton(
                        onClick = { videoViewModel.openFullscreen(videoTarget) },
                    )
                }
            }
        } else {
            null
        }
    Column(
        modifier = Modifier.zIndex(1f),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CoverArt(
            url = url,
            title = title,
            modifier = modifier.then(coverModifier),
            showShadow = showShadow,
            canvasUrl = if (embeddedActive) null else canvasUrl,
            canvasPlaying = canvasPlaying,
            animateArtworkChange = true,
            videoActive = embeddedActive,
            videoContent = if (embeddedActive) {
                {
                    NowPlayingEmbeddedVideo(
                        viewModel = videoViewModel,
                        playerService = videoPlayerService,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            } else {
                null
            },
            overlayContent = coverVideoOverlay,
            decodeSizePx = artworkDecodeSize,
            shape = coverShape,
            rightFadeColor = rightFadeColor,
            leftFadeColor = leftFadeColor,
        )
        if (showReflection && !embeddedActive) {
            Spacer(Modifier.height(2.dp))
            Box(
                modifier = Modifier
                    .width(coverSize * 0.86f)
                    .height(coverSize * 0.22f)
                    .graphicsLayer { alpha = 1f - (autoHide?.hidden?.value ?: 0f) }
                    .clipToBounds(),
            ) {
                MusicPlayerImage(
                    url = url,
                    contentDescription = null,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleY = -1f
                            alpha = 0.26f
                        },
                    placeholderType = PlaceholderType.SONG,
                    contentScale = ContentScale.Crop,
                    coilSizeOverride = artworkDecodeSize,
                )
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.Transparent,
                                    MaterialTheme.colorScheme.background,
                                ),
                            ),
                        ),
                )
            }
        }
    }
}
