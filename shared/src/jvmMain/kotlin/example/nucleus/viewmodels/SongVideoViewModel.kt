package example.nucleus.viewmodels

import androidx.lifecycle.viewModelScope
import example.nucleus.data.repository.SongVideoQuality
import example.nucleus.data.repository.SongVideoWindowMode
import example.nucleus.data.repository.UserPreferencesRepository
import example.nucleus.models.MediaMetadata
import example.nucleus.platform.Platform
import example.nucleus.player.DirectStreamProxyServer
import example.nucleus.player.ResolvedVideoPlayback
import example.nucleus.player.PlaybackState
import example.nucleus.player.SabrStreamSession
import example.nucleus.player.YtDlpResolver
import example.nucleus.player.YouTubePlayerService
import example.nucleus.player.YouTubeSabrResolver
import example.nucleus.player.YTPlayerutils
import example.nucleus.player.VideoResolutionCoordinator
import example.nucleus.player.VideoResponseCache
import example.nucleus.player.YouTubeVideoSourceResolver
import example.nucleus.utils.requestGcAfterRelease
import example.nucleus.innertube.YouTube
import example.youtube.YouTubeService
import example.youtube.model.YouTubeSearchItem
import example.youtube.model.YouTubeVideo
import example.youtube.model.YouTubeVideoDetails
import io.github.aakira.napier.Napier
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Espera tras cambiar de canción antes de precargar el vídeo siguiente (evita saltos rápidos). */
private const val PREFETCH_DEBOUNCE_MS = 650L

/**
 * El streaming SABR de vídeo queda deshabilitado por inestabilidad en los seeks.
 * Se mantiene el código y los tests para reactivarlo poniendo esto a true.
 */
private const val SABR_VIDEO_ENABLED = false

/** Interruptores solo para pruebas manuales, apagados por defecto. */
private fun readTestFlag(property: String, env: String): Boolean {
    val raw = System.getProperty(property)?.trim()?.lowercase()
        ?: System.getenv(env)?.trim()?.lowercase()
    return raw == "1" || raw == "true" || raw == "yes" || raw == "on"
}

data class SongVideoUiState(
    val songId: String? = null,
    val songTitle: String = "",
    val songArtist: String = "",
    val songThumbnailUrl: String? = null,
    val isLive: Boolean = false,
    val loading: Boolean = false,
    val status: String? = null,
    val error: String? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val bufferedUntilMs: Long = 0L,
    val volume: Int = 100,
    val isMuted: Boolean = false,
)

/**
 * Reproduce el vídeo de YouTube de la canción actual en la capa fullscreen in-app.
 *
 * La música del reproductor principal se pausa mientras el vídeo está abierto y
 * se reanuda (en la posición del vídeo) al terminar la animación de salida. Al
 * cerrar (o fallar) se liberan libmpv, la textura D3D11, proxies y temporales:
 * cuando no se usa el vídeo no queda memoria nativa retenida.
 */
