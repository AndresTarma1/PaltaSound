package example.nucleus.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import example.nucleus.data.remote.ApiService
import example.nucleus.data.repository.AlbumRepository
import example.nucleus.data.repository.ArtistRepository
import example.nucleus.data.account.AccountManager
import example.nucleus.data.repository.PlaylistRepository
import example.nucleus.data.repository.PodcastRepository
import example.nucleus.data.repository.SongRepository
import example.nucleus.data.repository.UserPreferencesRepository
import example.nucleus.data.repository.savedAlbumToAlbumItem
import example.nucleus.data.repository.savedArtistToArtistItem
import example.nucleus.data.repository.savedPlaylistToPlaylistItem
import example.nucleus.data.repository.savedPodcastToPodcastItem
import example.nucleus.data.repository.savedSongToSongItem
import example.nucleus.db.MusicDatabase
import example.nucleus.platform.AppPaths
import example.nucleus.platform.CsvFilePicker
import example.nucleus.utils.CsvPlaylistParser
import example.nucleus.utils.CsvSongRow
import example.nucleus.utils.visibleInLibrary
import example.nucleus.utils.withoutMirrorRemotes
import example.nucleus.utils.withMissingMetadataResolved
import example.nucleus.innertube.YouTube
import example.nucleus.innertube.models.AlbumItem
import example.nucleus.innertube.models.Artist
import example.nucleus.innertube.models.ArtistItem
import example.nucleus.innertube.models.PlaylistItem
import example.nucleus.innertube.models.PodcastItem
import example.nucleus.innertube.models.SongItem
import example.nucleus.innertube.models.filterVideoSongs
import io.github.aakira.napier.Napier
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlin.time.Duration.Companion.milliseconds
import kotlin.uuid.ExperimentalUuidApi
import java.io.File

enum class LibraryTab {
    LIBRARY, SONGS, ALBUMS, ARTISTS, PLAYLISTS, PODCASTS
}

enum class LibrarySortOrder {
    NAME_ASC, NAME_DESC, DATE_ADDED, DATE_ADDED_DESC
}

/** Eje de ordenación: el botón de campo del selector doble. */
enum class LibrarySortField {
    NAME, DATE_ADDED
}

val LibrarySortOrder.field: LibrarySortField
    get() = when (this) {
        LibrarySortOrder.NAME_ASC, LibrarySortOrder.NAME_DESC -> LibrarySortField.NAME
        LibrarySortOrder.DATE_ADDED, LibrarySortOrder.DATE_ADDED_DESC -> LibrarySortField.DATE_ADDED
    }

val LibrarySortOrder.ascending: Boolean
    get() = when (this) {
        LibrarySortOrder.NAME_ASC, LibrarySortOrder.DATE_ADDED -> true
        LibrarySortOrder.NAME_DESC, LibrarySortOrder.DATE_ADDED_DESC -> false
    }

fun LibrarySortOrder.withDirection(ascending: Boolean): LibrarySortOrder = when (field) {
    LibrarySortField.NAME -> if (ascending) LibrarySortOrder.NAME_ASC else LibrarySortOrder.NAME_DESC
    LibrarySortField.DATE_ADDED -> if (ascending) LibrarySortOrder.DATE_ADDED else LibrarySortOrder.DATE_ADDED_DESC
}

/** Cambia de campo conservando la dirección actual. */
fun LibrarySortOrder.withField(field: LibrarySortField): LibrarySortOrder =
    (if (field == LibrarySortField.NAME) LibrarySortOrder.NAME_ASC else LibrarySortOrder.DATE_ADDED)
        .withDirection(ascending)

/**
 * Origen de los elementos de la biblioteca. La biblioteca es una sola: local y
 * YouTube Music se fusionan por id y este filtro solo elige qué procedencia ver.
 */
enum class LibrarySourceFilter {
    ALL, LOCAL, YOUTUBE
}

// Estado para el contenido remoto de YTM
sealed class YtmLibraryState {
    data object Idle : YtmLibraryState()
    data object Loading : YtmLibraryState()
    data class Success(
        val playlists: List<PlaylistItem> = emptyList(),
        val likedSongs: List<SongItem> = emptyList(),
        val albums: List<AlbumItem> = emptyList(),
        val artists: List<ArtistItem> = emptyList(),
        val podcasts: List<PodcastItem> = emptyList(),
    ) : YtmLibraryState()
    data class Error(val message: String) : YtmLibraryState()
}

