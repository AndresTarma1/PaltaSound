package example.nucleus.data.repository

import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import example.nucleus.data.local.createDataStore
import example.nucleus.data.theme.ThemeConfig
import example.nucleus.data.theme.ThemeConfigJson
import example.nucleus.data.theme.ThemeSurfaceConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals

class BackgroundStyleMigrationTest {
    private val appBackgroundKey = stringPreferencesKey("app_background_style")
    private val nowPlayingBackgroundKey = stringPreferencesKey("now_playing_background")
    private val themeConfigKey = stringPreferencesKey("theme_config_v1")

    @Test
    fun legacyBackgroundPreferencesAreMigratedToSolid() = runBlocking {
        val file = Files.createTempFile("paltasound-bg-prefs", ".preferences_pb").toFile()
        try {
            val store = createDataStore { file.absolutePath }
            store.edit {
                it[appBackgroundKey] = BackgroundStyle.GRADIENT.name
                it[nowPlayingBackgroundKey] = BackgroundStyle.BLURRED_COVER.name
            }
            val repo = UserPreferencesRepository(store)

            assertEquals(BackgroundStyle.SOLID_COLOR, repo.appBackgroundStyle.first())
            assertEquals(BackgroundStyle.SOLID_COLOR, repo.nowPlayingBackground.first())

            val stored = store.data.first()
            assertEquals(BackgroundStyle.SOLID_COLOR.name, stored[appBackgroundKey])
            assertEquals(BackgroundStyle.SOLID_COLOR.name, stored[nowPlayingBackgroundKey])
        } finally {
            file.delete()
        }
    }

    @Test
    fun persistedThemeConfigWithRetiredBackgroundsIsMigratedToSolid() = runBlocking {
        val file = Files.createTempFile("paltasound-bg-theme", ".preferences_pb").toFile()
        try {
            val store = createDataStore { file.absolutePath }
            val oldConfig = ThemeConfig(
                surface = ThemeSurfaceConfig(
                    appBackground = BackgroundStyle.GRADIENT,
                    nowPlayingBackground = BackgroundStyle.BLURRED_COVER,
                ),
            )
            store.edit { it[themeConfigKey] = ThemeConfigJson.encode(oldConfig) }
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
            try {
                val repo = ThemeConfigRepository(store, UserPreferencesRepository(store), scope)
                withTimeout(5_000) { repo.isLoaded.first { it } }

                assertEquals(BackgroundStyle.SOLID_COLOR, repo.config.value.surface.appBackground)
                assertEquals(BackgroundStyle.SOLID_COLOR, repo.config.value.surface.nowPlayingBackground)

                val storedRaw = store.data.first()[themeConfigKey]
                val stored = ThemeConfigJson.decode(storedRaw!!).getOrThrow()
                assertEquals(BackgroundStyle.SOLID_COLOR, stored.surface.appBackground)
                assertEquals(BackgroundStyle.SOLID_COLOR, stored.surface.nowPlayingBackground)
            } finally {
                scope.cancel()
            }
        } finally {
            file.delete()
        }
    }
}
