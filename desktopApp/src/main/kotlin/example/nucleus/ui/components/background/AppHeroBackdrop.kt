package example.nucleus.ui.components.background

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import example.nucleus.ui.components.images.MusicPlayerImage
import example.nucleus.ui.components.images.PlaceholderType
import example.nucleus.ui.themes.LocalAppBackdrop

/** Alto del banner del artista en su pantalla (520 dp) + la titleBar (36 dp). */
const val ARTIST_BANNER_HEIGHT_DP = 520
const val TITLE_BAR_HEIGHT_DP = 36

/**
 * Imagen del backdrop global a todo el ancho, tras titleBar y rail: nace
 * arriba del todo (detras del chrome, que es transparente) y se funde al
 * scrollear hasta que el chrome recupera su superficie por defecto.
 */
@Composable
fun AppHeroBackdropLayer() {
    val backdrop = LocalAppBackdrop.current
    val url = backdrop.imageUrl
    val fraction = backdrop.scrollFraction.coerceIn(0f, 1f)
    if (!backdrop.active || url == null || fraction >= 1f) return
    val scrimBrush = rememberScrimBrush()
    val layerHeightPx = with(LocalDensity.current) {
        (ARTIST_BANNER_HEIGHT_DP + TITLE_BAR_HEIGHT_DP).dp.toPx()
    }
    Box(
        modifier = Modifier.fillMaxWidth()
            .height((ARTIST_BANNER_HEIGHT_DP + TITLE_BAR_HEIGHT_DP).dp),
    ) {
        MusicPlayerImage(
            url = url,
            contentDescription = null,
            modifier = Modifier.fillMaxSize().graphicsLayer {
                // La imagen sube con el contenido (no se funde fija): al
                // pasar el hero queda fuera por arriba del todo.
                translationY = -backdrop.scrollOffsetPx.coerceAtMost(layerHeightPx)
            },
            shape = RectangleShape,
            placeholderType = PlaceholderType.ARTIST,
            contentScale = ContentScale.Crop,
            alignment = androidx.compose.ui.Alignment.TopCenter,
            coilSizeOverride = 1200,
        )
        // Velo superior para que la titleBar se lea sobre la foto.
        Box(
            modifier = Modifier.fillMaxWidth().height(96.dp)
                .background(scrimBrush),
        )
    }
}

@Composable
private fun rememberScrimBrush(): Brush {
    val topAlpha = 0.35f
    return androidx.compose.runtime.remember {
        Brush.verticalGradient(
            listOf(Color.Black.copy(alpha = topAlpha), Color.Transparent),
        )
    }
}
