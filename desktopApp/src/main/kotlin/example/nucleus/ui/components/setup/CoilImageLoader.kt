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
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.newFixedThreadPoolContext
import okio.Path.Companion.toPath
import java.io.IOException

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
