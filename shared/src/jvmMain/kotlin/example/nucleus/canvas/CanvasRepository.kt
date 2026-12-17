package example.nucleus.canvas

import example.nucleus.models.MediaMetadata
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.logging.Logger

/**
 * Resuelve el Canvas de una canción con caché en memoria y orden de proveedores:
 * Spotify Canvas primero, carátula animada de Apple Music como alternativa.
 *
 * El resultado se cachea 30 días (o 60 s si no hay Canvas) y solo se consulta cuando
 * la interfaz lo pide con el ajuste Canvas activado.
 */
class CanvasRepository internal constructor(
    private val providers: List<CanvasProvider>,
    private val now: () -> Long,
) {
    constructor() : this(
        providers = listOf(SpotifyCanvasProvider(), AppleMusicCanvasProvider()),
        now = System::currentTimeMillis,
    )

    private data class CacheEntry(
        val media: CanvasMedia?,
        val expiresAtMs: Long,
    )

    private val log = Logger.getLogger("CanvasRepository")
    private val mutex = Mutex()
    private val cache = LinkedHashMap<String, CacheEntry>(16, 0.75f, true)

    /**
     * Devuelve el vídeo de Canvas de [song] o null si ninguna fuente lo tiene.
     * Cancelar la corrutina cancela las peticiones en curso; los fallos de red se
     * degradan a null para que la carátula estática siga funcionando.
     */
    suspend fun resolve(song: MediaMetadata): CanvasMedia? {
        val title = cleanCanvasTitle(song.title).ifBlank { song.title }
        val primaryArtist = song.artists.firstOrNull()?.name?.trim().orEmpty()
        if (title.isBlank() || primaryArtist.isBlank()) return null
        val artist = song.artists.joinToString(", ") { it.name }
        val album = song.album?.title?.takeIf { it.isNotBlank() }
        val durationMs = song.duration.takeIf { it > 0 }?.toLong()?.times(1000L)
        val key = listOf(
            normalizeCanvasText(title),
            normalizeCanvasArtistKey(artist),
            album?.let(::normalizeCanvasText).orEmpty(),
            (durationMs ?: 0L).toString(),
        ).joinToString("|")

        val nowMs = now()
        mutex.withLock {
            cache[key]?.let { entry ->
                if (nowMs < entry.expiresAtMs) return entry.media
            }
        }

        val media = lookup(
            title = title,
            artist = artist,
            primaryArtist = primaryArtist,
            album = album,
            durationMs = durationMs,
            explicit = song.explicit,
        )
        val ttlMs = if (media != null) HIT_TTL_MS else MISS_TTL_MS
        mutex.withLock {
            cache.remove(key)
            cache[key] = CacheEntry(media, now() + ttlMs)
            while (cache.size > MAX_CACHE_ENTRIES) {
                val eldest = cache.entries.iterator().next()
                cache.remove(eldest.key)
            }
        }
        return media
    }

    private suspend fun lookup(
        title: String,
        artist: String,
        primaryArtist: String,
        album: String?,
        durationMs: Long?,
        explicit: Boolean?,
    ): CanvasMedia? {
        for (provider in providers) {
            val url = try {
                withTimeoutOrNull(PROVIDER_TIMEOUT_MS) {
                    withContext(Dispatchers.IO) {
                        provider.resolve(title, artist, primaryArtist, album, durationMs, explicit)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log.warning("Canvas ${provider.source} lookup failed: ${e.message}")
                null
            }
            if (!url.isNullOrBlank()) {
                val trusted = when (provider.source) {
                    CanvasSource.SPOTIFY_CANVAS -> isTrustedSpotifyCanvasUrl(url)
                    CanvasSource.APPLE_MUSIC -> isTrustedAppleArtworkUrl(url)
                }
                if (trusted) return CanvasMedia(provider.source, url)
                log.warning("Canvas ${provider.source} returned untrusted URL; ignored")
            }
        }
        return null
    }

    private companion object {
        const val PROVIDER_TIMEOUT_MS = 12_000L
        const val HIT_TTL_MS = 30L * 24L * 3600L * 1000L
        const val MISS_TTL_MS = 60_000L
        const val MAX_CACHE_ENTRIES = 128
    }
}
