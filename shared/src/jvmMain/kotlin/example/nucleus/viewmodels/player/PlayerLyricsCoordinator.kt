package example.nucleus.viewmodels

import example.nucleus.innertube.YouTube
import example.nucleus.innertube.models.WatchEndpoint
import com.metrolist.kugou.KuGou
import com.metrolist.lrclib.LrcLib
import example.nucleus.lyrics.BetterLyrics
import example.nucleus.lyrics.LyricLine
import example.nucleus.lyrics.SyncedLyrics
import example.nucleus.lyrics.hasUsableWordTimings
import example.nucleus.lyrics.Unison
import example.nucleus.models.MediaMetadata
import io.github.aakira.napier.Napier
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.util.Collections
import kotlin.time.Duration.Companion.milliseconds

/** Estado y resolución de letras; el ViewModel sigue siendo la API pública. */
internal class PlayerLyricsCoordinator(
    private val uiState: StateFlow<PlayerUiState>,
    private val scope: CoroutineScope,
) {
    private val _currentLyrics = MutableStateFlow<String?>(null)
    val currentLyrics: StateFlow<String?> = _currentLyrics.asStateFlow()

    /** Letras sincronizadas por tiempo (BetterLyrics o LRC sincronizado de YouTube). Nulo cuando solo existe texto plano. */
    private val _syncedLyrics = MutableStateFlow<List<LyricLine>?>(null)
    val syncedLyrics: StateFlow<List<LyricLine>?> = _syncedLyrics.asStateFlow()

    /** true mientras se buscan letras de la canción actual (distinto de "sin letras"). */
    private val _lyricsLoading = MutableStateFlow(false)
    val lyricsLoading: StateFlow<Boolean> = _lyricsLoading.asStateFlow()

    private val _lyricsFetchFailed = MutableStateFlow(false)
    val lyricsFetchFailed: StateFlow<Boolean> = _lyricsFetchFailed.asStateFlow()

    /** Proveedor del que salieron las letras actuales (null si no hay letras que acreditar). */
    private val _lyricsProvider = MutableStateFlow<String?>(null)
    val lyricsProvider: StateFlow<String?> = _lyricsProvider.asStateFlow()

    fun retryFetchLyrics() {
        lastLyricsSongId = null
        scope.launch { fetchLyrics() }
    }

    // Canción para la que ya se pidieron (o están en curso) las letras. Evita re-fetch al solo
    // cambiar de pestaña (Cola/Info -> Letras) sobre la misma canción.
    private var lastLyricsSongId: String? = null

    /** Job único de búsqueda de letras: se cancela al cambiar de canción para no aplicar LRC viejo. */
    private var lyricsJob: Job? = null

    /** Prefetch en background de la siguiente pista; no toca el estado visible. */
    private var lyricsPrefetchJob: Job? = null

    /**
     * Cache en memoria de las letras por song id (LRU acotada). Es la unica persistencia:
     * las letras no se guardan en disco a proposito, asi que al cerrar la app se descartan
     * y se vuelven a resolver en la siguiente sesion.
     */
    private val lyricsMemoryCache = Collections.synchronizedMap(
        object : LinkedHashMap<String, CachedLyrics>(0, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedLyrics>?) =
                size > 48
        }
    )

    private data class CachedLyrics(
        val raw: String,
        val provider: String,
        val notFound: Boolean = false,
    )

    fun fetchLyrics() {
        val song = uiState.value.currentSong ?: return
        if (song.id == lastLyricsSongId && lyricsJob?.isActive == true) return
        if (song.id == lastLyricsSongId && _currentLyrics.value != null && !_lyricsLoading.value) return

        val requestSongId = song.id
        lastLyricsSongId = requestSongId
        lyricsJob?.cancel()

        // Cache en memoria: parsear fuera de Main para no congelar al cambiar de cancion.
        lyricsMemoryCache[requestSongId]?.let { cached ->
            lyricsJob = scope.launch(Dispatchers.Default) {
                if (uiState.value.currentSong?.id != requestSongId || lastLyricsSongId != requestSongId) return@launch
                applyCachedLyrics(cached)
                _lyricsLoading.value = false
                prefetchNextLyrics()
            }
            return
        }

        // Limpiar de inmediato para que la UI no muestre letras de la pista anterior.
        _currentLyrics.value = null
        _syncedLyrics.value = null
        _lyricsProvider.value = null
        _lyricsLoading.value = true

        lyricsJob = scope.launch(Dispatchers.IO) {
            fun stillCurrent(): Boolean =
                uiState.value.currentSong?.id == requestSongId && lastLyricsSongId == requestSongId

            fun publishPlain(text: String?, provider: String = "Unknown") {
                if (!stillCurrent()) return
                val plain = text.orEmpty()
                _syncedLyrics.value = null
                _currentLyrics.value = plain
                _lyricsProvider.value = provider.takeIf { plain.isNotBlank() }
                _lyricsLoading.value = false
                rememberLyrics(requestSongId, plain, provider, notFound = plain.isBlank())
            }

            fun publishSynced(parsed: List<LyricLine>, plainFallback: String, provider: String, raw: String) {
                if (!stillCurrent()) return
                _syncedLyrics.value = parsed
                _currentLyrics.value = plainFallback
                _lyricsProvider.value = provider
                _lyricsLoading.value = false
                rememberLyrics(requestSongId, raw, provider, notFound = false)
            }

            try {
                withTimeout(20_000L.milliseconds) {
                    val result = lookupLyricsRemote(song) ?: return@withTimeout
                    if (!stillCurrent()) return@withTimeout

                    if (result.raw.isNotEmpty() && SyncedLyrics.isSynced(result.raw)) {
                        val parsed = SyncedLyrics.parse(result.raw)
                        if (parsed.isNotEmpty()) {
                            publishSynced(
                                parsed = parsed,
                                plainFallback = parsed.joinToString("\n") { it.text },
                                provider = result.provider,
                                raw = result.raw,
                            )
                            return@withTimeout
                        }
                    }
                    publishPlain(result.raw.ifBlank { null }, result.provider)
                }
            } catch (_: TimeoutCancellationException) {
                Napier.w("Lyrics lookup timed out for $requestSongId")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Napier.w("Lyrics lookup failed for $requestSongId: ${e.message}")
            } finally {
                // null means loading in the UI; always finish with an explicit empty result
                // solo si seguimos en la misma canción (si no, otro job ya tomó el relevo).
                if (stillCurrent() && _currentLyrics.value == null) {
                    _currentLyrics.value = ""
                    _syncedLyrics.value = null
                    _lyricsProvider.value = null
                    _lyricsLoading.value = false
                    rememberLyrics(requestSongId, "", "None", notFound = true)
                }
                if (stillCurrent()) {
                    prefetchNextLyrics()
                }
            }
        }
    }

    private fun applyCachedLyrics(cached: CachedLyrics) {
        if (cached.notFound || cached.raw.isBlank()) {
            _syncedLyrics.value = null
            _currentLyrics.value = ""
            _lyricsProvider.value = null
            return
        }
        _lyricsProvider.value = cached.provider
        if (SyncedLyrics.isSynced(cached.raw)) {
            val parsed = SyncedLyrics.parse(cached.raw)
            if (parsed.isNotEmpty()) {
                _syncedLyrics.value = parsed
                _currentLyrics.value = parsed.joinToString("\n") { it.text }
                return
            }
        }
        _syncedLyrics.value = null
        _currentLyrics.value = cached.raw
    }

    private fun rememberLyrics(songId: String, raw: String, provider: String, notFound: Boolean) {
        // Solo memoria: las letras son material con licencia y no se guardan en disco.
        lyricsMemoryCache[songId] = CachedLyrics(
            raw = if (notFound) "" else raw,
            provider = provider,
            notFound = notFound,
        )
    }

    private data class RemoteLyrics(val raw: String, val provider: String)

    private suspend fun lookupLyricsRemote(song: MediaMetadata): RemoteLyrics? {
        val artist = song.artists.joinToString(", ") { it.name }
        val album = song.album?.title

        // Prefer word-synced lyrics when available; keep the first usable
        // line-synced/plain response so a richer provider never causes data loss.
        var fallback: RemoteLyrics? = null
        fun preferTimedWords(raw: String?, provider: String): RemoteLyrics? {
            if (raw.isNullOrBlank()) return null
            val candidate = RemoteLyrics(raw, provider)
            val parsed = if (SyncedLyrics.isSynced(raw)) SyncedLyrics.parse(raw) else emptyList()
            if (parsed.any { it.hasUsableWordTimings() }) return candidate
            if (fallback == null || (parsed.isNotEmpty() && !SyncedLyrics.isSynced(fallback!!.raw))) {
                fallback = candidate
            }
            return null
        }

        suspend fun <T> attempt(block: suspend () -> T): T? = try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }

        preferTimedWords(attempt { BetterLyrics.getLyrics(song.title, artist, song.duration, album) }, "BetterLyrics")
            ?.let { return it }
        preferTimedWords(attempt { BetterLyrics.getPortatoLyrics(song.title, artist, song.duration, album) }, "BetterLyrics Portato")
            ?.let { return it }
        preferTimedWords(attempt { Unison.getLyrics(song.id) }, "Unison")
            ?.let { return it }
        fallback?.takeIf { SyncedLyrics.parse(it.raw).isNotEmpty() }?.let { return it }

        attempt { LrcLib.getLyrics(song.title, artist, song.duration, album).getOrNull() }
            ?.takeIf { it.isNotBlank() }?.let { return RemoteLyrics(it, "LrcLib") }
        attempt { KuGou.getLyrics(song.title, artist, song.duration, album).getOrNull() }
            ?.takeIf { it.isNotBlank() }?.let { return RemoteLyrics(it, "KuGou") }

        val nextResult = attempt { YouTube.next(WatchEndpoint(videoId = song.id)).getOrNull() }
            ?: return fallback
        val endpoint = nextResult.lyricsEndpoint ?: return fallback
        val lyrics = attempt { YouTube.lyrics(endpoint).getOrNull() }
        return lyrics?.takeIf { it.isNotBlank() }?.let { RemoteLyrics(it, "YouTube") } ?: fallback
    }

    /** Prefetch de la siguiente canción de la cola (no bloquea UI ni pisa estado actual). */
    private fun prefetchNextLyrics() {
        val state = uiState.value
        val queue = state.queue
        val index = state.currentIndex
        if (queue.isEmpty() || index < 0 || index >= queue.lastIndex) return
        val next = queue.getOrNull(index + 1) ?: return
        if (lyricsMemoryCache.containsKey(next.id)) return

        lyricsPrefetchJob?.cancel()
        lyricsPrefetchJob = scope.launch(Dispatchers.IO) {
            try {
                withTimeout(20_000L.milliseconds) {
                    val result = lookupLyricsRemote(next) ?: run {
                        rememberLyrics(next.id, "", "None", notFound = true)
                        return@withTimeout
                    }
                    val notFound = result.raw.isBlank()
                    rememberLyrics(next.id, result.raw, result.provider, notFound = notFound)
                }
            } catch (_: TimeoutCancellationException) {
                Napier.w("Lyrics prefetch timed out for ${next.id}")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Napier.w("Lyrics prefetch failed for ${next.id}: ${e.message}")
            }
        }
    }

    fun cancel() {
        lyricsJob?.cancel()
        lyricsPrefetchJob?.cancel()
    }
}