class LibraryViewModel(
    private val apiService: ApiService,
    private val albumRepository: AlbumRepository,
    private val artistRepository: ArtistRepository,
    private val songRepository: SongRepository,
    private val playlistRepository: PlaylistRepository,
    private val podcastRepository: PodcastRepository,
    private val userPreferences: UserPreferencesRepository,
    private val loginState: StateFlow<Boolean>? = null
) : ViewModel() {

    private val _selectedTab = MutableStateFlow<LibraryTab?>(LibraryTab.LIBRARY)
    val selectedTab = _selectedTab.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery = _searchQuery.asStateFlow()

    private val _sortOrder = MutableStateFlow<LibrarySortOrder>(LibrarySortOrder.NAME_ASC)
    val sortOrder = _sortOrder.asStateFlow()

    private val _sourceFilter = MutableStateFlow(LibrarySourceFilter.ALL)
    val sourceFilter = _sourceFilter.asStateFlow()

    fun setSearchQuery(query: String) { _searchQuery.value = query }
    fun setSortOrder(order: LibrarySortOrder) { _sortOrder.value = order }

    val libraryViewMode: StateFlow<example.nucleus.data.repository.LibraryViewMode> =
        userPreferences.libraryViewMode.stateIn(viewModelScope, SharingStarted.Lazily, example.nucleus.data.repository.LibraryViewMode.GRID)

    fun setLibraryViewMode(mode: example.nucleus.data.repository.LibraryViewMode) {
        viewModelScope.launch { userPreferences.setLibraryViewMode(mode) }
    }
    fun clearSearch() { _searchQuery.value = "" }
    fun setSourceFilter(filter: LibrarySourceFilter) {
        _sourceFilter.value = filter
    }

    /** Fusión por id según el origen elegido: ALL une, LOCAL y YOUTUBE aíslan. */
    private fun <T> mergeBySource(local: List<T>, ytm: List<T>, filter: LibrarySourceFilter, id: (T) -> String): List<T> {
        val localPart = if (filter == LibrarySourceFilter.YOUTUBE) emptyList() else local
        val ytmPart = if (filter == LibrarySourceFilter.LOCAL) emptyList() else ytm
        return (localPart + ytmPart).distinctBy(id)
    }

    // Fuentes locales (SQLDelight). savedAlbums/savedPlaylists también las consume MusicOverlay.
    // distinctUntilChanged: las queries re-emiten ante cualquier escritura en
    // sus tablas; sin esto cada ráfaga de escrituras recalculaba todo.
    val savedAlbums = albumRepository.getSavedAlbums().map { it.map(::savedAlbumToAlbumItem) }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    val savedPlaylists = combine(
        playlistRepository.getSavedPlaylists().map { it.map(::savedPlaylistToPlaylistItem) },
        loginState ?: AccountManager.loginState,
        playlistRepository.privatePlaylistIds(),
    ) { list, loggedIn, privateIds ->
        list.visibleInLibrary(loggedIn, privateIds)
    }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    private val savedArtists = artistRepository.getSavedArtists().map { it.map(::savedArtistToArtistItem) }
        .distinctUntilChanged()

    val continuation = MutableStateFlow<String?>(null)

    // ── Remote YTM (cuenta) ─────────────────────────────────

    private val _ytmState = MutableStateFlow<YtmLibraryState>(YtmLibraryState.Idle)
    val ytmState: StateFlow<YtmLibraryState> = _ytmState.asStateFlow()
    private var ytmLoadJob: Job? = null
    private var ytmLibraryRequested = false

    // ── Fusión local+remoto (barata) → filtrado+ordenado en LibraryPresentation ──
    //
    // Antes cada combine fusionaba, filtraba y ordenaba en el hilo de
    // colección, y las tabs volvían a fusionar lo crudo de YTM encima. Ahora
    // aquí solo se concatena local-primero sin duplicar por id; filtrar y
    // ordenar lo hace LibraryPresentation en Dispatchers.Default con caché.
    private val mergedAlbums = combine(savedAlbums, ytmState, _sourceFilter) { local, ytm, source ->
        mergeBySource(local, (ytm as? YtmLibraryState.Success)?.albums.orEmpty(), source) { it.id }
    }.stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    private val mergedArtists = combine(savedArtists, ytmState, _sourceFilter) { local, ytm, source ->
        // Los perfiles de usuario (isProfile) no son artistas abribles: sin
        // página ni avatar, así que se excluyen de la colección.
        mergeBySource(
            local.filterNot { it.isProfile },
            (ytm as? YtmLibraryState.Success)?.artists.orEmpty().filterNot { it.isProfile },
            source,
        ) { it.id }
    }.stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    private val mergedPlaylists = combine(
        savedPlaylists,
        ytmState,
        _sourceFilter,
        playlistRepository.observeMirrorRemoteIds(),
    ) { local, ytm, source, mirrorRemoteIds ->
        val remotePlaylists = (ytm as? YtmLibraryState.Success)?.playlists.orEmpty()
            .withoutMirrorRemotes(mirrorRemoteIds)
        mergeBySource(local, remotePlaylists, source) { it.id }
    }.stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    // Los podcasts se guardan en la cuenta, pero tambien tienen copia local para que
    // aparezcan sin conexion. Se fusionan por id,MANDANDO la local: es la que tiene el
    // titulo y el autor cacheados del momento en que se guardo.
    val savedPodcasts = podcastRepository.getSavedPodcasts()
        .map { it.map(::savedPodcastToPodcastItem) }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    private val savedSongs = songRepository.getSavedSongs().map { it.map(::savedSongToSongItem) }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    private val mergedSongs = combine(savedSongs, ytmState, userPreferences.hideVideoSongs, _sourceFilter) { local, ytm, only, source ->
        mergeBySource(local, (ytm as? YtmLibraryState.Success)?.likedSongs.orEmpty(), source) { it.id }
            .filterVideoSongs(only)
    }.stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    private val mergedPodcasts = combine(savedPodcasts, ytmState, _sourceFilter) { local, ytm, source ->
        mergeBySource(local, (ytm as? YtmLibraryState.Success)?.podcasts.orEmpty(), source) { it.id }
    }.stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    // La búsqueda teclea por cada pulsación; el filtrado+ordenado pesado va
    // con debounce para no recalcular a cada tecla. El campo de texto sigue
    // ligado a searchQuery, así que el eco es instantáneo.
    @OptIn(FlowPreview::class)
    private val debouncedQuery = searchQuery
        .debounce(LIBRARY_SEARCH_DEBOUNCE_MILLIS.milliseconds)
        .stateIn(viewModelScope, SharingStarted.Lazily, "")

    /**
     * Fecha de guardado (epoch ms) por clave de la parrilla mixta ("alb_<id>",
     * "art_<id>", "pl_<id>", "pod_<id>"). Solo el contenido local trae fecha
     * (la query ya la expone como `savedAt`); lo remoto de YTM no la expone y
     * va al final en orden estable.
     *
     * Va antes que [preparedLibrary]: el combine la captura al construirse.
     */
    val libraryAddedDates: StateFlow<Map<String, Long>> = combine(
        albumRepository.getSavedAlbums(),
        artistRepository.getSavedArtists(),
        playlistRepository.getSavedPlaylists(),
        podcastRepository.getSavedPodcasts(),
    ) { albums, artists, playlists, podcasts ->
        buildMap {
            albums.forEach { put("alb_${it.browseId}", it.savedAt) }
            artists.forEach { put("art_${it.id}", it.savedAt) }
            playlists.forEach { put("pl_${it.id}", it.savedAt) }
            podcasts.forEach { put("pod_${it.id}", it.savedAt) }
        }
    }.stateIn(viewModelScope, SharingStarted.Lazily, emptyMap())

    private val presentation = LibraryPresentation()

    private data class MergedLibrary(
        val albums: List<AlbumItem>,
        val artists: List<ArtistItem>,
        val playlists: List<PlaylistItem>,
        val songs: List<SongItem>,
        val podcasts: List<PodcastItem>,
    )

    private val mergedLibrary = combine(
        mergedAlbums, mergedArtists, mergedPlaylists, mergedSongs, mergedPodcasts,
    ) { albums, artists, playlists, songs, podcasts ->
        MergedLibrary(albums, artists, playlists, songs, podcasts)
    }.stateIn(viewModelScope, SharingStarted.Lazily, MergedLibrary(emptyList(), emptyList(), emptyList(), emptyList(), emptyList()))

    /**
     * Resultado filtrado+ordenado listo para pintar. Un solo combine alimenta
     * a [LibraryPresentation], que cachea por igualdad del input y calcula en
     * Dispatchers.Default: emisiones repetidas (misma query, mismo orden,
     * mismos datos) no recalculan nada.
     */
    private val preparedLibrary = combine(
        mergedLibrary, debouncedQuery, sortOrder, libraryAddedDates,
    ) { merged, query, order, dates ->
        LibraryPresentationInput(
            merged.albums, merged.artists, merged.playlists,
            merged.songs, merged.podcasts, query, order, dates,
        )
    }.mapLatest { presentation.prepare(it) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Lazily, LibraryPresentationResult())

    val sortedFilteredAlbums = preparedLibrary.map { it.albums }
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    val sortedFilteredArtists = preparedLibrary.map { it.artists }
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    val sortedFilteredPlaylists = preparedLibrary.map { it.playlists }
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    val sortedFilteredSongs = preparedLibrary.map { it.songs }
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    val sortedFilteredPodcasts = preparedLibrary.map { it.podcasts }
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    private val _isRefreshingYtm = MutableStateFlow(false)
    /** Refresco de fondo con datos en pantalla: no hay skeleton, solo revalida. */
    val isRefreshingYtm: StateFlow<Boolean> = _isRefreshingYtm.asStateFlow()

    init {
        viewModelScope.launch(Dispatchers.IO) {
            playlistRepository.cleanupOrphanLocalPlaylists()
        }
        // La biblioteca remota se solicita solo cuando el usuario abre Library, no al arrancar.
        loginState?.onEach { isLoggedIn ->
                if (isLoggedIn) {
                    if (ytmLibraryRequested) loadYtmLibrary()
                } else {
                    // Logout: cancelar una carga en vuelo y vaciar el estado remoto.
                    ytmLoadJob?.cancel()
                    ytmLoadJob = null
                    _isRefreshingYtm.value = false
                    _ytmState.value = YtmLibraryState.Idle
                    if (_sourceFilter.value == LibrarySourceFilter.YOUTUBE) {
                        _sourceFilter.value = LibrarySourceFilter.ALL
                    }
                }
            }?.launchIn(viewModelScope)
    }

    /** Solicita la biblioteca remota al entrar en la pantalla Library. */
    fun ensureYtmLibraryLoaded() {
        ytmLibraryRequested = true
        if (loginState?.value != true) return
        // Refresca en segundo plano aunque haya datos en pantalla: así una playlist
        // borrada en YouTube desaparece al volver a Library sin reiniciar la app.
        loadYtmLibrary()
    }

    /** Carga la biblioteca remota de YouTube Music:
     *  - Playlists propias (FEmusic_liked_playlists)
     *  - Álbumes guardados (FEmusic_liked_albums)
     *  - Artistas suscritos (FEmusic_library_corpus_artists)
     *  - Podcasts guardados (FEmusic_library_non_music_audio_list)
     *
     *  Los podcasts van en un estante aparte del de música: no aparecen en ninguno de los
     *  tres anteriores, por eso hace falta pedirlo explícitamente.
     *
     *  Con datos en pantalla no se pasa por Loading (evita el flash del
     *  skeleton): se marca isRefreshingYtm y se sustituye al llegar.
     */
    fun loadYtmLibrary() {
        if (loginState?.value != true) {
            _ytmState.value = YtmLibraryState.Idle
            _isRefreshingYtm.value = false
            return
        }
        val hadData = _ytmState.value is YtmLibraryState.Success
        if (hadData) _isRefreshingYtm.value = true
        else _ytmState.value = YtmLibraryState.Loading
        ytmLoadJob?.cancel()
        ytmLoadJob = viewModelScope.launch {
            try {
                // Playlists
                val playlists = YouTube.library("FEmusic_liked_playlists")
                    .getOrNull()?.items?.filterIsInstance<PlaylistItem>() ?: emptyList()


                // Álbumes guardados
                val ytmAlbums = YouTube.library("FEmusic_liked_albums", tabIndex = 0)
                    .getOrNull()?.items?.filterIsInstance<AlbumItem>() ?: emptyList()

                // Artistas suscritos
                val ytmArtists = YouTube.library("FEmusic_library_corpus_artists", tabIndex = 0)
                    .getOrNull()?.items?.filterIsInstance<ArtistItem>() ?: emptyList()

                // Podcasts guardados
                val ytmPodcasts = fetchSavedPodcasts()

                if (loginState?.value != true) return@launch
                _ytmState.value = YtmLibraryState.Success(
                    playlists = playlists,
                    likedSongs = emptyList(),
                    albums = ytmAlbums,
                    artists = ytmArtists,
                    podcasts = ytmPodcasts,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Con datos en pantalla se conservan: el error no vacía la lista.
                if (_ytmState.value is YtmLibraryState.Loading) {
                    _ytmState.value = YtmLibraryState.Error(e.message ?: "Error al cargar biblioteca")
                }
            } finally {
                _isRefreshingYtm.value = false
            }
        }
    }

    /**
     * Podcasts guardados en la cuenta.
     *
     * El estante es `FEmusic_library_non_music_audio_list`, NO el de canales: el de
     * canales (`FEmusic_library_non_music_audio_channels_list`) devuelve los canales de
     * música suscritos como `USER_CHANNEL` y no contiene los podcasts guardados.
     * Este otro devuelve un grid con los accesos "Agregar podcast" / "Episodios para
     * después" y, detras, un `musicTwoRowItemRenderer` por podcast con `pageType`
     * `MUSIC_PAGE_TYPE_PODCAST_SHOW_DETAIL_PAGE`, que es lo que se convierte en
     * `PodcastItem`. Los dos primeros se descartan solos al filtrar por tipo.
     *
     * Un fallo aquí no debe tumbar el resto de la biblioteca.
     */
    private suspend fun fetchSavedPodcasts(): List<PodcastItem> =
        YouTube.libraryPodcastEpisodes()
            .getOrNull()
            ?.items
            ?.filterIsInstance<PodcastItem>()
            .orEmpty()

    /**
     * Recarga solo el estante de podcasts.
     *
     * Guardar un podcast es una llamada remota y no toca la base de datos local, así que
     * este ViewModel no se entera de nada: sin este refresco, uno guardado ahora no
     * aparecería hasta reiniciar la app.
     */
    fun refreshPodcasts() {
        if (loginState?.value != true) return
        val current = _ytmState.value as? YtmLibraryState.Success ?: return
        viewModelScope.launch {
            _ytmState.value = current.copy(podcasts = fetchSavedPodcasts())
        }
    }

    // ── Tabs / local actions ────────────────────────────────

    fun selectTab(tab: LibraryTab) {
        _selectedTab.value = tab
        // Al abrir la pestana se revalida el estante: es lo unico que puede haber cambiado
        // desde la ultima visita, porque guardar un podcast es remoto y no avisa a nadie.
        if (tab == LibraryTab.PODCASTS) refreshPodcasts()
    }

    fun selectMixedTab() { _selectedTab.value = LibraryTab.LIBRARY }

    fun removeSong(id: String) { viewModelScope.launch { songRepository.removeSong(id) } }
    fun removeAlbum(browseId: String) { viewModelScope.launch { albumRepository.removeAlbum(browseId) } }
    fun removeArtist(id: String) { viewModelScope.launch { artistRepository.removeArtist(id) } }
    fun removePlaylist(id: String) {
        viewModelScope.launch {
            if (!id.startsWith("LOCAL_")) {
                _ytmState.value = when (val state = _ytmState.value) {
                    is YtmLibraryState.Success ->
                        state.copy(playlists = state.playlists.filterNot { it.id == id })
                    else -> state
                }
            }
            playlistRepository.removePlaylistFromLibrary(id)
        }
    }

    /**
     * Crea una nueva playlist local
     */
    @OptIn(ExperimentalUuidApi::class)
    fun createLocalPlaylist(name: String) {
        viewModelScope.launch {
            val id = "LOCAL_${kotlin.uuid.Uuid.random()}"
            val playlist = PlaylistItem(
                id = id,
                title = name,
                author = Artist(name = "Local", id = null),
                songCountText = null,
                thumbnail = null,
                playEndpoint = null,
                shuffleEndpoint = null,
                radioEndpoint = null
            )
            playlistRepository.savePlaylist(playlist)
        }
    }

    @OptIn(ExperimentalUuidApi::class)
    fun createLocalPlaylistWithSong(name: String, song: SongItem) {
        viewModelScope.launch {
            val id = "LOCAL_${kotlin.uuid.Uuid.random()}"
            val playlist = PlaylistItem(
                id = id,
                title = name,
                author = Artist(name = "Local", id = null),
                songCountText = null,
                thumbnail = song.thumbnail,
                playEndpoint = null,
                shuffleEndpoint = null,
                radioEndpoint = null
            )
            playlistRepository.savePlaylistWithSongs(playlist, listOf(song))
        }
    }

    fun refreshYtmLibrary() = loadYtmLibrary()

    /**
     * Resuelve canciones remotas para reproducción inmediata con log + fallback.
     * Punto único para álbumes y playlists (antes había dos bloques idénticos).
     */
    private fun resolveRemoteSongs(
        what: String,
        fetch: suspend () -> List<SongItem>?,
        onResolved: (List<SongItem>) -> Unit,
        onFallback: () -> Unit,
    ) {
        viewModelScope.launch {
            try {
                val songs = fetch().orEmpty()
                if (songs.isNotEmpty()) {
                    onResolved(songs)
                } else {
                    Napier.w("resolveRemoteSongs vacío: $what")
                    onFallback()
                }
            } catch (e: Exception) {
                Napier.w("resolveRemoteSongs falló ($what): ${e.message}")
                onFallback()
            }
        }
    }

    fun resolveAlbumSongsForPlayback(
        browseId: String,
        onResolved: (List<SongItem>) -> Unit,
        onFallback: () -> Unit = {}
    ) = resolveRemoteSongs(
        what = "album:$browseId",
        fetch = { YouTube.album(browseId).getOrNull()?.songs },
        onResolved = onResolved,
        onFallback = onFallback,
    )

    fun resolvePlaylistSongsForPlayback(
        playlistId: String,
        onResolved: (List<SongItem>) -> Unit,
        onFallback: () -> Unit = {}
    ) = resolveRemoteSongs(
        what = "playlist:$playlistId",
        fetch = { YouTube.playlist(playlistId).getOrNull()?.songs },
        onResolved = onResolved,
        onFallback = onFallback,
    )

    /** Resuelve las canciones en caché local de una playlist LOCAL_ (usado por el overlay del juego). */
    fun resolveLocalPlaylistSongs(
        playlistId: String,
        onResolved: (List<SongItem>) -> Unit,
        onFallback: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val songs = playlistRepository.getCachedPlaylistSongs(playlistId).orEmpty()
            if (songs.isNotEmpty()) onResolved(songs) else onFallback()
        }
    }
}


