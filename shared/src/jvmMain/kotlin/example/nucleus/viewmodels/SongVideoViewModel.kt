package example.nucleus.viewmodels

import androidx.lifecycle.viewModelScope
import example.nucleus.data.repository.SongVideoWindowMode
import example.nucleus.data.repository.UserPreferencesRepository
import example.nucleus.models.MediaMetadata
import example.nucleus.platform.Platform
import example.nucleus.player.DirectStreamProxyServer
import example.nucleus.player.ResolvedVideoPlayback
import example.nucleus.player.PlaybackState
import example.nucleus.player.SabrLocalFiles
import example.nucleus.player.YtDlpResolver
import example.nucleus.player.YouTubePlayerService
import example.nucleus.player.YouTubeSabrResolver
import example.nucleus.player.YTPlayerutils
import example.nucleus.player.YouTubeVideoSourceResolver
import example.youtube.YouTubeService
import example.youtube.model.YouTubeSearchItem
import example.youtube.model.YouTubeVideo
import example.youtube.model.YouTubeVideoDetails
import io.github.aakira.napier.Napier
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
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

    private val _windowMode = MutableStateFlow(SongVideoWindowMode.FULLSCREEN)
    val windowMode: StateFlow<SongVideoWindowMode> = _windowMode.asStateFlow()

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

    @Volatile private var songVideoEnabled: Boolean = true

    init {
        viewModelScope.launch {
            playerService.isPlaying.collect { playing ->
                if (_fullscreen.value) _state.update { it.copy(isPlaying = playing) }
            }
        }
        viewModelScope.launch {
            playerService.isBuffering.collect { buffering ->
                if (_fullscreen.value) _state.update { it.copy(isBuffering = buffering) }
            }
        }
        viewModelScope.launch {
            playerService.positionMs.collect { position ->
                if (_fullscreen.value) {
                    _state.update { it.copy(positionMs = position.coerceAtLeast(0L)) }
                }
            }
        }
        viewModelScope.launch {
            playerService.durationMs.collect { duration ->
                if (_fullscreen.value && duration > 0L) {
                    _state.update { it.copy(durationMs = duration) }
                }
            }
        }
        viewModelScope.launch {
            playerService.error.collect { error ->
                if (error != null && _fullscreen.value && _state.value.error == null) {
                    _state.update {
                        it.copy(loading = false, status = null, error = error)
                    }
                    // Error de reproducción: liberar ya la memoria de vídeo; retry reinicializa.
                    playerService.dispose()
                }
            }
        }
        viewModelScope.launch {
            playerService.ended.collect {
                if (_fullscreen.value && !_state.value.loading && _state.value.error == null) {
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
                    if (_fullscreen.value && activeId != null && currentSongId != activeId) {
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
        // El volumen del vídeo es el mismo que el del reproductor principal:
        // PlayerVolumeVertical/hotkeys/espejo de estado comparten una sola fuente.
        viewModelScope.launch {
            musicPlayer.volume.collect { volume ->
                if (volume > 0) volumeBeforeMute = volume
                if (_fullscreen.value) {
                    playerService.setVolume(volume)
                    _state.update { it.copy(volume = volume, isMuted = volume == 0) }
                }
            }
        }
    }

    /** Abre el overlay de vídeo fullscreen para [song] y pausa la música. */
    fun openFullscreen(song: MediaMetadata) {
        if (!songVideoEnabled || !Platform.isWindows || song.isLive) return
        if (_fullscreen.value && activeSong?.id == song.id) return
        if (activeSong != null) {
            finalizeClose(resumeAudio = false, seekAudio = false)
        }

        val playbackState = musicPlayer.uiState.value.playbackState
        resumeAudioOnExit = playbackState == PlaybackState.PLAYING ||
            playbackState == PlaybackState.BUFFERING ||
            playbackState == PlaybackState.LOADING
        startPositionMs = musicPlayer.progressState.value.positionMs.coerceAtLeast(0L)

        val startVolume = musicPlayer.volume.value.coerceIn(0, 100)
        volumeBeforeMute = startVolume.takeIf { it > 0 } ?: 100
        musicPlayer.pauseForExternalPlayback()

        activeSong = song
        pendingResumeAudio = false
        pendingSeekAudio = true
        closeFallbackJob?.cancel()
        closeFallbackJob = null
        _sessionActive.value = true
        _fullscreen.value = true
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
        playerService.setVolume(startVolume)
        startLoad(song, startPositionMs)
    }

    /** Pide salir del vídeo: el overlay anima la salida y luego se limpia todo. */
    fun closeFullscreen() {
        if (!_fullscreen.value) return
        beginExit(resumeAudio = resumeAudioOnExit, seekAudio = true, pauseVideo = false)
    }

    /** Llamado por el overlay cuando termina su animación de salida y sale de composición. */
    fun onOverlayExited() {
        closeFallbackJob?.cancel()
        closeFallbackJob = null
        if (activeSong != null || _sessionActive.value) {
            finalizeClose(pendingResumeAudio, pendingSeekAudio)
        }
    }

    suspend fun awaitSessionClosed() {
        sessionActive.first { !it }
    }

    fun toggleWindowMode() {
        val next = when (_windowMode.value) {
            SongVideoWindowMode.FULLSCREEN -> SongVideoWindowMode.MAXIMIZED
            SongVideoWindowMode.MAXIMIZED -> SongVideoWindowMode.FULLSCREEN
        }
        _windowMode.value = next
        viewModelScope.launch { userPreferences.setSongVideoWindowMode(next) }
    }

    fun retry() {
        val song = activeSong ?: return
        if (!_fullscreen.value) return
        loadJob?.cancel()
        loadJob = null
        playerService.dispose()
        musicPlayer.pauseForExternalPlayback()
        _state.update {
            it.copy(
                loading = true,
                status = "Buscando vídeo…",
                error = null,
                isPlaying = false,
                isBuffering = false,
                positionMs = 0L,
            )
        }
        startLoad(song, startPositionMs)
    }

    fun togglePlayPause() {
        val state = _state.value
        if (!_fullscreen.value || state.loading || state.error != null) return
        playerService.togglePlayPause()
    }

    fun seekTo(positionMs: Long) {
        val state = _state.value
        if (!_fullscreen.value || state.isLive || state.durationMs <= 0L) return
        val target = positionMs.coerceIn(0L, state.durationMs)
        playerService.seekTo(target)
        _state.update { it.copy(positionMs = target) }
    }

    fun seekRelative(deltaMs: Long) {
        val state = _state.value
        if (!_fullscreen.value || state.loading || state.error != null || state.isLive) return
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
        if (!_fullscreen.value) return
        setVolume(_state.value.volume + delta)
    }

    fun toggleMute() {
        if (!_fullscreen.value) return
        val current = _state.value.volume
        if (current > 0) {
            volumeBeforeMute = current
            setVolume(0)
        } else {
            setVolume(volumeBeforeMute.coerceAtLeast(1))
        }
    }

    fun skipNext() {
        if (!_fullscreen.value) return
        beginExit(resumeAudio = false, seekAudio = false, pauseVideo = true)
        musicPlayer.next()
    }

    fun skipPrevious() {
        if (!_fullscreen.value) return
        val position = playerService.positionMs.value.takeIf { it > 0L } ?: _state.value.positionMs
        if (position > 3_000L) {
            seekTo(0L)
            return
        }
        beginExit(resumeAudio = true, seekAudio = false, pauseVideo = true)
        musicPlayer.previous()
    }

    private fun beginExit(resumeAudio: Boolean, seekAudio: Boolean, pauseVideo: Boolean) {
        if (!_fullscreen.value) return
        pendingResumeAudio = resumeAudio
        pendingSeekAudio = seekAudio
        if (pauseVideo) playerService.pause()
        _fullscreen.value = false
        if (loadJob?.isActive == true) {
            loadJob?.cancel()
            loadJob = null
        }
        closeFallbackJob?.cancel()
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
        _fullscreen.value = false
        playerService.dispose()
        activeSong = null
        _state.value = SongVideoUiState()

        val currentSong = musicPlayer.uiState.value.currentSong
        val sameSong = song != null && currentSong?.id == song.id
        if (sameSong) {
            if (seekAudio && videoPosition > 500L && !currentSong.isLive) {
                musicPlayer.seekTo(videoPosition)
            }
            if (resumeAudio) musicPlayer.resume()
        }
        pendingResumeAudio = false
        pendingSeekAudio = true
        resumeAudioOnExit = false
        _sessionActive.value = false
    }

    private fun startLoad(song: MediaMetadata, positionMs: Long) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            var sabrFiles: SabrLocalFiles? = null
            var pendingDash: YouTubeVideoSourceResolver.DashPlayback? = null
            try {
                val sabrEnabled = runCatching { userPreferences.sabrEnabled.first() }
                    .getOrDefault(true)

                // 1) Misma cadena de clientes/PoToken/cookies que el audio de la app.
                //    Es la ruta principal para canciones cuya versión de YouTube no
                //    responde a VISIONOS/NewPipe o necesita la sesión del usuario.
                _state.update { it.copy(status = "Buscando vídeo…") }
                val directClientVideo = tryResolveVideoPlayback(song.id)
                ensureActive()
                if (directClientVideo != null) {
                    playResolvedVideo(song.toYouTubeVideo(), directClientVideo, positionMs)
                    return@launch
                }

                // 2) DASH local vía NewPipe con rangos SegmentBase.
                val details = tryFetchVideoDetails(song.id)
                ensureActive()
                if (details != null) {
                    val durationMs = details.video.durationSeconds * 1000L
                    if (durationMs > 0L) _state.update { it.copy(durationMs = durationMs) }
                    val dash = YouTubeVideoSourceResolver.buildDashPlayback(details)
                    if (dash != null) {
                        pendingDash = dash
                        _state.update { it.copy(status = "Cargando vídeo…") }
                        revealSurface()
                        ensureActive()
                        playerService.playManifest(
                            dash.manifestUrl,
                            dash.cleanupUrls,
                            startPositionMs = positionMs,
                        )
                        pendingDash = null
                        finishLoad(positionMs)
                        return@launch
                    }
                }

                // 3) Descarga completa SABR.
                if (sabrEnabled) {
                    _state.update { it.copy(status = "Preparando SABR…") }
                    sabrFiles = YouTubeSabrResolver.download(song.id) { step ->
                        _state.update { it.copy(status = step) }
                    }
                    val files = sabrFiles
                    if (files != null) {
                        ensureActive()
                        revealSurface()
                        ensureActive()
                        playerService.playSabrFiles(files, startPositionMs = positionMs)
                        sabrFiles = null
                        finishLoad(positionMs)
                        return@launch
                    }
                }

                // 4) Si el vídeo exacto no está disponible, buscar otro vídeo
                //    de la misma canción por título/artista en YouTube.
                val alternative = findAlternativeVideo(song)
                ensureActive()
                if (alternative != null) {
                    playResolvedVideo(alternative.first, alternative.second, positionMs)
                    return@launch
                }

                // 5) yt-dlp como último recurso.
                _state.update { it.copy(status = "Resolviendo con yt-dlp…") }
                val streams = tryResolveYtDlpVideo(song.id)
                ensureActive()
                if (streams != null) {
                    val video = details?.video ?: song.toYouTubeVideo()
                    revealSurface()
                    ensureActive()
                    playerService.playVideo(video, streams, startPositionMs = positionMs)
                    finishLoad(positionMs)
                    return@launch
                }

                error("No se pudo encontrar un vídeo disponible para esta canción")
            } catch (e: CancellationException) {
                sabrFiles?.delete()
                pendingDash?.let(::cleanupDashProxy)
                throw e
            } catch (t: Throwable) {
                sabrFiles?.delete()
                pendingDash?.let(::cleanupDashProxy)
                Napier.w("[SongVideo] falló " + song.id + ": " + t.message)
                if (_fullscreen.value) {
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

    private suspend fun playResolvedVideo(
        video: YouTubeVideo,
        resolved: ResolvedVideoPlayback,
        positionMs: Long,
    ) {
        _state.update { it.copy(status = "Cargando vídeo…") }
        revealSurface()
        playerService.playVideo(
            video = video,
            streams = YtDlpResolver.ResolvedVideoStreams(
                videoUrl = resolved.videoUrl,
                audioUrl = resolved.audioUrl,
                muxed = resolved.muxed,
            ),
            startPositionMs = positionMs,
        )
        finishLoad(positionMs)
    }

    private suspend fun tryResolveVideoPlayback(videoId: String): ResolvedVideoPlayback? {
        val result = YTPlayerutils.resolveVideoPlayback(videoId)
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

    private suspend fun tryResolveYtDlpVideo(videoId: String): YtDlpResolver.ResolvedVideoStreams? {
        val result = runCatching { YtDlpResolver.resolveVideoUrls(videoId) }
        val error = result.exceptionOrNull()
        if (error is CancellationException) throw error
        if (error != null) {
            Napier.w("[SongVideo] yt-dlp falló para " + videoId + ": " + error.message)
        }
        return result.getOrNull()
    }

    private suspend fun findAlternativeVideo(
        song: MediaMetadata,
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
            val resolved = tryResolveVideoPlayback(candidate.id) ?: continue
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
        _state.update {
            it.copy(
                loading = false,
                status = null,
                isPlaying = playerService.isPlaying.value,
                isBuffering = playerService.isBuffering.value,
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
        closeFallbackJob?.cancel()
        closeFallbackJob = null
        loadJob?.cancel()
        loadJob = null
        activeSong = null
        _fullscreen.value = false
        _sessionActive.value = false
        playerService.dispose()
    }
}
