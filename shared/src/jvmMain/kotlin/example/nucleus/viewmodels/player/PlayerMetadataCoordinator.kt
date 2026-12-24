package example.nucleus.viewmodels

import example.nucleus.innertube.YouTube
import example.nucleus.innertube.models.MediaInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Consulta de metadatos de la pista actual. */
internal class PlayerMetadataCoordinator(
    private val uiState: StateFlow<PlayerUiState>,
    private val scope: CoroutineScope,
) {
    private val _currentMediaInfo = MutableStateFlow<MediaInfo?>(null)
    val currentMediaInfo: StateFlow<MediaInfo?> = _currentMediaInfo.asStateFlow()

    fun fetchMetadataInfo() {
        val song = uiState.value.currentSong ?: return
        scope.launch(Dispatchers.IO) {
            _currentMediaInfo.value = null
            try {
                val mediaInfo = YouTube.getMediaInfo(song.id).getOrNull()
                _currentMediaInfo.value = mediaInfo
            } catch (_: Exception) {
                _currentMediaInfo.value = null
            }
        }
    }

}
