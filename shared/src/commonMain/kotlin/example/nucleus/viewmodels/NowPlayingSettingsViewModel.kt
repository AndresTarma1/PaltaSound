package example.nucleus.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import example.nucleus.data.repository.BackgroundStyle
import example.nucleus.data.repository.LyricsAnimationStyle
import example.nucleus.data.repository.NowPlayingCoverSize
import example.nucleus.data.repository.NowPlayingDesign
import example.nucleus.data.repository.SongVideoQuality
import example.nucleus.data.repository.SongVideoWindowMode
import example.nucleus.data.repository.UserPreferencesRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Estado de la sección "Now Playing" de Ajustes: pantalla completa, portadas y letras. */
class NowPlayingSettingsViewModel(
    private val preferencesRepository: UserPreferencesRepository,
) : ViewModel() {

    val highResCoverArt: StateFlow<Boolean> = preferencesRepository.highResCoverArt
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    val imagesEnabled: StateFlow<Boolean> = preferencesRepository.imagesEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    val nowPlayingBackground: StateFlow<BackgroundStyle> = preferencesRepository.nowPlayingBackground
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), BackgroundStyle.SOLID_COLOR)

    val nowPlayingDesign: StateFlow<NowPlayingDesign> = preferencesRepository.nowPlayingDesign
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), NowPlayingDesign.YOUTUBE_MUSIC)

    val lyricsTextSize: StateFlow<Float> = preferencesRepository.lyricsTextSize
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 40f)

    val lyricsLineSpacing: StateFlow<Float> = preferencesRepository.lyricsLineSpacing
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 54f)

    val lyricsAnimationStyle: StateFlow<LyricsAnimationStyle> = preferencesRepository.lyricsAnimationStyle
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), LyricsAnimationStyle.KARAOKE)

    val lyricsRomanize: StateFlow<Boolean> = preferencesRepository.lyricsRomanize
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val lyricsOffsetMs: StateFlow<Int> = preferencesRepository.lyricsOffsetMs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val queuePersistenceEnabled: StateFlow<Boolean> = preferencesRepository.queuePersistenceEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    val nowPlayingAutoHide: StateFlow<Boolean> = preferencesRepository.nowPlayingAutoHide
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    val nowPlayingAutoHideDelaySeconds: StateFlow<Int> =
        preferencesRepository.nowPlayingAutoHideDelaySeconds
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 2)

    val nowPlayingCoverSize: StateFlow<NowPlayingCoverSize> = preferencesRepository.nowPlayingCoverSize
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), NowPlayingCoverSize.MEDIUM)

    val nowPlayingCoverShadow: StateFlow<Boolean> = preferencesRepository.nowPlayingCoverShadow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val nowPlayingCoverReflection: StateFlow<Boolean> = preferencesRepository.nowPlayingCoverReflection
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val canvasEnabled: StateFlow<Boolean> = preferencesRepository.canvasEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val songVideoEnabled: StateFlow<Boolean> = preferencesRepository.songVideoEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    val songVideoWindowMode: StateFlow<SongVideoWindowMode> = preferencesRepository.songVideoWindowMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SongVideoWindowMode.FULLSCREEN)

    val songVideoQuality: StateFlow<SongVideoQuality> = preferencesRepository.songVideoQuality
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SongVideoQuality.AUTO)

    fun setHighResCoverArt(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setHighResCoverArt(enabled) }
    }

    fun setImagesEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setImagesEnabled(enabled) }
    }

    fun setLyricsTextSize(size: Float) {
        viewModelScope.launch { preferencesRepository.setLyricsTextSize(size) }
    }

    fun setLyricsLineSpacing(spacing: Float) {
        viewModelScope.launch { preferencesRepository.setLyricsLineSpacing(spacing) }
    }

    fun setLyricsAnimationStyle(style: LyricsAnimationStyle) {
        viewModelScope.launch { preferencesRepository.setLyricsAnimationStyle(style) }
    }

    fun setLyricsRomanize(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setLyricsRomanize(enabled) }
    }

    fun setLyricsOffsetMs(offsetMs: Int) {
        viewModelScope.launch { preferencesRepository.setLyricsOffsetMs(offsetMs) }
    }

    fun setQueuePersistenceEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setQueuePersistenceEnabled(enabled) }
    }

    fun setNowPlayingAutoHide(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setNowPlayingAutoHide(enabled) }
    }

    fun setNowPlayingAutoHideDelaySeconds(seconds: Int) {
        viewModelScope.launch { preferencesRepository.setNowPlayingAutoHideDelaySeconds(seconds) }
    }

    fun setNowPlayingCoverSize(size: NowPlayingCoverSize) {
        viewModelScope.launch { preferencesRepository.setNowPlayingCoverSize(size) }
    }

    fun setNowPlayingCoverShadow(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setNowPlayingCoverShadow(enabled) }
    }

    fun setNowPlayingCoverReflection(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setNowPlayingCoverReflection(enabled) }
    }

    fun setCanvasEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setCanvasEnabled(enabled) }
    }

    fun setSongVideoEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setSongVideoEnabled(enabled) }
    }

    fun setSongVideoWindowMode(mode: SongVideoWindowMode) {
        viewModelScope.launch { preferencesRepository.setSongVideoWindowMode(mode) }
    }

    fun setSongVideoQuality(quality: SongVideoQuality) {
        viewModelScope.launch { preferencesRepository.setSongVideoQuality(quality) }
    }

    fun setNowPlayingDesign(design: NowPlayingDesign) {
        viewModelScope.launch { preferencesRepository.setNowPlayingDesign(design) }
    }

    fun setNowPlayingBackground(style: BackgroundStyle) {
        viewModelScope.launch { preferencesRepository.setNowPlayingBackground(style) }
    }
}
