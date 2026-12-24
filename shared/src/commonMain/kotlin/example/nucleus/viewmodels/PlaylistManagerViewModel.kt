package example.nucleus.viewmodels

import androidx.lifecycle.viewModelScope
import example.nucleus.data.account.AccountManager
import example.nucleus.data.repository.PlaylistRepository
import example.nucleus.data.repository.PodcastRepository
import example.nucleus.data.repository.SongRepository
import example.nucleus.data.repository.UserPreferencesRepository
import example.nucleus.innertube.models.filterVideoSongs
import example.nucleus.db.DatabaseDao
import example.nucleus.models.toMediaMetadata
import example.nucleus.platform.ImageFilePicker
import example.nucleus.viewmodels.queues.YouTubePlaylistQueue
import example.nucleus.innertube.YouTube
import example.nucleus.innertube.models.SongItem
import example.nucleus.innertube.models.PlaylistItem
import example.nucleus.innertube.models.PlaylistPrivacy
import example.nucleus.innertube.models.PodcastItem
import example.nucleus.innertube.pages.PlaylistExtrasPage
import example.nucleus.innertube.pages.PlaylistPage
import io.github.aakira.napier.Napier
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.logging.Logger
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.Dispatchers

sealed class PlaylistState {
    object Loading : PlaylistState()
    data class Success(
        val playlistPage: PlaylistPage,
        val isFromCache: Boolean = false,
        val isSaved: Boolean = false,
        val isSaving: Boolean = false,
        val isLoadingForPlay: Boolean = false,
    ) : PlaylistState()
    data class Error(val message: String) : PlaylistState()
}

/** Ordenación de las canciones de una playlist (mismo menú que en YouTube Music). */
enum class PlaylistSortMode {
    TOP_RATED, MANUAL, RECENT_FIRST, OLDEST_FIRST, TITLE, ARTIST, ALBUM
}

internal fun List<SongItem>.sortedByPlaylistMode(
    mode: PlaylistSortMode,
    likedIds: Set<String>,
): List<SongItem> = when (mode) {
    PlaylistSortMode.MANUAL, PlaylistSortMode.OLDEST_FIRST -> this
    PlaylistSortMode.RECENT_FIRST -> reversed()
    PlaylistSortMode.TOP_RATED -> sortedByDescending { it.id in likedIds }
    PlaylistSortMode.TITLE -> sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title })
    PlaylistSortMode.ARTIST -> sortedWith(
        compareBy<SongItem, String>(String.CASE_INSENSITIVE_ORDER) { it.artists.firstOrNull()?.name ?: "" }
            .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title }
    )
    PlaylistSortMode.ALBUM -> sortedWith(
        compareBy<SongItem, String>(String.CASE_INSENSITIVE_ORDER) { it.album?.name ?: "" }
            .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title }
    )
}

