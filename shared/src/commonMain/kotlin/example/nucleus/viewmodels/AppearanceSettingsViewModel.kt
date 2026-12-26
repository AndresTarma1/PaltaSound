package example.nucleus.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import example.nucleus.data.repository.BackgroundStyle
import example.nucleus.data.repository.DarkLevel
import example.nucleus.data.repository.CornerStyle
import example.nucleus.data.repository.HorizontalScrollMode
import example.nucleus.data.repository.LayoutMode
import example.nucleus.data.repository.MotionProfile
import example.nucleus.data.repository.TintIntensity
import example.nucleus.data.repository.UiDensity
import example.nucleus.data.repository.NavigationRailStyle
import example.nucleus.data.repository.ThemeMode
import example.nucleus.data.repository.ThemePalette
import example.nucleus.data.repository.ThemePaletteStyle
import example.nucleus.data.repository.UserPreferencesRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Estado de la sección "Apariencia" de Ajustes: tema, layout, fondo, escala y fuente. */
class AppearanceSettingsViewModel(
    private val preferencesRepository: UserPreferencesRepository,
) : ViewModel() {

    val themeMode: StateFlow<ThemeMode> = preferencesRepository.themeMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ThemeMode.DARK)

    val darkLevel: StateFlow<DarkLevel> = preferencesRepository.darkLevel
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DarkLevel.DIM)

    val layoutMode: StateFlow<LayoutMode> = preferencesRepository.layoutMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), LayoutMode.ATTACHED)

    val horizontalScrollMode: StateFlow<HorizontalScrollMode> = preferencesRepository.horizontalScrollMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), HorizontalScrollMode.SCROLLBAR)

    val motionProfile: StateFlow<MotionProfile> = preferencesRepository.motionProfile
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), MotionProfile.BALANCED)

    val reduceTransparency: StateFlow<Boolean> = preferencesRepository.reduceTransparency
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val highContrast: StateFlow<Boolean> = preferencesRepository.highContrast
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val tintIntensity: StateFlow<TintIntensity> = preferencesRepository.tintIntensity
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), TintIntensity.FULL)

    val uiDensity: StateFlow<UiDensity> = preferencesRepository.uiDensity
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UiDensity.COMFORTABLE)

    val navigationRailTranslucent: StateFlow<Boolean> = preferencesRepository.navigationRailTranslucent
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)


    val navigationRailStyle: StateFlow<NavigationRailStyle> = preferencesRepository.navigationRailStyle
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), NavigationRailStyle.DEFAULT)

    val themePalette: StateFlow<ThemePalette> = preferencesRepository.themePalette
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ThemePalette.DEFAULT)

    val themePaletteStyle: StateFlow<ThemePaletteStyle> = preferencesRepository.themePaletteStyle
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ThemePaletteStyle.CONTENT)

    val customSeedColor: StateFlow<Int> = preferencesRepository.themeCustomSeed
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val dynamicColorFromArtwork: StateFlow<Boolean> = preferencesRepository.dynamicColorFromArtwork
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val useSystemAccentColor: StateFlow<Boolean> = preferencesRepository.useSystemAccentColor
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    /**
     * Par de flags del origen del color emitido atómicamente (combine): la UI
     * deriva Sistema/Carátula/Paleta de este estado y nunca ve un estado mixto
     * al cambiar de origen, aunque DataStore propague cada flujo por separado.
     */
    val colorSourceFlags: StateFlow<Pair<Boolean, Boolean>> = combine(
        preferencesRepository.useSystemAccentColor,
        preferencesRepository.dynamicColorFromArtwork,
    ) { useSystemAccent, dynamicFromArtwork -> useSystemAccent to dynamicFromArtwork }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false to false)

    val appBackgroundStyle: StateFlow<BackgroundStyle> = preferencesRepository.appBackgroundStyle
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), BackgroundStyle.SOLID_COLOR)

    val uiScale: StateFlow<Float> = preferencesRepository.uiScale
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 1.0f)

    val selectedFont: StateFlow<String> = preferencesRepository.selectedFont
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "")

    val animationsEnabled: StateFlow<Boolean> = preferencesRepository.animationsEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    val liquidGlassEnabled: StateFlow<Boolean> = preferencesRepository.liquidGlassEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    val liquidGlassBlur: StateFlow<Float> = preferencesRepository.liquidGlassBlur
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 16f)

    val liquidGlassBaseAlpha: StateFlow<Float> = preferencesRepository.liquidGlassBaseAlpha
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0.9f)

    val liquidGlassSpecular: StateFlow<Float> = preferencesRepository.liquidGlassSpecular
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0.55f)

    val liquidGlassRefraction: StateFlow<Float> = preferencesRepository.liquidGlassRefraction
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0.8f)

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { preferencesRepository.setThemeMode(mode) }
    }

    fun setDarkLevel(level: DarkLevel) {
        viewModelScope.launch { preferencesRepository.setDarkLevel(level) }
    }

    fun setLayoutMode(mode: LayoutMode) {
        viewModelScope.launch { preferencesRepository.setLayoutMode(mode) }
    }

    fun setHorizontalScrollMode(mode: HorizontalScrollMode) {
        viewModelScope.launch { preferencesRepository.setHorizontalScrollMode(mode) }
    }

    fun setMotionProfile(profile: MotionProfile) {
        viewModelScope.launch { preferencesRepository.setMotionProfile(profile) }
    }

    fun setReduceTransparency(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setReduceTransparency(enabled) }
    }

    fun setHighContrast(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setHighContrast(enabled) }
    }

    fun setTintIntensity(intensity: TintIntensity) {
        viewModelScope.launch { preferencesRepository.setTintIntensity(intensity) }
    }

    fun setUiDensity(density: UiDensity) {
        viewModelScope.launch { preferencesRepository.setUiDensity(density) }
    }

    fun setNavigationRailTranslucent(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setNavigationRailTranslucent(enabled) }
    }

    val cornerStyle: StateFlow<CornerStyle> = preferencesRepository.cornerStyle
