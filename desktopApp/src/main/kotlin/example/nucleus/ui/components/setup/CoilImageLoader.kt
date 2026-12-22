package example.nucleus.ui.components

import coil3.ImageLoader
import coil3.PlatformContext
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import coil3.network.ktor3.KtorNetworkFetcherFactory
import coil3.request.CachePolicy
import coil3.request.crossfade
import example.nucleus.data.AppDirs
import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.HttpResponseValidator
import io.ktor.client.plugins.HttpTimeout
import io.ktor.http.contentLength
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.newFixedThreadPoolContext
import okio.Path.Companion.toPath
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.util.logging.Logger
import java.util.zip.CRC32

/**
 * Crea un [ImageLoader] optimizado con caché en memoria y en disco.
 */
object CoilSetup {

    // Pool de hilos dedicado para la obtención y decodificación de imágenes. Limitamos el despachador
    // IO global (`kotlinx.coroutines.io.parallelism`) por memoria; en sesiones largas ese pool se
    // satura con E/S bloqueante (resolución de streams, validaciones de URL de 8s, descargas), lo que
    // ahogaba a Coil y hacía que nuevas miniaturas dejaran de cargar mientras las en caché seguían
    // mostrándose. Aislar Coil en su propio pool soluciona esto sin elevar el límite global.
    @OptIn(DelicateCoroutinesApi::class)
    private val imageDispatcher = newFixedThreadPoolContext(4, "coil-io")

    /** Tope de respuesta de red para carátulas: más de 12 MiB se rechaza antes de
     *  decodificar, como el `ArtworkResponseSizeLimitInterceptor` de Metrolist. */
    private const val MAX_ARTWORK_BYTES = 12L * 1024 * 1024

    /** Loader singleton activo — permite evictar el memory cache en runtime sin acoplarse a Coil. */
    @Volatile
    private var activeLoader: ImageLoader? = null

    /** Libera los bitmaps decodificados en RAM. El disk cache los conserva, así que
     *  solo se pierde la copia en memoria; se usa al minimizar a bandeja / presión de memoria. */
    fun evictMemoryCache() {
        runCatching { activeLoader?.memoryCache?.clear() }
    }

    /** Vacía la caché de imágenes en disco (y memoria). Llamar desde corrutina. */
    suspend fun clearDiskCache() {
        runCatching { activeLoader?.diskCache?.clear() }
        runCatching { activeLoader?.memoryCache?.clear() }
    }

    /**
     * Cierra el ImageLoader (cancela peticiones y cierra la caché de disco) antes de un
     * halt(0): evita dejar escrituras de la caché a medias (entradas truncadas).
     */
    fun shutdown() {
        runCatching { activeLoader?.shutdown() }
    }

    private val sweepLogger = Logger.getLogger("CoilSetup")
    private val sweepScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /**
     * Barrido asíncrono de arranque: elimina las entradas truncadas de la caché de
     * disco (descargas cortadas). Esas entradas decodifican parcialmente sin error
     * en Skia —la carátula se ve cortada— y nunca disparan el reintento con
     * WRITE_ONLY de MusicPlayerImage. Se lanza antes de crear el ImageLoader.
     */
    fun sweepCorruptImageCacheAsync() {
        sweepScope.launch { runCatching { sweepCorruptImageCache(AppDirs.imageCacheDir) } }
    }

    internal fun sweepCorruptImageCache(dir: File): Int {
        if (!dir.isDirectory) return 0
        var removedEntries = 0
        dir.walkTopDown().forEach { file ->
            if (!file.isFile || !isTruncatedImage(file)) return@forEach
            val prefix = file.name.substringBeforeLast('.', file.name)
            val siblings = if ('.' in file.name) {
                dir.listFiles { f -> f.name.startsWith("$prefix.") }?.toList().orEmpty()
            } else {
                listOf(file)
            }
            siblings.forEach { if (it.delete()) removedEntries++ }
        }
        if (removedEntries > 0) {
            sweepLogger.info("Barrido de caché de imágenes: $removedEntries fichero(s) de entradas truncadas eliminados")
        }
        return removedEntries
    }

    private fun isTruncatedImage(file: File): Boolean = runCatching {
        val head = ByteArray(16)
        val read = file.inputStream().use { it.read(head) }
        if (read < 8) return false
        when {
            head[0] == 0x89.toByte() && head[1] == 'P'.code.toByte() -> isTruncatedPng(file)
            head[0] == 0xFF.toByte() && head[1] == 0xD8.toByte() -> isTruncatedJpeg(file)
            head[0] == 'R'.code.toByte() && head[1] == 'I'.code.toByte() &&
                head[8] == 'W'.code.toByte() -> isTruncatedWebp(file, head)
            head[0] == 'G'.code.toByte() && head[1] == 'I'.code.toByte() &&
                head[2] == 'F'.code.toByte() -> lastByte(file) != 0x3B.toByte()
            else -> false
        }
    }.getOrDefault(false)

