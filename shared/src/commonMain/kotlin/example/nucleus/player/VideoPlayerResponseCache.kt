package example.nucleus.player

import example.nucleus.innertube.models.YouTubeClient
import example.nucleus.innertube.models.response.PlayerResponse
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Clock

/**
 * Caché en memoria de respuestas /player que ya se usaron para reproducir audio.
 *
 * Reutilizarla al abrir el vídeo de la misma canción evita una segunda resolución
 * completa. Solo se guardan respuestas de clientes que no necesitan PoToken web
 * (el llamador lo comprueba), con TTL corto y acotada por número de entradas.
 * La clave incluye una etiqueta de sesión/cuenta para no reutilizar respuestas de
 * otra cuenta tras iniciar o cerrar sesión. No se escribe en disco ni en logs.
 */
internal class VideoPlayerResponseCache(
    private val nowMs: () -> Long = { Clock.System.now().toEpochMilliseconds() },
    private val maxEntries: Int = 3,
    private val maxTtlMs: Long = 10 * 60 * 1000L,
) {
    data class Entry(
        val response: PlayerResponse,
        val client: YouTubeClient,
        val createdAtMs: Long,
        val ttlMs: Long,
    ) {
        fun isFresh(now: Long): Boolean = now - createdAtMs <= ttlMs
    }

    private val mutex = Mutex()
    private val entries = LinkedHashMap<String, Entry>()

    private fun key(videoId: String, accountTag: Int): String = videoId + "|" + accountTag

    suspend fun get(videoId: String, accountTag: Int): Entry? = mutex.withLock {
        val k = key(videoId, accountTag)
        val entry = entries[k] ?: return@withLock null
        if (!entry.isFresh(nowMs())) {
            entries.remove(k)
            return@withLock null
        }
        // Mantener orden de uso reciente.
        entries.remove(k)
        entries[k] = entry
        entry
    }

    suspend fun put(
        videoId: String,
        accountTag: Int,
        response: PlayerResponse,
        client: YouTubeClient,
        expiresInSeconds: Int,
    ) {
        val ttlMs = minOf(
            maxTtlMs,
            (expiresInSeconds.takeIf { it > 0 }?.toLong() ?: 300L) * 1000L,
        )
        mutex.withLock {
            val k = key(videoId, accountTag)
            entries.remove(k)
            entries[k] = Entry(
                response = response,
                client = client,
                createdAtMs = nowMs(),
                ttlMs = ttlMs,
            )
            while (entries.size > maxEntries) {
                val it = entries.entries.iterator()
                if (!it.hasNext()) break
                it.next()
                it.remove()
            }
        }
    }

    suspend fun invalidate(videoId: String) = mutex.withLock {
        val prefix = videoId + "|"
        entries.keys.filter { it.startsWith(prefix) }.forEach(entries::remove)
        Unit
    }

    suspend fun clear() = mutex.withLock {
        entries.clear()
        Unit
    }
}

internal object VideoResponseCache {
    private val delegate = VideoPlayerResponseCache()

    suspend fun get(videoId: String, accountTag: Int): VideoPlayerResponseCache.Entry? =
        delegate.get(videoId, accountTag)

    suspend fun put(
        videoId: String,
        accountTag: Int,
        response: PlayerResponse,
        client: YouTubeClient,
        expiresInSeconds: Int,
    ) = delegate.put(videoId, accountTag, response, client, expiresInSeconds)

    suspend fun invalidate(videoId: String) = delegate.invalidate(videoId)

    suspend fun clear() = delegate.clear()
}
