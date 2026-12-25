package example.nucleus.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import example.nucleus.data.repository.BackgroundStyle
import example.nucleus.data.repository.LYRICS_LINE_SPACING_DEFAULT
import example.nucleus.data.repository.LYRICS_TEXT_SCALE_DEFAULT
import example.nucleus.data.repository.NowPlayingDesign
import example.nucleus.data.repository.SongVideoQuality
import example.nucleus.data.repository.SongVideoWindowMode
import example.nucleus.data.repository.UserPreferencesRepository
import example.nucleus.lyrics.LyricsProviderSettings
import example.nucleus.lyrics.LyricsSource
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
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), LYRICS_TEXT_SCALE_DEFAULT)

    val lyricsLineSpacing: StateFlow<Float> = preferencesRepository.lyricsLineSpacing
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), LYRICS_LINE_SPACING_DEFAULT)

    val lyricsKaraokeEnabled: StateFlow<Boolean> = preferencesRepository.lyricsKaraokeEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    val lyricsBlurEnabled: StateFlow<Boolean> = preferencesRepository.lyricsBlurEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    val lyricsRomanize: StateFlow<Boolean> = preferencesRepository.lyricsRomanize
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val lyricsOffsetMs: StateFlow<Int> = preferencesRepository.lyricsOffsetMs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val lyricsProviderSettings: StateFlow<LyricsProviderSettings> =
        preferencesRepository.lyricsProviderSettings
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), LyricsProviderSettings())

    val queuePersistenceEnabled: StateFlow<Boolean> = preferencesRepository.queuePersistenceEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    val nowPlayingAutoHide: StateFlow<Boolean> = preferencesRepository.nowPlayingAutoHide
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    val nowPlayingAutoHideDelaySeconds: StateFlow<Int> =
        preferencesRepository.nowPlayingAutoHideDelaySeconds
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 2)

    val canvasEnabled: StateFlow<Boolean> = preferencesRepository.canvasEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val canvasFullscreen: StateFlow<Boolean> = preferencesRepository.canvasFullscreen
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

    fun setLyricsKaraokeEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setLyricsKaraokeEnabled(enabled) }
    }

    fun setLyricsBlurEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setLyricsBlurEnabled(enabled) }
    }

    fun setLyricsRomanize(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setLyricsRomanize(enabled) }
    }

    fun setLyricsOffsetMs(offsetMs: Int) {
        viewModelScope.launch { preferencesRepository.setLyricsOffsetMs(offsetMs) }
    }

    fun setLyricsProviderEnabled(source: LyricsSource, enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setLyricsProviderEnabled(source, enabled) }
    }

    fun setLyricsProviderOrder(order: List<LyricsSource>) {
        viewModelScope.launch { preferencesRepository.setLyricsProviderOrder(order) }
    }

    fun setLyricsWordSyncedFirst(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setLyricsWordSyncedFirst(enabled) }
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

    fun setCanvasEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setCanvasEnabled(enabled) }
    }

    fun setCanvasFullscreen(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setCanvasFullscreen(enabled) }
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
