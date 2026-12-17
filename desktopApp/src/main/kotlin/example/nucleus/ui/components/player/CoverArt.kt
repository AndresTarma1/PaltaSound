@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package example.nucleus.ui.components.player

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
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import example.nucleus.ui.components.images.MusicPlayerImage
import example.nucleus.ui.components.player.canvas.CanvasVideoSurface
import example.nucleus.ui.components.images.PlaceholderType
import example.nucleus.ui.themes.AppShapes

@Composable
fun CoverArt(
    url: String?,
    title: String,
    modifier: Modifier = Modifier,
    showShadow: Boolean = false,
    canvasUrl: String? = null,
    canvasPlaying: Boolean = false,
) {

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
        shape = AppShapes.small,
        tonalElevation = 3.dp,
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            MusicPlayerImage(
                url = url,
                contentDescription = title,
                modifier = Modifier
                    .fillMaxSize(),
                placeholderType = PlaceholderType.SONG,
                contentScale = ContentScale.Crop,
            )
            if (!canvasUrl.isNullOrBlank()) {
                CanvasVideoSurface(
                    url = canvasUrl,
                    playing = canvasPlaying,
                    modifier = Modifier.matchParentSize(),
                    contentScale = ContentScale.Crop,
                )
            }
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
    restScale: Float = 1.1f,
    canvasUrl: String? = null,
    canvasPlaying: Boolean = false,
) {
    val reflectionHeight = if (showReflection) 2.dp + coverSize * 0.22f else 0.dp
    val totalHeight = coverSize + reflectionHeight
    val pivotY = if (totalHeight.value > 0f) {
        (coverSize.value / 2f / totalHeight.value).coerceIn(0f, 1f)
    } else {
        0.5f
    }
    Column(
        modifier = Modifier.graphicsLayer {
            val hidden = autoHide?.hidden?.value ?: 0f
            val scale = 1f + (restScale - 1f) * hidden
            scaleX = scale
            scaleY = scale
            transformOrigin = TransformOrigin(0.5f, pivotY)
        },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CoverArt(
            url = url,
            title = title,
            modifier = modifier,
            showShadow = showShadow,
            canvasUrl = canvasUrl,
            canvasPlaying = canvasPlaying,
        )
        if (showReflection) {
            Spacer(Modifier.height(2.dp))
            Box(
                modifier = Modifier
                    .width(coverSize * 0.86f)
                    .height(coverSize * 0.22f)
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
