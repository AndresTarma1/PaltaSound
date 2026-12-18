package example.nucleus.player

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async

/**
 * Caché pequeña de resultados de resolución de vídeo con TTL, compartición de
 * solicitudes en curso y cancelación por número de interesados.
 *
 * - Una resolución en curso se comparte entre la precarga y la apertura del vídeo:
 *   solo se hace una petición.
 * - Si un interesado cancela (por ejemplo el debounce de precarga) pero otro sigue
 *   esperando el resultado, la resolución continúa.
 * - Si no queda ningún interesado, se cancela el trabajo en curso.
 * - Solo se guardan resultados exitosos; los fallos no envenenan la caché.
 * - Las entradas se acotan por número y por [ttlMs]. [clear] e [invalidate] también
 *   invalidan resultados en curso para que no se cuelen en la caché tras un cambio.
 */
internal class VideoResolutionCoordinator(
    private val resolver: suspend (videoId: String, maxHeight: Int) -> Result<ResolvedVideoPlayback>,
    private val clockMs: () -> Long = System::currentTimeMillis,
    private val ttlMs: Long = 10 * 60 * 1000L,
    private val maxEntries: Int = 4,
) {
    enum class Source { CACHE, SHARED, NETWORK }

    data class Outcome(
        val result: Result<ResolvedVideoPlayback>,
        val source: Source,
        val elapsedMs: Long,
    )

    private data class Key(
        val videoId: String,
        val maxHeight: Int,
        val accountTag: String,
    )

    private data class Cached(
        val value: ResolvedVideoPlayback,
        val createdAtMs: Long,
    )

    private class Flight(
        val job: Deferred<Result<ResolvedVideoPlayback>>,
        var waiters: Int,
    )

    private val lock = Any()
    private val cache = LinkedHashMap<Key, Cached>()
    private val inFlight = HashMap<Key, Flight>()
    private var generation = 0L

    /**
     * Devuelve la resolución para [videoId]/[maxHeight], reutilizando la caché o
     * una solicitud en curso. [accountTag] aísla entradas entre sesiones/cuentas.
     */
    suspend fun resolve(
        scope: CoroutineScope,
        videoId: String,
        maxHeight: Int = 1080,
        accountTag: String = "",
    ): Outcome {
        val started = clockMs()
        val key = Key(videoId, maxHeight, accountTag)

        val cached = synchronized(lock) {
            val entry = cache[key] ?: return@synchronized null
            if (clockMs() - entry.createdAtMs <= ttlMs) {
                cache.remove(key)
                cache[key] = entry
                entry.value
            } else {
                cache.remove(key)
                null
            }
        }
        if (cached != null) {
            return Outcome(Result.success(cached), Source.CACHE, clockMs() - started)
        }

        var flight: Flight
        var created = false
        var token = 0L
        var deferredToStart: Deferred<Result<ResolvedVideoPlayback>>? = null
        synchronized(lock) {
            val existing = inFlight[key]
            if (existing != null && existing.job.isActive) {
                existing.waiters++
                flight = existing
            } else {
                token = generation
                var flightRef: Flight? = null
                val deferred = scope.async(Dispatchers.IO, start = CoroutineStart.LAZY) {
                    val result = try {
                        resolver(videoId, maxHeight)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (t: Throwable) {
                        Result.failure(t)
                    }
                    if (result.isSuccess) {
                        val value = result.getOrThrow()
                        synchronized(lock) {
                            if (generation == token) {
                                putCacheLocked(key, value)
                            }
                        }
                    }
                    result
                }
                val newFlight = Flight(deferred, waiters = 1)
                flightRef = newFlight
                inFlight[key] = newFlight
                flight = newFlight
                created = true
                deferredToStart = deferred
            }
        }
        deferredToStart?.start()

        val activeFlight = flight
        try {
            val result = activeFlight.job.await()
            val elapsed = clockMs() - started
            return Outcome(
                result = result,
                source = if (created) Source.NETWORK else Source.SHARED,
                elapsedMs = elapsed,
            )
        } finally {
            var toCancel: Job? = null
            synchronized(lock) {
                activeFlight.waiters--
                if (activeFlight.waiters <= 0) {
                    if (inFlight[key] === activeFlight) inFlight.remove(key)
                    if (activeFlight.job.isActive) toCancel = activeFlight.job
                }
            }
            toCancel?.cancel()
        }
    }

    /** Descarta la caché y cancela las resoluciones en curso de [videoId]. */
    fun invalidate(videoId: String) {
        val jobs = synchronized(lock) {
            generation++
            cache.keys.filter { it.videoId == videoId }.forEach(cache::remove)
            val matches = inFlight.entries.filter { it.key.videoId == videoId }
            matches.forEach { inFlight.remove(it.key) }
            matches.map { it.value.job }
        }
        jobs.forEach { it.cancel() }
    }

    /** Descarta toda la caché y cancela todas las resoluciones en curso. */
    fun clear() {
        val jobs = synchronized(lock) {
            generation++
            cache.clear()
            val active = inFlight.values.map { it.job }
            inFlight.clear()
            active
        }
        jobs.forEach { it.cancel() }
    }

    internal fun cachedCount(): Int = synchronized(lock) { cache.size }

    private fun putCacheLocked(key: Key, value: ResolvedVideoPlayback) {
        cache.remove(key)
        cache[key] = Cached(value, clockMs())
        while (cache.size > maxEntries) {
            val eldest = cache.entries.iterator()
            if (!eldest.hasNext()) break
            eldest.next()
            eldest.remove()
        }
    }
}
