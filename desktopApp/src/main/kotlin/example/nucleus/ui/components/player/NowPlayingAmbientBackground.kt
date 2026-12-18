package example.nucleus.ui.components.player

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.skiaCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import example.nucleus.data.repository.BackgroundStyle
import example.nucleus.ui.components.artwork.LocalArtworkColors
import example.nucleus.ui.components.player.canvas.LocalCanvasAmbientFrame
import example.nucleus.ui.themes.LocalHighContrast
import example.nucleus.ui.themes.expressiveEasing
import example.nucleus.ui.themes.LocalReduceTransparency
import example.nucleus.utils.LocalAnimationsEnabled
import example.nucleus.utils.LocalUserPreferences
import org.jetbrains.skia.FilterMipmap
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageFilter
import org.jetbrains.skia.MipmapMode
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect as SkiaRect
import kotlin.math.roundToInt

/**
 * Fondo ambiental de Now Playing: la base del tema con resplandores de la paleta
 * (primario, terciario, secundario) a la deriva, como el fullscreen de Sonora.
 *
 * Solo se pinta cuando el fondo de la app NO es la portada difuminada: en ese modo el
 * ambiente ya lo pone la carátula y estos orbes (que salen de la paleta del tema, no de
 * la portada) lo taparían y desentonarían. Con fondo plano o degradado sí se dibuja,
 * porque ahí no hay nada que concordar.
 *
 * No es un blur de la carátula sino orbes radiales que se mueven despacio: cuesta una
 * fracción del blur real y nunca toca layout. Con animaciones desactivadas queda fijo.
 * El velo de fondo apaga los orbes por igual en tema claro y oscuro para que el texto
 * siempre se lea.
 */
@Composable
fun NowPlayingAmbientBackground(
    isPlaying: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val animationsEnabled = LocalAnimationsEnabled.current
    val backgroundStyle by LocalUserPreferences.current.appBackgroundStyle
        .collectAsState(BackgroundStyle.SOLID_COLOR)
    val reduceTransparency = LocalReduceTransparency.current
    val highContrast = LocalHighContrast.current

    if (reduceTransparency || highContrast) {
        Box(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background))
        return
    }

    // El fondo difuminado de la app ya es el ambiente: no redibujar encima.
    if (backgroundStyle == BackgroundStyle.BLURRED_COVER) return

    // Frame real del Canvas de la portada, desenfocado y ampliado como capa de
    // ambiente. Se comparte la textura del renderer de la carátula (no se crea
    // otro decoder) y se actualiza a ~11 fps; el blur se dibuja en la GPU.
    val canvasFrame = LocalCanvasAmbientFrame.current
    val blurSigma = with(LocalDensity.current) { 34.dp.toPx() }
    val ambientBlur = remember(blurSigma) {
        ImageFilter.makeBlur(blurSigma, blurSigma, FilterTileMode.CLAMP)
    }
    val ambientPaint = remember(ambientBlur) {
        Paint().apply {
            imageFilter = ambientBlur
            setAlphaf(0.62f)
        }
    }
    DisposableEffect(ambientPaint, ambientBlur) {
        onDispose {
            runCatching { ambientPaint.close() }
            runCatching { ambientBlur.close() }
        }
    }

    val dark = scheme.background.luminance() < 0.5f
    // En claro los orbes van mas apagados: el fondo ya es luminoso y el contraste lo
    // da el texto, no el velo. Valores contenidos a proposito: esto es un lavado de
    // fondo, no focos; el velo los apaga otro tanto por encima.
    val glowAlpha = if (dark) 0.24f else 0.15f
    val veilAlpha = if (dark) 0.42f else 0.48f

    // Tres fases desincronizadas para que el movimiento no se lea como un bucle.
    // Solo animan mientras suena: en pausa la transición se dispone y la escena
    // queda idle para que el reclaim de GPU de Tao pueda actuar.
    val phases = if (animationsEnabled && isPlaying) ambientPhases() else Triple(0.5f, 0.5f, 0.5f)
    val (pa, pb, pc) = phases

    // Si la paleta de la portada está lista, los orbes toman sus colores para que el
    // ambiente cambie con cada canción (con crossfade si hay animaciones).
    val artwork = LocalArtworkColors.current
    val colorSpec = if (animationsEnabled) {
        tween<Color>(durationMillis = 700, easing = expressiveEasing)
    } else {
        snap()
    }
    val orb1Color by animateColorAsState(
        targetValue = if (artwork.resolved) artwork.vibrant else scheme.tertiary,
        animationSpec = colorSpec,
        label = "ambient_orb_1",
    )
    val orb2Color by animateColorAsState(
        targetValue = if (artwork.resolved) artwork.dominant else scheme.primary,
        animationSpec = colorSpec,
        label = "ambient_orb_2",
    )
    val orb3Color by animateColorAsState(
        targetValue = if (artwork.resolved) artwork.muted else scheme.secondary,
        animationSpec = colorSpec,
        label = "ambient_orb_3",
    )
    val orb4Color by animateColorAsState(
        targetValue = if (artwork.resolved) artwork.vibrant else scheme.primary,
        animationSpec = colorSpec,
        label = "ambient_orb_4",
    )

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val widthPx = with(density) { maxWidth.toPx() }
        val heightPx = with(density) { maxHeight.toPx() }
        val unit = minOf(widthPx, heightPx).coerceAtLeast(1f)

        Box(modifier = Modifier.fillMaxSize().background(scheme.background))

        if (canvasFrame != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawBehind {
                        if (canvasFrame.stamp <= 0L) return@drawBehind
                        val image = canvasFrame.image ?: return@drawBehind
                        drawBlurredAmbientFrame(image, ambientPaint)
                    },
            )
        }

        // Violeta arriba-izquierda, magenta a la derecha, azul abajo-derecha: la misma
        // composición de resplandores de la referencia. Diametros contenidos para que el
        // centro quede oscuro y el resplandor viva en los bordes.
        AmbientOrb(
            color = orb1Color,
            alpha = glowAlpha,
            diameterPx = unit * 0.95f,
            centerX = widthPx * (0.08f + (pa - 0.5f) * 0.12f),
            centerY = heightPx * (0.10f + (pb - 0.5f) * 0.10f),
        )
        AmbientOrb(
            color = orb2Color,
            alpha = glowAlpha * 0.85f,
            diameterPx = unit * 1.05f,
            centerX = widthPx * (0.88f + (pb - 0.5f) * 0.12f),
            centerY = heightPx * (0.32f + (pc - 0.5f) * 0.12f),
        )
        AmbientOrb(
            color = orb3Color,
            alpha = glowAlpha,
            diameterPx = unit * 0.9f,
            centerX = widthPx * (0.82f + (pc - 0.5f) * 0.12f),
            centerY = heightPx * (0.92f + (pa - 0.5f) * 0.10f),
        )
        AmbientOrb(
            color = orb4Color,
            alpha = glowAlpha * 0.45f,
            diameterPx = unit * 0.75f,
            centerX = widthPx * (0.10f + (pc - 0.5f) * 0.10f),
            centerY = heightPx * (0.90f + (pb - 0.5f) * 0.08f),
        )

        // Velo plano del fondo: apaga los orbes sin teñir, en ambos temas.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(scheme.background.copy(alpha = veilAlpha)),
        )
    }
}

