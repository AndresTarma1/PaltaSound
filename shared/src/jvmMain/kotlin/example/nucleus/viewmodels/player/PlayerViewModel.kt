package example.nucleus.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import example.nucleus.data.account.AccountManager
import example.nucleus.data.remote.ApiService
import example.nucleus.data.repository.AudioQuality
import example.nucleus.data.repository.BackgroundStyle
import example.nucleus.data.repository.UserPreferencesRepository
import example.nucleus.db.DatabaseDao
import example.nucleus.db.entities.ArtistEntity
import example.nucleus.download.DownloadService
import example.nucleus.lyrics.LyricLine
import example.nucleus.models.MediaMetadata
import example.nucleus.models.toMediaMetadata
import example.nucleus.player.*
import example.nucleus.utils.NetworkMonitor
import example.nucleus.utils.PendingAction
import example.nucleus.utils.PendingSyncQueue
import example.nucleus.utils.awaitOnline
import example.nucleus.utils.withMissingMetadataResolved
import example.nucleus.viewmodels.queues.YouTubePlaylistQueue
import example.nucleus.innertube.YouTube
import example.nucleus.innertube.models.MediaInfo
import example.nucleus.innertube.models.SongItem
import example.nucleus.innertube.models.WatchEndpoint
import io.github.aakira.napier.Napier
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.net.HttpURLConnection
import java.net.URI
import java.util.Collections
import java.util.logging.Logger
import kotlin.time.Duration.Companion.milliseconds