class PlaylistManagerViewModel(
    private val repository: PlaylistRepository,
    private val songRepository: SongRepository,
    private val podcastRepository: PodcastRepository,
    private val playerCoordinator: PlayerCoordinator,
    private val databaseDao: DatabaseDao,
    private val userPreferences: UserPreferencesRepository,
) : ApplicationViewModel() {
    private val songsOnly: StateFlow<Boolean> = userPreferences.hideVideoSongs
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val _sortMode = MutableStateFlow(PlaylistSortMode.MANUAL)
    val sortMode: StateFlow<PlaylistSortMode> = _sortMode.asStateFlow()

    fun setSortMode(mode: PlaylistSortMode) {
        _sortMode.value = mode
    }

    private val likedSongIds: StateFlow<Set<String>> = databaseDao.likedSongs()
        .map { songs -> songs.map { it.id }.toSet() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    private val log = Logger.getLogger("PlaylistViewModel")

    private var loadJob: Job? = null

    private val _uiState = MutableStateFlow<PlaylistState>(PlaylistState.Loading)
    val uiState = _uiState.asStateFlow()

    private val _currentPlaylistId = MutableStateFlow<String?>(null)
    val currentPlaylistId: StateFlow<String?> = _currentPlaylistId.asStateFlow()

    /** Canciones acumuladas de todas las páginas cargadas (sin filtrar: la BD guarda todo). */
    private val _songs = MutableStateFlow<List<SongItem>>(emptyList())

    /** Vista filtrada: con Solo canciones oculta las video-songs en UI y reproducción. */
    val songs: StateFlow<List<SongItem>> = combine(_songs, songsOnly, _sortMode, likedSongIds) { list, only, mode, liked ->
        list.filterVideoSongs(only).sortedByPlaylistMode(mode, liked)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _continuation = MutableStateFlow<String?>(null)

    private val _isLoadingMore = MutableStateFlow(false)
    val isLoadingMore: StateFlow<Boolean> = _isLoadingMore.asStateFlow()

    val hasMoreSongs: StateFlow<Boolean> = _continuation
        .map { token -> token != null }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = false
        )

    /** Ultima sincronización con YouTube de la playlist abierta (null si nunca / es local). */
    private val _lastSyncedAt = MutableStateFlow<Long?>(null)
    val lastSyncedAt: StateFlow<Long?> = _lastSyncedAt.asStateFlow()

    /** Hay un refresco en segundo plano en curso (stale-while-revalidate al abrir). */
    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    // Secciones extra de la playlist (continuaciones de YouTube): sugerencias y relacionadas.
    private val _suggestions = MutableStateFlow<List<SongItem>>(emptyList())
    val suggestions: StateFlow<List<SongItem>> = _suggestions.asStateFlow()
    private val _suggestionsTitle = MutableStateFlow<String?>(null)
    val suggestionsTitle: StateFlow<String?> = _suggestionsTitle.asStateFlow()
    private val _relatedPlaylists = MutableStateFlow<List<PlaylistItem>>(emptyList())
    val relatedPlaylists: StateFlow<List<PlaylistItem>> = _relatedPlaylists.asStateFlow()
    private val _relatedTitle = MutableStateFlow<String?>(null)
    val relatedTitle: StateFlow<String?> = _relatedTitle.asStateFlow()
    private val _isLoadingExtras = MutableStateFlow(false)
    val isLoadingExtras: StateFlow<Boolean> = _isLoadingExtras.asStateFlow()
    private val _addingSuggestionIds = MutableStateFlow<Set<String>>(emptySet())
    val addingSuggestionIds: StateFlow<Set<String>> = _addingSuggestionIds.asStateFlow()
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val messages = _messages.asSharedFlow()
    private var extrasJob: Job? = null
    private val playlistContinuations = mutableMapOf<String, String>()

    /** Actualiza un campo de PlaylistState.Success de forma segura; no-op si el estado no es Success */
    private inline fun updateSuccess(transform: PlaylistState.Success.() -> PlaylistState.Success) {
        _uiState.update { state ->
            if (state is PlaylistState.Success) state.transform() else state
        }
    }

    /**
     * Texto de conteo honesto: refleja las canciones visibles cargadas, no el encabezado
     * de YouTube (que miente con "100 canciones" en listas grandes). Se recalcula tras
     * cada carga y al cambiar Solo canciones.
     */
    private fun updateCountText() {
        val count = songs.value.size
        updateSuccess {
            copy(
                playlistPage = playlistPage.copy(
                    playlist = playlistPage.playlist.copy(songCountText = "$count canciones")
                )
            )
        }
    }

    init {
        viewModelScope.launch {
            songs.collect { updateCountText() }
        }
    }

    fun loadPlaylist(playlistId: String, force: Boolean = false) {
        if (!force && _currentPlaylistId.value == playlistId && playlistId != "LOCAL_DOWNLOADS") return
        _currentPlaylistId.value = playlistId
        loadJob?.cancel()
        extrasJob?.cancel()
        _suggestions.value = emptyList()
        _suggestionsTitle.value = null
        _relatedPlaylists.value = emptyList()
        _relatedTitle.value = null
        _isLoadingExtras.value = false
        _addingSuggestionIds.value = emptySet()

        loadJob = viewModelScope.launch {
            _uiState.value = PlaylistState.Loading
            _songs.value = emptyList()
            _continuation.value = null

            // Special case: local downloads playlist
            if (playlistId == "LOCAL_DOWNLOADS") {
                val downloadedSongs = songRepository.getDownloadedSongs()
                _songs.value = downloadedSongs
                _continuation.value = null
                _uiState.value = PlaylistState.Success(
                    playlistPage = PlaylistPage(
                        playlist = PlaylistItem(
                            id = playlistId,
                            title = "Descargas",
                            author = null,
                            songCountText = "${downloadedSongs.size} canciones",
                            thumbnail = downloadedSongs.firstOrNull()?.thumbnail,
                            playEndpoint = null,
                            shuffleEndpoint = null,
                            radioEndpoint = null
                        ),
                        songs = downloadedSongs,
                        songsContinuation = null,
                        continuation = null
                    ),
                    isFromCache = true,
                    isSaved = true,
                )
                return@launch
            }

            // Special case: local playlists created in the app
            if (playlistId.startsWith("LOCAL_")) {
                val localPlaylist = repository.getCachedPlaylistItem(playlistId)
                val localSongs = repository.getCachedPlaylistSongs(playlistId) ?: emptyList()

                if (localPlaylist != null) {
                    _songs.value = localSongs
                    _continuation.value = null
                    _uiState.value = PlaylistState.Success(
                        playlistPage = PlaylistPage(
                            playlist = localPlaylist,
                            songs = localSongs,
                            songsContinuation = null,
                            continuation = null
                        ),
                        isFromCache = true,
                        isSaved = true,
                    )
                    return@launch
                }
            }

            // Podcast detail (MPSP...): reuses PlaylistScreen via YouTube.podcast — never cached locally
            if (playlistId.startsWith("MPSP")) {
                val result = YouTube.podcast(playlistId)
                if (!isActive) return@launch
                result
                    .onSuccess { page ->
                        val songs = page.episodes.map { it.asSongItem() }
                        _songs.value = songs
                        _continuation.value = page.continuation?.takeIf { it.isNotBlank() }
                        _uiState.value = PlaylistState.Success(
                            playlistPage = PlaylistPage(
                                playlist = page.podcast.asPlaylistItem(),
                                songs = songs,
                                songsContinuation = page.continuation?.takeIf { it.isNotBlank() },
                                continuation = page.continuation?.takeIf { it.isNotBlank() },
                            ),
                            isSaved = page.podcast.libraryRemoveToken != null || page.isChannelSubscribed,
                        )
                    }
                    .onFailure {
                        _uiState.value = PlaylistState.Error(it.message ?: "Error desconocido")
                    }
                return@launch
            }

            // 1. Intentar cargar desde caché local
            val cachedSongs = repository.getCachedPlaylistSongs(playlistId)
            val cachedPlaylist = repository.getCachedPlaylistItem(playlistId)

            if (!force && cachedSongs != null && cachedPlaylist != null) {
                if (repository.isPlaylistPrivate(playlistId) && !AccountManager.loginState.value) {
                    _uiState.value = PlaylistState.Error("Esta playlist es privada. Inicia sesión para verla.")
                    return@launch
                }
                log.info("Cargando playlist desde caché local: $playlistId (${cachedSongs.size} canciones)")
                _songs.value = cachedSongs
                _continuation.value = null
                val saved = repository.isPlaylistSavedOnce(playlistId)
                _lastSyncedAt.value = repository.getSavedAt(playlistId)
                _uiState.value = PlaylistState.Success(
                    playlistPage = PlaylistPage(
                        playlist = cachedPlaylist,
                        songs = cachedSongs,
                        songsContinuation = null,
                        continuation = null
                    ),
                    isFromCache = true,
                    isSaved = saved,
                )
                // Stale-while-revalidate solo si la sincronización automática está activada.
                // Con el toggle apagado se respeta la caché local y no se llama a YouTube al abrir.
                val refreshId = if (playlistId == "LM") "LM" else repository.getBrowseId(playlistId)
                if (refreshId != null && repository.isAutoSyncEnabled(playlistId)) {
                    refreshFromNetwork(playlistId, refreshId)
                } else if (refreshId != null && shouldLoadExtras(playlistId)) {
                    // Las secciones extra (Sugerencias / relacionadas) se piden aparte
                    // sin tocar la caché de canciones ni el estado de sincronización.
                    loadExtrasFromScratch(playlistId, refreshId)
                }
                return@launch
            }

            // 2. No está en caché → buscar en YouTube
            log.info("Playlist no cacheada, cargando desde YouTube: $playlistId")
            val result = YouTube.playlist(playlistId)
            if (!isActive) return@launch
            result
                .onSuccess { page ->
                    if (page.playlist.privacy?.isPrivate == true &&
                        !AccountManager.loginState.value
                    ) {
                        _uiState.value = PlaylistState.Error("Esta playlist es privada. Inicia sesión para verla.")
                        return@onSuccess
                    }
                    // Una respuesta sin header ni canciones (p. ej. playlist privada sin sesión)
                    // no debe dejar la pantalla en Loading para siempre.
                    if (page.playlist.title.isBlank() && page.songs.isEmpty()) {
                        _uiState.value = PlaylistState.Error(
                            "No se pudo cargar la playlist. Puede haber sido eliminada, ser privada o necesitar iniciar sesión."
                        )
                        return@onSuccess
                    }
                    repository.recordPlaylistPrivacy(playlistId, page.playlist.privacy)
                    _songs.value = page.songs
                    _continuation.value = page.songsContinuation?.takeIf { it.isNotBlank() }
                    val saved = repository.isPlaylistSavedOnce(playlistId)
                    _uiState.value = PlaylistState.Success(
                        playlistPage = page,
                        isFromCache = false,
                        isSaved = saved,
                    )
                    page.continuation?.let { token ->
                        if (shouldLoadExtras(playlistId)) loadExtras(playlistId, token)
                    }
                }
                .onFailure {
                    _uiState.value = PlaylistState.Error(it.message ?: "Error desconocido")
                }
        }
    }

    fun refreshLocalDownloadsPlaylist() {
        if (_currentPlaylistId.value != "LOCAL_DOWNLOADS") return

        viewModelScope.launch {
            val downloadedSongs = songRepository.getDownloadedSongs()
            _songs.value = downloadedSongs
            updateSuccess {
                val updatedPlaylist = playlistPage.playlist.copy(
                    songCountText = "${downloadedSongs.size} canciones",
                    thumbnail = downloadedSongs.firstOrNull()?.thumbnail
                )
                copy(
                    playlistPage = playlistPage.copy(
                        playlist = updatedPlaylist,
                        songs = downloadedSongs,
                    ),
                    isFromCache = true,
                    isSaved = true,
                )
            }
        }
    }

    fun loadMoreSongs() {
        val token = _continuation.value ?: return
        if (_isLoadingMore.value) return

        viewModelScope.launch {
            _isLoadingMore.value = true
            var success = false

            repeat(3) { attempt ->
                if (success) return@repeat
                YouTube.playlistContinuation(token)
                .onSuccess { page ->
                        if (page.songs.isNotEmpty()) {
                            _songs.value += page.songs
                            // La caché refleja lo cargado: al reabrir no se empieza de cero
                            // aunque la sincronización automática esté desactivada.
                            if (_currentPlaylistId.value?.let { repository.isPlaylistSavedOnce(it) } == true) {
                                val merged = _songs.value
                                repository.savePlaylistWithSongs(
                                    playlist = (_uiState.value as? PlaylistState.Success)?.playlistPage?.playlist
                                        ?.copy(songCountText = "${merged.size} canciones")
                                        ?: return@onSuccess,
                                    songs = merged
                                )
                            }
                        }
                        _continuation.value = page.continuation?.takeIf { it.isNotBlank() }
                        success = true
                    }
                    .onFailure {
                        delay((500L * (attempt + 1)).milliseconds)
                    }
            }

            if (!success) log.warning("Falló la carga de más canciones tras 3 intentos")
            _isLoadingMore.value = false
        }
    }

    /**
     * Mixes/Radios de YouTube ("RD..."): su continuación no termina nunca.
     * Paginarlos enteros al guardar/descargar/refrescar sería una carga infinita;
     * en su lugar se usa solo lo ya cargado en pantalla.
     */
    private fun isMixPlaylist(playlistId: String): Boolean = playlistId.startsWith("RD")

    suspend fun fetchAllRemainingPages(): List<SongItem> {
        var token = _continuation.value
        val accumulatedSongs = _songs.value.toMutableList()

        while (token != null) {
            var fetched = false
            repeat(3) { attempt ->
                if (fetched) return@repeat

                YouTube.playlistContinuation(token!!)
                    .onSuccess { page ->
                        if (page.songs.isNotEmpty()) {
                            accumulatedSongs.addAll(page.songs)
                            // Actualizamos el flujo de canciones para que el usuario vea progreso
                            _songs.value = accumulatedSongs.toList()
                        }
                        token = page.continuation?.takeIf { it.isNotBlank() }
                        _continuation.value = token
                        fetched = true
                    }
                    .onFailure {
                        delay((500L * (attempt + 1)).milliseconds)
                    }
            }
            if (!fetched) break
        }
        return _songs.value
    }

    fun playAllSongs(shuffle: Boolean = false) {
        val state = _uiState.value as? PlaylistState.Success ?: return
        if (state.isLoadingForPlay) return
        // Siempre reproducir la lista finita de canciones (sin recomendaciones/automix)
        loadAndPlayAll(shuffle, state)
    }

    private fun loadAndPlayAll(shuffle: Boolean, state: PlaylistState.Success) {
        viewModelScope.launch {
            val queue = YouTubePlaylistQueue(
                playlistId = state.playlistPage.playlist.id,
                playlistTitle = state.playlistPage.playlist.title,
                initialSongs = songs.value,
                initialContinuation = _continuation.value,
            )
            playerCoordinator.playPlaylistWithQueue(queue, shuffle)
        }
    }

    fun playSongFromPlaylist(index: Int, shuffle: Boolean = false) {
        val state = _uiState.value as? PlaylistState.Success ?: return
        viewModelScope.launch {
            val queue = YouTubePlaylistQueue(
                playlistId = state.playlistPage.playlist.id,
                playlistTitle = state.playlistPage.playlist.title,
                initialSongs = songs.value,
                initialContinuation = _continuation.value,
                startIndex = index,
            )
            playerCoordinator.playPlaylistWithQueue(queue, shuffle)
        }
    }

    /**
     * Reverso de [PodcastItem.asPlaylistItem], que es como el podcast llega a este estado
     * (la pantalla de podcast reutiliza la de playlist). Sin esto, al guardar solo se
     * tendria el `PlaylistItem` y no habria forma de escribir la copia local tipada.
     */
    private fun PlaylistItem.asPodcastItem(): PodcastItem = PodcastItem(
        id = id,
        title = title,
        author = author,
        episodeCountText = songCountText,
        thumbnail = thumbnail,
        playEndpoint = playEndpoint,
        shuffleEndpoint = shuffleEndpoint,
    )

    /** Quita la playlist actual de la biblioteca, incluso si YouTube ya no puede cargarla. */
    fun removeFromLibrary(playlistId: String, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            try {
                repository.removePlaylistFromLibrary(playlistId)
                if (_currentPlaylistId.value == playlistId) {
                    _messages.tryEmit("Playlist eliminada de la biblioteca")
                }
            } finally {
                onDone()
            }
        }
    }

    fun toggleSave() {
        val playlistId = _currentPlaylistId.value ?: return
        val state = _uiState.value as? PlaylistState.Success ?: return
        if (state.isSaving) return

        viewModelScope.launch {
            // Podcasts (MPSP...): save via YTM likePlaylist. La copia local se escribe despues, para
            // que la biblioteca los muestre sin conexion, pero nunca decide el estado: si el
            // like falla, el podcast no esta guardado, diga lo que diga la tabla.
            if (playlistId.startsWith("MPSP")) {
                val willSave = !state.isSaved
                updateSuccess { copy(isSaving = true) }
                YouTube.savePodcast(playlistId, willSave)
                    .onSuccess {
                        updateSuccess { copy(isSaved = willSave) }
                        val podcast = state.playlistPage.playlist.asPodcastItem()
                        if (willSave) podcastRepository.savePodcast(podcast)
                        else podcastRepository.removePodcast(playlistId)
                        log.info("Podcast ${if (willSave) "guardado" else "eliminado"}: $playlistId")
                    }
                    .onFailure {
                        // Antes solo se escribia el log y el boton se quedaba como estaba,
                        // dando a entender que el guardado habia funcionado.
                        log.warning("No se pudo guardar el podcast $playlistId: ${it.message}")
                        updateSuccess { copy(isSaved = state.isSaved) }
                    }
                updateSuccess { copy(isSaving = false) }
                return@launch
            }

            if (state.isSaved) {
                repository.removePlaylist(playlistId)
                updateSuccess { copy(isSaved = false) }
                log.info("Playlist eliminada de guardados: $playlistId")
            } else {
                updateSuccess { copy(isSaving = true) }
                try {
                    val allSongs = if (_continuation.value != null && !isMixPlaylist(playlistId)) {
                        log.info("Cargando todas las páginas antes de guardar...")
                        fetchAllRemainingPages()
                    } else {
                        if (_continuation.value != null) {
                            log.info("Mix (continuación infinita): se guarda solo lo ya cargado (${_songs.value.size} canciones)")
                        }
                        _songs.value
                    }

                    repository.savePlaylistWithSongs(
                        playlist = state.playlistPage.playlist.copy(
                            songCountText = "${allSongs.size} canciones"
                        ),
                        songs = allSongs
                    )
                    _lastSyncedAt.value = repository.getSavedAt(playlistId)
                    updateSuccess { copy(isSaved = true) }
                    log.info("Playlist guardada localmente: $playlistId (${allSongs.size} canciones)")
                } finally {
                    updateSuccess { copy(isSaving = false) }
                }
            }
        }
    }

    /**
     * Refresca en segundo plano una playlist vinculada: primera página de YouTube, actualiza la
     * vista y la copia local (y con ella la marca de sincronización). Mejor esfuerzo y
     * silencioso: si falla, la caché sigue mandando.
     */
    private fun refreshFromNetwork(playlistId: String, remoteId: String) {
        viewModelScope.launch {
            if (_currentPlaylistId.value != playlistId) return@launch
            _isRefreshing.value = true
            try {
                YouTube.playlist(remoteId)
                    .onSuccess { page ->
                        if (_currentPlaylistId.value != playlistId) return@onSuccess
                        _songs.value = page.songs
                        _continuation.value = page.songsContinuation?.takeIf { it.isNotBlank() }
                        // Si la playlist está guardada, traer TODAS las páginas antes de reemplazar:
                        // antes la caché completa se sustituía por la primera página de red y la
                        // lista volvía a modo lazy aunque ya estuviera en BD.
                        val allSongs = if (_continuation.value != null &&
                            !isMixPlaylist(playlistId) &&
                            repository.isPlaylistSavedOnce(playlistId)
                        ) {
                            fetchAllRemainingPages()
                        } else {
                            page.songs
                        }
                        if (_currentPlaylistId.value != playlistId) return@onSuccess
                        // Guardar bajo el id con el que se abrió (no el browseId remoto), para
                        // no partir la caché cuando difieren. Conteo real, no el encabezado de YT.
                        // En mixes no se sobrescribe la copia guardada (parcial, hasta donde
                        // bajó el usuario) con la primera página del refresco.
                        if (!isMixPlaylist(playlistId)) {
                            repository.savePlaylistWithSongs(
                                playlist = page.playlist.copy(
                                    id = playlistId,
                                    songCountText = "${allSongs.size} canciones"
                                ),
                                songs = allSongs
                            )
                            _lastSyncedAt.value = repository.getSavedAt(playlistId)
                        }
                        updateSuccess {
                            copy(
                                isFromCache = false,
                                playlistPage = playlistPage.copy(
                                    playlist = playlistPage.playlist.copy(
                                        privacy = page.playlist.privacy,
                                        isEditable = page.playlist.isEditable,
                                    )
                                ),
                            )
                        }
                        page.continuation?.let { token ->
                            if (shouldLoadExtras(playlistId)) loadExtras(playlistId, token)
                        }
                        log.info("Playlist refrescada desde YouTube: $playlistId (${allSongs.size} canciones)")
                    }
                    .onFailure {
                        log.warning("Refresh de $playlistId falló, se mantiene caché: ${it.message}")
                    }
            } finally {
                if (_currentPlaylistId.value == playlistId) _isRefreshing.value = false
            }
        }
    }

    private fun shouldLoadExtras(playlistId: String): Boolean {
        if (!AccountManager.loginState.value) return false
        if (playlistId.startsWith("LOCAL_") || playlistId == "LOCAL_DOWNLOADS") return false
        if (playlistId == "LM" || playlistId == "SE" ||
            playlistId.startsWith("RD") || playlistId.startsWith("MPSP")
        ) return false
        return true
    }

    private suspend fun applyExtras(playlistId: String, result: Result<PlaylistExtrasPage>) {
        if (_currentPlaylistId.value != playlistId) return
        result
            .onSuccess { extras ->
                if (_currentPlaylistId.value != playlistId) return@onSuccess
                _suggestionsTitle.value = extras.suggestionsTitle
                _suggestions.value = extras.suggestions.filterNot { suggestion ->
                    _songs.value.any { it.id == suggestion.id }
                }
                _relatedTitle.value = extras.relatedTitle
                _relatedPlaylists.value = extras.relatedPlaylists
            }
            .onFailure { error ->
                log.warning("No se pudieron cargar las secciones extra de $playlistId: ${error.message}")
            }
    }

    private fun loadExtras(playlistId: String, continuation: String) {
        if (!shouldLoadExtras(playlistId)) return
        playlistContinuations[playlistId] = continuation
        extrasJob?.cancel()
        extrasJob = viewModelScope.launch {
            _isLoadingExtras.value = true
            try {
                applyExtras(playlistId, YouTube.playlistExtras(continuation))
            } finally {
                if (_currentPlaylistId.value == playlistId) _isLoadingExtras.value = false
            }
        }
    }

    /**
     * Para playlists cargadas desde caché no tenemos el token de continuación;
     * se pide la cabecera de la playlist (sin guardar canciones ni tocar el sync)
     * solo si hay sesión, para descubrir las secciones extra.
     */
    private fun loadExtrasFromScratch(playlistId: String, remoteId: String) {
        if (!shouldLoadExtras(playlistId)) return
        extrasJob?.cancel()
        extrasJob = viewModelScope.launch {
            _isLoadingExtras.value = true
            try {
                val page = YouTube.playlist(remoteId).getOrNull() ?: return@launch
                if (_currentPlaylistId.value != playlistId) return@launch
                updateSuccess {
                    copy(
                        playlistPage = playlistPage.copy(
                            playlist = playlistPage.playlist.copy(
                                isEditable = page.playlist.isEditable,
                                privacy = page.playlist.privacy ?: playlistPage.playlist.privacy,
                            )
                        )
                    )
                }
                val token = page.continuation ?: return@launch
                playlistContinuations[playlistId] = token
                applyExtras(playlistId, YouTube.playlistExtras(token))
            } finally {
                if (_currentPlaylistId.value == playlistId) _isLoadingExtras.value = false
            }
        }
    }

    /** Añade una canción sugerida a la playlist actual en YouTube y en la vista. */
    fun addSuggestedSong(song: SongItem) {
        val playlistId = _currentPlaylistId.value ?: return
        val state = _uiState.value as? PlaylistState.Success ?: return
        if (!AccountManager.loginState.value) {
            _messages.tryEmit("Inicia sesión para añadir canciones a la playlist")
            return
        }
        if (song.id in _addingSuggestionIds.value) return
        if (_songs.value.any { it.id == song.id }) {
            _suggestions.update { list -> list.filterNot { it.id == song.id } }
            return
        }
        _addingSuggestionIds.update { it + song.id }
        viewModelScope.launch {
            try {
                val added = YouTube.addToPlaylist(playlistId.removePrefix("VL"), song.id)
                if (added.isFailure) {
                    _messages.tryEmit("No se pudo añadir la canción a la playlist")
                    return@launch
                }
                val addedSong = song.copy(setVideoId = added.getOrNull())
                val updatedSongs = _songs.value + addedSong
                _songs.value = updatedSongs
                _suggestions.update { list -> list.filterNot { it.id == song.id } }
                val basePlaylist = (_uiState.value as? PlaylistState.Success)
                    ?.playlistPage?.playlist ?: state.playlistPage.playlist
                val updatedPlaylist = basePlaylist.copy(songCountText = "${updatedSongs.size} canciones")
                updateSuccess {
                    copy(playlistPage = playlistPage.copy(playlist = updatedPlaylist))
                }
                if (repository.isPlaylistSavedOnce(playlistId)) {
                    repository.savePlaylistWithSongs(updatedPlaylist, updatedSongs)
                }
                _messages.tryEmit("Canción añadida a la playlist")
            } finally {
                _addingSuggestionIds.update { it - song.id }
            }
        }
    }

    fun observeAutoSync(playlistId: String): Flow<Boolean> = repository.observeAutoSync(playlistId)

    fun setAutoSync(playlistId: String, enabled: Boolean) {
        viewModelScope.launch {
            repository.setAutoSync(playlistId, enabled)
        }
    }

    suspend fun isPlaylistEditable(playlistId: String): Boolean =
        repository.isEditablePlaylist(playlistId)

    /** Resultado del último cambio de portada (true/false, null = sin intento pendiente de mostrar). */
    private val _coverResult = MutableStateFlow<Boolean?>(null)
    val coverResult: StateFlow<Boolean?> = _coverResult.asStateFlow()

    fun consumeCoverResult() {
        _coverResult.value = null
    }

    fun renamePlaylist(newTitle: String) {
        val playlistId = _currentPlaylistId.value ?: return
        val state = _uiState.value as? PlaylistState.Success ?: return
        val title = newTitle.trim()
        if (title.isBlank() || title == state.playlistPage.playlist.title) return
        viewModelScope.launch {
            repository.renamePlaylist(playlistId, title)
            updateSuccess { copy(playlistPage = playlistPage.copy(playlist = playlistPage.playlist.copy(title = title))) }
            // Empujar a la playlist real si está vinculada y hay sesión; mejor esfuerzo.
            val browseId = repository.getBrowseId(playlistId)
            if (browseId != null && AccountManager.loginState.value) {
                runCatching { YouTube.renamePlaylist(browseId, title) }
                    .onFailure { log.warning("Failed to rename remote playlist $browseId: ${it.message}") }
            }
            log.info("Playlist renombrada: $playlistId -> $title")
        }
    }

    suspend fun getBrowseId(playlistId: String): String? = repository.getBrowseId(playlistId)

    fun downloadPlaylist() {
        viewModelScope.launch(Dispatchers.IO) {
            val playlistId = _currentPlaylistId.value
            val songs = if (playlistId != null && isMixPlaylist(playlistId)) {
                _songs.value
            } else {
                fetchAllRemainingPages()
            }
            playerCoordinator.downloadSongs(songs)
        }
    }

        /** Reordena una playlist local (arrastre manual): solo memoria durante el
         *  arrastre; la persistencia llega al soltar (ver persistReorder). */
    fun moveSongInPlaylist(fromKey: String, toKey: String) {
        val playlistId = _currentPlaylistId.value ?: return
        if (!playlistId.startsWith("LOCAL_")) return
        if (fromKey == toKey) return
        val current = _songs.value
        // Índices resueltos contra el estado actual por clave estable, no por
        // el índice que trae la UI: en arrastre rápido la lista pintada va un
        // paso por detrás y aplicar índices viejos movía canciones de más.
        val counts = mutableMapOf<String, Int>()
        val keys = current.map { song ->
            val occurrence = counts.getOrDefault(song.id, 0)
            counts[song.id] = occurrence + 1
            "${song.id}#${occurrence}"
        }
        val fromIndex = keys.indexOf(fromKey)
        val toIndex = keys.indexOf(toKey)
        if (fromIndex < 0 || toIndex < 0 || fromIndex == toIndex) return
        _songs.value = current.toMutableList().apply { add(toIndex, removeAt(fromIndex)) }
    }

    /** Persiste el orden solo al soltar el item (fin del arrastre).
     *  Mientras dura el arrastre la BD no se toca: solo memoria. */
    fun persistReorder() {
        val playlistId = _currentPlaylistId.value ?: return
        if (!playlistId.startsWith("LOCAL_")) return
        val orderedIds = _songs.value.map { it.id }
        viewModelScope.launch {
            repository.reorderPlaylistSongs(playlistId, orderedIds)
        }
    }

fun removeSongFromPlaylist(songId: String) {
        val playlistId = _currentPlaylistId.value ?: return
        val state = _uiState.value as? PlaylistState.Success ?: return
        // Mixes/Radios ("RD..." ids), "SE" (saved episodes) and podcasts ("MPSP...") have no
        // real "remove one song" action — don't allow removal for them.
        if (playlistId == "SE" || playlistId.startsWith("RD") || playlistId.startsWith("MPSP")) return
        // Local playlists are always editable; a saved (bookmarked) YouTube playlist has its
        // songs cached locally too, and repository.removeSongFromPlaylist pushes the removal to
        // the real YouTube playlist (browseId = the playlist's own id for these).
        if (!playlistId.startsWith("LOCAL_") && !state.isSaved) return

        viewModelScope.launch {
            if (playlistId == "LM") {
                // "Liked Music" isn't a playlist you remove items from — it's driven entirely by
                // the like state. Map "remove" to a real unlike so it actually does something on
                // the account, instead of a local-only delete that looked like it worked but never
                // touched YouTube (removeFromPlaylist isn't a valid operation on "LM").
                val song = _songs.value.firstOrNull { it.id == songId }
                val entity = databaseDao.songById(songId).first()
                if (entity != null) {
                    databaseDao.insertSong(entity.copy(liked = false, likedDate = null))
                } else if (song != null) {
                    databaseDao.insertSong(song.toMediaMetadata().toSongEntity().copy(liked = false, likedDate = null))
                }
                if (AccountManager.isLoggedIn) {
                    runCatching { YouTube.likeVideo(songId, false) }
                        .onFailure { Napier.w("Failed to unlike $songId: ${it.message}") }
                }
            } else {
                repository.removeSongFromPlaylist(playlistId, songId)
            }
            val updatedSongs = _songs.value.filterNot { it.id == songId }
            _songs.value = updatedSongs
            val updatedPlaylist = state.playlistPage.playlist.copy(
                songCountText = "${updatedSongs.size} canciones"
            )
            updateSuccess {
                copy(
                    playlistPage = state.playlistPage.copy(
                        playlist = updatedPlaylist,
                        songs = updatedSongs,
                    ),
                )
            }
        }
    }

    fun pickAndSetCustomThumbnail() {
        val playlistId = _currentPlaylistId.value ?: return
        if (!AccountManager.isLoggedIn) return

        viewModelScope.launch(Dispatchers.IO) {
            val result = ImageFilePicker.pickImageFile() ?: return@launch
            YouTube.uploadCustomThumbnailLink(playlistId, result.bytes)
                .onSuccess { newThumbnailUrl ->
                    if (newThumbnailUrl != null) {
                        updateSuccess {
                            val updated = playlistPage.playlist.copy(thumbnail = newThumbnailUrl)
                            copy(playlistPage = playlistPage.copy(playlist = updated))
                        }
                    }
                    _coverResult.value = newThumbnailUrl != null
                }
                .onFailure {
                    Napier.e("Failed to upload playlist thumbnail: ${it.message}")
                    _coverResult.value = false
                }
        }
    }
}
