package example.nucleus.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import example.nucleus.data.repository.UserPreferencesRepository
import example.nucleus.data.account.AccountManager
import example.nucleus.db.entities.SongWithRelations
import example.nucleus.db.DatabaseDao
import example.nucleus.utils.NetworkMonitor
import example.nucleus.utils.awaitOnline
import example.nucleus.innertube.YouTube
import example.nucleus.innertube.models.Album
import example.nucleus.innertube.models.Artist
import example.nucleus.innertube.models.SongItem
import example.nucleus.innertube.models.WatchEndpoint
import example.nucleus.innertube.models.filterVideoSongs
import example.nucleus.innertube.pages.ChartsPage
import example.nucleus.innertube.pages.HomePage
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import io.github.aakira.napier.Napier

sealed class HomeState {
    data class Success(
        val page: HomePage,
        val selectedParams: String? = null,
        val isLoadingMore: Boolean = false,
    ) : HomeState()
    data class Error(val message: String, val isOffline: Boolean = false) : HomeState()
    object Loading : HomeState()
}

sealed class HomeUiEvent {
    data class ChipSelected(val params: String?) : HomeUiEvent()
    object LoadMore : HomeUiEvent()
    object Retry : HomeUiEvent()
}

class HomeViewModel(
    private val databaseDao: DatabaseDao? = null,
    private val loginState: StateFlow<Boolean>? = null,
    private val preferencesRepository: UserPreferencesRepository? = null,
) : ViewModel() {

    private val songsOnly: StateFlow<Boolean> =
        (preferencesRepository?.hideVideoSongs ?: flowOf(false))
            .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /** Verdadero cuando el usuario activó el modo sin conexión, o una sonda de conectividad indica que estamos caídos. */
    private suspend fun isEffectivelyOffline(): Boolean =
        preferencesRepository?.offlineModeEnabled?.first() == true || !NetworkMonitor.isOnline()

    private var reconnectWatchJob: Job? = null
    private var homeFetchJob: Job? = null
    private var loadMoreJob: Job? = null

    /** Reintenta automáticamente [fetchHome] cuando se restablece la conectividad, para que el banner de sin conexión desaparezca solo. */
    private fun watchForReconnect(params: String?) {
        reconnectWatchJob = viewModelScope.launch {
            NetworkMonitor.awaitOnline()
            fetchHome(params)
        }
    }

    private fun SongWithRelations.toHomeSongItem(): SongItem = SongItem(
        id = song.id,
        title = song.title,
        artists = artists.map { Artist(name = it.name, id = it.id) },
        album = album?.let { Album(name = it.title, id = it.id) },
        duration = song.duration.takeIf { it >= 0 },
        thumbnail = song.thumbnailUrl.orEmpty(),
        explicit = song.explicit,
        musicVideoType = if (song.isVideo) "MUSIC_VIDEO_TYPE_OMV" else null,
    )

    private val recentSongsRaw: Flow<List<SongItem>> = (databaseDao?.recentPlayedSongs(15) ?: flowOf(emptyList())).map { list ->
        list.map { it.toHomeSongItem() }
    }

    /** Recientes sin video-songs cuando Solo canciones está activo (requiere flag de BD). */
    val recentSongs: StateFlow<List<SongItem>> = combine(recentSongsRaw, songsOnly) { list, only ->
        list.filterVideoSongs(only)
    }.stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    private val _uiState = MutableStateFlow<HomeState>(HomeState.Loading)

    /** Solo canciones global: filtra las video-songs de cada sección del Home. */
    val uiState: StateFlow<HomeState> = combine(_uiState, songsOnly) { state, only ->
        if (state is HomeState.Success) state.copy(page = state.page.filterVideoSongs(only))
        else state
    }.stateIn(viewModelScope, SharingStarted.Eagerly, HomeState.Loading)

    private val _charts = MutableStateFlow<ChartsPage?>(null)

    /** Solo canciones global también en charts. */
    val charts: StateFlow<ChartsPage?> = combine(_charts, songsOnly) { page, only ->
        if (only && page != null) page.copy(
            sections = page.sections.map { section ->
                section.copy(items = section.items.filterVideoSongs(true))
            }
        ) else page
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    // Para disparar efectos de una sola vez hacia la UI (snackbars, navegar, etc.)
    val events = MutableSharedFlow<String>(extraBufferCapacity = 1)

    init {
        loadHome()
        loadCharts()

        loginState
            ?.drop(1)
            ?.onEach { forceReload() }
            ?.launchIn(viewModelScope)
    }

    private fun loadCharts() {
        viewModelScope.launch {
            if (isEffectivelyOffline()) return@launch
            YouTube.getChartsPage()
                .onSuccess { _charts.value = it }
        }
    }

    fun onEvent(event: HomeUiEvent) {
        when (event) {
            is HomeUiEvent.ChipSelected -> {
                val params = event.params
                val currentSuccess = _uiState.value as? HomeState.Success
                val newParams = if (currentSuccess?.selectedParams == params) null else params
                loadHome(newParams)
            }
            HomeUiEvent.LoadMore -> loadMore()
            HomeUiEvent.Retry -> forceReload()
        }
    }

    fun forceReload(params: String? = currentParams()) {
        _uiState.value = HomeState.Loading
        fetchHome(params)
    }

    private fun loadHome(params: String? = null) {
        // Evitar recargar si ya estamos en el mismo estado
        val current = _uiState.value
        if (current is HomeState.Success && current.selectedParams == params) return

        _uiState.value = HomeState.Loading
        fetchHome(params)
    }

    private fun isLoggedIn(): Boolean = loginState?.value ?: AccountManager.loginState.value

    /**
     * Secciones locales para cuando no hay sesión: más escuchadas + relacionadas
     * con la más escuchada (YouTube.next funciona sin cuenta). Vacío si no hay
     * datos locales; best-effort, nunca debe tumbar el Home.
     */
    private suspend fun buildLocalSections(): List<HomePage.Section> {
        val dao = databaseDao ?: return emptyList()
        val local = mutableListOf<HomePage.Section>()
        val topRows = runCatching { dao.topSongsWithRelations(12) }.getOrDefault(emptyList())
        if (topRows.isNotEmpty()) {
            local += HomePage.Section(
                title = "Tus más escuchadas",
                label = null,
                thumbnail = null,
                endpoint = null,
                items = topRows.map { it.toHomeSongItem() },
            )
        }
        val seed = topRows.firstOrNull()
        if (seed != null && !isEffectivelyOffline()) {
            val related = runCatching {
                YouTube.next(WatchEndpoint(videoId = seed.song.id)).getOrNull()?.items.orEmpty()
            }.getOrDefault(emptyList())
            val items = related.filterNot { it.id == seed.song.id }.take(12)
            if (items.isNotEmpty()) {
                local += HomePage.Section(
                    title = "Porque escuchas ${seed.song.title}",
                    label = null,
                    thumbnail = null,
                    endpoint = null,
                    items = items,
                )
            }
        }
        return local
    }

    private fun fetchHome(params: String?) {
        reconnectWatchJob?.cancel()
        homeFetchJob?.cancel()
        loadMoreJob?.cancel()
        val sessionAtStart = isLoggedIn()
        homeFetchJob = viewModelScope.launch {
            if (isEffectivelyOffline()) {
                // Sin sesión y sin red: el Home local (más escuchadas) si hay datos.
                val local = if (isLoggedIn()) emptyList() else buildLocalSections()
                if (local.isNotEmpty()) {
                    _uiState.value = HomeState.Success(
                        page = HomePage(chips = null, sections = local),
                        selectedParams = params,
                    )
                } else {
                    _uiState.value = HomeState.Error("Sin conexión a internet", isOffline = true)
                }
                watchForReconnect(params)
                return@launch
            }
            val pageResult = YouTube.home(params = params)
            // Si la sesión cambió mientras cargaba, otra recarga ya está en curso:
            // no publicar datos de la cuenta anterior.
            if (sessionAtStart != isLoggedIn()) return@launch
            val page = pageResult.getOrNull()
            if (page != null) {
                // Sin sesión, las secciones locales van delante de las públicas.
                val sections = if (params == null && !isLoggedIn()) {
                    buildLocalSections() + page.sections
                } else {
                    page.sections
                }
                _uiState.value = HomeState.Success(page = page.copy(sections = sections), selectedParams = params)
            } else {
                _uiState.value = HomeState.Error(
                    pageResult.exceptionOrNull()?.message ?: "Error al cargar el home"
                )
            }
        }
    }

    private fun loadMore() {
        val current = _uiState.value as? HomeState.Success ?: return
        if (current.isLoadingMore) return
        val continuation = current.page.continuation?.takeIf { it.isNotBlank() } ?: return

        _uiState.value = current.copy(isLoadingMore = true)
        val sessionAtStart = isLoggedIn()

        loadMoreJob?.cancel()
        loadMoreJob = viewModelScope.launch {
            YouTube.home(continuation = continuation)
                .onSuccess { newPage ->
                    if (sessionAtStart != isLoggedIn()) return@onSuccess
                    Napier.d(
                        "Home continuation loaded: sections=${newPage.sections.size}, " +
                            "nextContinuation=${newPage.continuation != null}"
                    )
                    _uiState.update { state ->
                        val latest = state as? HomeState.Success ?: return@update state
                        latest.copy(
                            page = newPage.copy(
                                sections = latest.page.sections + newPage.sections,
                                chips = latest.page.chips,
                            ),
                            isLoadingMore = false,
                        )
                    }
                }
                .onFailure { error ->
                    Napier.e("Home continuation failed: ${error.message}", error)
                    _uiState.update { state ->
                        (state as? HomeState.Success)?.copy(isLoadingMore = false) ?: state
                    }
                }
        }
    }

    private fun currentParams(): String? =
        (_uiState.value as? HomeState.Success)?.selectedParams
}
