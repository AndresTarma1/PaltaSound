package example.nucleus.viewmodels

import androidx.lifecycle.viewModelScope
import example.nucleus.data.repository.UserPreferencesRepository
import example.nucleus.innertube.models.filterVideoSongs
import example.nucleus.innertube.YouTube
import example.nucleus.innertube.pages.BrowseResult
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed class YouTubeBrowseState {
    object Loading : YouTubeBrowseState()
    data class Success(val result: BrowseResult) : YouTubeBrowseState()
    data class Error(val message: String) : YouTubeBrowseState()
}

class YouTubeBrowseManagerViewModel(
    userPreferences: UserPreferencesRepository,
) : ApplicationViewModel() {
    private val songsOnly: StateFlow<Boolean> = userPreferences.hideVideoSongs
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private var loadJob: Job? = null

    private val _uiState = MutableStateFlow<YouTubeBrowseState>(YouTubeBrowseState.Loading)

    /** Solo canciones global: filtra las video-songs del resultado explorado. */
    val uiState: StateFlow<YouTubeBrowseState> = combine(_uiState, songsOnly) { state, only ->
        if (state is YouTubeBrowseState.Success) state.copy(result = state.result.filterVideoSongs(only))
        else state
    }.stateIn(viewModelScope, SharingStarted.Eagerly, YouTubeBrowseState.Loading)

    private val _title = MutableStateFlow("")
    val title: StateFlow<String> = _title.asStateFlow()

    fun load(browseId: String, params: String?) {
        _uiState.value = YouTubeBrowseState.Loading
        loadJob?.cancel()

        loadJob = viewModelScope.launch {
            val result = YouTube.browse(browseId, params)
            if (!isActive) return@launch
            result
                .onSuccess { result ->
                    _title.value = result.title ?: ""
                    _uiState.value = YouTubeBrowseState.Success(result)
                }
                .onFailure { error ->
                    _uiState.value = YouTubeBrowseState.Error(
                        error.message ?: "Error al cargar contenido"
                    )
                }
        }
    }
}
