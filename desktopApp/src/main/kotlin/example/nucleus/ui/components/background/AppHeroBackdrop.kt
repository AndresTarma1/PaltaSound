package example.nucleus.ui.components.background

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import example.nucleus.ui.components.images.MusicPlayerImage
import example.nucleus.ui.components.images.PlaceholderType
import example.nucleus.ui.themes.LocalAppBackdrop

/** Alto del banner del artista en su pantalla (520 dp). */
const val ARTIST_BANNER_HEIGHT_DP = 520

/**
 * Imagen del backdrop global a todo el ancho, tras titleBar y rail: nace
 * arriba del todo (detras del chrome, que es transparente) y sube con el
 * contenido al scrollear, con sus mismos gradientes (fundido inferior a
 * surface y sombra izquierda para el texto) viajando con la foto, para que
 * rail, titleBar y contenido se vean con el mismo tratamiento sin costuras.
 */
@Composable
fun AppHeroBackdropLayer(modifier: Modifier = Modifier) {
    val backdrop = LocalAppBackdrop.current
    val url = backdrop.imageUrl
    val fraction = backdrop.scrollFraction.coerceIn(0f, 1f)
    if (!backdrop.active || url == null || fraction >= 1f) return
    val surfaceColor = MaterialTheme.colorScheme.background
    val layerHeightPx = with(LocalDensity.current) { ARTIST_BANNER_HEIGHT_DP.dp.toPx() }
    val verticalBrush = remember(surfaceColor) {
        Brush.verticalGradient(
            colorStops = arrayOf(
                0.00f to Color.Transparent,
                0.28f to Color.Transparent,
                0.52f to surfaceColor.copy(alpha = 0.20f),
                0.70f to surfaceColor.copy(alpha = 0.62f),
                0.84f to surfaceColor.copy(alpha = 0.88f),
                1.00f to surfaceColor,
            ),
        )
    }
    val horizontalBrush = remember {
        Brush.horizontalGradient(
            colorStops = arrayOf(
                0.00f to Color.Black.copy(alpha = 0.55f),
                1.00f to Color.Transparent,
            ),
        )
    }
    val scrimBrush = remember {
        Brush.verticalGradient(
            listOf(Color.Black.copy(alpha = 0.35f), Color.Transparent),
        )
    }
    BoxWithConstraints(
        modifier = modifier.fillMaxWidth()
            .height(ARTIST_BANNER_HEIGHT_DP.dp),
    ) {
        // Mismo calculo que el banner del artista: lado mayor en px reales, tope 1200.
        val bannerSizePx = with(LocalDensity.current) {
            maxOf(maxWidth.toPx().toInt(), ARTIST_BANNER_HEIGHT_DP.dp.roundToPx())
        }.coerceIn(384, 1200)
        Box(
            modifier = Modifier.fillMaxSize().graphicsLayer {
                // La foto y sus gradientes suben juntos con el scroll.
                translationY = -backdrop.scrollOffsetPx.coerceAtMost(layerHeightPx)
            },
        ) {
            MusicPlayerImage(
                url = url,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                shape = RectangleShape,
                placeholderType = PlaceholderType.ARTIST,
                contentScale = ContentScale.Crop,
                alignment = androidx.compose.ui.Alignment.TopCenter,
                coilSizeOverride = bannerSizePx,
            )
            Box(modifier = Modifier.fillMaxSize().background(verticalBrush))
            Box(modifier = Modifier.fillMaxSize().background(horizontalBrush))
        }
        // Velo superior fijo para que la titleBar se lea sobre la foto.
        Box(
            modifier = Modifier.fillMaxWidth().height(96.dp)
                .background(scrimBrush),
        )
    }
}
