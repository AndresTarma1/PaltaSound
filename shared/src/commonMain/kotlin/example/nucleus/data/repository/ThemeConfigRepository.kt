package example.nucleus.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import example.nucleus.data.theme.ThemeConfig
import example.nucleus.data.theme.ThemeConfigJson
import example.nucleus.data.theme.ThemeProfile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Persiste la configuracion de tema como JSON versionado en DataStore.
 *
 * Clave principal: [Keys.CONFIG]. Cada [update] guarda antes el JSON vigente en
 * [Keys.PREVIOUS_CONFIG], para poder recuperar el ultimo estado bueno si el
 * siguiente guardado queda corrupto.
 */
class ThemeConfigRepository(
    private val dataStore: DataStore<Preferences>,
    private val legacy: UserPreferencesRepository? = null,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
) {

    private object Keys {
        val CONFIG = stringPreferencesKey("theme_config_v1")
        val PREVIOUS_CONFIG = stringPreferencesKey("theme_config_previous_v1")
        val PROFILES = stringPreferencesKey("theme_profiles_v1")
        val CORRUPT_CONFIG = stringPreferencesKey("theme_config_corrupt_v1")
    }

    private val mutex = Mutex()

    private val _config = MutableStateFlow(ThemeConfig.Defaults)
    val config: StateFlow<ThemeConfig> = _config.asStateFlow()

    private val _isLoaded = MutableStateFlow(false)
    /** True once the persisted config (or its safe fallback) has been applied. */
    val isLoaded: StateFlow<Boolean> = _isLoaded.asStateFlow()

    @Volatile
    private var syncingToLegacy = false

    private val _loadError = MutableStateFlow<String?>(null)
    val loadError: StateFlow<String?> = _loadError.asStateFlow()

    private val _userProfiles = MutableStateFlow<List<ThemeProfile>>(emptyList())

    private val _profiles = MutableStateFlow(builtinProfiles())
    val profiles: StateFlow<List<ThemeProfile>> = _profiles.asStateFlow()

    init {
        scope.launch { load(); startSync() }
    }

    suspend fun update(transform: (ThemeConfig) -> ThemeConfig) {
        mutex.withLock {
            val current = _config.value
            val next = transform(current).sanitized().copy(revision = current.revision + 1)
            val currentJson = ThemeConfigJson.encode(current)
            val nextJson = ThemeConfigJson.encode(next)
            dataStore.edit { prefs ->
                prefs[Keys.PREVIOUS_CONFIG] = currentJson
                prefs[Keys.CONFIG] = nextJson
            }
            _config.value = next
        }
    }

    suspend fun saveProfile(profile: ThemeProfile) {
        mutex.withLock {
            val stored = profile.copy(
                config = profile.config.sanitized(),
                builtin = false,
            )
            val updated = _userProfiles.value.filterNot { it.id == stored.id } + stored
            persistUserProfiles(updated)
        }
    }

    suspend fun deleteProfile(id: String) {
        mutex.withLock {
            val updated = _userProfiles.value.filterNot { it.id == id }
            persistUserProfiles(updated)
        }
    }

    suspend fun applyProfile(id: String) {
        val profile = _profiles.value.firstOrNull { it.id == id } ?: return
        update { profile.config }
    }

    private suspend fun load() {
        mutex.withLock {
            try {
                val prefs = dataStore.data.first()

                val rawProfiles = prefs[Keys.PROFILES]
                if (rawProfiles != null) {
                    ThemeConfigJson.decodeProfiles(rawProfiles).fold(
                        onSuccess = { decoded ->
                            val userProfiles = decoded.map { profile ->
                                profile.copy(
                                    config = profile.config.sanitized(),
                                    builtin = false,
                                )
                            }
                            if (userProfiles != decoded) {
                                dataStore.edit { editPrefs ->
                                    editPrefs[Keys.PROFILES] = ThemeConfigJson.encodeProfiles(userProfiles)
                                }
                            }
                            _userProfiles.value = userProfiles
                            _profiles.value = withBuiltins(userProfiles)
                        },
                        onFailure = { error ->
                            _loadError.value = error.message ?: "Failed to load theme profiles"
                        },
                    )
                }

                val raw = prefs[Keys.CONFIG]
                if (raw == null) {
                    val initial = if (legacy != null) {
                        snapshotLegacy(legacy)
                    } else {
                        ThemeConfig.Defaults
                    }
                    val sanitized = initial.sanitized()
                    dataStore.edit { editPrefs ->
                        editPrefs[Keys.CONFIG] = ThemeConfigJson.encode(sanitized)
                    }
                    _config.value = sanitized
                } else {
                    ThemeConfigJson.decode(raw).fold(
                        onSuccess = { decoded ->
                            val sanitized = decoded.sanitized()
                            _config.value = sanitized
                            if (sanitized != decoded) {
                                dataStore.edit { editPrefs ->
                                    editPrefs[Keys.PREVIOUS_CONFIG] = raw
                                    editPrefs[Keys.CONFIG] = ThemeConfigJson.encode(sanitized)
                                }
                            }
                        },
                        onFailure = { error ->
                            _loadError.value = error.message ?: "Corrupt theme config"
                            _config.value = ThemeConfig.Defaults
                            runCatching {
                                dataStore.edit { editPrefs ->
                                    editPrefs[Keys.CORRUPT_CONFIG] = raw.take(20000)
                                    editPrefs[Keys.CONFIG] =
                                        ThemeConfigJson.encode(ThemeConfig.Defaults)
                                }
                            }
                        },
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _loadError.value = e.message ?: "Failed to load theme config"
                _config.value = ThemeConfig.Defaults
            }
            _isLoaded.value = true
        }
    }

    /**
     * Puente bidireccional config <-> preferencias legacy.
     *
     * La config es la fuente de verdad para AppTheme/LocalThemeConfig; los
     * flujos legacy siguen alimentando a las pantallas que aun los leen
     * directamente (Ajustes, Navigation, miniplayer...). Al cambiar uno se
     * refleja en el otro con supresion de ecos (bandera + comparacion previa)
     * para no entrar en bucle ni pisar campos que solo viven en la config
     * (textScale, tamanos/posicion del rail, posicion del miniplayer, fades).
     */
    private fun startSync() {
        val legacy = this.legacy ?: return
        scope.launch {
            _config.collect { cfg -> writeLegacy(cfg) }
        }
        scope.launch {
            legacyConfigFlow(legacy).collect { snapshot ->
                if (syncingToLegacy) return@collect
                try {
                val current = _config.value
                val merged = snapshot.copy(
                    // Campos que solo viven en la config (sin flujo legacy): si no
                    // se preservan aquí, CUALQUIER cambio de un ajuste legacy
                    // (mini player, seek bar, animaciones…) borraba los overrides
                    // de color y desactivaba el tema archivo activo.
                    color = snapshot.color.copy(colorOverrides = current.color.colorOverrides),
                    extensions = current.extensions,
                    typography = snapshot.typography.copy(textScale = current.typography.textScale),
                    layout = snapshot.layout.copy(
                        navigationRailWidthDp = current.layout.navigationRailWidthDp,
                        navigationRailWideCollapsedWidthDp = current.layout.navigationRailWideCollapsedWidthDp,
                        navigationRailWideExpandedWidthDp = current.layout.navigationRailWideExpandedWidthDp,
                        navigationRailCompactCollapsedWidthDp = current.layout.navigationRailCompactCollapsedWidthDp,
                        navigationRailCompactExpandedWidthDp = current.layout.navigationRailCompactExpandedWidthDp,
                        navigationRailIconSizeDp = current.layout.navigationRailIconSizeDp,
                        navigationRailAlwaysShowLabel = current.layout.navigationRailAlwaysShowLabel,
                        navigationRailShowIndicator = current.layout.navigationRailShowIndicator,
                        navigationRailExpandedByDefault = current.layout.navigationRailExpandedByDefault,
                        navigationRailPosition = current.layout.navigationRailPosition,
                        navigationRailHeightDp = current.layout.navigationRailHeightDp,
                    ),
                    components = snapshot.components.copy(
                        miniPlayerPosition = current.components.miniPlayerPosition,
                    ),
                    motion = snapshot.motion.copy(
                        fadeMs = current.motion.fadeMs,
                        colorMs = current.motion.colorMs,
                        layoutMs = current.motion.layoutMs,
                    ),
                ).sanitized()
                if (merged.copy(revision = current.revision, updatedAtEpochMs = current.updatedAtEpochMs) != current) {
                    update { merged }
                }
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                }
            }
        }
    }

    private suspend fun writeLegacy(cfg: ThemeConfig) {
        val legacy = this.legacy ?: return
        syncingToLegacy = true
        try {
            if (legacy.themeMode.first() != cfg.color.mode) legacy.setThemeMode(cfg.color.mode)
            if (legacy.themePalette.first() != cfg.color.palette) legacy.setThemePalette(cfg.color.palette)
            if (legacy.themePaletteStyle.first() != cfg.color.paletteStyle) legacy.setThemePaletteStyle(cfg.color.paletteStyle)
            val seedInt = cfg.color.customSeedArgb?.toInt() ?: 0
            if (legacy.themeCustomSeed.first() != seedInt) legacy.setThemeCustomSeed(seedInt)
            if (legacy.dynamicColorFromArtwork.first() != cfg.color.dynamicFromArtwork) legacy.setDynamicColorFromArtwork(cfg.color.dynamicFromArtwork)
            if (legacy.darkLevel.first() != cfg.color.darkLevel) legacy.setDarkLevel(cfg.color.darkLevel)
            val font = cfg.typography.fontFamilyName ?: ""
            if (legacy.selectedFont.first() != font) legacy.setSelectedFont(font)
            if (legacy.uiScale.first() != cfg.typography.uiScale) legacy.setUiScale(cfg.typography.uiScale)
            if (legacy.layoutMode.first() != cfg.layout.layoutMode) legacy.setLayoutMode(cfg.layout.layoutMode)
            if (legacy.cornerStyle.first() != cfg.layout.cornerStyle) legacy.setCornerStyle(cfg.layout.cornerStyle)
            if (legacy.navigationRailStyle.first() != cfg.layout.navigationRailStyle) legacy.setNavigationRailStyle(cfg.layout.navigationRailStyle)
            if (legacy.titleBarCenter.first() != cfg.layout.titleBarCenter) legacy.setTitleBarCenter(cfg.layout.titleBarCenter)
            if (legacy.libraryViewMode.first() != cfg.layout.libraryViewMode) legacy.setLibraryViewMode(cfg.layout.libraryViewMode)
            if (legacy.appBackgroundStyle.first() != cfg.surface.appBackground) legacy.setAppBackgroundStyle(cfg.surface.appBackground)
            if (legacy.nowPlayingBackground.first() != cfg.surface.nowPlayingBackground) legacy.setNowPlayingBackground(cfg.surface.nowPlayingBackground)
            if (legacy.miniPlayerStyle.first() != cfg.components.miniPlayerStyle) legacy.setMiniPlayerStyle(cfg.components.miniPlayerStyle)
            if (legacy.miniPlayerDesign.first() != cfg.components.miniPlayerDesign) legacy.setMiniPlayerDesign(cfg.components.miniPlayerDesign)
            if (legacy.miniPlayerBackgroundStyle.first() != cfg.components.miniPlayerBackground) legacy.setMiniPlayerBackgroundStyle(cfg.components.miniPlayerBackground)
            if (legacy.seekBarStyle.first() != cfg.components.seekBarStyle) legacy.setSeekBarStyle(cfg.components.seekBarStyle)
            if (legacy.nowPlayingDesign.first() != cfg.components.nowPlayingDesign) legacy.setNowPlayingDesign(cfg.components.nowPlayingDesign)
            if (legacy.nowPlayingAutoHide.first() != cfg.components.nowPlayingAutoHide) legacy.setNowPlayingAutoHide(cfg.components.nowPlayingAutoHide)
            if (legacy.animationsEnabled.first() != cfg.motion.animationsEnabled) legacy.setAnimationsEnabled(cfg.motion.animationsEnabled)
            if (legacy.liquidGlassEnabled.first() != cfg.effects.liquidGlassEnabled) legacy.setLiquidGlassEnabled(cfg.effects.liquidGlassEnabled)
            if (legacy.liquidGlassBlur.first() != cfg.effects.liquidGlassBlurDp) legacy.setLiquidGlassBlur(cfg.effects.liquidGlassBlurDp)
            if (legacy.liquidGlassBaseAlpha.first() != cfg.effects.liquidGlassBaseAlpha) legacy.setLiquidGlassBaseAlpha(cfg.effects.liquidGlassBaseAlpha)
            if (legacy.liquidGlassSpecular.first() != cfg.effects.liquidGlassSpecular) legacy.setLiquidGlassSpecular(cfg.effects.liquidGlassSpecular)
            if (legacy.liquidGlassRefraction.first() != cfg.effects.liquidGlassRefraction) legacy.setLiquidGlassRefraction(cfg.effects.liquidGlassRefraction)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            // Escritura legacy fallida (p. ej. contencion entre instancias):
            // se reintenta en la siguiente emision de la config.
        } finally {
            syncingToLegacy = false
        }
    }

    private fun legacyConfigFlow(legacy: UserPreferencesRepository): Flow<ThemeConfig> {
        val flows: List<Flow<Any?>> = listOf(
            legacy.themeMode, legacy.themePalette, legacy.themePaletteStyle, legacy.themeCustomSeed,
            legacy.dynamicColorFromArtwork, legacy.darkLevel, legacy.selectedFont, legacy.uiScale,
            legacy.layoutMode, legacy.cornerStyle, legacy.navigationRailStyle,
            legacy.titleBarCenter, legacy.libraryViewMode, legacy.appBackgroundStyle, legacy.nowPlayingBackground,
            legacy.miniPlayerStyle, legacy.miniPlayerDesign, legacy.miniPlayerBackgroundStyle, legacy.seekBarStyle,
            legacy.nowPlayingDesign, legacy.nowPlayingAutoHide, legacy.animationsEnabled, legacy.liquidGlassEnabled,
            legacy.liquidGlassBlur, legacy.liquidGlassBaseAlpha, legacy.liquidGlassSpecular, legacy.liquidGlassRefraction,
        )
        return combine(flows) { arr ->
            ThemeConfig(
                color = ThemeConfig.Defaults.color.copy(
                    mode = arr[0] as ThemeMode,
                    palette = arr[1] as ThemePalette,
                    paletteStyle = arr[2] as ThemePaletteStyle,
                    customSeedArgb = (arr[3] as Int).let { if (it == 0) null else it.toLong() and 0xFFFFFFFFL },
                    dynamicFromArtwork = arr[4] as Boolean,
                    darkLevel = arr[5] as DarkLevel,
                ),
                typography = ThemeConfig.Defaults.typography.copy(
                    fontFamilyName = (arr[6] as String).takeIf { it.isNotBlank() },
                    uiScale = arr[7] as Float,
                ),
                layout = ThemeConfig.Defaults.layout.copy(
                    layoutMode = arr[8] as LayoutMode,
                    cornerStyle = arr[9] as CornerStyle,
                    navigationRailStyle = arr[10] as NavigationRailStyle,
                    titleBarCenter = arr[11] as TitleBarCenterContent,
                    libraryViewMode = arr[12] as LibraryViewMode,
                ),
                surface = ThemeConfig.Defaults.surface.copy(
                    appBackground = arr[13] as BackgroundStyle,
                    nowPlayingBackground = arr[14] as BackgroundStyle,
                ),
                components = ThemeConfig.Defaults.components.copy(
                    miniPlayerStyle = arr[15] as MiniPlayerStyle,
                    miniPlayerDesign = arr[16] as MiniPlayerDesign,
                    miniPlayerBackground = arr[17] as MiniPlayerBackgroundStyle,
                    seekBarStyle = arr[18] as SeekBarStyle,
                    nowPlayingDesign = arr[19] as NowPlayingDesign,
                    nowPlayingAutoHide = arr[20] as Boolean,
                ),
                motion = ThemeConfig.Defaults.motion.copy(
                    animationsEnabled = arr[21] as Boolean,
                ),
                effects = ThemeConfig.Defaults.effects.copy(
                    liquidGlassEnabled = arr[22] as Boolean,
                    liquidGlassBlurDp = arr[23] as Float,
                    liquidGlassBaseAlpha = arr[24] as Float,
                    liquidGlassSpecular = arr[25] as Float,
                    liquidGlassRefraction = arr[26] as Float,
                ),
            )
        }.distinctUntilChanged()
    }
    private suspend fun persistUserProfiles(updated: List<ThemeProfile>) {
        dataStore.edit { prefs ->
            prefs[Keys.PROFILES] = ThemeConfigJson.encodeProfiles(updated)
        }
        _userProfiles.value = updated
        _profiles.value = withBuiltins(updated)
    }

    private fun withBuiltins(userProfiles: List<ThemeProfile>): List<ThemeProfile> {
        val userIds = userProfiles.map { it.id }.toSet()
        val builtins = builtinProfiles().filterNot { it.id in userIds }
        return builtins + userProfiles
    }

    private fun builtinProfiles(): List<ThemeProfile> =
        ThemePalette.entries.map { palette ->
            ThemeProfile(
                id = "builtin:" + palette.name,
                name = palette.name,
                config = ThemeConfig.Defaults.copy(
                    color = ThemeConfig.Defaults.color.copy(palette = palette),
                ),
                builtin = true,
            )
        }

    private suspend fun snapshotLegacy(legacy: UserPreferencesRepository): ThemeConfig {
        val customSeed = legacy.themeCustomSeed.first()
        val font = legacy.selectedFont.first()
        return ThemeConfig(
            color = ThemeConfig.Defaults.color.copy(
                mode = legacy.themeMode.first(),
                palette = legacy.themePalette.first(),
                paletteStyle = legacy.themePaletteStyle.first(),
                customSeedArgb = if (customSeed == 0) {
                    null
                } else {
                    customSeed.toLong() and 0xFFFFFFFFL
                },
                dynamicFromArtwork = legacy.dynamicColorFromArtwork.first(),
                darkLevel = legacy.darkLevel.first(),
            ),
            typography = ThemeConfig.Defaults.typography.copy(
                fontFamilyName = font.takeIf { it.isNotBlank() },
                uiScale = legacy.uiScale.first(),
            ),
            layout = ThemeConfig.Defaults.layout.copy(
                layoutMode = legacy.layoutMode.first(),
                cornerStyle = legacy.cornerStyle.first(),
                navigationRailStyle = legacy.navigationRailStyle.first(),
                titleBarCenter = legacy.titleBarCenter.first(),
                libraryViewMode = legacy.libraryViewMode.first(),
            ),
            surface = ThemeConfig.Defaults.surface.copy(
                appBackground = legacy.appBackgroundStyle.first(),
                nowPlayingBackground = legacy.nowPlayingBackground.first(),
            ),
            components = ThemeConfig.Defaults.components.copy(
                miniPlayerStyle = legacy.miniPlayerStyle.first(),
                miniPlayerDesign = legacy.miniPlayerDesign.first(),
                miniPlayerBackground = legacy.miniPlayerBackgroundStyle.first(),
                seekBarStyle = legacy.seekBarStyle.first(),
                nowPlayingDesign = legacy.nowPlayingDesign.first(),
                nowPlayingAutoHide = legacy.nowPlayingAutoHide.first(),
            ),
            motion = ThemeConfig.Defaults.motion.copy(
                animationsEnabled = legacy.animationsEnabled.first(),
            ),
            effects = ThemeConfig.Defaults.effects.copy(
                liquidGlassEnabled = legacy.liquidGlassEnabled.first(),
                liquidGlassBlurDp = legacy.liquidGlassBlur.first(),
                liquidGlassBaseAlpha = legacy.liquidGlassBaseAlpha.first(),
                liquidGlassSpecular = legacy.liquidGlassSpecular.first(),
                liquidGlassRefraction = legacy.liquidGlassRefraction.first(),
            ),
        )
    }
}