class LibrarySongsViewModel(
    private val songRepository: SongRepository,
    private val albumRepository: AlbumRepository,
    private val playlistRepository: PlaylistRepository,
    private val artistRepository: ArtistRepository,
) : ViewModel() {
    val savedSongs = songRepository.getSavedSongs().map { it.map(::savedSongToSongItem) }
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())
}

class LibraryAlbumsViewModel(
    private val albumRepository: AlbumRepository,
) : ViewModel() {
    val savedAlbums = albumRepository.getSavedAlbums().map { it.map(::savedAlbumToAlbumItem) }
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())
}

class LibraryArtistsViewModel(
    private val artistRepository: ArtistRepository,
) : ViewModel() {
    val savedArtists = artistRepository.getSavedArtists().map { it.map(::savedArtistToArtistItem) }
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())
}

sealed class CsvImportState {
    data object Idle : CsvImportState()
    data class Ready(
        val suggestedName: String,
        val songs: List<CsvSongRow>,
        val totalCount: Int,
    ) : CsvImportState()
    data class Searching(
        val currentTitle: String,
        val found: Int,
        val total: Int,
    ) : CsvImportState()
    data class Done(
        val playlistName: String,
        val foundCount: Int,
        val totalCount: Int,
    ) : CsvImportState()
    data class Error(val message: String) : CsvImportState()
}

