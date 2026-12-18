package example.nucleus

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import example.nucleus.data.local.DatabaseDriverFactory
import example.nucleus.db.DatabaseDao
import example.nucleus.db.MusicPlayerDatabase
import kotlinx.coroutines.runBlocking
import java.io.File
import java.util.Properties
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AccountLibraryCleanupTest {
    private val files = mutableListOf<File>()

    private fun freshDb(): Pair<JdbcSqliteDriver, MusicPlayerDatabase> {
        val f = File.createTempFile("account_cleanup", ".db")
        f.delete()
        files += f
        val driver = JdbcSqliteDriver(
            url = "jdbc:sqlite:${f.absolutePath}",
            properties = Properties().apply { setProperty("journal_mode", "WAL") },
        )
        MusicPlayerDatabase.Schema.create(driver)
        return driver to MusicPlayerDatabase(driver)
    }

    @AfterTest
    fun cleanup() {
        files.forEach {
            it.delete()
            File(it.absolutePath + "-wal").delete()
            File(it.absolutePath + "-shm").delete()
        }
    }

    @Test
    fun `logout keeps saved public playlists and local bookmarks but clears account caches`() = runBlocking {
        val (driver, db) = freshDb()
        val dao = DatabaseDao(db)

        // Playlist pública guardada localmente: debe sobrevivir.
        db.savedPlaylistQueries.insert(
            id = "PL_public",
            title = "Mi playlist pública",
            authorName = "Autor",
            authorId = "UC_1",
            songCountText = "3 canciones",
            thumbnail = "https://example.invalid/p.jpg",
            savedAt = 1L,
        )
        // Copia de canción/podcast de la cuenta: debe limpiarse.
        db.savedSongQueries.insert(
            id = "song_account",
            title = "Canción de cuenta",
            artists = "[]",
            albumName = null,
            albumId = null,
            duration = 100L,
            thumbnail = "https://example.invalid/s.jpg",
            explicit = 0L,
            savedAt = 1L,
            isVideo = 0L,
        )
        db.savedPodcastQueries.insert(
            id = "MPSP_account",
            title = "Podcast de cuenta",
            authorName = "Autor",
            authorId = "UC_1",
            episodeCountText = "1 episodio",
            thumbnail = null,
            savedAt = 1L,
        )
        // Álbum/artista: uno del sync (marcado) y uno guardado local (sin marca).
        listOf("album_sync", "album_local").forEach { id ->
            db.savedAlbumQueries.insert(
                browseId = id,
                playlistId = "PL_$id",
                title = id,
                artists = "[]",
                year = null,
                thumbnail = "https://example.invalid/a.jpg",
                explicit = 0L,
                savedAt = 1L,
            )
        }
        db.accountSyncedQueries.markAlbumSynced("album_sync")
        listOf("artist_sync", "artist_local").forEach { id ->
            db.savedArtistQueries.insert(
                id = id,
                title = id,
                thumbnail = null,
                subscriberCount = null,
                savedAt = 1L,
            )
        }
        db.accountSyncedQueries.markArtistSynced("artist_sync")
        db.accountSyncedQueries.markPrivatePlaylist("PL_public")
        assertTrue(db.accountSyncedQueries.isPrivatePlaylist("PL_public").executeAsOne())
        // Caché de playlist remota (Playlist) vs playlist local.
        db.playlistQueries.insertPlaylist(
            id = "PL_cached", name = "Cache cuenta", browseId = "PL_cached",
            createdAt = null, lastUpdateTime = null, isEditable = 0L, bookmarkedAt = null,
            remoteSongCount = null, playEndpointParams = null, thumbnailUrl = null,
            shuffleEndpointParams = null, radioEndpointParams = null, isLocal = 0L, isAutoSync = 0L,
        )
        db.playlistQueries.insertPlaylist(
            id = "LOCAL_1", name = "Local", browseId = null,
            createdAt = null, lastUpdateTime = null, isEditable = 1L, bookmarkedAt = null,
            remoteSongCount = null, playEndpointParams = null, thumbnailUrl = null,
            shuffleEndpointParams = null, radioEndpointParams = null, isLocal = 1L, isAutoSync = 0L,
        )

        dao.clearAccountLibrary()

        assertNotNull(db.savedPlaylistQueries.selectById("PL_public").executeAsOneOrNull())
        assertNotNull(db.savedAlbumQueries.selectById("album_local").executeAsOneOrNull())
        assertNull(db.savedAlbumQueries.selectById("album_sync").executeAsOneOrNull())
        assertNotNull(db.savedArtistQueries.selectById("artist_local").executeAsOneOrNull())
        assertNull(db.savedArtistQueries.selectById("artist_sync").executeAsOneOrNull())
        assertEquals(0L, db.savedSongQueries.selectAll().executeAsList().size.toLong())
        assertEquals(0L, db.savedPodcastQueries.selectAll().executeAsList().size.toLong())
        assertNull(db.playlistQueries.playlistById("PL_cached").executeAsOneOrNull())
        assertNotNull(db.playlistQueries.playlistById("LOCAL_1").executeAsOneOrNull())
        // El marcador de privacidad no se borra al cerrar sesión: la playlist
        // sigue guardada y se vuelve a mostrar al iniciar sesión de nuevo.
        assertTrue(db.accountSyncedQueries.isPrivatePlaylist("PL_public").executeAsOne())
        driver.close()
    }

    @Test
    fun `existing db gets account sync marker tables`() {
        val (driver, _) = freshDb()
        driver.execute(null, "DROP TABLE AccountSyncedAlbum", 0)
        driver.execute(null, "DROP TABLE AccountSyncedArtist", 0)
        driver.execute(null, "DROP TABLE PrivatePlaylist", 0)
        DatabaseDriverFactory.applyAdditiveSchema(driver)
        DatabaseDriverFactory.applyAdditiveSchema(driver)
        driver.close()
    }

    @Test
    fun `legacy zero-song saved playlists are marked private only once`() {
        val (driver, db) = freshDb()
        driver.execute(null, "DROP TABLE PrivatePlaylist", 0)
        db.savedPlaylistQueries.insert(
            id = "PL_empty_private",
            title = "Sad Songs",
            authorName = "brend soor",
            authorId = null,
            songCountText = "0 canciones",
            thumbnail = null,
            savedAt = 1L,
        )
        db.savedPlaylistQueries.insert(
            id = "LOCAL_1",
            title = "Local",
            authorName = null,
            authorId = null,
            songCountText = "0 canciones",
            thumbnail = null,
            savedAt = 1L,
        )

        DatabaseDriverFactory.applyAdditiveSchema(driver)
        assertTrue(db.accountSyncedQueries.isPrivatePlaylist("PL_empty_private").executeAsOne())
        assertFalse(db.accountSyncedQueries.isPrivatePlaylist("LOCAL_1").executeAsOne())

        // Si luego se vuelve pública/conocida, un arranque posterior no debe re-marcarla.
        db.accountSyncedQueries.clearPrivatePlaylist("PL_empty_private")
        DatabaseDriverFactory.applyAdditiveSchema(driver)
        assertFalse(db.accountSyncedQueries.isPrivatePlaylist("PL_empty_private").executeAsOne())
        driver.close()
    }
}
