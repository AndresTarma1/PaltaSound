package example.nucleus.ui.components.player.canvas

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.skiaCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.IntSize
import dev.nucleusframework.window.tao.TaoOpenGlRenderContext
import dev.nucleusframework.window.tao.rememberTaoGpuRenderContext
import kotlinx.coroutines.isActive
import org.jetbrains.skia.FilterMipmap
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.MipmapMode
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import java.util.logging.Logger
import kotlin.math.roundToInt

private const val FIRST_FRAME_TIMEOUT_NANOS = 12_000_000_000L

/** Cada cuánto se publica un frame al fondo ambiental: ~11 fps, suficiente para un blur. */
private const val AMBIENT_PUBLISH_INTERVAL_NANOS = 90_000_000L

/**
 * Superficie de Canvas animado para Now Playing.
 *
 * Solo se compone cuando hay una URL de Canvas (el ajuste está activado y el resolvedor
 * encontró vídeo). Usa el TaoGpuRenderContext de la escena para que una segunda instancia
 * de libmpv pinte directamente en una textura que Skia muestrea sin copias por frame.
 */
@Composable
fun CanvasVideoSurface(
    url: String?,
    playing: Boolean,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
) {
    if (url.isNullOrBlank()) return
    val renderContext = rememberTaoGpuRenderContext() ?: return
    val glContext = renderContext as? TaoOpenGlRenderContext ?: return
    key(glContext, url) {
        CanvasVideoSurfaceActive(
            glContext = glContext,
            url = url,
            playing = playing,
            modifier = modifier,
            contentScale = contentScale,
        )
    }
}

@Composable
private fun CanvasVideoSurfaceActive(
    glContext: TaoOpenGlRenderContext,
    url: String,
    playing: Boolean,
    modifier: Modifier,
    contentScale: ContentScale,
) {
    val log = remember { Logger.getLogger("CanvasVideoSurface") }
    var failed by remember(url) { mutableStateOf(false) }
    if (failed) return

    val renderer = remember(glContext, url) {
        runCatching { CanvasMpvRenderer.create(glContext, url) }
            .onFailure { log.warning("Canvas renderer unavailable: ${it.message}") }
            .getOrNull()
    }
    if (renderer == null) return

    val ambientFrame = LocalCanvasAmbientFrame.current
    val frameStamp = remember(renderer) { mutableLongStateOf(0L) }
    DisposableEffect(renderer) {
        onDispose {
            renderer.close()
            ambientFrame?.clear()
        }
    }

    LaunchedEffect(renderer, playing) {
        renderer.setPaused(!playing)
        if (!playing) return@LaunchedEffect
        val startedAtNanos = System.nanoTime()
        var gotFrame = false
        var lastAmbientPublishNanos = 0L
        while (isActive) {
            var rendered = false
            withFrameNanos { rendered = renderer.renderFrame() }
            if (rendered) {
                gotFrame = true
                frameStamp.longValue = frameStamp.longValue + 1L
                val target = ambientFrame
                if (target != null) {
                    val now = System.nanoTime()
                    if (lastAmbientPublishNanos == 0L ||
                        now - lastAmbientPublishNanos >= AMBIENT_PUBLISH_INTERVAL_NANOS
                    ) {
                        lastAmbientPublishNanos = now
                        renderer.currentImage()?.let(target::publish)
                    }
                }
            } else if (!gotFrame && System.nanoTime() - startedAtNanos > FIRST_FRAME_TIMEOUT_NANOS) {
                log.warning("Canvas watchdog: no video frame within 12s; falling back to static cover")
                failed = true
                ambientFrame?.clear()
                break
            }
        }
    }

    Box(
        modifier = modifier.drawBehind {
            // Leer el stamp registra la dependencia de dibujo: cada frame nuevo de mpv
            // invalida el draw sin recomponer todo el árbol.
            val stamp = frameStamp.longValue
            if (stamp == 0L) return@drawBehind
            val image = renderer.currentImage() ?: return@drawBehind
            drawCanvasImage(image, contentScale)
        }
    )
}

private fun DrawScope.drawCanvasImage(image: Image, contentScale: ContentScale) {
    val imageWidth = image.width.toFloat()
    val imageHeight = image.height.toFloat()
    if (imageWidth <= 0f || imageHeight <= 0f) return
    val srcRect = Rect(0f, 0f, imageWidth, imageHeight)
    val scale = contentScale.computeScaleFactor(Size(imageWidth, imageHeight), size)
    val scaledWidth = imageWidth * scale.scaleX
    val scaledHeight = imageHeight * scale.scaleY
    val offset = Alignment.Center.align(
        IntSize(scaledWidth.roundToInt(), scaledHeight.roundToInt()),
        IntSize(size.width.roundToInt(), size.height.roundToInt()),
        layoutDirection,
    )
    val dstRect = Rect.makeXYWH(offset.x.toFloat(), offset.y.toFloat(), scaledWidth, scaledHeight)
    val sampling: SamplingMode = FilterMipmap(FilterMode.LINEAR, MipmapMode.NONE)
    clipRect {
        drawIntoCanvas { canvas ->
            canvas.skiaCanvas.drawImageRect(image, srcRect, dstRect, sampling, null, true)
        }
    }
}
