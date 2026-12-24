package example.nucleus.data.repository

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.cash.sqldelight.coroutines.mapToOneOrNull
import example.nucleus.db.MusicPlayerDatabase
import example.nucleus.db.SavedSong
import example.nucleus.innertube.models.Artist
import example.nucleus.innertube.models.SongItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class SongRepository(private val database: MusicPlayerDatabase) {
    fun getSavedSongs(): Flow<List<SavedSong>> {
        return database.savedSongQueries.selectAll()
            .asFlow()
            .mapToList(Dispatchers.IO)
    }

    fun isSongSaved(id: String): Flow<Boolean> {
        return database.savedSongQueries.exists(id)
            .asFlow()
            .mapToOneOrNull(Dispatchers.IO)
            .map { it ?: false }
    }

    suspend fun saveSong(song: SongItem) = withContext(Dispatchers.IO) {
        database.savedSongQueries.insert(
            id = song.id,
            title = song.title,
            artists = jsonSerializer.encodeToString(song.artists.map { SerializableArtist(it.name, it.id) }),
            albumName = song.album?.name,
            albumId = song.album?.id,
            duration = song.duration?.toLong(),
            thumbnail = song.thumbnail,
            explicit = if (song.explicit) 1L else 0L,
            savedAt = System.currentTimeMillis(),
            isVideo = if (song.isVideoSong) 1L else 0L
        )
    }

    suspend fun removeSong(id: String) = withContext(Dispatchers.IO) {
        database.savedSongQueries.delete(id)
    }

    suspend fun getDownloadedSongs(): List<SongItem> = withContext(Dispatchers.IO) {
        val songs = database.songQueries.downloadedSongs().executeAsList()
        if (songs.isEmpty()) return@withContext emptyList()

        val artistRows = database.songArtistMapQueries.artistsForDownloadedSongs().executeAsList()
        val artistsBySong: Map<String, List<Artist>> = artistRows
            .groupBy { it.songId }
            .mapValues { (_, rows) -> rows.map { row -> Artist(name = row.name, id = row.id) } }

        songs.map { song -> dbSongToSongItem(song, artistsBySong[song.id] ?: emptyList()) }
    }
}
