package example.nucleus.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import example.nucleus.data.repository.UserPreferencesRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Estado de la sección "Avanzado" de Ajustes: caché, logs y mantenimiento. */
class AdvancedSettingsViewModel(
    private val preferencesRepository: UserPreferencesRepository,
) : ViewModel() {

    val cacheImages: StateFlow<Boolean> = preferencesRepository.cacheImages
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    val logToFile: StateFlow<Boolean> = preferencesRepository.logToFile
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val logVerbose: StateFlow<Boolean> = preferencesRepository.logVerbose
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val showSongInfoPanel: StateFlow<Boolean> = preferencesRepository.showSongInfoPanel
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val sabrEnabled: StateFlow<Boolean> = preferencesRepository.sabrEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    fun setSabrEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setSabrEnabled(enabled) }
    }

    fun setShowSongInfoPanel(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setShowSongInfoPanel(enabled) }
    }

    fun setCacheImages(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setCacheImages(enabled) }
    }

    val imageDiskCacheMb: StateFlow<Int> = preferencesRepository.imageDiskCacheMb
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 128)

    fun setImageDiskCacheMb(mb: Int) {
        viewModelScope.launch { preferencesRepository.setImageDiskCacheMb(mb) }
    }

    val imageMemoryCacheMb: StateFlow<Int> = preferencesRepository.imageMemoryCacheMb
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 12)

    fun setImageMemoryCacheMb(mb: Int) {
        viewModelScope.launch { preferencesRepository.setImageMemoryCacheMb(mb) }
    }

    val apiDiskCacheMb: StateFlow<Int> = preferencesRepository.apiDiskCacheMb
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 50)

    fun setApiDiskCacheMb(mb: Int) {
        viewModelScope.launch { preferencesRepository.setApiDiskCacheMb(mb) }
    }

    fun setLogToFile(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setLogToFile(enabled) }
    }

    fun setLogVerbose(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setLogVerbose(enabled) }
    }
}
