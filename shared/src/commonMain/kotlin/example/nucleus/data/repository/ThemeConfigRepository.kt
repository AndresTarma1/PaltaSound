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
import kotlinx.coroutines.flow.MutableStateFlow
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

    private val _loadError = MutableStateFlow<String?>(null)
    val loadError: StateFlow<String?> = _loadError.asStateFlow()

    private val _userProfiles = MutableStateFlow<List<ThemeProfile>>(emptyList())

    private val _profiles = MutableStateFlow(builtinProfiles())
    val profiles: StateFlow<List<ThemeProfile>> = _profiles.asStateFlow()

    init {
        scope.launch { load() }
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
                            _config.value = decoded.sanitized()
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
        }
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
                islandStyle = legacy.islandStyle.first(),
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