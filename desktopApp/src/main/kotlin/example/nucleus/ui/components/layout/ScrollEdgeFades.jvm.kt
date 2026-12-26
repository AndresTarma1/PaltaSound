package example.nucleus.ui.components.layout

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import example.nucleus.ui.themes.expressiveFadeTween
import example.nucleus.utils.LocalAnimationsEnabled

private val VerticalScrollEdgeFadeHeight = 56.dp

/**
 * Desvanecido de los bordes superior e inferior de listas y cuadrículas con
 * scroll vertical (mismo lenguaje que [HorizontalScrollEdgeFades]):
 *  - arriba: aparece cuando la lista ya se desplazó y queda contenido oculto.
 *  - abajo: aparece mientras quedan elementos fuera del viewport.
 *
 * [topFadeEnabled] permite desactivar solo el borde superior en listas con una
 * cabecera fija/sticky que ya tapa y separa el contenido (Playlist/Álbum
 * compactos). Las cabeceras fijas con difuminado propio (búsqueda) pueden
 * desactivar el superior del mismo modo.
 */
@Composable
fun BoxScope.VerticalScrollEdgeFades(
    state: LazyListState,
    topFadeEnabled: Boolean = true,
    bottomFadeEnabled: Boolean = true,
) {
    val canScrollBackward by remember(state) { derivedStateOf { state.canScrollBackward } }
    val canScrollForward by remember(state) { derivedStateOf { state.canScrollForward } }
    VerticalScrollEdgeFadeLayer(
        canScrollBackward = canScrollBackward,
        canScrollForward = canScrollForward,
        topFadeEnabled = topFadeEnabled,
        bottomFadeEnabled = bottomFadeEnabled,
    )
}

@Composable
fun BoxScope.VerticalScrollEdgeFades(
    state: LazyGridState,
    topFadeEnabled: Boolean = true,
    bottomFadeEnabled: Boolean = true,
) {
    val canScrollBackward by remember(state) { derivedStateOf { state.canScrollBackward } }
    val canScrollForward by remember(state) { derivedStateOf { state.canScrollForward } }
    VerticalScrollEdgeFadeLayer(
        canScrollBackward = canScrollBackward,
        canScrollForward = canScrollForward,
        topFadeEnabled = topFadeEnabled,
        bottomFadeEnabled = bottomFadeEnabled,
    )
}

@Composable
private fun BoxScope.VerticalScrollEdgeFadeLayer(
    canScrollBackward: Boolean,
    canScrollForward: Boolean,
    topFadeEnabled: Boolean,
    bottomFadeEnabled: Boolean,
) {
    val background = MaterialTheme.colorScheme.background
    val animationsEnabled = LocalAnimationsEnabled.current
    val fadeSpec = if (animationsEnabled) expressiveFadeTween() else snap()
    val topAlpha by animateFloatAsState(
        targetValue = if (topFadeEnabled && canScrollBackward) 1f else 0f,
        animationSpec = fadeSpec,
        label = "verticalScrollTopFade",
    )
    val bottomAlpha by animateFloatAsState(
        targetValue = if (bottomFadeEnabled && canScrollForward) 1f else 0f,
        animationSpec = fadeSpec,
        label = "verticalScrollBottomFade",
    )
    val topBrush = remember(background) {
        Brush.verticalGradient(
            colorStops = arrayOf(
                0f to background,
                0.55f to background.copy(alpha = 0.42f),
                1f to background.copy(alpha = 0f),
            ),
        )
    }
    val bottomBrush = remember(background) {
        Brush.verticalGradient(
            colorStops = arrayOf(
                0f to background.copy(alpha = 0f),
                0.45f to background.copy(alpha = 0.42f),
                1f to background,
            ),
        )
    }

    Box(modifier = Modifier.matchParentSize()) {
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(VerticalScrollEdgeFadeHeight)
                .graphicsLayer { alpha = topAlpha }
                .background(topBrush),
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(VerticalScrollEdgeFadeHeight)
                .graphicsLayer { alpha = bottomAlpha }
                .background(bottomBrush),
        )
    }
}

/**
 * Variante enmascarada de los desvanecidos verticales: funde el contenido de la
 * lista a transparente (`BlendMode.DstIn`) en vez de pintar el color de fondo.
 * Necesaria cuando la lista vive sobre una superficie transparente (p. ej. la
 * cola de Now Playing sobre el fondo ambiental): un degradado al color de
 * `background` se vería como una banda opaca sobre el ambiente.
 *
 * Aplicar directamente al scrollable (LazyColumn/LazyVerticalGrid), no a un
 * contenedor que incluya el scrollbar.
 */
@Composable
fun Modifier.verticalScrollEdgeFadeMask(
    state: LazyListState,
    topFadeEnabled: Boolean = true,
    bottomFadeEnabled: Boolean = true,
): Modifier {
    val animationsEnabled = LocalAnimationsEnabled.current
    val fadeSpec = if (animationsEnabled) expressiveFadeTween() else snap()
    val canScrollBackward by remember(state) { derivedStateOf { state.canScrollBackward } }
    val canScrollForward by remember(state) { derivedStateOf { state.canScrollForward } }
    val topFade by animateFloatAsState(
        targetValue = if (topFadeEnabled && canScrollBackward) 1f else 0f,
        animationSpec = fadeSpec,
        label = "verticalScrollTopFadeMask",
    )
    val bottomFade by animateFloatAsState(
        targetValue = if (bottomFadeEnabled && canScrollForward) 1f else 0f,
        animationSpec = fadeSpec,
        label = "verticalScrollBottomFadeMask",
    )
    val fadeHeightPx = with(LocalDensity.current) { VerticalScrollEdgeFadeHeight.toPx() }

    return this
        .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
        .drawWithContent {
            drawContent()
            if (size.height <= 0f || fadeHeightPx <= 0f) return@drawWithContent
            val bandHeight = minOf(fadeHeightPx, size.height)

            // El canal alfa del degradado actúa como multiplicador del contenido
            // (DstIn): visibility = 1 - progreso * formaDelFade, con la misma
            // curva que el degradado pintado para que ambos se vean igual.
            val top = topFade
            if (top > 0.001f) {
                drawRect(
                    brush = Brush.verticalGradient(
                        colorStops = arrayOf(
                            0f to Color.Black.copy(alpha = 1f - top),
                            0.55f to Color.Black.copy(alpha = 1f - 0.42f * top),
                            1f to Color.Black,
                        ),
                        startY = 0f,
                        endY = bandHeight,
                    ),
                    blendMode = BlendMode.DstIn,
                )
            }
            val bottom = bottomFade
            if (bottom > 0.001f) {
                drawRect(
                    brush = Brush.verticalGradient(
                        colorStops = arrayOf(
                            0f to Color.Black,
                            0.45f to Color.Black.copy(alpha = 1f - 0.42f * bottom),
                            1f to Color.Black.copy(alpha = 1f - bottom),
                        ),
                        startY = size.height - bandHeight,
                        endY = size.height,
                    ),
                    blendMode = BlendMode.DstIn,
                )
            }
        }
}
