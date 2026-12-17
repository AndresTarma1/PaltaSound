package example.nucleus.ui.components.player.canvas

import example.nucleus.platform.Platform
import java.io.File
import java.lang.foreign.Arena
import java.lang.foreign.FunctionDescriptor
import java.lang.foreign.Linker
import java.lang.foreign.MemorySegment
import java.lang.foreign.SymbolLookup
import java.lang.foreign.ValueLayout
import java.lang.invoke.MethodHandle
import java.lang.invoke.MethodHandles
import java.lang.invoke.MethodType
import java.util.concurrent.ConcurrentHashMap

/**
 * Acceso GL/GLES mínimo para que la segunda instancia de libmpv pinte en una textura
 * adoptada por Skia a través del DirectContext de Tao (ANGLE en Windows, EGL en Linux).
 *
 * Los punteros se resuelven con eglGetProcAddress y se exponen a mpv mediante un upcall
 * FFM, de modo que no hace falta JNI ni una segunda GPU/contexto.
 */
internal object CanvasGlProcs {
    private val arena: Arena = Arena.ofShared()
    private val linker: Linker = Linker.nativeLinker()
    private val C_POINTER = ValueLayout.ADDRESS
    private val C_INT = ValueLayout.JAVA_INT
    private val C_CHAR = ValueLayout.JAVA_BYTE

    const val GL_TEXTURE_2D = 0x0DE1
    const val GL_RGBA = 0x1908
    const val GL_RGBA8 = 0x8058
    const val GL_UNSIGNED_BYTE = 0x1401
    const val GL_TEXTURE_MIN_FILTER = 0x2801
    const val GL_TEXTURE_MAG_FILTER = 0x2800
    const val GL_TEXTURE_WRAP_S = 0x2802
    const val GL_TEXTURE_WRAP_T = 0x2803
    const val GL_LINEAR = 0x2601
    const val GL_CLAMP_TO_EDGE = 0x812F
    const val GL_FRAMEBUFFER = 0x8D40
    const val GL_COLOR_ATTACHMENT0 = 0x8CE0
    const val GL_FRAMEBUFFER_COMPLETE = 0x8CD5
    const val GL_FRAMEBUFFER_BINDING = 0x8CA6
    const val GL_VIEWPORT = 0x0BA2
    const val GL_BLEND = 0x0BE2
    const val GL_SCISSOR_TEST = 0x0C11
    const val GL_DEPTH_TEST = 0x0B71
    const val GL_CULL_FACE = 0x0B44
    const val GL_STENCIL_TEST = 0x0B90
    const val GL_TEXTURE0 = 0x84C0

    data class SavedGlState(
        val framebuffer: Int,
        val viewport: IntArray,
    )

    private val eglGetProcAddress: MethodHandle = run {
        val address = resolveEglGetProcAddress()
        linker.downcallHandle(address, FunctionDescriptor.of(C_POINTER, C_POINTER))
    }

    private val procCache = ConcurrentHashMap<String, MemorySegment>()
    private val upcallArena: Arena = Arena.ofShared()

    val getProcAddressStub: MemorySegment = run {
        val resolver = MethodHandles.lookup().findStatic(
            CanvasGlProcResolver::class.java,
            "resolve",
            MethodType.methodType(
                MemorySegment::class.java,
                MemorySegment::class.java,
                MemorySegment::class.java,
            ),
        )
        linker.upcallStub(
            resolver,
            FunctionDescriptor.of(C_POINTER, C_POINTER, C_POINTER),
            upcallArena,
        )
    }

    private val glGenTextures: MethodHandle =
        bind("glGenTextures", null, FunctionDescriptor.ofVoid(C_INT, C_POINTER))
    private val glDeleteTextures: MethodHandle =
        bind("glDeleteTextures", null, FunctionDescriptor.ofVoid(C_INT, C_POINTER))
    private val glBindTexture: MethodHandle =
        bind("glBindTexture", null, FunctionDescriptor.ofVoid(C_INT, C_INT))
    private val glTexParameteri: MethodHandle =
        bind("glTexParameteri", null, FunctionDescriptor.ofVoid(C_INT, C_INT, C_INT))
    private val glTexImage2D: MethodHandle = bind(
        "glTexImage2D",
        null,
        FunctionDescriptor.ofVoid(C_INT, C_INT, C_INT, C_INT, C_INT, C_INT, C_INT, C_INT, C_POINTER),
    )
    private val glGetIntegerv: MethodHandle =
        bind("glGetIntegerv", null, FunctionDescriptor.ofVoid(C_INT, C_POINTER))
    private val glViewport: MethodHandle =
        bind("glViewport", null, FunctionDescriptor.ofVoid(C_INT, C_INT, C_INT, C_INT))
    private val glDisable: MethodHandle =
        bind("glDisable", null, FunctionDescriptor.ofVoid(C_INT))
    private val glActiveTexture: MethodHandle =
        bind("glActiveTexture", null, FunctionDescriptor.ofVoid(C_INT))

