package example.nucleus.ui.components.player.canvas

import dev.nucleusframework.window.tao.TaoOpenGlRenderContext
import example.nucleus.player.MpvLib
import org.jetbrains.skia.BackendTexture
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Image
import org.jetbrains.skia.SurfaceOrigin
import java.lang.foreign.MemorySegment
import java.util.logging.Logger
import kotlin.math.roundToInt

/**
 * Segunda instancia libmpv solo-vídeo que pinta en una textura GL propia adoptada
 * por el DirectContext de Skia de Tao.
 *
 * Todas las operaciones GL/mpv_render_* ocurren en el hilo de composición dentro de
 * `TaoOpenGlRenderContext.withContextCurrent`, tal como exige el contrato de Tao.
 * No toca el reproductor de audio ni crea hilos propios.
 */
internal class CanvasMpvRenderer private constructor(
    private val context: TaoOpenGlRenderContext,
) : AutoCloseable {

    private val log = Logger.getLogger("CanvasMpvRenderer")

    private var handle: MemorySegment? = null
    private var renderContext: MemorySegment? = null
    private var textureId = 0
    private var framebufferId = 0
    private var textureAdopted = false
    private var width = 0
    private var height = 0
    @Volatile
    private var image: Image? = null
    @Volatile
    private var released = false
    private var lastRenderErrorLoggedAt = 0L

    fun currentImage(): Image? = image

    fun setPaused(paused: Boolean) {
        if (released) return
        val h = handle ?: return
        runCatching {
            MpvLib.mpv_set_property_string(h, "pause", if (paused) "yes" else "no")
        }.onFailure { log.warning("Canvas mpv pause failed: ${it.message}") }
    }

    /**
     * Avanza el renderer un frame de Compose. Devuelve true cuando mpv pintó un frame nuevo
     * en la textura (para invalidar la fase de dibujo).
     */
    fun renderFrame(): Boolean {
        if (released) return false
        val ctx = renderContext ?: return false
        val h = handle ?: return false
        val rendered = context.withContextCurrent {
            if (released) return@withContextCurrent false
            if (image == null) {
                val size = queryVideoSize(h) ?: return@withContextCurrent false
                ensureTarget(size.first, size.second)
            }
            val flags = MpvLib.mpv_render_context_update(ctx)
            if ((flags and MpvLib.MPV_RENDER_UPDATE_FRAME) == 0L) return@withContextCurrent false
            val targetWidth = width
            val targetHeight = height
            if (targetWidth <= 0 || targetHeight <= 0 || framebufferId == 0) return@withContextCurrent false

            CanvasGlProcs.prepareForMpvRender()
            val savedState = CanvasGlProcs.bindFramebufferAndViewport(framebufferId, targetWidth, targetHeight)
            val rc = try {
                MpvLib.mpv_render_context_render_opengl(
                    ctx = ctx,
                    fbo = framebufferId,
                    width = targetWidth,
                    height = targetHeight,
                    // El FBO de mpv queda invertido verticalmente respecto al origen
                    // BOTTOM_LEFT con el que Skia adopta la textura; FLIP_Y lo corrige.
                    flipY = true,
                    blockForTargetTime = false,
                )
            } finally {
                CanvasGlProcs.restoreFramebufferAndViewport(savedState)
            }
            if (rc >= 0) {
                MpvLib.mpv_render_context_report_swap(ctx)
                true
            } else {
                val now = System.currentTimeMillis()
                if (now - lastRenderErrorLoggedAt > 5_000L) {
                    lastRenderErrorLoggedAt = now
                    log.warning("Canvas mpv render failed (rc=$rc)")
                }
                false
            }
        } ?: false
        return rendered
    }

    private fun queryVideoSize(h: MemorySegment): Pair<Int, Int>? {
        val displayWidth = MpvLib.mpv_get_property_int64(h, "dwidth") ?: 0L
        val displayHeight = MpvLib.mpv_get_property_int64(h, "dheight") ?: 0L
        if (displayWidth > 0L && displayHeight > 0L) {
            return displayWidth.toInt() to displayHeight.toInt()
        }
        val rawWidth = MpvLib.mpv_get_property_int64(h, "width") ?: 0L
        val rawHeight = MpvLib.mpv_get_property_int64(h, "height") ?: 0L
        if (rawWidth > 0L && rawHeight > 0L) {
            return rawWidth.toInt() to rawHeight.toInt()
        }
        return null
    }

    private fun ensureTarget(sourceWidth: Int, sourceHeight: Int) {
        // El Canvas se pinta a tamaño de pantalla (1:1 con el área visible, también
        // en HiDPI). Renderizar a resolución de origen y dejar que Skia lo estire
        // se veía borroso; mpv escala al tamaño de la textura con mejor filtro.
        val shortSide = minOf(sourceWidth, sourceHeight).toDouble().coerceAtLeast(1.0)
        val longSide = maxOf(sourceWidth, sourceHeight).toDouble().coerceAtLeast(1.0)
        var scale = (MAX_SHORT_SIDE / shortSide).coerceIn(0.25, MAX_UPSCALE)
        if (longSide * scale > MAX_LONG_SIDE) {
            scale = MAX_LONG_SIDE / longSide
        }
        var targetWidth = (sourceWidth * scale).roundToInt().coerceAtLeast(2)
        var targetHeight = (sourceHeight * scale).roundToInt().coerceAtLeast(2)
        if (targetWidth % 2 != 0) targetWidth += 1
        if (targetHeight % 2 != 0) targetHeight += 1

        val texture = CanvasGlProcs.createTexture(targetWidth, targetHeight)
        if (texture == 0) error("No se pudo crear la textura GL del Canvas")
        val framebuffer = CanvasGlProcs.createFramebuffer(texture)
        if (framebuffer == null) {
            CanvasGlProcs.deleteTexture(texture)
            error("Framebuffer GL incompleto para el Canvas")
        }
        try {
            val backendTexture = BackendTexture.makeGL(
                targetWidth,
                targetHeight,
                false,
                texture,
                CanvasGlProcs.GL_TEXTURE_2D,
                CanvasGlProcs.GL_RGBA8,
            )
            val adopted = Image.adoptTextureFrom(
                context.skiaContext,
                backendTexture,
                SurfaceOrigin.BOTTOM_LEFT,
                ColorType.RGBA_8888,
            )
            textureId = texture
            framebufferId = framebuffer
            textureAdopted = true
            width = targetWidth
            height = targetHeight
            image = adopted
            log.info("Canvas target ${targetWidth}x${targetHeight} (video ${sourceWidth}x${sourceHeight})")
        } catch (t: Throwable) {
            CanvasGlProcs.deleteFramebuffer(framebuffer)
            CanvasGlProcs.deleteTexture(texture)
            throw t
        }
    }

    override fun close() {
        if (released) return
        released = true
        val ctx = renderContext
        renderContext = null
        val h = handle
        handle = null
        val img = image
        image = null
        val framebuffer = framebufferId
        framebufferId = 0
        val texture = textureId
        textureId = 0
        val adopted = textureAdopted
        textureAdopted = false

        var cleanedInContext = false
        runCatching {
            val bound = context.withContextCurrent {
                ctx?.let { runCatching { MpvLib.mpv_render_context_free(it) } }
                if (framebuffer != 0) runCatching { CanvasGlProcs.deleteFramebuffer(framebuffer) }
                if (img != null) {
                    runCatching { img.close() }
                } else if (texture != 0 && !adopted) {
                    runCatching { CanvasGlProcs.deleteTexture(texture) }
                }
                true
            }
            cleanedInContext = bound == true
        }.onFailure { log.warning("Canvas GPU cleanup failed: ${it.message}") }

        if (!cleanedInContext) {
            ctx?.let { runCatching { MpvLib.mpv_render_context_free(it) } }
            img?.let { runCatching { it.close() } }
        }
        h?.let {
            runCatching { MpvLib.mpv_command(it, arrayOf("stop")) }
            runCatching { MpvLib.mpv_terminate_destroy(it) }
        }
    }

    private fun start(url: String) {
        val h = MpvLib.mpv_create() ?: error("mpv_create devolvió null")
        handle = h
        configureOptions(h)
        val initRc = MpvLib.mpv_initialize(h)
        if (initRc < 0) error("mpv_initialize falló (código $initRc)")
        val ctx = context.withContextCurrent {
            MpvLib.mpv_render_context_create_opengl(h, CanvasGlProcs.getProcAddressStub)
        }
        if (ctx == null || ctx.address() == 0L) {
            error("mpv_render_context_create OpenGL falló")
        }
        renderContext = ctx
        MpvLib.mpv_set_property_string(h, "pause", "yes")
        val commandRc = MpvLib.mpv_command(h, arrayOf("loadfile", url, "replace"))
        if (commandRc < 0) error("loadfile falló (rc=$commandRc)")
    }

    private fun configureOptions(h: MemorySegment) {
        MpvLib.mpv_set_option_string(h, "ytdl", "no")
        MpvLib.mpv_set_option_string(h, "vo", "libmpv")
        MpvLib.mpv_set_option_string(h, "video", "yes")
        MpvLib.mpv_set_option_string(h, "aid", "no")
        MpvLib.mpv_set_option_string(h, "ao", "null")
        MpvLib.mpv_set_option_string(h, "audio-display", "no")
        MpvLib.mpv_set_option_string(h, "osc", "no")
        MpvLib.mpv_set_option_string(h, "input-default-bindings", "no")
        MpvLib.mpv_set_option_string(h, "input-vo-keyboard", "no")
        MpvLib.mpv_set_option_string(h, "keep-open", "no")
        MpvLib.mpv_set_option_string(h, "loop-file", "inf")
        MpvLib.mpv_set_option_string(h, "hwdec", "no")
        // Escalado de alta calidad al llevar el Canvas a la textura de pantalla.
        MpvLib.mpv_set_option_string(h, "scale", "lanczos")
        MpvLib.mpv_set_option_string(h, "vd-lavc-dr", "yes")
        MpvLib.mpv_set_option_string(h, "video-timing-offset", "0")
        MpvLib.mpv_set_option_string(h, "cache", "yes")
        MpvLib.mpv_set_option_string(h, "cache-secs", "10")
        MpvLib.mpv_set_option_string(h, "demuxer-max-bytes", "16777216")
        MpvLib.mpv_set_option_string(h, "demuxer-max-back-bytes", "4194304")
        MpvLib.mpv_set_option_string(
            h,
            "user-agent",
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36",
        )
    }

    companion object {
        private const val MAX_SHORT_SIDE = 1440.0
        private const val MAX_LONG_SIDE = 2560.0
        private const val MAX_UPSCALE = 2.0
        private val log: Logger = Logger.getLogger("CanvasMpvRenderer")

        fun create(context: TaoOpenGlRenderContext, url: String): CanvasMpvRenderer? {
            val renderer = CanvasMpvRenderer(context)
            return try {
                renderer.start(url)
                renderer
            } catch (t: Throwable) {
                log.warning("Canvas renderer init failed: ${t.message}")
                renderer.close()
                null
            }
        }
    }
}
