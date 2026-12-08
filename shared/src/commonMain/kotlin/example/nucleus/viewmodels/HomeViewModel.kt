package example.nucleus.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import example.nucleus.data.repository.UserPreferencesRepository
import example.nucleus.db.DatabaseDao
import example.nucleus.utils.NetworkMonitor
import example.nucleus.utils.awaitOnline
import com.metrolist.innertube.YouTube
import com.metrolist.innertube.models.Album
import com.metrolist.innertube.models.Artist
import com.metrolist.innertube.models.SongItem
import com.metrolist.innertube.models.filterVideoSongs
import com.metrolist.innertube.pages.ChartsPage
import com.metrolist.innertube.pages.HomePage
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
    databaseDao: DatabaseDao? = null,
    loginState: StateFlow<Boolean>? = null,
    private val preferencesRepository: UserPreferencesRepository? = null,
) : ViewModel() {

    private val songsOnly: StateFlow<Boolean> =
        (preferencesRepository?.hideVideoSongs ?: flowOf(false))
            .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /** Verdadero cuando el usuario activó el modo sin conexión, o una sonda de conectividad indica que estamos caídos. */
    private suspend fun isEffectivelyOffline(): Boolean =
        preferencesRepository?.offlineModeEnabled?.first() == true || !NetworkMonitor.isOnline()

    private var reconnectWatchJob: Job? = null

    /** Reintenta automáticamente [fetchHome] cuando se restablece la conectividad, para que el banner de sin conexión desaparezca solo. */
    private fun watchForReconnect(params: String?) {
        reconnectWatchJob = viewModelScope.launch {
            NetworkMonitor.awaitOnline()
            fetchHome(params)
        }
    }

    private val recentSongsRaw: Flow<List<SongItem>> = (databaseDao?.recentPlayedSongs(15) ?: flowOf(emptyList())).map { list ->
        list.map { row ->
            SongItem(
                id = row.song.id,
                title = row.song.title,
                artists = row.artists.map { Artist(name = it.name, id = it.id) },
                album = row.album?.let { Album(name = it.title, id = it.id) },
                duration = row.song.duration.takeIf { it >= 0 },
                thumbnail = row.song.thumbnailUrl.orEmpty(),
                explicit = row.song.explicit,
                musicVideoType = if (row.song.isVideo) "MUSIC_VIDEO_TYPE_OMV" else null,
            )
        }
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

    private fun fetchHome(params: String?) {
        reconnectWatchJob?.cancel()
        viewModelScope.launch {
            if (isEffectivelyOffline()) {
                _uiState.value = HomeState.Error("Sin conexión a internet", isOffline = true)
                watchForReconnect(params)
                return@launch
            }
            YouTube.home(params = params)
                .onSuccess { page ->
                    _uiState.value = HomeState.Success(page = page, selectedParams = params)
                }
                .onFailure { error ->
                    _uiState.value = HomeState.Error(
                        error.message ?: "Error al cargar el home"
                    )
                }
        }
    }

    private fun loadMore() {
        val current = _uiState.value as? HomeState.Success ?: return
        if (current.isLoadingMore) return
        val continuation = current.page.continuation?.takeIf { it.isNotBlank() } ?: return

        _uiState.value = current.copy(isLoadingMore = true)

        viewModelScope.launch {
            YouTube.home(continuation = continuation)
                .onSuccess { newPage ->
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