    private val glGenFramebuffers: MethodHandle =
        bind("glGenFramebuffers", "glGenFramebuffersOES", FunctionDescriptor.ofVoid(C_INT, C_POINTER))
    private val glDeleteFramebuffers: MethodHandle =
        bind("glDeleteFramebuffers", "glDeleteFramebuffersOES", FunctionDescriptor.ofVoid(C_INT, C_POINTER))
    private val glBindFramebuffer: MethodHandle =
        bind("glBindFramebuffer", "glBindFramebufferOES", FunctionDescriptor.ofVoid(C_INT, C_INT))
    private val glFramebufferTexture2D: MethodHandle =
        bind("glFramebufferTexture2D", "glFramebufferTexture2DOES", FunctionDescriptor.ofVoid(C_INT, C_INT, C_INT, C_INT, C_INT))
    private val glCheckFramebufferStatus: MethodHandle =
        bind("glCheckFramebufferStatus", "glCheckFramebufferStatusOES", FunctionDescriptor.of(C_INT, C_INT))

    internal fun lookupGlProc(name: String): MemorySegment {
        procCache[name]?.let { cached ->
            return if (cached.address() == 0L) MemorySegment.NULL else cached
        }
        val ptr = Arena.ofConfined().use { a ->
            eglGetProcAddress.invokeWithArguments(a.cString(name)) as MemorySegment
        }
        val result = if (ptr.address() == 0L) MemorySegment.NULL else MemorySegment.ofAddress(ptr.address())
        procCache[name] = result
        return result
    }

    private fun bind(primary: String, fallback: String?, descriptor: FunctionDescriptor): MethodHandle {
        val address = lookupGlProc(primary).takeIf { it.address() != 0L }
            ?: fallback?.let(::lookupGlProc)?.takeIf { it.address() != 0L }
            ?: error("GL symbol not found: $primary")
        return linker.downcallHandle(address, descriptor)
    }

    private fun resolveEglGetProcAddress(): MemorySegment {
        if (Platform.isWindows) {
            val windowsProc = runCatching { resolveEglFromLoadedModule() }.getOrNull()
            if (windowsProc != null && windowsProc.address() != 0L) return windowsProc
            for (name in listOf("libEGL.dll")) {
                val found = runCatching {
                    SymbolLookup.libraryLookup(name, arena).find("eglGetProcAddress").orElse(null)
                }.getOrNull()
                if (found != null && found.address() != 0L) return found
            }
            val dirs = buildList {
                val userDir = File(System.getProperty("user.dir", "."))
                add(userDir)
                add(File(userDir, "resources"))
                System.getProperty("compose.application.resources.dir")?.let { add(File(it)) }
            }
            for (dir in dirs) {
                val file = File(dir, "libEGL.dll")
                if (!file.isFile) continue
                val found = runCatching {
                    SymbolLookup.libraryLookup(file.absolutePath, arena)
                        .find("eglGetProcAddress")
                        .orElse(null)
                }.getOrNull()
                if (found != null && found.address() != 0L) return found
            }
        } else {
            for (name in listOf("libEGL.so.1", "libEGL.so")) {
                val found = runCatching {
                    SymbolLookup.libraryLookup(name, arena).find("eglGetProcAddress").orElse(null)
                }.getOrNull()
                if (found != null && found.address() != 0L) return found
            }
            val found = runCatching {
                linker.defaultLookup().find("eglGetProcAddress").orElse(null)
            }.getOrNull()
            if (found != null && found.address() != 0L) return found
        }
        error("eglGetProcAddress no disponible")
    }

    private fun resolveEglFromLoadedModule(): MemorySegment? {
        val kernel32 = SymbolLookup.libraryLookup("kernel32.dll", arena)
        val getModuleHandleW = linker.downcallHandle(
            kernel32.find("GetModuleHandleW").orElseThrow(),
            FunctionDescriptor.of(C_POINTER, C_POINTER),
        )
        val getProcAddress = linker.downcallHandle(
            kernel32.find("GetProcAddress").orElseThrow(),
            FunctionDescriptor.of(C_POINTER, C_POINTER, C_POINTER),
        )
        val module = getModuleHandleW.invokeWithArguments(wideString("libEGL.dll")) as MemorySegment
        if (module.address() == 0L) return null
        val proc = Arena.ofConfined().use { a ->
            getProcAddress.invokeWithArguments(module, a.cString("eglGetProcAddress")) as MemorySegment
        }
        return if (proc.address() == 0L) null else proc
    }

    private fun wideString(text: String): MemorySegment {
        val bytes = (text + "\u0000").toByteArray(Charsets.UTF_16LE)
        val segment = arena.allocate(bytes.size.toLong(), 2L)
        for (i in bytes.indices) segment.set(C_CHAR, i.toLong(), bytes[i])
        return segment
    }

