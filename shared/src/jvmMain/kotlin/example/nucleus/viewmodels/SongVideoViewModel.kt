package example.nucleus.viewmodels

import androidx.lifecycle.viewModelScope
import example.nucleus.data.repository.UserPreferencesRepository
import example.nucleus.models.MediaMetadata
import example.nucleus.platform.Platform
import example.nucleus.player.DirectStreamProxyServer
import example.nucleus.player.PlaybackState
import example.nucleus.player.SabrLocalFiles
import example.nucleus.player.YtDlpResolver
import example.nucleus.player.YouTubePlayerService
import example.nucleus.player.YouTubeSabrResolver
import example.nucleus.player.YouTubeVideoSourceResolver
import example.youtube.YouTubeService
import example.youtube.model.YouTubeVideo
import io.github.aakira.napier.Napier
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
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
 * Reproduce el vídeo de YouTube de la canción actual en una ventana fullscreen.
 *
 * La música del reproductor principal se pausa mientras el vídeo está abierto y
 * se reanuda (en la posición del vídeo) al salir. La resolución sigue la misma
 * cascada que el modo YouTube: DASH local, SABR y yt-dlp como último recurso.
 */
class SongVideoViewModel(
    private val service: YouTubeService,
    private val playerService: YouTubePlayerService,
    private val musicPlayer: PlayerViewModel,
    private val userPreferences: UserPreferencesRepository,
) : ApplicationViewModel() {
    private val _state = MutableStateFlow(SongVideoUiState())
    val state: StateFlow<SongVideoUiState> = _state.asStateFlow()

    private val _fullscreen = MutableStateFlow(false)
    val fullscreen: StateFlow<Boolean> = _fullscreen.asStateFlow()

    private var loadJob: Job? = null
    private var activeSong: MediaMetadata? = null
    private var startPositionMs: Long = 0L
    private var resumeAudioOnExit: Boolean = false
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
        // Si la canción cambia mientras el vídeo está abierto (teclas multimedia,
        // siguiente en la cola...), cerramos el vídeo sin tocar el audio nuevo.
        viewModelScope.launch {
            musicPlayer.uiState
                .map { it.currentSong?.id }
                .distinctUntilChanged()
                .collect { currentSongId ->
                    val activeId = activeSong?.id
                    if (_fullscreen.value && activeId != null && currentSongId != activeId) {
                        closeInternal(resumeAudio = false, seekAudio = false)
                    }
                }
        }
        viewModelScope.launch {
            userPreferences.songVideoEnabled.collect { enabled ->
                songVideoEnabled = enabled
            }
        }
    }

    /** Abre la ventana de vídeo fullscreen para [song] y pausa la música. */
    fun openFullscreen(song: MediaMetadata) {
        if (!songVideoEnabled || !Platform.isWindows || song.isLive) return
        if (_fullscreen.value && activeSong?.id == song.id) return
        if (_fullscreen.value) closeInternal(resumeAudio = false, seekAudio = false)

        val playbackState = musicPlayer.uiState.value.playbackState
        resumeAudioOnExit = playbackState == PlaybackState.PLAYING ||
            playbackState == PlaybackState.BUFFERING ||
            playbackState == PlaybackState.LOADING
        startPositionMs = musicPlayer.progressState.value.positionMs.coerceAtLeast(0L)

        val startVolume = musicPlayer.volume.value.coerceIn(0, 100)
        volumeBeforeMute = startVolume.takeIf { it > 0 } ?: 100
        musicPlayer.pauseForExternalPlayback()

        activeSong = song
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

    /** Cierra la ventana y devuelve la música a la posición del vídeo. */
    fun closeFullscreen() {
        closeInternal(resumeAudio = resumeAudioOnExit, seekAudio = true)
    }

    fun retry() {
        val song = activeSong ?: return
        if (!_fullscreen.value) return
        loadJob?.cancel()
        playerService.stop()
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
        musicPlayer.pauseForExternalPlayback()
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
        closeInternal(resumeAudio = false, seekAudio = false)
        musicPlayer.next()
    }

    fun skipPrevious() {
        if (!_fullscreen.value) return
        val position = playerService.positionMs.value.takeIf { it > 0L } ?: _state.value.positionMs
        if (position > 3_000L) {
            seekTo(0L)
            return
        }
        closeInternal(resumeAudio = true, seekAudio = false)
        musicPlayer.previous()
    }

    private fun startLoad(song: MediaMetadata, positionMs: Long) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            var sabrFiles: SabrLocalFiles? = null
            var pendingDash: YouTubeVideoSourceResolver.DashPlayback? = null
            try {
                val sabrEnabled = runCatching { userPreferences.sabrEnabled.first() }
                    .getOrDefault(true)
                val details = runCatching { service.video(song.id) }
                    .onFailure {
                        Napier.w("[SongVideo] no se pudieron obtener metadatos de ${song.id}: ${it.message}")
                    }
                    .getOrNull()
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

                _state.update { it.copy(status = "Resolviendo con yt-dlp…") }
                val streams = YtDlpResolver.resolveVideoUrls(song.id)
                    ?: error("No se pudo obtener el vídeo de YouTube")
                ensureActive()
                val video = details?.video ?: YouTubeVideo(
                    id = song.id,
                    title = song.title,
                    url = "https://www.youtube.com/watch?v=${song.id}",
                    channelName = song.artists.firstOrNull()?.name,
                    channelUrl = null,
                    durationSeconds = song.duration.coerceAtLeast(0).toLong(),
                    thumbnailUrl = song.thumbnailUrl,
                    viewCount = null,
                    uploadedText = null,
                    isLive = song.isLive,
                )
                revealSurface()
                ensureActive()
                playerService.playVideo(video, streams, startPositionMs = positionMs)
                finishLoad(positionMs)
            } catch (e: CancellationException) {
                sabrFiles?.delete()
                pendingDash?.let(::cleanupDashProxy)
                throw e
            } catch (t: Throwable) {
                sabrFiles?.delete()
                pendingDash?.let(::cleanupDashProxy)
                Napier.w("[SongVideo] falló ${song.id}: ${t.message}")
                if (_fullscreen.value) {
                    _state.update {
                        it.copy(
                            loading = false,
                            status = null,
                            error = t.message?.takeIf { msg -> msg.isNotBlank() }
                                ?: "No se pudo cargar el vídeo",
                        )
                    }
                }
            }
        }
    }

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
        closeInternal(resumeAudio = false, seekAudio = false)
        if (sameSong) musicPlayer.next()
    }

    private fun closeInternal(resumeAudio: Boolean, seekAudio: Boolean) {
        if (!_fullscreen.value && activeSong == null) return
        val song = activeSong
        val videoPosition = playerService.positionMs.value
            .takeIf { it > 0L } ?: _state.value.positionMs

        loadJob?.cancel()
        loadJob = null
        playerService.stop()
        _fullscreen.value = false
        activeSong = null
        _state.value = SongVideoUiState()

        val current = musicPlayer.uiState.value
        val currentSong = current.currentSong
        val sameSong = song != null && currentSong?.id == song.id
        if (sameSong) {
            if (seekAudio && videoPosition > 500L && !currentSong.isLive) {
                musicPlayer.seekTo(videoPosition)
            }
            if (resumeAudio) musicPlayer.resume()
        }
        resumeAudioOnExit = false
    }

    override fun onCleared() {
        loadJob?.cancel()
        loadJob = null
        playerService.stop()
    }
}
