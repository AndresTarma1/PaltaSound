package example.nucleus.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import example.nucleus.data.repository.SearchRepository
import example.nucleus.data.repository.UserPreferencesRepository
import example.nucleus.innertube.models.filterVideoSongs
import example.nucleus.db.entities.SearchHistoryEntry
import io.github.aakira.napier.Napier
import example.nucleus.innertube.YouTube
import example.nucleus.innertube.models.YTItem
import example.nucleus.innertube.pages.ChartsPage
import example.nucleus.innertube.pages.ExplorePage
import example.nucleus.innertube.pages.MoodAndGenres
import example.nucleus.innertube.pages.SearchSummaryPage
import example.nucleus.innertube.pages.coverKey
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.logging.Logger

sealed class SearchState {
    data class Success(val items: List<YTItem>, val continuation: String? = null, val isLoadingMore: Boolean = false) : SearchState()
    data class SummarySuccess(val summary: SearchSummaryPage) : SearchState()
    data class Error(val message: String) : SearchState()
    object Loading : SearchState()
    object Idle : SearchState()
}

class SearchViewModel(
    private val searchRepository: SearchRepository,
    userPreferences: UserPreferencesRepository,
) : ViewModel() {
    /** Solo canciones: además de filtrar resultados, oculta la pestaña Videos del buscador. */
    val songsOnly: StateFlow<Boolean> = userPreferences.hideVideoSongs
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val _uiState = MutableStateFlow<SearchState>(SearchState.Idle)

    /** Solo canciones global: oculta las video-songs de resultados y resúmenes. */
    val uiState: StateFlow<SearchState> = combine(_uiState, songsOnly) { state, only ->
        when (state) {
            is SearchState.Success -> state.copy(items = state.items.filterVideoSongs(only))
            is SearchState.SummarySuccess -> state.copy(summary = state.summary.filterVideoSongs(only))
            else -> state
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, SearchState.Idle)

    private val _charts = MutableStateFlow<ChartsPage?>(null)
    val charts = _charts.asStateFlow()

    private val _explore = MutableStateFlow<ExplorePage?>(null)
    val explore: StateFlow<ExplorePage?> = _explore.asStateFlow()

    private val _moodAndGenres = MutableStateFlow<List<MoodAndGenres>>(emptyList())
    val moodAndGenres: StateFlow<List<MoodAndGenres>> = _moodAndGenres.asStateFlow()

    private val _categoryCovers = MutableStateFlow<Map<String, String>>(emptyMap())
    val categoryCovers: StateFlow<Map<String, String>> = _categoryCovers.asStateFlow()
    private val categoryCoverRequests = mutableSetOf<String>()
    private val categoryCoverSemaphore = Semaphore(3)

    private val _suggestions = MutableStateFlow<List<String>>(emptyList())
    val suggestions = _suggestions.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery = _searchQuery.asStateFlow()

    /**
     * Historial de búsqueda como un StateFlow reactivo.
     */
    val searchHistory: StateFlow<List<SearchHistoryEntry>> = searchRepository.getSearchHistory()
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    init {
        loadExploreData()
    }

    /** Recarga el contenido de exploración (charts, explore, estados de ánimo). */
    fun refresh() {
        loadExploreData()
    }

    private fun loadExploreData() {
        viewModelScope.launch {
            YouTube.getChartsPage()
                .onSuccess { _charts.value = it }
                .onFailure { Napier.w("charts falló: ${it.message}") }
        }
        viewModelScope.launch {
            YouTube.explore()
                .onSuccess { _explore.value = it }
                .onFailure { Napier.w("explore falló: ${it.message}") }
        }
        viewModelScope.launch {
            YouTube.moodAndGenres()
                .onSuccess { _moodAndGenres.value = it }
                .onFailure { Napier.w("moods falló: ${it.message}") }
        }
    }

    /** Carga bajo demanda la portada de una categoría (solo tarjetas visibles). */
    fun loadCategoryCover(item: MoodAndGenres.Item) {
        val key = item.coverKey
        if (_categoryCovers.value.containsKey(key)) return
        if (!categoryCoverRequests.add(key)) return
        val browseId = item.endpoint.browseId
        val params = item.endpoint.params
        viewModelScope.launch {
            val result = categoryCoverSemaphore.withPermit {
                YouTube.moodAndGenresCover(browseId, params)
            }
            val url = result.getOrNull()
            if (url != null) {
                _categoryCovers.update { it + (key to url) }
            } else {
                categoryCoverRequests.remove(key)
                result.onFailure { Napier.w("portada de categoría falló: ${it.message}") }
            }
        }
    }

    private var suggestionsJob: Job? = null
    private fun fetchSuggestions(query: String) {
        suggestionsJob?.cancel()

        suggestionsJob = viewModelScope.launch {
            delay(300)
            YouTube.searchSuggestions(query)
                .onSuccess {
                    _suggestions.value = it.queries
                }
                .onFailure {
                    _suggestions.value = emptyList()
                }
        }
    }

    private val _filter = MutableStateFlow<YouTube.SearchFilter?>(null)
    val filter = _filter.asStateFlow()

    fun onQueryChange(newQuery: String) {
        _searchQuery.value = newQuery
        if (newQuery.isNotEmpty()) {
            fetchSuggestions(newQuery)
        } else {
            _suggestions.value = emptyList()
        }
    }

    fun onFilterChange(newFilter: YouTube.SearchFilter?) {
        _filter.value = newFilter
        search()
    }

    private var searchJob: Job? = null
    private var continuationJob: Job? = null
    fun search() {
        searchJob?.cancel()
        continuationJob?.cancel()

        if (_searchQuery.value.isBlank()) {
            _uiState.value = SearchState.Idle
            return
        }

        // Guardar la consulta en el historial de búsqueda
        viewModelScope.launch {
            searchRepository.addSearchQuery(_searchQuery.value)
        }

        searchJob = viewModelScope.launch {
            _uiState.value = SearchState.Loading
            if (_filter.value === null) {
                YouTube.searchSummary(_searchQuery.value)
                    .onSuccess { page ->
                        _uiState.value = SearchState.SummarySuccess(page)
                    }
                    .onFailure {
                        _uiState.value = SearchState.Error(it.message ?: "Unknown error")
                    }
            } else {
                YouTube.search(
                    query = _searchQuery.value,
                    filter = _filter.value!!
                ).onSuccess { listItems ->
                    _uiState.value = SearchState.Success(listItems.items, listItems.continuation)
                }.onFailure {
                    _uiState.value = SearchState.Error(it.message ?: "Unknown error")
                }
            }
        }
    }

    fun searchContinuation() {
        val current = _uiState.value

        if (current !is SearchState.Success) return
        if (current.isLoadingMore) return
        if (current.continuation == null) return

        continuationJob?.cancel()
        val filter = _filter.value
        continuationJob = viewModelScope.launch {
            _uiState.value = current.copy(isLoadingMore = true)

            YouTube.searchContinuation(current.continuation, filter)
                .onSuccess { response ->
                    val latest = _uiState.value
                    if (latest !is SearchState.Success || !latest.isLoadingMore) return@onSuccess
                    _uiState.value = latest.copy(
                        items = (latest.items + response.items).distinctBy { it.id },
                        continuation = response.continuation,
                        isLoadingMore = false
                    )
                }
                .onFailure {
                    Logger.getGlobal().warning("Failed to load continuation: ${it.message}")
                    val latest = _uiState.value
                    if (latest is SearchState.Success && latest.isLoadingMore) {
                        _uiState.value = latest.copy(isLoadingMore = false)
                    }
                }
        }
    }

    /**
     * Elimina una sola entrada del historial de búsqueda.
     */
    fun deleteHistoryEntry(query: String) {
        viewModelScope.launch {
            searchRepository.deleteSearchQuery(query)
        }
    }

    /**
     * Borra todo el historial de búsqueda.
     */
    fun clearHistory() {
        viewModelScope.launch {
            searchRepository.clearSearchHistory()
        }
    }
}