    fun createTexture(width: Int, height: Int): Int {
        return Arena.ofConfined().use { a ->
            val out = a.allocate(C_INT)
            glGenTextures.invokeWithArguments(1, out)
            val texture = out.get(C_INT, 0L)
            if (texture == 0) return@use 0
            glBindTexture.invokeWithArguments(GL_TEXTURE_2D, texture)
            glTexParameteri.invokeWithArguments(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR)
            glTexParameteri.invokeWithArguments(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR)
            glTexParameteri.invokeWithArguments(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE)
            glTexParameteri.invokeWithArguments(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE)
            glTexImage2D.invokeWithArguments(
                GL_TEXTURE_2D,
                0,
                GL_RGBA,
                width,
                height,
                0,
                GL_RGBA,
                GL_UNSIGNED_BYTE,
                MemorySegment.NULL,
            )
            glBindTexture.invokeWithArguments(GL_TEXTURE_2D, 0)
            texture
        }
    }

    fun deleteTexture(texture: Int) {
        if (texture == 0) return
        Arena.ofConfined().use { a ->
            val out = a.allocate(C_INT).also { it.set(C_INT, 0L, texture) }
            glDeleteTextures.invokeWithArguments(1, out)
        }
    }

    fun createFramebuffer(texture: Int): Int? {
        return Arena.ofConfined().use { a ->
            val out = a.allocate(C_INT)
            glGenFramebuffers.invokeWithArguments(1, out)
            val framebuffer = out.get(C_INT, 0L)
            if (framebuffer == 0) return@use null
            glBindFramebuffer.invokeWithArguments(GL_FRAMEBUFFER, framebuffer)
            glFramebufferTexture2D.invokeWithArguments(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, texture, 0)
            val status = glCheckFramebufferStatus.invokeWithArguments(GL_FRAMEBUFFER) as Int
            glBindFramebuffer.invokeWithArguments(GL_FRAMEBUFFER, 0)
            if (status != GL_FRAMEBUFFER_COMPLETE) {
                val p = a.allocate(C_INT).also { it.set(C_INT, 0L, framebuffer) }
                glDeleteFramebuffers.invokeWithArguments(1, p)
                null
            } else {
                framebuffer
            }
        }
    }

    fun deleteFramebuffer(framebuffer: Int) {
        if (framebuffer == 0) return
        Arena.ofConfined().use { a ->
            val out = a.allocate(C_INT).also { it.set(C_INT, 0L, framebuffer) }
            glDeleteFramebuffers.invokeWithArguments(1, out)
        }
    }

    /**
     * mpv's OpenGL renderer expects GL state close to the defaults (docs in render_gl.h):
     * scissor/blend/depth/cull test disabled. Skia resets its state cache after
     * withContextCurrent, so it will reapply what it needs for the scene draw.
     */
    fun prepareForMpvRender() {
        glDisable.invokeWithArguments(GL_BLEND)
        glDisable.invokeWithArguments(GL_SCISSOR_TEST)
        glDisable.invokeWithArguments(GL_DEPTH_TEST)
        glDisable.invokeWithArguments(GL_CULL_FACE)
        glDisable.invokeWithArguments(GL_STENCIL_TEST)
        glActiveTexture.invokeWithArguments(GL_TEXTURE0)
        glBindTexture.invokeWithArguments(GL_TEXTURE_2D, 0)
    }

    fun bindFramebufferAndViewport(framebuffer: Int, width: Int, height: Int): SavedGlState {
        return Arena.ofConfined().use { a ->
            val fboOut = a.allocate(C_INT)
            val viewportOut = a.allocate(C_INT, 4)
            glGetIntegerv.invokeWithArguments(GL_FRAMEBUFFER_BINDING, fboOut)
            glGetIntegerv.invokeWithArguments(GL_VIEWPORT, viewportOut)
            val viewport = IntArray(4) { index -> viewportOut.get(C_INT, index * 4L) }
            glBindFramebuffer.invokeWithArguments(GL_FRAMEBUFFER, framebuffer)
            glViewport.invokeWithArguments(0, 0, width, height)
            SavedGlState(fboOut.get(C_INT, 0L), viewport)
        }
    }

    fun restoreFramebufferAndViewport(state: SavedGlState) {
        Arena.ofConfined().use { a ->
            glBindFramebuffer.invokeWithArguments(GL_FRAMEBUFFER, state.framebuffer)
            glViewport.invokeWithArguments(state.viewport[0], state.viewport[1], state.viewport[2], state.viewport[3])
        }
    }

    private fun Arena.cString(text: String): MemorySegment {
        val bytes = text.toByteArray(Charsets.UTF_8)
        val seg = allocate(bytes.size + 1L)
        for (i in bytes.indices) seg.set(C_CHAR, i.toLong(), bytes[i])
        seg.set(C_CHAR, bytes.size.toLong(), 0)
        return seg
    }
}

/** Upcall C que mpv invoca para resolver los entry points GL de su renderer OpenGL. */
internal object CanvasGlProcResolver {
    @JvmStatic
    fun resolve(ctx: MemorySegment, name: MemorySegment): MemorySegment {
        val procName = runCatching { name.reinterpret(256L).getString(0L) }.getOrNull()
            ?: return MemorySegment.NULL
        return CanvasGlProcs.lookupGlProc(procName)
    }
}