.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), CornerStyle.SOFT)


    fun setCornerStyle(style: CornerStyle) {
        viewModelScope.launch { preferencesRepository.setCornerStyle(style) }
    }

    fun setNavigationRailStyle(style: NavigationRailStyle) {
        viewModelScope.launch { preferencesRepository.setNavigationRailStyle(style) }
    }

    fun setThemePalette(palette: ThemePalette) {
        viewModelScope.launch { preferencesRepository.setThemePalette(palette) }
    }

    fun setThemePaletteStyle(style: ThemePaletteStyle) {
        viewModelScope.launch { preferencesRepository.setThemePaletteStyle(style) }
    }

    fun setCustomSeedColor(argb: Int) {
        viewModelScope.launch { preferencesRepository.setThemeCustomSeed(argb) }
    }

    fun clearCustomSeedColor() {
        viewModelScope.launch { preferencesRepository.setThemeCustomSeed(0) }
    }

    fun setDynamicColorFromArtwork(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setDynamicColorFromArtwork(enabled) }
    }

    fun setUseSystemAccentColor(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setUseSystemAccentColor(enabled) }
    }

    /** Origen del color en una sola escritura: sin estado mixto en la UI. */
    fun setColorSource(
        useSystemAccent: Boolean,
        dynamicFromArtwork: Boolean,
    ) {
        viewModelScope.launch {
            preferencesRepository.setColorSource(
                useSystemAccent = useSystemAccent,
                dynamicFromArtwork = dynamicFromArtwork,
            )
        }
    }

    fun setAppBackgroundStyle(style: BackgroundStyle) {
        viewModelScope.launch { preferencesRepository.setAppBackgroundStyle(style) }
    }

    fun setUiScale(scale: Float) {
        viewModelScope.launch { preferencesRepository.setUiScale(scale) }
    }

    fun setSelectedFont(name: String) {
        viewModelScope.launch { preferencesRepository.setSelectedFont(name) }
    }

    fun setAnimationsEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setAnimationsEnabled(enabled) }
    }

    fun setLiquidGlassEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setLiquidGlassEnabled(enabled) }
    }


    fun setLiquidGlassBlur(blurDp: Float) {
        viewModelScope.launch { preferencesRepository.setLiquidGlassBlur(blurDp) }
    }

    fun setLiquidGlassBaseAlpha(alpha: Float) {
        viewModelScope.launch { preferencesRepository.setLiquidGlassBaseAlpha(alpha) }
    }

    fun setLiquidGlassSpecular(intensity: Float) {
        viewModelScope.launch { preferencesRepository.setLiquidGlassSpecular(intensity) }
    }

    fun setLiquidGlassRefraction(strength: Float) {
        viewModelScope.launch { preferencesRepository.setLiquidGlassRefraction(strength) }
    }
}