@Composable
private fun ambientPhases(): Triple<Float, Float, Float> {
    val transition = rememberInfiniteTransition(label = "now_playing_ambient")
    val a by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(16000),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "ambient_a",
    )
    val b by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(21000),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "ambient_b",
    )
    val c by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(26000),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "ambient_c",
    )
    return Triple(a, b, c)
}

@Composable
private fun AmbientOrb(
    color: Color,
    alpha: Float,
    diameterPx: Float,
    centerX: Float,
    centerY: Float,
) {
    val density = LocalDensity.current
    val diameter: Dp = with(density) { diameterPx.toDp() }
    Box(
        modifier = Modifier
            .size(diameter)
            .offset {
                IntOffset(
                    (centerX - diameterPx / 2f).roundToInt(),
                    (centerY - diameterPx / 2f).roundToInt(),
                )
            }
            .background(
                Brush.radialGradient(
                    colors = listOf(color.copy(alpha = alpha), Color.Transparent),
                ),
            ),
    )
}

private fun DrawScope.drawBlurredAmbientFrame(image: Image, paint: Paint) {
    val imageWidth = image.width.toFloat()
    val imageHeight = image.height.toFloat()
    if (imageWidth <= 0f || imageHeight <= 0f || size.width <= 0f || size.height <= 0f) return
    val srcRect = SkiaRect(0f, 0f, imageWidth, imageHeight)
    val scale = ContentScale.Crop.computeScaleFactor(Size(imageWidth, imageHeight), size)
    val scaledWidth = imageWidth * scale.scaleX
    val scaledHeight = imageHeight * scale.scaleY
    val offset = Alignment.Center.align(
        IntSize(scaledWidth.roundToInt(), scaledHeight.roundToInt()),
        IntSize(size.width.roundToInt(), size.height.roundToInt()),
        layoutDirection,
    )
    val dstRect = SkiaRect.makeXYWH(offset.x.toFloat(), offset.y.toFloat(), scaledWidth, scaledHeight)
    val sampling = FilterMipmap(FilterMode.LINEAR, MipmapMode.NONE)
    clipRect {
        drawIntoCanvas { canvas ->
            canvas.skiaCanvas.drawImageRect(image, srcRect, dstRect, sampling, paint, true)
        }
    }
}
