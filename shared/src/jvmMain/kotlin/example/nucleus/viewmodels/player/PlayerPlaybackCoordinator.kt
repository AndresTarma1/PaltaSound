package example.nucleus.viewmodels

import example.nucleus.data.account.AccountManager
import example.nucleus.data.repository.AudioQuality
import example.nucleus.data.repository.UserPreferencesRepository
import example.nucleus.db.DatabaseDao
import example.nucleus.db.entities.ArtistEntity
import example.nucleus.download.DownloadService
import example.nucleus.models.MediaMetadata
import example.nucleus.player.AudioStreamResolver
import example.nucleus.player.PlaybackData
import example.nucleus.player.PlaybackState
import example.nucleus.player.PlayerService
import example.nucleus.player.SabrResolver
import example.nucleus.player.YtDlpResolver
import example.nucleus.utils.NetworkMonitor
import example.nucleus.utils.awaitOnline
import io.github.aakira.napier.Napier
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Resolución de audio, reproducción, recuperación y crossfade. */
internal class PlayerPlaybackCoordinator(
    private val scope: CoroutineScope,
    private val uiState: MutableStateFlow<PlayerUiState>,
    private val progressState: MutableStateFlow<PlayerProgressState>,
    private val playbackMessages: MutableSharedFlow<String>,
    private val playerService: PlayerService,
    private val streamResolver: AudioStreamResolver,
    private val userPreferences: UserPreferencesRepository,
    private val databaseDao: DatabaseDao,
    private val tracker: PlayerPlaybackTracker,
    private val isGuest: () -> Boolean,
    private val onNeedMoreSongs: (PlayerUiState, Int) -> Unit,
    private val onPlaybackFailureExhausted: () -> Unit,
) {
    private var resolveJob: Job? = null
    private var prefetchJob: Job? = null
    private var reconnectWatchJob: Job? = null
    private var crossfadeWatchJob: Job? = null
    private var crossfadePrepareJob: Job? = null
    private var crossfadePrepareSongId: String? = null
    @Volatile private var crossfadePrepareFailedSongId: String? = null
    @Volatile private var crossfadePrepareFailedAtMs: Long = 0L
    @Volatile private var preparedCrossfade: PreparedCrossfade? = null
    @Volatile private var crossfadeEnabledPref: Boolean = true
    @Volatile private var crossfadeDurationMs: Long = 6_000L
    private var playRequestId = 0L
    private var consecutiveFailures = 0
    private var ytDlpLoginNoticeShown = false

    private data class CrossfadeSource(
        val url: String,
        val playbackData: PlaybackData?,
        val quality: AudioQuality?,
    )

    private data class PreparedCrossfade(
        val songId: String,
        val playbackData: PlaybackData?,
        val quality: AudioQuality?,
    )

    private suspend fun isEffectivelyOffline(): Boolean =
        userPreferences.offlineModeEnabled.first() || !NetworkMonitor.isOnline()

    /**
     * Reproduce la canción dada, resolviendo su fuente de audio mediante múltiples estrategias
     * de respaldo.
     *
     * @param resumePositionMs si > 0, reanuda cerca de esa posición tras re-resolver (stall mid-track).
     */
    fun resolveAndPlay(song: MediaMetadata, resumePositionMs: Long = 0L) {
        cancelCrossfadePlan()
        resolveJob?.cancel()
        reconnectWatchJob?.cancel()
        playRequestId += 1
        val requestId = playRequestId
        val liveRequest = song.isLive
        val resumeMs = if (liveRequest) 0L else resumePositionMs.coerceAtLeast(0L)
        val isResume = !liveRequest && resumeMs > 500L
        val fallbackDurationMs = if (liveRequest) 0L else song.duration.toLong() * 1000

        if (!isResume) {
            progressState.update { it.copy(positionMs = 0, durationMs = fallbackDurationMs) }
        } else {
            progressState.update {
                it.copy(
                    positionMs = resumeMs,
                    durationMs = it.durationMs.takeIf { d -> d > 0 } ?: fallbackDurationMs,
                )
            }
        }

        resolveJob = scope.launch {
            uiState.update {
                it.copy(
                    playbackState = if (isResume) PlaybackState.BUFFERING else PlaybackState.LOADING,
                    error = null,
                    lastPlaybackData = null,
                    lastResolvedAtEpochMs = 0L,
                    lastRequestedQuality = null,
                )
            }
            if (!isResume) {
                progressState.update { it.copy(positionMs = 0, durationMs = fallbackDurationMs) }
            }
            playerService.stopAudioOnly()

            try {
                val cachedFile = if (liveRequest) {
                    null
                } else {
                    withContext(Dispatchers.IO) {
                        DownloadService.getCachedFile(song.id)
                    }
                }
                if (requestId != playRequestId) return@launch

                // Las canciones sin caché necesitan una resolución en vivo; fallar rápido si estamos
                // sin conexión (o el usuario activó el modo sin conexión).
                val offline = cachedFile == null && isEffectivelyOffline()
                if (offline) {
                    if (requestId == playRequestId) handlePlaybackFailure(song)
                    return@launch
                }

                fun startUrl(url: String, live: Boolean = liveRequest) {
                    if (isResume && !live) playerService.playFrom(url, resumeMs) else playerService.play(url, isLive = live)
                }

                val played: Boolean = when {
                    cachedFile != null -> {
                        startUrl(cachedFile.absolutePath, live = liveRequest)
                        true
                    }
                    YtDlpResolver.needsYtDlp(song.id) -> {
                        playViaYtDlp(song, requestId, resumeMs, live = liveRequest)
                    }
                    else -> {
                        val playbackData = try {
                            withContext(Dispatchers.IO) {
                                streamResolver.resolveAudioStream(song.id)
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            Napier.w("In-process resolve failed for ${song.id} (${e.message}); falling back to yt-dlp")
                            null
                        }
                        val streamUrl = playbackData?.streamUrl
                        playbackData?.playbackTracking?.videostatsPlaybackUrl?.baseUrl
                            ?.takeIf { it.isNotBlank() }
                            ?.let { tracker.rememberTrackingUrl(song.id, it) }
                        if (requestId != playRequestId) return@launch
                        val playbackIsLive = playbackData?.isLive == true
                        val isLivePlayback = playbackIsLive || liveRequest
                        if (playbackIsLive) markSongLive(song.id)
                        if (playbackData != null) {
                            val requestedQuality = streamResolver.currentAudioQuality()
                            uiState.update {
                                it.copy(
                                    lastPlaybackData = playbackData,
                                    lastResolvedAtEpochMs = System.currentTimeMillis(),
                                    lastRequestedQuality = requestedQuality,
                                )
                            }
                        }

                        if (!streamUrl.isNullOrEmpty()) {
                            startUrl(streamUrl, live = isLivePlayback)
                            val started = playerService.awaitPlaybackStarted(
                                timeoutMs = if (isLivePlayback) 15_000 else 6000,
                            )
                            started || requestId != playRequestId || if (isLivePlayback) {
                                Napier.w("Live stream did not start for ${song.id}; trying yt-dlp live fallback")
                                playViaYtDlp(song, requestId, resumePositionMs = 0L, live = true)
                            } else {
                                Napier.w("Stream did not start for ${song.id}; trying SABR fallback")
                                trySabrThenYtDlp(song, requestId, resumeMs)
                            }
                        } else if (isLivePlayback) {
                            Napier.w("No in-process live stream for ${song.id}; trying yt-dlp live fallback")
                            playViaYtDlp(song, requestId, resumePositionMs = 0L, live = true)
                        } else {
                            Napier.w("No in-process stream for ${song.id}; trying SABR fallback")
                            trySabrThenYtDlp(song, requestId, resumeMs)
                        }
                    }
                }
                if (requestId != playRequestId) return@launch

                if (!played) {
                    handlePlaybackFailure(song)
                    return@launch
                }

                withContext(Dispatchers.IO) {
                    cacheSongMetadata(song)
                }

                prefetchNext()
                if (!liveRequest) startCrossfadeWatcher()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Napier.e("Playback failed for ${song.id} - ${song.title}", e)
                if (requestId == playRequestId) handlePlaybackFailure(song)
            }
        }
    }

    fun onPlaybackStarted() {
        consecutiveFailures = 0
    }

    fun retry() {
        val song = uiState.value.currentSong ?: return
        uiState.update { it.copy(error = null) }
        resolveAndPlay(song)
    }

    fun cancelActiveResolution() {
        resolveJob?.cancel()
        resolveJob = null
        cancelCrossfadePlan()
    }

    fun stopPendingPlayback() {
        cancelCrossfadePlan()
        resolveJob?.cancel()
        playRequestId += 1
    }

    fun cancelPendingWork() {
        resolveJob?.cancel()
        reconnectWatchJob?.cancel()
        playRequestId += 1
        resolveJob = null
    }

    fun onCrossfadeEnabledChanged(enabled: Boolean) {
        crossfadeEnabledPref = enabled
        playerService.setCrossfadeEnabled(enabled)
        if (enabled) {
            startCrossfadeWatcher()
        } else {
            cancelCrossfadePlan()
        }
    }

    fun onCrossfadeDurationChanged(seconds: Int) {
        crossfadeDurationMs = seconds.coerceIn(5, 10) * 1000L
    }

    private fun markSongLive(songId: String) {
        if (uiState.value.currentSong?.id == songId) {
            progressState.update { it.copy(durationMs = 0L) }
        }
        uiState.update { state ->
            val current = state.currentSong
            val currentNeeds = current?.id == songId && !current.isLive
            val queueNeeds = state.queue.any { it.id == songId && !it.isLive }
            val sessionNeeds = state.queueSession.items.any { it.id == songId && !it.isLive }
            if (!currentNeeds && !queueNeeds && !sessionNeeds) return@update state
            state.copy(
                currentSong = if (currentNeeds) current.copy(isLive = true) else current,
                queue = if (queueNeeds) state.queue.map { if (it.id == songId) it.copy(isLive = true) else it } else state.queue,
                queueSession = if (sessionNeeds) {
                    state.queueSession.copy(
                        items = state.queueSession.items.map { if (it.id == songId) it.copy(isLive = true) else it },
                    )
                } else {
                    state.queueSession
                },
            )
        }
    }

    /**
     * Una pista no pudo ser resuelta/reproducida. Sin conexión se detiene; en otro caso
     * notifica y avanza a la siguiente, hasta un máximo de fallos consecutivos.
     */
    private suspend fun handlePlaybackFailure(song: MediaMetadata) {
        consecutiveFailures++
        uiState.update { it.copy(error = null) }

        val manualOffline = userPreferences.offlineModeEnabled.first()
        if (manualOffline || !NetworkMonitor.isOnline()) {
            consecutiveFailures = 0
            val message = if (manualOffline) "Modo sin conexión activado. Reproducción pausada."
            else "Sin conexión a internet. Reproducción pausada."
            playbackMessages.tryEmit(message)
            uiState.update { it.copy(playbackState = PlaybackState.ERROR, error = message) }
            if (!manualOffline) watchForReconnect(song)
            return
        }

        val hasNext = PlayerQueueCoordinator.nextIndex(uiState.value) != null
        if (consecutiveFailures >= MAX_CONSECUTIVE_FAILURES || !hasNext) {
            consecutiveFailures = 0
            playbackMessages.tryEmit("No se pudo reproducir «${song.title}»")
            uiState.update { it.copy(playbackState = PlaybackState.ERROR) }
        } else {
            playbackMessages.tryEmit("No se pudo reproducir «${song.title}», pasando a la siguiente")
            onPlaybackFailureExhausted()
        }
    }

    private fun watchForReconnect(song: MediaMetadata) {
        reconnectWatchJob?.cancel()
        reconnectWatchJob = scope.launch {
            NetworkMonitor.awaitOnline()
            if (!userPreferences.offlineModeEnabled.first() && uiState.value.currentSong?.id == song.id) {
                uiState.update { it.copy(error = null) }
                resolveAndPlay(song)
            }
        }
    }

    private suspend fun playViaYtDlp(
        song: MediaMetadata,
        requestId: Long,
        resumePositionMs: Long = 0L,
        live: Boolean = false,
    ): Boolean {
        uiState.update {
            it.copy(
                playbackState = if (resumePositionMs > 500L) PlaybackState.BUFFERING else PlaybackState.LOADING,
                error = null,
            )
        }
        val ytUrl = withContext(Dispatchers.IO) {
            if (live) {
                YtDlpResolver.resolveLiveAudioUrl(song.id)
            } else {
                YtDlpResolver.resolveAudioUrl(
                    song.id,
                    streamResolver.currentAudioQuality(),
                    invalidate = resumePositionMs > 0L,
                )
            }
        }
        return requestId != playRequestId || if (ytUrl != null) {
            if (live) {
                markSongLive(song.id)
                playerService.play(ytUrl, isLive = true)
            } else if (resumePositionMs > 500L) {
                playerService.playFrom(ytUrl, resumePositionMs)
            } else {
                playerService.play(ytUrl)
            }
            true
        } else {
            false
        }
    }

    private suspend fun trySabrThenYtDlp(
        song: MediaMetadata,
        requestId: Long,
        resumeMs: Long,
    ): Boolean {
        if (song.isLive || uiState.value.currentSong?.isLive == true) {
            return playViaYtDlp(song, requestId, resumePositionMs = 0L, live = true)
        }
        val sabrEnabled = userPreferences.sabrEnabled.first()
        val sabrUrl = if (sabrEnabled) {
            try {
                withContext(Dispatchers.IO) {
                    SabrResolver.resolveLocalUrl(song.id, streamResolver.currentAudioQuality())
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Napier.w("SABR resolve failed for ${song.id} (${e.message}); falling back to yt-dlp")
                null
            }
        } else {
            Napier.d("SABR desactivado en ajustes para ${song.id}; yt-dlp directo")
            null
        }
        if (!sabrUrl.isNullOrEmpty() && requestId == playRequestId) {
            if (resumeMs > 500L) playerService.playFrom(sabrUrl, resumeMs) else playerService.play(sabrUrl)
            if (playerService.awaitPlaybackStarted(timeoutMs = 45_000)) return true
            Napier.w("SABR stream did not start for ${song.id}; falling back to yt-dlp")
        }
        if (requestId == playRequestId && sabrEnabled) YtDlpResolver.markNeedsYtDlp(song.id)
        if (requestId == playRequestId && !AccountManager.isLoggedIn && !ytDlpLoginNoticeShown) {
            ytDlpLoginNoticeShown = true
            playbackMessages.tryEmit(
                "yt-dlp extrae mejor con sesión iniciada. Iniciá sesión en Ajustes > Cuenta para videos difíciles.",
            )
        }
        return playViaYtDlp(song, requestId, resumeMs)
    }

    private suspend fun cacheSongMetadata(song: MediaMetadata) {
        val existing = databaseDao.songById(song.id).firstOrNull()
        if (existing == null) {
            databaseDao.insertSong(song.toSongEntity())
        } else if (song.isVideoSong && !existing.isVideo) {
            databaseDao.updateSongIsVideo(song.id, true)
        }
        val currentArtists = databaseDao.artistsForSong(song.id)
        if (currentArtists.isEmpty() && song.artists.isNotEmpty()) {
            song.artists.forEachIndexed { i, artist ->
                val id = artist.id ?: "local:${artist.name.trim().lowercase().hashCode()}"
                if (artist.name.isBlank()) return@forEachIndexed
                val artistEntity = ArtistEntity(
                    id = id,
                    name = artist.name,
                    lastUpdateTime = java.time.LocalDateTime.now()
                )
                databaseDao.insertArtist(artistEntity)
                databaseDao.insertSongArtistMap(song.id, id, i)
            }
        }
        song.album?.let { album ->
            val currentAlbum = databaseDao.albumForSong(song.id)
            if (currentAlbum == null) {
                databaseDao.insertSongAlbumMap(song.id, album.id, 0)
            }
        }
    }

    fun cancelCrossfadePlan() {
        crossfadeWatchJob?.cancel()
        crossfadeWatchJob = null
        crossfadePrepareJob?.cancel()
        crossfadePrepareJob = null
        crossfadePrepareSongId = null
        crossfadePrepareFailedSongId = null
        crossfadePrepareFailedAtMs = 0L
        preparedCrossfade = null
        playerService.discardPreparedCrossfade()
    }

    private fun isCrossfadeTargetStillValid(currentId: String, nextId: String): Boolean {
        val s = uiState.value
        if (s.currentSong?.id != currentId) return false
        val idx = PlayerQueueCoordinator.nextIndex(s) ?: return false
        val ns = s.queueSession.order.getOrNull(idx)?.let(s.queueSession.items::getOrNull) ?: return false
        return ns.id == nextId
    }

    private fun startCrossfadeWatcher() {
        crossfadeWatchJob?.cancel()
        crossfadePrepareJob?.cancel()
        crossfadePrepareJob = null
        crossfadePrepareSongId = null
        crossfadePrepareFailedSongId = null
        crossfadePrepareFailedAtMs = 0L
        preparedCrossfade = null
        if (uiState.value.currentSong == null) return
        crossfadeWatchJob = scope.launch {
            while (isActive) {
                delay(120L)
                val state = uiState.value
                val currentSong = state.currentSong ?: break
                if (isGuest() || currentSong.isLive || !crossfadeEnabledPref) continue
                if (playerService.playbackState.value != PlaybackState.PLAYING) continue
                val durationMs = playerService.duration.value
                if (durationMs <= 500L) continue
                val remainingMs = durationMs - playerService.position.value
                val nextIndex = PlayerQueueCoordinator.nextIndex(state) ?: continue
                val nextSong = state.queueSession.order.getOrNull(nextIndex)
                    ?.let(state.queueSession.items::getOrNull) ?: continue
                if (nextSong.isLive) continue

                if (crossfadePrepareSongId != null && crossfadePrepareSongId != nextSong.id) {
                    crossfadePrepareJob?.cancel()
                    crossfadePrepareJob = null
                    crossfadePrepareSongId = null
                    crossfadePrepareFailedSongId = null
                    crossfadePrepareFailedAtMs = 0L
                    if (preparedCrossfade?.songId != nextSong.id) {
                        preparedCrossfade = null
                        playerService.discardPreparedCrossfade()
                    }
                }
                if (preparedCrossfade != null && preparedCrossfade?.songId != nextSong.id) {
                    preparedCrossfade = null
                    playerService.discardPreparedCrossfade()
                }

                val fadeMs = minOf(crossfadeDurationMs, (durationMs / 2).coerceAtLeast(1_000L))
                if (fadeMs < 800L) continue
                val prepareWindowMs = fadeMs + 12_000L
                val prepareFailedRecently = crossfadePrepareFailedSongId == nextSong.id &&
                    System.currentTimeMillis() - crossfadePrepareFailedAtMs < 5_000L
                if (remainingMs in 1L..prepareWindowMs &&
                    preparedCrossfade?.songId != nextSong.id &&
                    crossfadePrepareJob?.isActive != true &&
                    !prepareFailedRecently
                ) {
                    val targetCurrentId = currentSong.id
                    val targetNextId = nextSong.id
                    crossfadePrepareSongId = targetNextId
                    val prefetch = prefetchJob
                    crossfadePrepareJob = scope.launch(Dispatchers.IO) {
                        var failed = false
                        try {
                            prefetch?.join()
                            val source = resolveCrossfadeSource(nextSong)
                            if (source == null) {
                                failed = true
                                return@launch
                            }
                            if (!isCrossfadeTargetStillValid(targetCurrentId, targetNextId)) return@launch
                            val loaded = playerService.prepareCrossfade(source.url, timeoutMs = 12_000L)
                            if (!loaded) {
                                failed = true
                                return@launch
                            }
                            if (!isCrossfadeTargetStillValid(targetCurrentId, targetNextId)) {
                                playerService.discardPreparedCrossfade()
                                return@launch
                            }
                            preparedCrossfade = PreparedCrossfade(
                                songId = targetNextId,
                                playbackData = source.playbackData,
                                quality = source.quality,
                            )
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            failed = true
                            Napier.w("Crossfade prepare failed for ${nextSong.id}: ${e.message}")
                        } finally {
                            if (failed) {
                                crossfadePrepareFailedSongId = targetNextId
                                crossfadePrepareFailedAtMs = System.currentTimeMillis()
                            }
                        }
                    }
                }

                val ready = preparedCrossfade
                if (remainingMs in 350L..fadeMs && ready?.songId == nextSong.id) {
                    val rampMs = remainingMs.coerceAtMost(fadeMs).coerceAtLeast(350L)
                    val started = playerService.startCrossfade(rampMs)
                    if (!started) {
                        preparedCrossfade = null
                        playerService.discardPreparedCrossfade()
                        continue
                    }
                    preparedCrossfade = null
                    crossfadePrepareJob?.cancel()
                    crossfadePrepareJob = null
                    crossfadePrepareSongId = null
                    advanceAfterCrossfade(
                        nextSong = nextSong,
                        nextIndex = nextIndex,
                        expectedCurrentId = currentSong.id,
                        playbackData = ready.playbackData,
                        quality = ready.quality,
                    )
                    break
                }
            }
        }
    }

    private suspend fun resolveCrossfadeSource(song: MediaMetadata): CrossfadeSource? {
        if (song.isLive) return null
        val cachedFile = withContext(Dispatchers.IO) { DownloadService.getCachedFile(song.id) }
        if (cachedFile != null) return CrossfadeSource(cachedFile.absolutePath, null, null)
        if (isEffectivelyOffline()) return null
        val quality = streamResolver.currentAudioQuality()
        if (!YtDlpResolver.needsYtDlp(song.id)) {
            val playbackData = try {
                withContext(Dispatchers.IO) { streamResolver.resolveAudioStream(song.id) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Napier.w("Crossfade in-process resolve failed for ${song.id}: ${e.message}")
                null
            }
            if (playbackData?.isLive == true) return null
            val url = playbackData?.streamUrl
            if (!url.isNullOrBlank()) {
                playbackData.playbackTracking?.videostatsPlaybackUrl?.baseUrl
                    ?.takeIf { it.isNotBlank() }
                    ?.let { tracker.rememberTrackingUrl(song.id, it) }
                return CrossfadeSource(url, playbackData, quality)
            }
        }
        val ytUrl = try {
            withContext(Dispatchers.IO) { YtDlpResolver.resolveAudioUrl(song.id, quality) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Napier.w("Crossfade yt-dlp resolve failed for ${song.id}: ${e.message}")
            null
        }
        return if (!ytUrl.isNullOrBlank()) CrossfadeSource(ytUrl, null, null) else null
    }

    private fun advanceAfterCrossfade(
        nextSong: MediaMetadata,
        nextIndex: Int,
        expectedCurrentId: String,
        playbackData: PlaybackData?,
        quality: AudioQuality?,
    ) {
        val state = uiState.value
        if (state.currentSong?.id != expectedCurrentId) return
        progressState.update {
            it.copy(positionMs = 0L, durationMs = nextSong.duration.toLong() * 1000L)
        }
        uiState.update { s ->
            if (s.currentSong?.id != expectedCurrentId) s else s.copy(
                currentSong = nextSong,
                currentIndex = nextIndex,
                error = null,
                queueSession = s.queueSession.copy(currentIndex = nextIndex),
                lastPlaybackData = playbackData,
                lastResolvedAtEpochMs = if (playbackData != null) System.currentTimeMillis() else 0L,
                lastRequestedQuality = quality,
            )
        }
        onNeedMoreSongs(uiState.value, nextIndex)
        scope.launch(Dispatchers.IO) { cacheSongMetadata(nextSong) }
        prefetchNext()
        startCrossfadeWatcher()
    }

    fun prefetchNext() {
        val state = uiState.value
        val nextIdx = PlayerQueueCoordinator.nextIndex(state) ?: return
        val nextSong = state.queueSession.order.getOrNull(nextIdx)
            ?.let(state.queueSession.items::getOrNull) ?: return
        prefetchJob?.cancel()
        prefetchJob = scope.launch(Dispatchers.IO) {
            try {
                if (nextSong.isLive) return@launch
                if (DownloadService.getCachedFile(nextSong.id) != null) return@launch
                if (YtDlpResolver.needsYtDlp(nextSong.id)) {
                    YtDlpResolver.resolveAudioUrl(nextSong.id, streamResolver.currentAudioQuality())
                } else {
                    streamResolver.resolveAudioStream(nextSong.id)
                }
            } catch (e: Exception) {
                Napier.w("Prefetch ${nextSong.id} fallido: ${e.message}")
            }
        }
    }

    companion object {
        private const val MAX_CONSECUTIVE_FAILURES = 5
    }
}
