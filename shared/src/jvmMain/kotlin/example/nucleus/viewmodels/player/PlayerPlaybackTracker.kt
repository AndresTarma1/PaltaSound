package example.nucleus.viewmodels

import example.nucleus.db.DatabaseDao
import example.nucleus.innertube.YouTube
import example.nucleus.player.YTPlayerutils
import io.github.aakira.napier.Napier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.util.Collections

/** Historial de reproducción en YouTube y estadísticas locales. */
internal class PlayerPlaybackTracker(
    private val scope: CoroutineScope,
    private val uiState: StateFlow<PlayerUiState>,
    private val progressState: StateFlow<PlayerProgressState>,
    private val databaseDao: DatabaseDao,
) {
    /**
     * Cache LRU (500) de `videostatsPlaybackUrl` por canción. Se llena al resolver el stream
     * en-proceso y permite registrar reproducciones de canciones reproducidas desde caché/offline
     * (que no pasan por la resolución).
     */
    private val trackingUrlCache = Collections.synchronizedMap(
        object : LinkedHashMap<String, String>(0, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?) =
                size > 500
        }
    )

    /** Canciones ya reportadas a YouTube (acotado): evita re-reportar el mismo tick. */
    private val reportedPlaybackIds = Collections.synchronizedMap(
        object : LinkedHashMap<String, Boolean>(0, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Boolean>?) =
                size > 100
        }
    )

    fun rememberTrackingUrl(songId: String, url: String) {
        trackingUrlCache[songId] = url
    }

    fun startObserving() {
        // Registro de reproducción en YouTube: el tick se envía solo cuando la
        // canción se escuchó al menos [HISTORY_REPORT_MS] (30s), una vez por canción, y con
        // fallback del player response para las reproducidas desde caché/offline.
        scope.launch {
            uiState
                .combine(progressState) { state, progress -> state to progress }
                .collect { (state, progress) ->
                    val song = state.currentSong ?: return@collect
                    if (YouTube.cookie == null) return@collect
                    if (progress.positionMs < HISTORY_REPORT_MS) return@collect
                    if (reportedPlaybackIds.containsKey(song.id)) return@collect
                    reportedPlaybackIds[song.id] = true
                    scope.launch(Dispatchers.IO) {
                        registerPlaybackFor(song.id)
                    }
                }
        }

        // Estadísticas locales: registra playTime real + PlayCount cuando cambia la canción
        // (incluido el final de la cola / stop, donde currentSong pasa a null).
        scope.launch {
            var statSongId: String? = null
            var statStartPos = 0L
            uiState
                .map { it.currentSong?.id }
                .distinctUntilChanged()
                .collect { songId ->
                    if (songId != statSongId) {
                        statSongId?.let { id ->
                            val endPos = progressState.value.positionMs
                            recordPlaybackStats(id, statStartPos, endPos)
                        }
                        statSongId = songId
                        statStartPos = progressState.value.positionMs
                    }
                }
        }
    }

    /**
     * Registra la reproducción en YouTube (videostatsPlaybackUrl) una vez la canción se escuchó
     * el umbral mínimo. Usa el URL cacheado al resolver el stream; si falta (reproducción desde
     * caché/offline o vía yt-dlp), re-fetchea el player response ligero para obtenerlo.
     */
    private suspend fun registerPlaybackFor(songId: String) {
        val url = trackingUrlCache[songId]
            ?: YTPlayerutils.playbackTrackingUrl(songId)
        if (url.isNullOrBlank()) {
            Napier.w("No playback tracking URL for $songId; skipping YouTube history registration")
            return
        }
        // SIN `runCatching` ANIDADO. `YouTube.registerPlayback` ya era `= runCatching { ... }`: no
        // lanzaba, devolvia un `Result.failure` como valor. Envolverlo aqui en otro `runCatching`
        // hacia que el bloque terminara bien y este `.onFailure` no se ejecutara nunca, con lo que
        // un 403 o un 500 se perdia en silencio. Ahora `registerPlayback` propaga la excepcion y
        // este es el unico sitio que la captura y la registra.
        runCatching { YouTube.registerPlayback(playbackTracking = url) }
            .onSuccess { Napier.d("registerPlayback OK for $songId") }
            .onFailure { Napier.w("registerPlayback failed for $songId: ${it.message}") }
    }

    /**
     * Estadísticas locales: registra el tiempo escuchado real de una canción
     * (>= [HISTORY_REPORT_MS] para evitar ruido), acumula totalPlayTime en Song e incrementa el
     * PlayCount del mes actual.
     */
    private suspend fun recordPlaybackStats(songId: String, startPosMs: Long, endPosMs: Long) {
        val playedMs = (endPosMs - startPosMs).coerceAtLeast(0L)
        if (playedMs < HISTORY_REPORT_MS) return
        val now = java.time.LocalDateTime.now()
        kotlinx.coroutines.withContext(Dispatchers.IO) {
            runCatching {
                databaseDao.insertEvent(songId, now, playedMs)
                databaseDao.updateSongTotalPlayTime(playedMs, songId)
                databaseDao.incrementPlayCount(songId, now.year, now.monthValue)
            }.onFailure { Napier.w("Failed to record stats for $songId: ${it.message}") }
        }
    }

    companion object {
        /** Mínimo escuchado (ms) antes de registrar la reproducción en YouTube (default 30s). */
        private const val HISTORY_REPORT_MS = 30_000L
    }
}