class LibraryPlaylistsViewModel(
    private val playlistRepository: PlaylistRepository,
    private val userPreferences: UserPreferencesRepository,
) : ViewModel() {
    val savedPlaylists = combine(
        playlistRepository.getSavedPlaylists().map { it.map(::savedPlaylistToPlaylistItem) },
        AccountManager.loginState,
        playlistRepository.privatePlaylistIds(),
    ) { list, loggedIn, privateIds ->
        list.visibleInLibrary(loggedIn, privateIds)
    }.stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    val localPlaylists = savedPlaylists.map { playlists ->
        playlists.filter { it.id.startsWith("LOCAL_") }
    }.stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    /** Remotos que son espejo de playlists locales: la biblioteca los oculta para no duplicar. */
    val mirrorRemoteIds: StateFlow<Set<String>> = playlistRepository.observeMirrorRemoteIds()
        .stateIn(viewModelScope, SharingStarted.Lazily, emptySet())

    private val _csvImportState = MutableStateFlow<CsvImportState>(CsvImportState.Idle)

    // Serializa el check-then-create de la playlist espejo en YTM: añadir
    // canciones rápido lanzaba un mirror por canción y, antes de que la
    // primera guardara el mapeo, el resto creaba su propia playlist remota
    // con el mismo nombre (una por canción añadida).
    private val mirrorCreateMutex = Mutex()
    val csvImportState: StateFlow<CsvImportState> = _csvImportState.asStateFlow()

    private var importJob: kotlinx.coroutines.Job? = null

    @OptIn(ExperimentalUuidApi::class)
    fun createLocalPlaylist(name: String, song: SongItem? = null) {
        viewModelScope.launch {
            val id = "LOCAL_${kotlin.uuid.Uuid.random()}"
            val playlist = PlaylistItem(
                id = id,
                title = name,
                author = Artist(name = "Local", id = null),
                songCountText = null,
                thumbnail = song?.thumbnail,
                playEndpoint = null,
                shuffleEndpoint = null,
                radioEndpoint = null
            )
            if (song == null) {
                playlistRepository.savePlaylist(playlist)
            } else {
                playlistRepository.savePlaylistWithSongs(playlist, listOf(song))
                mirrorAddToYtm(id, song)
            }
        }
    }

    @OptIn(ExperimentalUuidApi::class)
    fun createLocalPlaylist(name: String, songs: List<SongItem>) {
        if (songs.isEmpty()) return
        viewModelScope.launch {
            val id = "LOCAL_${kotlin.uuid.Uuid.random()}"
            val playlist = PlaylistItem(
                id = id,
                title = name,
                author = Artist(name = "Local", id = null),
                songCountText = "${songs.size} canciones",
                thumbnail = songs.firstOrNull()?.thumbnail,
                playEndpoint = null,
                shuffleEndpoint = null,
                radioEndpoint = null
            )
            playlistRepository.savePlaylistWithSongs(playlist, songs)
            songs.forEach { mirrorAddToYtm(id, it) }
        }
    }

    fun addSongToLocalPlaylist(playlistId: String, song: SongItem) {
        // "Me gusta" no es una playlist con elementos: añadir ahí equivale a dar like,
        // espejo del mapeo eliminar→unlike de PlaylistManagerViewModel.removeSongFromPlaylist.
        if (playlistId == "LM") {
            likeSongs(listOf(song))
            return
        }
        viewModelScope.launch {
            val resolvedSong = withContext(Dispatchers.IO){ song.withMissingMetadataResolved()}
            playlistRepository.addSongToPlaylist(playlistId, resolvedSong)
            mirrorAddToYtm(playlistId, resolvedSong)
        }
    }

    /** Marca Me gusta (local + YouTube si hay sesión). Es la vía de "añadir a Me gusta". */
    fun likeSongs(songs: List<SongItem>) {
        if (songs.isEmpty()) return
        viewModelScope.launch {
            songs.forEach { song ->
                val resolved = withContext(Dispatchers.IO) { song.withMissingMetadataResolved() }
                playlistRepository.setSongLiked(resolved, true)
            }
            if (AccountManager.loginState.value) {
                songs.forEach { song ->
                    runCatching { YouTube.likeVideo(song.id, true) }
                        .onFailure { Napier.w("Failed to like ${song.id}: ${it.message}") }
                }
            }
        }
    }

    suspend fun isEditablePlaylist(playlistId: String): Boolean =
        playlistRepository.isEditablePlaylist(playlistId)

    fun removeSongFromLocalPlaylist(playlistId: String, songId: String) {
        viewModelScope.launch {
            // Leer el setVideoId antes de eliminar la fila local; necesario para la eliminación remota.
            val setVideoId = playlistRepository.getSetVideoId(playlistId, songId)
            playlistRepository.removeSongFromPlaylist(playlistId, songId)
            mirrorRemoveFromYtm(playlistId, songId, setVideoId)
        }
    }

    // ── Sincronización con YouTube Music (experimental) ────────────────────────────────────
    // Refleja las ediciones de playlists locales en una playlist de YTM en la cuenta iniciada.
    // Es optimista y mejor esfuerzo: el cambio local nunca se revierte si la llamada remota falla.

    private suspend fun ytmSyncActive(): Boolean =
        userPreferences.ytmSyncEnabled.first() && AccountManager.loginState.value

    private suspend fun mirrorAddToYtm(localPlaylistId: String, song: SongItem) {
        if (!ytmSyncActive()) return
        // Las playlists que ya tienen un browseId son playlists reales de YouTube (guardadas desde YTM);
        // PlaylistRepository.addSongToPlaylist ya las sincroniza incondicionalmente. Reflejar aquí
        // también crearía una SEGUNDA playlist duplicada (resolveOrCreateRemotePlaylist no tiene
        // forma de saber que esta ya existe remotamente) y añadiría la canción dos veces.
        if (playlistRepository.getBrowseId(localPlaylistId) != null) return
        runCatching {
            withContext(Dispatchers.IO) {
                val remoteId = resolveOrCreateRemotePlaylist(localPlaylistId) ?: return@withContext
                val setVideoId = YouTube.addToPlaylist(remoteId, song.id).getOrNull()
                if (setVideoId != null) {
                    playlistRepository.updateSetVideoId(localPlaylistId, song.id, setVideoId)
                }
            }
        }.onFailure { Napier.e("[ytm-sync] add failed", it) }
    }

    private suspend fun mirrorRemoveFromYtm(localPlaylistId: String, songId: String, setVideoId: String?) {
        if (setVideoId == null || !ytmSyncActive()) return
        // Misma lógica que mirrorAddToYtm: las playlists vinculadas con browseId ya son
        // gestionadas por PlaylistRepository.removeSongFromPlaylist.
        if (playlistRepository.getBrowseId(localPlaylistId) != null) return
        val remoteId = userPreferences.getRemotePlaylistId(localPlaylistId) ?: return
        runCatching {
            withContext(Dispatchers.IO) { YouTube.removeFromPlaylist(remoteId, songId, setVideoId) }
        }.onFailure { Napier.e("[ytm-sync] remove failed", it) }
    }

    /** La playlist remota de YTM que refleja [localPlaylistId], creándola en el primer uso. */
    private suspend fun resolveOrCreateRemotePlaylist(localPlaylistId: String): String? =
        mirrorCreateMutex.withLock { resolveOrCreateRemotePlaylistLocked(localPlaylistId) }

    private suspend fun resolveOrCreateRemotePlaylistLocked(localPlaylistId: String): String? {
        val existingMapping = userPreferences.getRemotePlaylistId(localPlaylistId)
        if (existingMapping != null) {
            // Asegurar la fila de vínculo (instalaciones que mapearon antes de que existiera):
            // sin ella el pull no la recoge y la biblioteca muestra local + remoto duplicados.
            playlistRepository.linkLocalToRemote(localPlaylistId, existingMapping)
            return existingMapping
        }
        val name = playlistRepository.getCachedPlaylistItem(localPlaylistId)?.title ?: return null
        val remoteId = runCatching { YouTube.createPlaylist(name) }.getOrNull() ?: return null
        userPreferences.setRemotePlaylistId(localPlaylistId, remoteId)
        playlistRepository.linkLocalToRemote(localPlaylistId, remoteId)
        return remoteId
    }

    fun exportPlaylist(playlistId: String, onDone: (Boolean, String) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val item = playlistRepository.getCachedPlaylistItem(playlistId)
                val songs = playlistRepository.getCachedPlaylistSongs(playlistId).orEmpty()
                if (item == null || songs.isEmpty()) {
                    withContext(Dispatchers.Main) { onDone(false, "Playlist vacía") }
                    return@launch
                }
                val csv = buildString {
                    appendLine("Track Name,Artist Name,Album")
                    songs.forEach { s ->
                        val t = s.title.replace("\"", "\"\"")
                        val a = s.artists.joinToString(", ") { it.name }.replace("\"", "\"\"")
                        val al = s.album?.name?.replace("\"", "\"\"") ?: ""
                        appendLine("\"$t\",\"$a\",\"$al\"")
                    }
                }
                val dir = File(AppPaths.exportsDir).apply { mkdirs() }
                val safeName = item.title
                    .replace(Regex("[^A-Za-z0-9 _-]"), "_")
                    .ifBlank { "playlist" }
                val file = File(dir, "playlist_$safeName.csv")
                file.writeText(csv)
                withContext(Dispatchers.Main) { onDone(true, file.absolutePath) }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) { onDone(false, e.message ?: "Error") }
            }
        }
    }

    fun importCsvFile() {
        viewModelScope.launch(Dispatchers.IO) {
            val result = CsvFilePicker.pickAndReadCsvFile() ?: return@launch
            val songs = CsvPlaylistParser.parse(result.content)
            withContext(Dispatchers.Main) {
                if (songs.isEmpty()) {
                    _csvImportState.value = CsvImportState.Error("No se encontraron canciones válidas en el archivo")
                } else {
                    _csvImportState.value = CsvImportState.Ready(
                        suggestedName = result.fileName,
                        songs = songs,
                        totalCount = songs.size,
                    )
                }
            }
        }
    }

    fun initiateCsvImport(suggestedName: String, songs: List<CsvSongRow>) {
        if (songs.isEmpty()) {
            _csvImportState.value = CsvImportState.Error("No songs to import")
            return
        }
        _csvImportState.value = CsvImportState.Ready(
            suggestedName = suggestedName,
            songs = songs,
            totalCount = songs.size,
        )
    }

    fun confirmCsvImport(playlistName: String) {
        val current = _csvImportState.value as? CsvImportState.Ready ?: return
        val songs = current.songs
        if (songs.isEmpty()) return

        importJob = viewModelScope.launch {
            _csvImportState.value = CsvImportState.Searching(
                currentTitle = songs.first().title,
                found = 0,
                total = songs.size,
            )

            val foundSongs = mutableListOf<SongItem>()
            val mutex = kotlinx.coroutines.sync.Mutex()
            val semaphore = Semaphore(6)
            // Procesar en chunks para no saturar y actualizar UI cada ~10
            for (chunk in songs.chunked(20)) {
                coroutineScope {
                    chunk.map { row ->
                        async(Dispatchers.IO) {
                            semaphore.withPermit {
                                // ISRC primero si existe (1 hit), sino title+artist
                                val query = row.isrc?.takeIf { it.isNotBlank() } ?: "${row.title} ${row.artist}"
                                val result = YouTube.search(query, YouTube.SearchFilter.FILTER_SONG).getOrNull()
                                result?.items?.firstOrNull { it is SongItem }?.let {
                                    mutex.withLock { foundSongs.add(it as SongItem) }
                                }
                            }
                        }
                    }.awaitAll()
                }
                // Batch UI update cada chunk
                val currentSize = mutex.withLock { foundSongs.size }
                _csvImportState.value = CsvImportState.Searching(
                    currentTitle = chunk.lastOrNull()?.title ?: "",
                    found = currentSize,
                    total = songs.size,
                )
            }

            if (foundSongs.isEmpty()) {
                _csvImportState.value = CsvImportState.Error("No se encontraron canciones en YouTube Music")
                return@launch
            }

            val id = "LOCAL_${kotlin.uuid.Uuid.random()}"
            val playlist = PlaylistItem(
                id = id,
                title = playlistName,
                author = Artist(name = "Local", id = null),
                songCountText = null,
                thumbnail = foundSongs.firstOrNull()?.thumbnail,
                playEndpoint = null,
                shuffleEndpoint = null,
                radioEndpoint = null,
            )
            playlistRepository.savePlaylistWithSongs(playlist, foundSongs)

            _csvImportState.value = CsvImportState.Done(
                playlistName = playlistName,
                foundCount = foundSongs.size,
                totalCount = songs.size,
            )
        }
    }

    fun dismissCsvImportResult() {
        _csvImportState.value = CsvImportState.Idle
    }

    fun cancelCsvImport() {
        importJob?.cancel()
        _csvImportState.value = CsvImportState.Idle
    }
}

class LibraryMixedViewModel(
    musicDatabase: MusicDatabase
) : ViewModel() {
    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing

    val database = musicDatabase.database

    var albums = database.savedAlbumQueries.selectAll()
    var playlists = database.playlistQueries.playlistsByNameAsc()
}