    private fun isTruncatedJpeg(file: File): Boolean {
        val tailSize = minOf(file.length(), 4096L).toInt()
        if (tailSize < 2) return true
        val tail = ByteArray(tailSize)
        RandomAccessFile(file, "r").use { raf ->
            raf.seek(file.length() - tailSize)
            raf.readFully(tail)
        }
        return (0 until tailSize - 1).none { i -> tail[i] == 0xFF.toByte() && tail[i + 1] == 0xD9.toByte() }
    }

    private fun isTruncatedWebp(file: File, head: ByteArray): Boolean {
        val declared = (head[4].toLong() and 0xFF) or
            ((head[5].toLong() and 0xFF) shl 8) or
            ((head[6].toLong() and 0xFF) shl 16) or
            ((head[7].toLong() and 0xFF) shl 24)
        return declared + 8 != file.length()
    }

    private fun isTruncatedPng(file: File): Boolean {
        val data = file.readBytes()
        if (data.size < 8) return true
        var pos = 8
        var seenIend = false
        while (pos + 8 <= data.size) {
            val length = ((data[pos].toLong() and 0xFF) shl 24) or
                ((data[pos + 1].toLong() and 0xFF) shl 16) or
                ((data[pos + 2].toLong() and 0xFF) shl 8) or
                (data[pos + 3].toLong() and 0xFF)
            val type = data.copyOfRange(pos + 4, pos + 8)
            val end = pos + 8 + length + 4
            if (end > data.size) return true
            val crc = CRC32().apply {
                update(type)
                update(data, pos + 8, length.toInt())
            }.value
            val stored = ((data[pos + 8 + length.toInt()].toLong() and 0xFF) shl 24) or
                ((data[pos + 9 + length.toInt()].toLong() and 0xFF) shl 16) or
                ((data[pos + 10 + length.toInt()].toLong() and 0xFF) shl 8) or
                (data[pos + 11 + length.toInt()].toLong() and 0xFF)
            if (crc != stored) return true
            if (type.contentEquals(byteArrayOf('I'.code.toByte(), 'E'.code.toByte(), 'N'.code.toByte(), 'D'.code.toByte()))) {
                seenIend = true
                break
            }
            pos = end.toInt()
        }
        return !seenIend
    }

    private fun lastByte(file: File): Byte {
        if (file.length() == 0L) return 0
        val b = ByteArray(1)
        RandomAccessFile(file, "r").use { raf ->
            raf.seek(file.length() - 1)
            raf.readFully(b)
        }
        return b[0]
    }

    fun createImageLoader(
        context: PlatformContext,
        diskCacheMb: Long = 128L,
        memoryCacheMb: Long = 12L,
    ): ImageLoader {
        val cacheDir = AppDirs.imageCacheDir
        if (!cacheDir.exists()) cacheDir.mkdirs()

        return ImageLoader.Builder(context)
            .components {
                // Cliente propio: timeouts acotados y rechazo de respuestas gigantes.
                // Tiene prioridad sobre el fetcher por defecto del ServiceLoader.
                add(
                    KtorNetworkFetcherFactory(
                        httpClient = {
                            HttpClient(CIO) {
                                install(HttpTimeout) {
                                    connectTimeoutMillis = 10_000
                                    requestTimeoutMillis = 30_000
                                }
                                HttpResponseValidator {
                                    validateResponse { response ->
                                        val length = response.contentLength()
                                        if (length != null && length > MAX_ARTWORK_BYTES) {
                                            throw IOException("Carátula de $length bytes supera el tope de $MAX_ARTWORK_BYTES")
                                        }
                                    }
                                }
                            }
                        },
                    ),
                )
            }
            .fetcherCoroutineContext(imageDispatcher)
            .decoderCoroutineContext(imageDispatcher)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizeBytes(1024 * 1024 * memoryCacheMb)
                    .build()
            }
            .diskCachePolicy(CachePolicy.ENABLED)
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.absolutePath.toPath())
                    .maxSizeBytes(diskCacheMb * 1024 * 1024)
                    .build()
            }
            .crossfade(200)
            .build()
            .also { activeLoader = it }
    }
}