class SongVideoViewModel(
    private val service: YouTubeService,
    private val playerService: YouTubePlayerService,
    private val musicPlayer: PlayerViewModel,
    private val userPreferences: UserPreferencesRepository,
) : ApplicationViewModel() {
    private val _state = MutableStateFlow(SongVideoUiState())
    val state: StateFlow<SongVideoUiState> = _state.asStateFlow()

    /** Visibilidad lógica del overlay de vídeo (se apaga al pedir salir). */
    private val _fullscreen = MutableStateFlow(false)
    val fullscreen: StateFlow<Boolean> = _fullscreen.asStateFlow()

    /** Visible integrado en la portada de Now Playing. */
    private val _embedded = MutableStateFlow(false)
    val embedded: StateFlow<Boolean> = _embedded.asStateFlow()

    /** True cuando el overlay fullscreen ya terminó su animación de salida. */
    private val _overlayDisposed = MutableStateFlow(true)

    private var returnToEmbeddedAfterFullscreen = false

    /** Hay una sesión de vídeo visible (integrada o fullscreen). */
    private val isPresented: Boolean
        get() = _fullscreen.value || _embedded.value

    private val _windowMode = MutableStateFlow(SongVideoWindowMode.FULLSCREEN)
    val windowMode: StateFlow<SongVideoWindowMode> = _windowMode.asStateFlow()

    private val _quality = MutableStateFlow(SongVideoQuality.AUTO)
    val quality: StateFlow<SongVideoQuality> = _quality.asStateFlow()

    /** True mientras hay una sesión de vídeo (incluida su animación de salida). */
    private val _sessionActive = MutableStateFlow(false)
    val sessionActive: StateFlow<Boolean> = _sessionActive.asStateFlow()

    private var loadJob: Job? = null
    private var closeFallbackJob: Job? = null
    private var activeSong: MediaMetadata? = null
    private var startPositionMs: Long = 0L
    private var resumeAudioOnExit: Boolean = false
    private var pendingResumeAudio: Boolean = false
    private var pendingSeekAudio: Boolean = true
    private var volumeBeforeMute: Int = 100
    private var audioPausedForVideo: Boolean = false
    private var forcedStartPositionMs: Long? = null
    private var startPausedAfterLoad: Boolean = false
    /** El usuario pausó el vídeo a mano: al salir, la música debe quedar en pausa. */
    private var videoPausedByUser: Boolean = false
    private var prefetchJob: Job? = null
    private var prefetchSongId: String? = null
    private var prefetchCurrentJob: Job? = null
    private var prefetchCurrentSongId: String? = null

    /**
     * Caché limitada con TTL y solicitudes compartidas entre precarga y apertura
     * del vídeo. No crea libmpv, textura ni proxies; solo guarda URLs y metadatos.
     */
    private val videoResolution = VideoResolutionCoordinator(
        resolver = { videoId, maxHeight ->
            val startedAtMs = System.currentTimeMillis()
            val result = YTPlayerutils.resolveVideoPlayback(videoId, maxHeight = maxHeight)
            val error = result.exceptionOrNull()
            if (error is CancellationException) throw error
            Napier.i(
                "[SongVideo][timing] resolver " + videoId + " red=" +
                    (System.currentTimeMillis() - startedAtMs) + "ms ok=" + (error == null),
            )
            result
        },
    )

    @Volatile private var songVideoEnabled: Boolean = true

    /** Solo pruebas: -Dpalta.forceSabrVideo=true o PALTA_FORCE_SABR_VIDEO=1. */
    private val forceSabrVideoForTesting: Boolean =
        readTestFlag("palta.forceSabrVideo", "PALTA_FORCE_SABR_VIDEO")

    init {
        musicPlayer.registerVideoPlaybackController(object : VideoPlaybackController {
            override fun isPresented(): Boolean = _fullscreen.value || _embedded.value

            override fun snapshot(): VideoPlaybackSnapshot {
                val state = _state.value
                return VideoPlaybackSnapshot(
                    isPlaying = state.isPlaying,
                    isLoading = state.loading,
                    isBuffering = state.isBuffering,
                    hasError = state.error != null,
                    positionMs = state.positionMs,
                    durationMs = state.durationMs,
                )
            }

            override fun togglePlayPause() = this@SongVideoViewModel.togglePlayPause()
            override fun next() = skipNext()
            override fun previous() = skipPrevious()
            override fun seekTo(positionMs: Long) = this@SongVideoViewModel.seekTo(positionMs)
            override fun stop() = stopPlayback()
        })
        // Mantiene sincronizados el estado del thumbar/SMTC con el vídeo activo.
        viewModelScope.launch {
            _state
                .map { listOf(it.songId, it.isPlaying, it.loading, it.isBuffering, it.error != null) }
                .distinctUntilChanged()
                .collect { musicPlayer.onVideoPlaybackChanged() }
        }
        viewModelScope.launch {
            _fullscreen.collect { musicPlayer.onVideoPlaybackChanged() }
        }
        viewModelScope.launch {
            _embedded.collect { musicPlayer.onVideoPlaybackChanged() }
        }
        viewModelScope.launch {
            playerService.isPlaying.collect { playing ->
                if (_sessionActive.value) _state.update { it.copy(isPlaying = playing) }
            }
        }
        viewModelScope.launch {
            playerService.isBuffering.collect { buffering ->
                if (_sessionActive.value) _state.update { it.copy(isBuffering = buffering) }
            }
        }
        viewModelScope.launch {
            playerService.positionMs.collect { position ->
                if (_sessionActive.value) {
                    val posMs = position.coerceAtLeast(0L)
                    val bufferedMs = maxOf(
                        playerService.bufferedUntilMs.value,
                        playerService.sabrBufferedEndMs(posMs),
                    )
                    _state.update { it.copy(positionMs = posMs, bufferedUntilMs = bufferedMs) }
                }
            }
        }
        viewModelScope.launch {
            playerService.durationMs.collect { duration ->
                if (_sessionActive.value && duration > 0L) {
                    _state.update { it.copy(durationMs = duration) }
                }
            }
        }
        viewModelScope.launch {
            playerService.bufferedUntilMs.collect { buffered ->
                if (_sessionActive.value) {
                    val mergedMs = maxOf(
                        buffered.coerceAtLeast(0L),
                        playerService.sabrBufferedEndMs(_state.value.positionMs),
                    )
                    _state.update { it.copy(bufferedUntilMs = mergedMs) }
                }
            }
        }
        viewModelScope.launch {
            playerService.error.collect { error ->
                if (error != null && _sessionActive.value && _state.value.error == null) {
                    _state.update {
                        it.copy(loading = false, status = null, error = error)
                    }
                    // Error de reproducción: invalidar lo cacheado para esa canción y liberar ya
                    // la memoria de vídeo; retry vuelve a resolver desde cero.
                    activeSong?.id?.let { failedSongId ->
                        videoResolution.invalidate(failedSongId)
                        VideoResponseCache.invalidate(failedSongId)
                    }
                    playerService.dispose()
                }
            }
        }
        viewModelScope.launch {
            playerService.ended.collect {
                if (_sessionActive.value && !_state.value.loading && _state.value.error == null) {
                    onVideoEnded()
                }
            }
        }
        // La canción cambia (teclas multimedia, siguiente en la cola...): salir del
        // vídeo sin tocar el audio nuevo y pausar el vídeo para no solapar sonido.
        viewModelScope.launch {
            musicPlayer.uiState
                .map { it.currentSong?.id }
                .distinctUntilChanged()
                .collect { currentSongId ->
                    val activeId = activeSong?.id
                    if (isPresented && activeId != null && currentSongId != activeId) {
                        beginExit(resumeAudio = false, seekAudio = false, pauseVideo = true)
                    }
                }
        }
        viewModelScope.launch {
            userPreferences.songVideoEnabled.collect { enabled ->
                songVideoEnabled = enabled
            }
        }
        viewModelScope.launch {
            userPreferences.songVideoWindowMode.collect { mode ->
                _windowMode.value = mode
            }
        }
        viewModelScope.launch {
            userPreferences.songVideoQuality.collect { quality ->
                _quality.value = quality
            }
        }
        // El volumen del vídeo es el mismo que el del reproductor principal:
        // PlayerVolumeVertical/hotkeys/espejo de estado comparten una sola fuente.
        viewModelScope.launch {
            musicPlayer.volume.collect { volume ->
                if (volume > 0) volumeBeforeMute = volume
                if (_sessionActive.value) {
                    playerService.setVolume(volume)
                    _state.update { it.copy(volume = volume, isMuted = volume == 0) }
                }
            }
        }
    }

    /**
     * Abre el overlay de vídeo fullscreen para [song]. La música sigue sonando
     * mientras se busca/resuelve el vídeo y solo se pausa cuando la reproducción
     * del vídeo va a comenzar de verdad (sincronizando la posición con el audio).
     */
    fun openFullscreen(song: MediaMetadata) {
        if (!songVideoEnabled || !Platform.isWindows || song.isLive) return
        if (_fullscreen.value && activeSong?.id == song.id) return
        // Si el vídeo ya está integrado (o cargando) en la portada, expandirlo
        // reutiliza la sesión y la textura sin volver a resolver ni reiniciar.
        if (activeSong?.id == song.id && _sessionActive.value) {
            returnToEmbeddedAfterFullscreen = _embedded.value
            _embedded.value = false
            _overlayDisposed.value = false
            _fullscreen.value = true
            return
        }
        if (activeSong != null) {
            finalizeClose(resumeAudio = false, seekAudio = false)
        }
        startSession(song, fullscreen = true)
    }

    /**
     * Alterna el vídeo integrado en la portada de Now Playing: lo abre si no hay
     * sesión o lo cierra liberando libmpv, la textura y los proxies.
     */
    fun toggleEmbedded(song: MediaMetadata) {
        if (!songVideoEnabled || !Platform.isWindows || song.isLive) return
        if (activeSong?.id == song.id && _sessionActive.value) {
            if (_embedded.value) closeEmbedded()
            return
        }
        if (_fullscreen.value) return
        if (activeSong != null) finalizeClose(resumeAudio = false, seekAudio = false)
        startSession(song, fullscreen = false)
    }

    fun closeEmbedded() {
        if (!_embedded.value) return
        // Si el vídeo estaba pausado a mano, la canción también debe seguir en pausa
        // (sincronizada en la posición del vídeo), no reanudarse sola.
        finalizeClose(resumeAudio = resumeAudioOnExit && !videoPausedByUser, seekAudio = true)
    }

    /** Cierra el vídeo sin reanudar el audio (p. ej. parada desde controles del sistema). */
    fun stopPlayback() {
        if (!isPresented) return
        beginExit(resumeAudio = false, seekAudio = false, pauseVideo = true)
    }

    private fun startSession(song: MediaMetadata, fullscreen: Boolean) {
        val startVolume = musicPlayer.volume.value.coerceIn(0, 100)
        volumeBeforeMute = startVolume.takeIf { it > 0 } ?: 100

        activeSong = song
        audioPausedForVideo = false
        forcedStartPositionMs = null
        startPausedAfterLoad = false
        resumeAudioOnExit = false
        pendingResumeAudio = false
        pendingSeekAudio = true
        returnToEmbeddedAfterFullscreen = false
        videoPausedByUser = false
        closeFallbackJob?.cancel()
        closeFallbackJob = null
        // Publicar el estado antes de encender los flags: la portada ya conoce
        // el songId cuando empieza a componer el vídeo integrado.
        _state.value = SongVideoUiState(
            songId = song.id,
            songTitle = song.title,
            songArtist = song.artists.joinToString(", ") { it.name },
            songThumbnailUrl = song.thumbnailUrl,
            isLive = song.isLive,
            loading = true,
            status = "Buscando vídeo…",
            durationMs = song.duration.coerceAtLeast(0).toLong() * 1000L,
            volume = startVolume,
            isMuted = startVolume == 0,
        )
        _sessionActive.value = true
        _embedded.value = !fullscreen
        _fullscreen.value = fullscreen
        _overlayDisposed.value = !fullscreen
        playerService.setVolume(startVolume)
        startLoad(song)
    }

    /** Pide salir del vídeo: el overlay anima la salida y luego se limpia todo. */
    fun closeFullscreen() {
        if (!_fullscreen.value) return
        if (returnToEmbeddedAfterFullscreen) {
            // Venía del vídeo integrado: al cerrar fullscreen la sesión sigue
            // viva y onOverlayExited devuelve la reproducción a la portada.
            _fullscreen.value = false
            pendingResumeAudio = false
            pendingSeekAudio = true
            closeFallbackJob?.cancel()
            closeFallbackJob = viewModelScope.launch {
                delay(750)
                if (returnToEmbeddedAfterFullscreen) {
                    returnToEmbeddedAfterFullscreen = false
                    _overlayDisposed.value = true
                    restoreEmbeddedAfterFullscreenExit()
                }
            }
            return
        }
        beginExit(
            resumeAudio = resumeAudioOnExit && !videoPausedByUser,
            seekAudio = true,
            pauseVideo = false,
        )
    }

    /** Llamado por el overlay cuando termina su animación de salida y sale de composición. */
    fun onOverlayExited() {
        closeFallbackJob?.cancel()
        closeFallbackJob = null
        _overlayDisposed.value = true
        if (_embedded.value) return
        if (returnToEmbeddedAfterFullscreen) {
            returnToEmbeddedAfterFullscreen = false
            restoreEmbeddedAfterFullscreenExit()
            return
        }
        if (activeSong != null || _sessionActive.value) {
            finalizeClose(pendingResumeAudio, pendingSeekAudio)
        }
    }

    private fun restoreEmbeddedAfterFullscreenExit() {
        if (_embedded.value) return
        if (_sessionActive.value && activeSong != null) {
            _embedded.value = true
            pendingResumeAudio = false
            pendingSeekAudio = true
        } else {
            finalizeClose(pendingResumeAudio, pendingSeekAudio)
        }
    }

    suspend fun awaitSessionClosed() {
        sessionActive.first { !it }
    }

    /** Espera a que el overlay fullscreen termine su animación de salida. */
    suspend fun awaitOverlayExited() {
        _overlayDisposed.first { it }
    }

    /**
     * Precarga el vídeo de la canción actual (prioridad alta, sin debounce) y el
     * de la siguiente (con debounce). No crea libmpv, textura ni proxies; la
     * apertura del vídeo comparte la misma resolución en curso y la caché.
     */
    fun prefetchSongVideos(currentSong: MediaMetadata?, nextSong: MediaMetadata?) {
        prefetchCurrentSongVideo(currentSong)
        prefetchNextSongVideo(nextSong)
    }

    private fun prefetchCurrentSongVideo(song: MediaMetadata?) {
        if (!isPrefetchable(song)) {
            prefetchCurrentSongId = null
            prefetchCurrentJob?.cancel()
            prefetchCurrentJob = null
            return
        }
        val target = song ?: return
        if (_sessionActive.value && activeSong?.id == target.id) return
        if (prefetchCurrentSongId == target.id && prefetchCurrentJob?.isActive == true) return
        prefetchCurrentJob?.cancel()
        prefetchCurrentSongId = target.id
        prefetchCurrentJob = viewModelScope.launch {
            runPrefetchResolution(
                songId = target.id,
                maxHeight = _quality.value.maxHeight,
                label = "actual",
            )
        }
    }

    fun prefetchNextSongVideo(nextSong: MediaMetadata?) {
        if (!isPrefetchable(nextSong)) {
            prefetchSongId = null
            prefetchJob?.cancel()
            prefetchJob = null
            return
        }
        val target = nextSong ?: return
        if (_sessionActive.value && activeSong?.id == target.id) return
        if (prefetchSongId == target.id && prefetchJob?.isActive == true) return
        prefetchSongId = target.id
        prefetchJob?.cancel()
        prefetchJob = viewModelScope.launch {
            delay(PREFETCH_DEBOUNCE_MS)
            if (_sessionActive.value && activeSong?.id == target.id) return@launch
            runPrefetchResolution(
                songId = target.id,
                maxHeight = _quality.value.maxHeight,
                label = "siguiente",
            )
        }
    }

    private suspend fun runPrefetchResolution(songId: String, maxHeight: Int, label: String) {
        val outcome = try {
            videoResolution.resolve(
                scope = viewModelScope,
                videoId = songId,
                maxHeight = maxHeight,
                accountTag = videoAccountTag(),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            Napier.w("[SongVideo] precarga falló para " + songId + ": " + t.message)
            return
        }
        val error = outcome.result.exceptionOrNull()
        if (error is CancellationException) throw error
        if (error != null) {
            Napier.w("[SongVideo] precarga falló para " + songId + " (" + label + "): " + error.message)
        } else if (outcome.source != VideoResolutionCoordinator.Source.CACHE) {
            Napier.d(
                "[SongVideo][timing] precarga " + label + " " + songId +
                    " source=" + outcome.source + " wait=" + outcome.elapsedMs + "ms",
            )
        }
    }

    private fun isPrefetchable(song: MediaMetadata?): Boolean =
        song != null &&
            song.isVideoSong &&
            !song.isLive &&
            songVideoEnabled &&
            Platform.isWindows

    private fun videoAccountTag(): String = YouTube.cookie?.hashCode()?.toString() ?: "anon"

    /** Cancela las precargas en curso sin descartar lo ya cacheado. */
    fun cancelPrefetch() {
        prefetchSongId = null
        prefetchJob?.cancel()
        prefetchJob = null
        prefetchCurrentSongId = null
        prefetchCurrentJob?.cancel()
        prefetchCurrentJob = null
    }

    fun toggleWindowMode() {
        val next = when (_windowMode.value) {
            SongVideoWindowMode.FULLSCREEN -> SongVideoWindowMode.MAXIMIZED
            SongVideoWindowMode.MAXIMIZED -> SongVideoWindowMode.FULLSCREEN
        }
        _windowMode.value = next
        viewModelScope.launch { userPreferences.setSongVideoWindowMode(next) }
    }

    fun setQuality(quality: SongVideoQuality) {
        if (_quality.value == quality) return
        _quality.value = quality
        viewModelScope.launch { userPreferences.setSongVideoQuality(quality) }

        val song = activeSong ?: return
        if (!isPresented || _state.value.loading || _state.value.error != null) return
        videoResolution.clear()
        val position = playerService.positionMs.value.takeIf { it > 0L } ?: _state.value.positionMs
        val wasPlaying = _state.value.isPlaying
        loadJob?.cancel()
        loadJob = null
        playerService.dispose()
        forcedStartPositionMs = position
        startPausedAfterLoad = !wasPlaying
        _state.update {
            it.copy(
                loading = true,
                status = "Cambiando calidad…",
                isPlaying = false,
                isBuffering = false,
                positionMs = position,
                bufferedUntilMs = 0L,
            )
        }
        startLoad(song)
    }

    fun retry() {
        val song = activeSong ?: return
        if (!isPresented) return
        loadJob?.cancel()
        loadJob = null
        playerService.dispose()
        if (audioPausedForVideo) {
            if (resumeAudioOnExit && musicPlayer.uiState.value.playbackState != PlaybackState.PLAYING) {
                // Reanudar la música mientras se vuelve a buscar el vídeo.
                musicPlayer.resume()
                audioPausedForVideo = false
                forcedStartPositionMs = null
            } else {
                forcedStartPositionMs = startPositionMs
            }
        } else {
            forcedStartPositionMs = null
        }
        _state.update {
            it.copy(
                loading = true,
                status = "Buscando vídeo…",
                error = null,
                isPlaying = false,
                isBuffering = false,
                positionMs = if (audioPausedForVideo) startPositionMs else it.positionMs,
            )
        }
        startLoad(song)
    }

    fun togglePlayPause() {
        val state = _state.value
        if (!isPresented || state.loading || state.error != null) return
        val wasPlaying = state.isPlaying
        playerService.togglePlayPause()
        // Al pausar a mano recordamos que la pausa es intencional para no reanudar
        // la música sola al cerrar el vídeo.
        videoPausedByUser = wasPlaying
    }

    fun seekTo(positionMs: Long) {
        val state = _state.value
        if (!isPresented || state.isLive || state.durationMs <= 0L) return
        val target = positionMs.coerceIn(0L, state.durationMs)
        playerService.seekTo(target)
        _state.update { it.copy(positionMs = target) }
    }

    fun seekRelative(deltaMs: Long) {
        val state = _state.value
        if (!isPresented || state.loading || state.error != null || state.isLive) return
        seekTo((state.positionMs + deltaMs).coerceAtLeast(0L))
    }

    fun setVolume(value: Int) {
        val clamped = value.coerceIn(0, 100)
        if (clamped > 0) volumeBeforeMute = clamped
        _state.update { it.copy(volume = clamped, isMuted = clamped == 0) }
        playerService.setVolume(clamped)
        musicPlayer.setVolume(clamped)
    }

    fun nudgeVolume(delta: Int) {
        if (!isPresented) return
        setVolume(_state.value.volume + delta)
    }

    fun toggleMute() {
        if (!isPresented) return
        val current = _state.value.volume
        if (current > 0) {
            volumeBeforeMute = current
            setVolume(0)
        } else {
            setVolume(volumeBeforeMute.coerceAtLeast(1))
        }
    }

    fun skipNext() {
        if (!isPresented) return
        beginExit(resumeAudio = false, seekAudio = false, pauseVideo = true)
        musicPlayer.next()
    }

    fun skipPrevious() {
        if (!isPresented) return
        val position = playerService.positionMs.value.takeIf { it > 0L } ?: _state.value.positionMs
        if (position > 3_000L) {
            seekTo(0L)
            return
        }
        beginExit(resumeAudio = true, seekAudio = false, pauseVideo = true)
        musicPlayer.previous()
    }

    private fun beginExit(resumeAudio: Boolean, seekAudio: Boolean, pauseVideo: Boolean) {
        if (!isPresented) return
        val wasFullscreen = _fullscreen.value
        pendingResumeAudio = resumeAudio
        pendingSeekAudio = seekAudio
        if (pauseVideo) playerService.pause()
        _fullscreen.value = false
        _embedded.value = false
        returnToEmbeddedAfterFullscreen = false
        if (loadJob?.isActive == true) {
            loadJob?.cancel()
            loadJob = null
        }
        closeFallbackJob?.cancel()
        if (!wasFullscreen) {
            // Vídeo integrado: no hay overlay que espere una animación de salida.
            finalizeClose(resumeAudio, seekAudio)
            return
        }
        closeFallbackJob = viewModelScope.launch {
            // Red de seguridad si el overlay no llega a componerse (p. ej. cierre
            // durante la transición de entrada): el onDispose normal lo cancela.
            delay(750)
            finalizeClose(pendingResumeAudio, pendingSeekAudio)
        }
    }

    private fun finalizeClose(resumeAudio: Boolean, seekAudio: Boolean) {
        closeFallbackJob?.cancel()
        closeFallbackJob = null
        loadJob?.cancel()
        loadJob = null
        val song = activeSong
        val videoPosition = playerService.positionMs.value
            .takeIf { it > 0L } ?: _state.value.positionMs
        val audioWasPaused = audioPausedForVideo
        _fullscreen.value = false
        _embedded.value = false
        _overlayDisposed.value = true
        returnToEmbeddedAfterFullscreen = false
        playerService.dispose()
        activeSong = null
        _state.value = SongVideoUiState()

        val currentSong = musicPlayer.uiState.value.currentSong
        val sameSong = song != null && currentSong?.id == song.id
        if (sameSong && audioWasPaused) {
            if (seekAudio && videoPosition > 500L && !currentSong.isLive) {
                musicPlayer.seekTo(videoPosition)
            }
            if (resumeAudio) musicPlayer.resume()
        }
        pendingResumeAudio = false
        pendingSeekAudio = true
        resumeAudioOnExit = false
        audioPausedForVideo = false
        forcedStartPositionMs = null
        startPausedAfterLoad = false
        videoPausedByUser = false
        _sessionActive.value = false
        // Liberar libmpv/textura/buffers de vídeo y luego pedir una pasada de GC
        // fuera del hilo de UI para devolver esa memoria al sistema.
        requestGcAfterRelease()
    }

    /** Pausa la música justo cuando el vídeo ya está listo y sincroniza la posición. */
    private fun pauseAudioForVideo(): Long {
        if (!audioPausedForVideo) {
            val playbackState = musicPlayer.uiState.value.playbackState
            resumeAudioOnExit = playbackState == PlaybackState.PLAYING ||
                playbackState == PlaybackState.BUFFERING ||
                playbackState == PlaybackState.LOADING
            audioPausedForVideo = true
            musicPlayer.pauseForExternalPlayback()
        }
        val forced = forcedStartPositionMs
        forcedStartPositionMs = null
        val position = forced
            ?: musicPlayer.progressState.value.positionMs.coerceAtLeast(0L)
        startPositionMs = position
        return position
    }

    private fun startLoad(song: MediaMetadata) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            var pendingDash: YouTubeVideoSourceResolver.DashPlayback? = null
            val loadStartedAtMs = System.currentTimeMillis()
            fun elapsedMs(): Long = System.currentTimeMillis() - loadStartedAtMs
            try {
                val maxHeight = _quality.value.maxHeight

                if (forceSabrVideoForTesting && SABR_VIDEO_ENABLED) {
                    Napier.w("[SongVideo][test] forzar SABR activo: se intenta el streaming SABR antes que las rutas directas")
                    if (tryPlaySabrStreaming(song, maxHeight, force = true)) return@launch
                    Napier.w("[SongVideo][test] SABR forzado no arrancó; se continua con las rutas normales")
                }

                // 1) Misma cadena de clientes/PoToken/cookies que el audio de la app.
                //    Se comparte con la precarga (single-flight) y se reutiliza la
                //    respuesta /player del audio si está en caché.
                _state.update { it.copy(status = "Buscando vídeo…") }
                val outcome = try {
                    videoResolution.resolve(
                        scope = viewModelScope,
                        videoId = song.id,
                        maxHeight = maxHeight,
                        accountTag = videoAccountTag(),
                    )
                } catch (e: CancellationException) {
                    throw e
                }
                val directClientVideo = outcome.result.getOrNull()
                val directError = outcome.result.exceptionOrNull()
                if (directError is CancellationException) throw directError
                if (directError != null) {
                    Napier.w(
                        "[SongVideo] cadena de clientes sin vídeo para " + song.id +
                            " (" + outcome.source + "): " + directError.message,
                    )
                }
                Napier.i(
                    "[SongVideo][timing] " + song.id + " resolve=" + outcome.source +
                        " wait=" + outcome.elapsedMs + "ms ok=" + (directClientVideo != null) +
                        " total=" + elapsedMs() + "ms",
                )
                ensureActive()
                if (directClientVideo != null) {
                    playResolvedVideo(song.toYouTubeVideo(), directClientVideo)
                    Napier.i(
                        "[SongVideo][timing] " + song.id + " started direct total=" +
                            elapsedMs() + "ms",
                    )
                    return@launch
                }

                // 2) DASH local vía NewPipe con rangos SegmentBase.
                val detailsStartedAtMs = System.currentTimeMillis()
                val details = tryFetchVideoDetails(song.id)
                ensureActive()
                Napier.i(
                    "[SongVideo][timing] " + song.id + " details=" +
                        (System.currentTimeMillis() - detailsStartedAtMs) +
                        "ms found=" + (details != null) + " total=" + elapsedMs() + "ms",
                )
                if (details != null) {
                    val durationMs = details.video.durationSeconds * 1000L
                    if (durationMs > 0L) _state.update { it.copy(durationMs = durationMs) }
                    val dashStartedAtMs = System.currentTimeMillis()
                    val dash = YouTubeVideoSourceResolver.buildDashPlayback(details, maxHeight)
                    Napier.i(
                        "[SongVideo][timing] " + song.id + " dash=" +
                            (System.currentTimeMillis() - dashStartedAtMs) +
                            "ms ready=" + (dash != null) + " total=" + elapsedMs() + "ms",
                    )
                    if (dash != null) {
                        pendingDash = dash
                        _state.update { it.copy(status = "Cargando vídeo…") }
                        revealSurface()
                        ensureActive()
                        val startPos = pauseAudioForVideo()
                        playerService.playManifest(
                            dash.manifestUrl,
                            dash.cleanupUrls,
                            startPositionMs = startPos,
                        )
                        pendingDash = null
                        finishLoad(startPos)
                        Napier.i(
                            "[SongVideo][timing] " + song.id + " started dash total=" +
                                elapsedMs() + "ms",
                        )
                        return@launch
                    }
                }

                // 3) yt-dlp directo: mismo vídeo exacto, sin descargar el archivo completo.
                _state.update { it.copy(status = "Resolviendo con yt-dlp…") }
                val ytDlpStartedAtMs = System.currentTimeMillis()
                val streams = tryResolveYtDlpVideo(song.id, maxHeight)
                ensureActive()
                Napier.i(
                    "[SongVideo][timing] " + song.id + " ytdlp=" +
                        (System.currentTimeMillis() - ytDlpStartedAtMs) +
                        "ms ok=" + (streams != null) + " total=" + elapsedMs() + "ms",
                )
                if (streams != null) {
                    val video = details?.video ?: song.toYouTubeVideo()
                    revealSurface()
                    ensureActive()
                    val startPos = pauseAudioForVideo()
                    playerService.playVideo(video, streams, startPositionMs = startPos)
                    finishLoad(startPos)
                    Napier.i(
                        "[SongVideo][timing] " + song.id + " started ytdlp total=" +
                            elapsedMs() + "ms",
                    )
                    return@launch
                }

                // 4) SABR en streaming (mismo vídeo exacto): los productores llenan
                //    la caché en disco mientras mpv reproduce desde el proxy local.
                if (tryPlaySabrStreaming(song, maxHeight, force = false)) return@launch

                error("No se pudo encontrar un vídeo disponible para esta canción")
            } catch (e: CancellationException) {
                                pendingDash?.let(::cleanupDashProxy)
                throw e
            } catch (t: Throwable) {
                                pendingDash?.let(::cleanupDashProxy)
                Napier.w("[SongVideo] falló " + song.id + ": " + t.message)
                if (_sessionActive.value) {
                    _state.update {
                        it.copy(
                            loading = false,
                            status = null,
                            error = t.message?.takeIf { msg -> msg.isNotBlank() }
                                ?: "No se pudo cargar el vídeo",
                        )
                    }
                    // No retener libmpv/textura mientras se muestra el error; retry reinicializa.
                    playerService.dispose()
                }
            }
        }
    }

    private suspend fun tryPlaySabrStreaming(
        song: MediaMetadata,
        maxHeight: Int,
        force: Boolean,
    ): Boolean {
        if (!SABR_VIDEO_ENABLED) return false
        if (!force && !runCatching { userPreferences.sabrEnabled.first() }.getOrDefault(true)) {
            return false
        }
        val sabrStartedAtMs = System.currentTimeMillis()
        _state.update { it.copy(status = "Preparando SABR…") }
        var session: SabrStreamSession? = null
        try {
            val approxStartMs = musicPlayer.progressState.value.positionMs.coerceAtLeast(0L)
            session = YouTubeSabrResolver.openStreaming(
                song.id,
                maxHeight = maxHeight,
                startPositionMs = approxStartMs,
                positionProvider = {
                    if (playerService.positionMs.value > 0L) {
                        playerService.positionMs.value
                    } else {
                        musicPlayer.progressState.value.positionMs.coerceAtLeast(0L)
                    }
                },
            ) { step ->
                _state.update { it.copy(status = step) }
            }
            val activeSession = session
            Napier.i(
                "[SongVideo][timing] " + song.id + " sabr-stream=" +
                    (System.currentTimeMillis() - sabrStartedAtMs) +
                    "ms ok=" + (activeSession != null),
            )
            if (activeSession == null) return false
            currentCoroutineContext().ensureActive()
            revealSurface()
            currentCoroutineContext().ensureActive()
            val startPos = pauseAudioForVideo()
            val cachedAtStart = activeSession.cachedBytes()
            val totalAtStart = activeSession.totalBytes()
            playerService.playSabrStreams(activeSession, startPositionMs = startPos)
            session = null
            finishLoad(startPos)
            Napier.i(
                "[SongVideo][timing] " + song.id + " started sabr-stream=" +
                    (System.currentTimeMillis() - sabrStartedAtMs) +
                    "ms cachedAtStart=" + cachedAtStart + "/" + totalAtStart,
            )
            return true
        } catch (e: CancellationException) {
            session?.close()
            throw e
        }
    }

    private suspend fun playResolvedVideo(
        video: YouTubeVideo,
        resolved: ResolvedVideoPlayback,
    ) {
        _state.update { it.copy(status = "Cargando vídeo…") }
        revealSurface()
        val startPos = pauseAudioForVideo()
        playerService.playVideo(
            video = video,
            streams = YtDlpResolver.ResolvedVideoStreams(
                videoUrl = resolved.videoUrl,
                audioUrl = resolved.audioUrl,
                muxed = resolved.muxed,
            ),
            startPositionMs = startPos,
        )
        finishLoad(startPos)
    }

    private suspend fun tryResolveVideoPlayback(
        videoId: String,
        maxHeight: Int,
    ): ResolvedVideoPlayback? {
        val result = YTPlayerutils.resolveVideoPlayback(videoId, maxHeight = maxHeight)
        val error = result.exceptionOrNull()
        if (error is CancellationException) throw error
        if (error != null) {
            Napier.w("[SongVideo] cadena de clientes sin vídeo para " + videoId + ": " + error.message)
        }
        return result.getOrNull()
    }

    private suspend fun tryFetchVideoDetails(videoId: String): YouTubeVideoDetails? {
        val result = runCatching { service.video(videoId) }
        val error = result.exceptionOrNull()
        if (error is CancellationException) throw error
        if (error != null) {
            Napier.w("[SongVideo] no se pudieron obtener metadatos de " + videoId + ": " + error.message)
        }
        return result.getOrNull()
    }

    private suspend fun tryResolveYtDlpVideo(
        videoId: String,
        maxHeight: Int,
    ): YtDlpResolver.ResolvedVideoStreams? {
        val result = runCatching { YtDlpResolver.resolveVideoUrls(videoId, maxHeight = maxHeight) }
        val error = result.exceptionOrNull()
        if (error is CancellationException) throw error
        if (error != null) {
            Napier.w("[SongVideo] yt-dlp falló para " + videoId + ": " + error.message)
        }
        return result.getOrNull()
    }

    private suspend fun findAlternativeVideo(
        song: MediaMetadata,
        maxHeight: Int,
    ): Pair<YouTubeVideo, ResolvedVideoPlayback>? {
        val query = buildString {
            append(song.title)
            val artists = song.artists.joinToString(" ") { it.name }
            if (artists.isNotBlank()) append(' ').append(artists)
        }.trim()
        if (query.isBlank()) return null

        _state.update { it.copy(status = "Buscando otro vídeo…") }
        val searchResult = runCatching { service.search(query) }
        val searchError = searchResult.exceptionOrNull()
        if (searchError is CancellationException) throw searchError
        val page = searchResult.getOrNull()
        if (page == null) {
            Napier.w("[SongVideo] búsqueda de vídeo alternativo falló: " + searchError?.message)
            return null
        }
        val candidates = page.items
            .filterIsInstance<YouTubeSearchItem.Video>()
            .map { it.video }
            .filter { it.id != song.id && !it.isLive && it.durationSeconds <= 15 * 60 }
            .sortedByDescending { scoreVideoCandidate(song, it) }
            .take(4)

        for (candidate in candidates) {
            if (!currentCoroutineContext().isActive) return null
            _state.update { it.copy(status = "Probando vídeo alternativo…") }
            val resolved = tryResolveVideoPlayback(candidate.id, maxHeight) ?: continue
            Napier.i(
                "[SongVideo] vídeo alternativo " + candidate.id +
                    " para " + song.id + " (" + candidate.title + ")",
            )
            return candidate to resolved
        }
        return null
    }

    private fun scoreVideoCandidate(song: MediaMetadata, video: YouTubeVideo): Int {
        val wanted = normalizeText(
            song.title + " " + song.artists.joinToString(" ") { it.name },
        )
        val got = normalizeText(video.title + " " + video.channelName.orEmpty())
        val tokens = wanted.split(Regex("[^\\p{L}\\p{N}]+")).filter { it.length > 2 }
        var score = tokens.count { got.contains(it) } * 10
        if (song.duration > 0 && video.durationSeconds > 0) {
            val diff = kotlin.math.abs(video.durationSeconds - song.duration)
            score += when {
                diff <= 10L -> 25
                diff <= 30L -> 15
                diff <= 90L -> 0
                else -> -10
            }
            if (video.durationSeconds < 30L) score -= 30
            if (video.durationSeconds > 15 * 60L) score -= 50
        }
        return score
    }

    private fun normalizeText(raw: String): String =
        java.text.Normalizer.normalize(raw.lowercase(), java.text.Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")

    private fun MediaMetadata.toYouTubeVideo(): YouTubeVideo = YouTubeVideo(
        id = id,
        title = title,
        url = "https://www.youtube.com/watch?v=" + id,
        channelName = artists.firstOrNull()?.name,
        channelUrl = null,
        durationSeconds = duration.coerceAtLeast(0).toLong(),
        thumbnailUrl = thumbnailUrl,
        viewCount = null,
        uploadedText = null,
        isLive = isLive,
    )

    private fun cleanupDashProxy(dash: YouTubeVideoSourceResolver.DashPlayback) {
        DirectStreamProxyServer.unregister(dash.manifestUrl)
        dash.cleanupUrls.forEach(DirectStreamProxyServer::unregister)
    }

    /** Da un frame a la superficie para que el HWND quede visible antes de init de mpv. */
    private suspend fun revealSurface() {
        _state.update { it.copy(loading = false, status = null) }
        delay(100)
    }

    private fun finishLoad(positionMs: Long) {
        val pauseAfterLoad = startPausedAfterLoad
        startPausedAfterLoad = false
        if (pauseAfterLoad) playerService.pause()
        _state.update {
            it.copy(
                loading = false,
                status = null,
                isPlaying = if (pauseAfterLoad) false else playerService.isPlaying.value,
                isBuffering = if (pauseAfterLoad) false else playerService.isBuffering.value,
                positionMs = positionMs.coerceAtLeast(0L),
            )
        }
    }

    private fun onVideoEnded() {
        val song = activeSong ?: return
        val sameSong = musicPlayer.uiState.value.currentSong?.id == song.id
        beginExit(resumeAudio = false, seekAudio = false, pauseVideo = false)
        if (sameSong) musicPlayer.next()
    }

    override fun onCleared() {
        musicPlayer.registerVideoPlaybackController(null)
        closeFallbackJob?.cancel()
        closeFallbackJob = null
        loadJob?.cancel()
        loadJob = null
        cancelPrefetch()
        videoResolution.clear()
        activeSong = null
        _fullscreen.value = false
        _embedded.value = false
        _overlayDisposed.value = true
        returnToEmbeddedAfterFullscreen = false
        videoPausedByUser = false
        _sessionActive.value = false
        playerService.dispose()
        requestGcAfterRelease()
    }
}