class PlayerViewModel(
    private val playerService: PlayerService,
    private val streamResolver: AudioStreamResolver,
    private val mediaSession: WindowsMediaSession,
    private val apiService: ApiService,
    private val userPreferences: UserPreferencesRepository,
    val databaseDao: DatabaseDao,
    private val queueManager: QueueManager,
    private val pendingSyncQueue: PendingSyncQueue,
) : ViewModel() {
    private val log = Logger.getLogger("PlayerViewModel")

    @Volatile
    private var videoPlaybackController: VideoPlaybackController? = null

    val highResCoverArt = userPreferences.highResCoverArt
    val seekBarStyle = userPreferences.seekBarStyle
    val playbackSpeed = userPreferences.playbackSpeed

    fun setPlaybackSpeed(speed: Float) {
        viewModelScope.launch { userPreferences.setPlaybackSpeed(speed) }
    }

    val likedSongIds: StateFlow<Set<String>> = databaseDao.likedSongs()
        .map { list -> list.map { it.id }.toSet() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    private val _uiState = MutableStateFlow(PlayerUiState())
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    private val lyrics = PlayerLyricsCoordinator(uiState, viewModelScope, userPreferences)
    val currentLyrics: StateFlow<String?> = lyrics.currentLyrics
    val syncedLyrics: StateFlow<List<LyricLine>?> = lyrics.syncedLyrics
    val lyricsLoading: StateFlow<Boolean> = lyrics.lyricsLoading
    val lyricsFetchFailed: StateFlow<Boolean> = lyrics.lyricsFetchFailed
    val lyricsProvider: StateFlow<String?> = lyrics.lyricsProvider
    fun fetchLyrics() = lyrics.fetchLyrics()
    fun retryFetchLyrics() = lyrics.retryFetchLyrics()

    private val metadata = PlayerMetadataCoordinator(uiState, viewModelScope)
    val currentMediaInfo: StateFlow<MediaInfo?> = metadata.currentMediaInfo
    fun fetchMetadataInfo() = metadata.fetchMetadataInfo()

    private val _queueRestored = MutableStateFlow(false)
    /** Startup barrier: true after persisted queue hydration has finished (including the empty case). */
    val queueRestored: StateFlow<Boolean> = _queueRestored.asStateFlow()

    private val _volume = MutableStateFlow(100)
    val volume: StateFlow<Int> = _volume.asStateFlow()

    private val _progressState = MutableStateFlow(PlayerProgressState())
    val progressState: StateFlow<PlayerProgressState> = _progressState.asStateFlow()

    val mpvError: StateFlow<String?> = playerService.mpvError
    fun clearMpvError() = playerService.clearMpvError()

    /**
     * Emite la posición objetivo (ms) cada vez que el usuario realiza un salto. Se usa en Listen Together
     * para transmitir los saltos del anfitrión; es inofensivo cuando la función no está en uso.
     */
    private val _seekEvents = MutableSharedFlow<Long>(extraBufferCapacity = 8)
    val seekEvents: SharedFlow<Long> = _seekEvents.asSharedFlow()

    /** Mensajes transitorios para el usuario (por ejemplo, si una canción no se pudo reproducir). La UI los muestra como snackbars. */
    private val _playbackMessages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val playbackMessages: SharedFlow<String> = _playbackMessages.asSharedFlow()

    private val likes = PlayerLikeCoordinator(_uiState, viewModelScope, databaseDao, pendingSyncQueue)
    private val tracker = PlayerPlaybackTracker(viewModelScope, uiState, progressState, databaseDao)
    private val autoplay = PlayerAutoplayCoordinator(
        scope = viewModelScope,
        uiState = _uiState,
        userPreferences = userPreferences,
        log = log,
        isGuest = { listenTogetherGuestMode },
    )
    private val queuePersistence = PlayerQueuePersistence(
        scope = viewModelScope,
        uiState = _uiState,
        queueRestored = _queueRestored,
        userPreferences = userPreferences,
    )
    private val playback = PlayerPlaybackCoordinator(
        scope = viewModelScope,
        uiState = _uiState,
        progressState = _progressState,
        playbackMessages = _playbackMessages,
        playerService = playerService,
        streamResolver = streamResolver,
        userPreferences = userPreferences,
        databaseDao = databaseDao,
        tracker = tracker,
        isGuest = { listenTogetherGuestMode },
        onNeedMoreSongs = { state, nextIndex -> autoplay.checkAndFetchMoreSongs(state, nextIndex) },
        onPlaybackFailureExhausted = { next() },
    )
    private val queueStarter = PlayerQueueStarter(
        scope = viewModelScope,
        uiState = _uiState,
        queueManager = queueManager,
        apiService = apiService,
        autoplay = autoplay,
        log = log,
        isGuest = { listenTogetherGuestMode },
        onPlay = { song -> playback.resolveAndPlay(song) },
    )

    /**
     * Cuando es verdadero, Listen Together está aplicando un comando remoto, por lo que los
     * observadores no deben retransmitir el cambio de estado resultante (previene bucles de
     * retroalimentación entre anfitrión e invitado).
     */
    @Volatile
    var allowInternalSync: Boolean = false

    /**
     * Verdadero mientras el usuario es invitado en Listen Together: no puede controlar la
     * reproducción compartida, por lo que el botón de play/pause local se reutiliza para
     * silenciar/activar su propia salida de audio.
     */
    @Volatile
    var listenTogetherGuestMode: Boolean = false

    /**
     * En modo invitado, anadir a la cola / reproducir siguiente NO muta la cola
     * local: se entrega aqui (lo conecta ListenTogetherManager) para enviarselo
     * al anfitrion como sugerencia. Null = sin sesion LT como invitado.
     */
    @Volatile
    var guestQueueSuggestionHandler: ((MediaMetadata) -> Unit)? = null

    /**
     * Inicialización de mpv. Se delega al primer `play()` (PlayerService.play llama a init()
     * internamente), así que NO se llama al arrancar: mpv y su DLL + cache (~20 MB) se cargan
     * solo cuando el usuario reproduce algo.
     */
    fun initialize() {
        playerService.init()
        viewModelScope.launch {
            val savedVolume = userPreferences.readSavedVolume()
            playerService.setVolume(savedVolume)
        }
    }

    /** Al arranque: hidrata el volumen guardado en la UI sin crear mpv (se crea en el primer play). */
    fun primeVolume() {
        viewModelScope.launch {
            playerService.primeVolume()
        }
    }

    init {
        // Seek desde los media controls del sistema (SMTC/MPRIS) hacia el reproductor.
        mediaSession.setSeekHandler { target -> seekTo(target) }

        queuePersistence.start()

        autoplay.observeAfterRestored(queueRestored)

        viewModelScope.launch {
            userPreferences.equalizerBands.collect { bands ->
                playerService.setEqualizer(bands)
            }
        }

        viewModelScope.launch {
            userPreferences.loudnessLevel.collect { level ->
                playerService.setLoudness(level.lufs)
            }
        }

        viewModelScope.launch {
            userPreferences.crossfadeEnabled.collect { enabled ->
                playback.onCrossfadeEnabledChanged(enabled)
            }
        }

        viewModelScope.launch {
            userPreferences.crossfadeDurationSeconds.collect { seconds ->
                playback.onCrossfadeDurationChanged(seconds)
            }
        }

        viewModelScope.launch {
            userPreferences.sabrEnabled.drop(1).collect { enabled ->
                // Al reactivar SABR, las canciones marcadas en esta sesión deben
                // volver a intentarlo por la vía normal (clientes/SABR), no seguir
                // atadas a yt-dlp hasta reiniciar.
                if (enabled) YtDlpResolver.clearNeedsYtDlp()
            }
        }

        viewModelScope.launch {
            userPreferences.playbackSpeed.collect { speed ->
                playerService.setPlaybackSpeed(speed)
            }
        }

        viewModelScope.launch {
            playerService.playbackState.collect { state ->
                _uiState.update { it.copy(playbackState = state) }

                publishMediaSessionStatus()

                when (state) {
                    PlaybackState.PLAYING -> playback.onPlaybackStarted() // una pista realmente inició
                    PlaybackState.ENDED -> {
                        playback.cancelCrossfadePlan()
                        onTrackEnded()
                    }
                    PlaybackState.ERROR -> log.warning("Error de reproducción; el usuario puede reintentar manualmente")
                    else -> Unit
                }
            }
        }

        // Anti-stall: re-resolve + seek si la posición se congela o el stream muere a mitad.
        viewModelScope.launch {
            playerService.recoveryRequests.collect { resumeMs ->
                val song = _uiState.value.currentSong ?: return@collect
                val liveResumeMs = if (song.isLive) 0L else resumeMs
                Napier.w("Playback recovery requested for ${song.id} @${resumeMs}ms (live=${song.isLive})")
                _playbackMessages.tryEmit("Reconectando…")
                resolveAndPlay(song, resumePositionMs = liveResumeMs)
            }
        }

        viewModelScope.launch {
            playerService.position
                .combine(playerService.duration) { pos, dur -> pos to dur }
                .combine(playerService.bufferedUntil) { (pos, dur), buffered ->
                    Triple(pos, dur, buffered)
                }
                .distinctUntilChanged()
                .collect { (pos, dur, buffered) ->
                    _progressState.update {
                        it.copy(
                            positionMs = pos,
                            durationMs = dur,
                            bufferedUntilMs = buffered,
                        )
                    }
                }
        }

        tracker.startObserving()

        viewModelScope.launch {
            playerService.volume
                .collect { vol ->
                    _volume.value = vol
                    mediaSession.setVolume(vol / 100f)
                }
        }

        viewModelScope.launch {
            _uiState
                .map { it.currentSong }
                .distinctUntilChanged()
                .collectLatest { song ->
                    if (song != null) {
                        mediaSession.updateMetadata(
                            title = song.title,
                            artist = song.artists.joinToString(", ") { it.name },
                            album = song.album?.title ?: "",
                            // URL remota directa: el SMTC la descarga vía CreateFromUri(https://).
                            // Un archivo local (file://) es best-effort en SMTC de Windows y no carga.
                            thumbnailUrl = song.thumbnailUrl,
                            durationMs = if (song.isLive) 0L else song.duration.toLong() * 1000L,
                        )
                    } else {
                        mediaSession.resetToIdle()
                    }
                }
        }

        viewModelScope.launch {
            _uiState.map { it.currentSong?.id }
                .distinctUntilChanged()
                .filterNotNull()
                .collectLatest { fetchLyrics(); fetchMetadataInfo() }
        }
    }

    fun setAutoplayEnabled(enabled: Boolean) = autoplay.setAutoplayEnabled(enabled)

    internal fun registerVideoPlaybackController(controller: VideoPlaybackController?) {
        videoPlaybackController = controller
        publishMediaSessionStatus()
    }

    internal fun onVideoPlaybackChanged() {
        publishMediaSessionStatus()
    }

    private fun activeVideoController(): VideoPlaybackController? =
        videoPlaybackController?.takeIf { it.isPresented() }

    /** Posición del reproductor activo (vídeo si está presentado; si no, audio). */
    fun activePositionMs(): Long =
        activeVideoController()?.snapshot()?.positionMs ?: progressState.value.positionMs

    private fun publishMediaSessionStatus() {
        val video = activeVideoController()
        if (video != null) {
            val snapshot = video.snapshot()
            val playing = snapshot.isPlaying || snapshot.isBuffering
            mediaSession.setPlaybackStatus(
                isPlaying = playing,
                isPaused = !playing && !snapshot.isLoading && !snapshot.hasError,
            )
            return
        }
        val state = _uiState.value.playbackState
        mediaSession.setPlaybackStatus(
            isPlaying = state == PlaybackState.PLAYING || state == PlaybackState.BUFFERING,
            isPaused = state == PlaybackState.PAUSED,
        )
    }

    fun toggleLike() = likes.toggleLike()

    fun toggleLikeForSong(song: SongItem) = likes.toggleLikeForSong(song)

    fun playSingle(song: SongItem) = queueStarter.playSingle(song)

    fun playSingle(song: MediaMetadata) = queueStarter.playSingle(song)

    fun playAlbumFromBrowseId(
        browseId: String,
        playlistId: String? = null,
        title: String,
        startIndex: Int = 0,
        shuffle: Boolean = false,
        onEmpty: (() -> Unit)? = null
    ) = queueStarter.playAlbumFromBrowseId(browseId, playlistId, title, startIndex, shuffle, onEmpty)

    fun playAlbumWithSuggestions(
        songs: List<SongItem>,
        browseId: String,
        playlistId: String?,
        title: String,
        shuffle: Boolean = false,
    ) = queueStarter.playAlbumWithSuggestions(songs, browseId, playlistId, title, shuffle)

    fun playPlaylistFromId(
        playlistId: String,
        endpoint: WatchEndpoint? = null,
        title: String,
        startIndex: Int = 0,
        shuffle: Boolean = false,
        onEmpty: (() -> Unit)? = null
    ) = queueStarter.playPlaylistFromId(playlistId, endpoint, title, startIndex, shuffle, onEmpty)

    @JvmName("playAlbumFromSongItems")
    fun playAlbum(songs: List<SongItem>, startIndex: Int = 0, browseId: String, title: String, shuffle: Boolean = false) =
        queueStarter.playAlbum(songs, startIndex, browseId, title, shuffle)

    fun playAlbum(songs: List<MediaMetadata>, startIndex: Int = 0, browseId: String, title: String, shuffle: Boolean = false) =
        queueStarter.playAlbum(songs, startIndex, browseId, title, shuffle)

    @JvmName("playPlaylistFromSongItems")
    fun playPlaylist(songs: List<SongItem>, startIndex: Int = 0, playlistId: String, title: String, shuffle: Boolean = false) =
        queueStarter.playPlaylist(songs, startIndex, playlistId, title, shuffle)

    fun playPlaylist(songs: List<MediaMetadata>, startIndex: Int = 0, playlistId: String, title: String, shuffle: Boolean = false) =
        queueStarter.playPlaylist(songs, startIndex, playlistId, title, shuffle)

    fun playPlaylistWithQueue(queue: YouTubePlaylistQueue, shuffle: Boolean = false) =
        queueStarter.playPlaylistWithQueue(queue, shuffle)

    @JvmName("playCustomFromSongItems")
    fun playCustom(songs: List<SongItem>, startIndex: Int = 0) =
        queueStarter.playCustom(songs, startIndex)

    fun playCustom(songs: List<MediaMetadata>, startIndex: Int = 0) =
        queueStarter.playCustom(songs, startIndex)

    fun playEndpoint(endpoint: WatchEndpoint, shuffle: Boolean = false, previewSong: MediaMetadata? = null) =
        queueStarter.playEndpoint(endpoint, shuffle, previewSong)


    fun togglePlayPause() {
        activeVideoController()?.let { video ->
            video.togglePlayPause()
            return
        }
        // Como invitado en Listen Together, el anfitrión controla la reproducción — el botón de
        // play/pause silencia la salida local en su lugar. Las acciones aplicadas remotamente
        // (allowInternalSync) ignoran esto.
        if (listenTogetherGuestMode && !allowInternalSync) {
            toggleMute()
            return
        }
        val state = _uiState.value
        if (state.currentSong == null || state.queue.isEmpty() || state.currentIndex !in state.queue.indices) {
            mediaSession.resetToIdle()
            return
        }
        // Tras restaurar la cola persistente, mpv aún no tiene medio cargado: un toggle
        // (resume sin pista) no haría nada y la canción quedaría en 0:00. Hay que resolver
        // y reproducir la pista actual en su lugar.
        if (!playerService.hasLoadedMedia()) {
            resolveAndPlay(state.currentSong)
            return
        }
        playerService.togglePlayPause()
    }

    /** Pausa la música sin alterar la cola (usado al abrir un vídeo de YouTube). */
    fun pause() {
        if (playerService.hasLoadedMedia()) playerService.pause()
    }

    /**
     * Pausa la música para ceder el audio al reproductor de vídeo fullscreen.
     * Si la canción aún se está resolviendo, cancela la resolución para que no
     * empiece a sonar detrás del vídeo; [resume] la retomará al salir.
     */
    fun pauseForExternalPlayback() {
        if (playerService.hasLoadedMedia()) {
            pause()
            return
        }
        playback.cancelActiveResolution()
        _uiState.update {
            if (it.playbackState == PlaybackState.LOADING ||
                it.playbackState == PlaybackState.BUFFERING
            ) {
                it.copy(playbackState = PlaybackState.PAUSED)
            } else {
                it
            }
        }
    }

    /** Reanuda la música tras cerrar un vídeo fullscreen o un modo externo. */
    fun resume() {
        val state = _uiState.value
        if (state.currentSong == null || state.queue.isEmpty() ||
            state.currentIndex !in state.queue.indices
        ) {
            return
        }
        if (!playerService.hasLoadedMedia()) {
            resolveAndPlay(state.currentSong)
            return
        }
        playerService.resume()
    }

    fun seekTo(millis: Long) {
        activeVideoController()?.let { video ->
            video.seekTo(millis)
            return
        }
        if (_uiState.value.currentSong?.isLive == true) return
        playerService.seekTo(millis)
        _seekEvents.tryEmit(millis)
    }

    private var volumePersistJob: Job? = null

    fun setVolume(value: Int) {
        playerService.setVolume(value)
        volumePersistJob?.cancel()
        volumePersistJob = viewModelScope.launch {
            delay(500.milliseconds)
            userPreferences.setVolumen(value)
        }
    }

    /**
     * Alterna entre la salida de audio silenciada y activada.
     */
    fun toggleMute() {
        playerService.toggleMute()
    }

    fun next() {
        activeVideoController()?.let { video ->
            video.next()
            return
        }
        if (listenTogetherGuestMode && !allowInternalSync) return
        val state = _uiState.value
        if (state.queueSession.order.isEmpty()) return

        // Skip manual: no respetar Repeat.ONE (eso solo aplica al fin de pista).
        val nextIndex = PlayerQueueCoordinator.nextIndex(state, ignoreRepeatOne = true) ?: run {
            if (state.repeatMode == RepeatMode.OFF) stop()
            return
        }

        // Evitar “recargar” la misma canción si no hay avance real.
        if (nextIndex == state.currentIndex &&
            state.queueSession.order.size <= 1 &&
            state.repeatMode == RepeatMode.OFF
        ) {
            stop()
            return
        }

        playAtIndex(nextIndex)

        // Prefetch / auto-carga de cola tras el salto
        queueStarter.afterAdvance(nextIndex)
    }

    fun previous() {
        activeVideoController()?.let { video ->
            video.previous()
            return
        }
        if (listenTogetherGuestMode && !allowInternalSync) return
        val state = _uiState.value
        if (state.queueSession.order.isEmpty()) return

        // Estándar media player: >3s reinicia la pista actual; no re-resuelve stream.
        if (state.currentSong?.isLive != true && _progressState.value.positionMs > 3000L) {
            seekTo(0L)
            return
        }

        val prevIndex = PlayerQueueCoordinator.previousIndex(state, ignoreRepeatOne = true) ?: return
        if (prevIndex == state.currentIndex) {
            // Ya en la primera (o cola de 1): solo reiniciar sin cascade resolve.
            seekTo(0L)
            return
        }
        playAtIndex(prevIndex)
    }

    fun toggleShuffle() {
        _uiState.update(PlayerQueueCoordinator::toggleShuffle)
        // El orden cambio: la siguiente pista puede ser otra.
        playback.prefetchNext()
    }

    fun toggleRepeat() {
        _uiState.update {
            it.copy(
                repeatMode = when (it.repeatMode) {
                    RepeatMode.OFF -> RepeatMode.ALL
                    RepeatMode.ALL -> RepeatMode.ONE
                    RepeatMode.ONE -> RepeatMode.OFF
                }
            )
        }
    }

    fun stop() {
        activeVideoController()?.stop()
        playback.stopPendingPlayback()
        playerService.stop()
        _progressState.value = PlayerProgressState()
        _uiState.update {
            it.copy(
                currentSong = null,
                queue = emptyList(),
                currentIndex = 0,
                playbackState = PlaybackState.IDLE
            )
        }
        mediaSession.resetToIdle()
    }

    /** Invitado: entrega la canción al host como sugerencia y avisa en pantalla. */
    private fun suggestToHost(song: MediaMetadata) {
        guestQueueSuggestionHandler?.invoke(song)
        _playbackMessages.tryEmit("Sugerencia enviada al anfitrión")
    }

    fun addToQueue(song: SongItem) = addToQueue(song.toMediaMetadata())

    fun addToQueue(song: MediaMetadata) {
        if (listenTogetherGuestMode && !allowInternalSync) {
            suggestToHost(song)
            return
        }
        // append() agrega la canción al final del orden de reproducción, lo cual es correcto
        // tanto si el barajeo está activado como no (termina al final del orden barajeo actual).
        // No se necesita re-barajear.
        _uiState.update { state -> PlayerQueueCoordinator.append(state, song) }
        playback.prefetchNext()
    }

    fun playNext(song: SongItem) = playNext(song.toMediaMetadata())

    fun playNext(song: MediaMetadata) {
        if (listenTogetherGuestMode && !allowInternalSync) {
            suggestToHost(song)
            return
        }
        // insertNext() coloca la canción justo después de la actual en el orden de reproducción,
        // lo cual ya respeta el barajeo (currentIndex es un índice dentro del orden barajeo). El
        // código anterior TAMBIÉN llamaba a rebuildShuffleOrder aquí, lo cual duplicaba la canción
        // y re-barajeaba toda la cola — enviando la pista "reproducir siguiente" a una posición
        // aleatoria/última. Usar insertNext solo.
        _uiState.update { state -> PlayerQueueCoordinator.insertNext(state, song) }
        // La siguiente pista cambio: recalienta su resolucion en segundo plano.
        playback.prefetchNext()
    }

    /** Añade una colección completa al final de la cola. */
    fun addToQueue(songs: List<SongItem>) {
        if (songs.isEmpty()) return
        if (listenTogetherGuestMode && !allowInternalSync) {
            songs.forEach { suggestToHost(it.toMediaMetadata()) }
            return
        }
        _uiState.update { state -> PlayerQueueCoordinator.appendAll(state, songs.map { it.toMediaMetadata() }) }
        playback.prefetchNext()
    }

    /** Inserta una colección justo después de la canción actual, en orden. */
    fun playNext(songs: List<SongItem>) {
        if (songs.isEmpty()) return
        if (listenTogetherGuestMode && !allowInternalSync) {
            songs.forEach { suggestToHost(it.toMediaMetadata()) }
            return
        }
        _uiState.update { state -> PlayerQueueCoordinator.insertNextAll(state, songs.map { it.toMediaMetadata() }) }
        playback.prefetchNext()
    }

    fun playNextResolved(song: SongItem) {
        viewModelScope.launch {
            val resolvedSong = withContext(Dispatchers.IO) { song.withMissingMetadataResolved() }
            playNext(resolvedSong)
        }
    }

    fun addToQueueResolved(song: SongItem) {
        viewModelScope.launch {
            val resolvedSong = withContext(Dispatchers.IO) { song.withMissingMetadataResolved() }
            addToQueue(resolvedSong)
        }
    }

    fun removeFromQueue(index: Int) {
        val state = _uiState.value
        if (index < 0 || index >= state.queueSession.order.size) return

        val session = state.queueSession
        val newOrder = session.order.toMutableList().apply { removeAt(index) }
        val newItems = session.items
        val newIndex = when {
            newOrder.isEmpty() -> {
                stop()
                return
            }

            index < state.currentIndex -> state.currentIndex - 1
            index == state.currentIndex -> {
                val nextIdx = index.coerceAtMost(newOrder.lastIndex)
                val nextSong = newOrder.getOrNull(nextIdx)?.let(newItems::getOrNull)
                _uiState.update {
                    it.copy(
                        queue = newOrder.mapNotNull { idx -> newItems.getOrNull(idx) },
                        currentIndex = nextIdx,
                        currentSong = nextSong,
                        queueSession = session.copy(order = newOrder, currentIndex = nextIdx)
                    )
                }
                nextSong?.let(::resolveAndPlay)
                return
            }

            else -> state.currentIndex
        }
        _uiState.update {
            it.copy(
                queue = newOrder.mapNotNull { idx -> newItems.getOrNull(idx) },
                currentIndex = newIndex,
                queueSession = session.copy(order = newOrder, currentIndex = newIndex)
            )
        }
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        _uiState.update { state -> PlayerQueueCoordinator.move(state, fromIndex, toIndex) }
    }

    /**
     * Aplica el orden soltado por el arrastre, identificado por claves de
     * ocurrencia. Solo reordena el bloque base; las sugerencias conservan su
     * sitio hasta fusionarse con la cola.
     */
    fun reorderQueueByKeys(orderedKeys: List<String>) {
        _uiState.update { state ->
            val session = state.queueSession
            val baseCount = session.suggestionStart
                ?.takeIf { it in session.order.indices }
                ?: session.order.size
            if (baseCount <= 0) return@update state
            val currentBaseKeys = (0 until baseCount).map { index ->
                session.occurrenceKeyAt(index) ?: return@update state
            }
            if (orderedKeys.size != baseCount || orderedKeys.toSet() != currentBaseKeys.toSet()) {
                return@update state
            }
            val keyToBase = currentBaseKeys.zip(session.order.take(baseCount)).toMap()
            val newBaseOrder = orderedKeys.map { keyToBase.getValue(it) }
            if (newBaseOrder == session.order.take(baseCount)) return@update state
            val newOrder = newBaseOrder + session.order.drop(baseCount)
            val currentBase = session.order.getOrNull(state.currentIndex)
            val newCurrentIndex = currentBase
                ?.let { newOrder.indexOf(it) }
                ?.takeIf { it >= 0 }
                ?: state.currentIndex
            val newSession = session.copy(order = newOrder, currentIndex = newCurrentIndex)
            state.copy(
                queueSession = newSession,
                queue = newSession.queueItems(),
                currentIndex = newCurrentIndex,
            )
        }
    }

    /** Sincroniza la cola completa desde el host (invitado) sin reiniciar la pista actual. */
    fun syncQueueFromHost(items: List<MediaMetadata>, currentIndex: Int) {
        if (items.isEmpty()) return
        val idx = currentIndex.coerceIn(0, items.lastIndex)
        val session = QueueSession(
            source = QueueSource.Custom,
            items = items,
            order = items.indices.toList(),
            currentIndex = idx,
        )
        _uiState.update {
            it.copy(
                queueSession = session,
                queue = session.queueItems(),
                currentIndex = idx,
                // No tocamos currentSong/playbackState/progress — solo la cola
            )
        }
    }

    /** Marca la canción como directo en el estado actual y en la cola (lo confirma el player response). */
    private fun markSongLive(songId: String) {
        if (_uiState.value.currentSong?.id == songId) {
            _progressState.update { it.copy(durationMs = 0L) }
        }
        _uiState.update { state ->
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

    /** Reintenta la reproducción de la canción actual (para una acción de "reintentar" en un error de reproducción). */
    fun retry() {
        val song = _uiState.value.currentSong ?: return
        _uiState.update { it.copy(error = null) }
        resolveAndPlay(song)
    }

    fun playAtIndex(index: Int) {
        if (listenTogetherGuestMode && !allowInternalSync) return
        val state = _uiState.value
        if (index < 0 || index >= state.queueSession.order.size) return

        val song = state.queueSession.order.getOrNull(index)?.let(state.queueSession.items::getOrNull) ?: return
        _progressState.update { it.copy( positionMs = 0, durationMs = song.duration.toLong() * 1000) }
        _uiState.update {
            it.copy(
                currentSong = song,
                currentIndex = index,
                error = null,
                queueSession = state.queueSession.copy(currentIndex = index)
            )
        }
        autoplay.checkAndFetchMoreSongs(_uiState.value, index)
        resolveAndPlay(song)
    }

    private fun resolveAndPlay(song: MediaMetadata, resumePositionMs: Long = 0L) {
        playback.resolveAndPlay(song, resumePositionMs)
    }

    private fun onTrackEnded() {
        if (listenTogetherGuestMode) return
        val state = _uiState.value
        when (state.repeatMode) {
            RepeatMode.ONE -> state.currentSong?.let(::resolveAndPlay)
            RepeatMode.ALL -> next()
            RepeatMode.OFF -> if (state.currentIndex < state.queue.lastIndex) next()
        }
    }

    override fun onCleared() {
        playback.cancelPendingWork()
        autoplay.cancel()
        lyrics.cancel()
        playerService.stopAudioOnly()
        super.onCleared()
    }
}
