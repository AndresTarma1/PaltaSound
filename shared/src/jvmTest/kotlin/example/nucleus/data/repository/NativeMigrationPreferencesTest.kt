package example.nucleus.data.repository

import example.nucleus.data.local.createDataStore
import example.nucleus.platform.AppPaths
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NativeMigrationPreferencesTest {

    @Test
    fun migrationVersionsRoundTripAndClear() = runBlocking {
        val file = Files.createTempFile("paltasound-native-migration", ".preferences_pb").toFile()
        try {
            val store = createDataStore { file.absolutePath }
            val repo = UserPreferencesRepository(store)

            assertNull(repo.nativeMigrationDismissedVersion.first())
            assertNull(repo.nativeMigrationAttemptedVersion.first())

            repo.setNativeMigrationDismissedVersion("0.9.3")
            repo.setNativeMigrationAttemptedVersion("0.9.3")
            assertEquals("0.9.3", repo.nativeMigrationDismissedVersion.first())
            assertEquals("0.9.3", repo.nativeMigrationAttemptedVersion.first())

            repo.setNativeMigrationDismissedVersion(null)
            repo.setNativeMigrationAttemptedVersion("")
            assertNull(repo.nativeMigrationDismissedVersion.first())
            assertNull(repo.nativeMigrationAttemptedVersion.first())
        } finally {
            file.delete()
        }
    }

    @Test
    fun titleBarAppNamePreferenceDefaultsToVisibleAndPersists() = runBlocking {
        val file = Files.createTempFile("paltasound-titlebar-name", ".preferences_pb").toFile()
        try {
            val store = createDataStore { file.absolutePath }
            val repo = UserPreferencesRepository(store)

            assertTrue(repo.showAppNameInTitleBar.first())
            repo.setShowAppNameInTitleBar(false)
            assertEquals(false, repo.showAppNameInTitleBar.first())
            repo.setShowAppNameInTitleBar(true)
            assertTrue(repo.showAppNameInTitleBar.first())
        } finally {
            file.delete()
        }
    }

    @Test
    fun dataPathsKeepTheSameIdentityForJvmAndNative() {
        // La migración JVM -> Native Image no mueve datos: ambos binarios deben seguir
        // resolviendo exactamente la misma carpeta de aplicación.
        assertEquals("PaltaSound", AppPaths.appName)
        assertEquals("PaltaSound", File(AppPaths.roamingRoot).name)
        assertEquals("PaltaSound", File(AppPaths.localRoot).name)
        assertTrue(File(AppPaths.databaseDir).path.replace('\\', '/').endsWith("/PaltaSound/db"))
        assertTrue(File(AppPaths.songsDir).path.replace('\\', '/').endsWith("/PaltaSound/cache/songs"))
    }
}
