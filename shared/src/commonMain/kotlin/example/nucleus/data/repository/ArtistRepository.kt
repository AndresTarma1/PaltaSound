package example.nucleus.data.repository

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.cash.sqldelight.coroutines.mapToOneOrNull
import example.nucleus.db.MusicPlayerDatabase
import example.nucleus.db.SavedArtist
import example.nucleus.innertube.models.ArtistItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class ArtistRepository(private val database: MusicPlayerDatabase) {
    fun getSavedArtists(): Flow<List<SavedArtist>> {
        return database.savedArtistQueries.selectAll()
            .asFlow()
            .mapToList(Dispatchers.IO)
    }

    fun isArtistSaved(id: String): Flow<Boolean> {
        return database.savedArtistQueries.exists(id)
            .asFlow()
            .mapToOneOrNull(Dispatchers.IO)
            .map { it ?: false }
    }

    suspend fun saveArtist(artist: ArtistItem, subscriberCount: String? = null) = withContext(Dispatchers.IO) {
        database.savedArtistQueries.insert(
            id = artist.id,
            title = artist.title,
            thumbnail = artist.thumbnail,
            subscriberCount = subscriberCount,
            savedAt = System.currentTimeMillis()
        )
        // Guardado explícito del usuario: overvive al logout.
        database.accountSyncedQueries.clearArtistSynced(artist.id)
    }

    /** Upsert de un artista traído por el sync de la cuenta (se limpia al cerrar sesión). */
    suspend fun saveAccountArtist(artist: ArtistItem) = withContext(Dispatchers.IO) {
        val existing = database.savedArtistQueries.selectById(artist.id).executeAsOneOrNull()
        val alreadySynced = database.accountSyncedQueries.isArtistSynced(artist.id).executeAsOne()
        database.savedArtistQueries.insert(
            id = artist.id,
            title = artist.title,
            thumbnail = artist.thumbnail,
            subscriberCount = null,
            savedAt = System.currentTimeMillis()
        )
        if (existing == null || alreadySynced) {
            database.accountSyncedQueries.markArtistSynced(artist.id)
        }
    }

    suspend fun removeArtist(id: String) = withContext(Dispatchers.IO) {
        database.savedArtistQueries.delete(id)
    }
}
