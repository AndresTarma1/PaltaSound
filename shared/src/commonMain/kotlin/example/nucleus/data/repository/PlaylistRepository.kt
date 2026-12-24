package example.nucleus.data.repository

import example.nucleus.data.account.AccountManager
import example.nucleus.db.MusicPlayerDatabase
import example.nucleus.db.Playlist
import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.cash.sqldelight.coroutines.mapToOneOrNull
import example.nucleus.db.SavedPlaylist
import example.nucleus.utils.retryWithBackoff
import example.nucleus.innertube.YouTube
import example.nucleus.innertube.models.Artist
import example.nucleus.innertube.models.PlaylistItem
import example.nucleus.innertube.models.PlaylistPrivacy
import example.nucleus.innertube.models.SongItem
import io.github.aakira.napier.Napier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.withContext

class PlaylistRepository(
    val database: MusicPlayerDatabase,
    private val userPreferences: UserPreferencesRepository,
) {

    companion object {
        /**
         * Estanterías del sistema que YouTube no permite editar manualmente: "LM" (Me gusta, se
         * maneja con likes), "SE" (episodios guardados), mezclas/radios ("RD...") y podcasts
         * ("MPSP..."). Nunca son destino válido para añadir canciones.
         */
        fun isSystemShelf(playlistId: String): Boolean =
            playlistId == "LM" || playlistId == "SE" ||
                playlistId.startsWith("RD") || playlistId.startsWith("MPSP")

        /** Subconjunto que además invalida el `browseId` para operaciones remotas (comportamiento histórico). */
        private fun hasNoBrowseId(playlistId: String): Boolean =
            playlistId.startsWith("LOCAL_") ||
                playlistId == "LM" || playlistId == "SE" || playlistId.startsWith("RD")
    }

    /**
     * ¿Puede el usuario añadir canciones a esta playlist? Locales siempre; estanterías del
     * sistema nunca; playlists de YouTube solo si la fila sincronizada dice que son editables
     * (sin fila conocida se asume editable para no bloquear listas propias aún no sincronizadas).
     */
    suspend fun isEditablePlaylist(playlistId: String): Boolean = withContext(Dispatchers.IO) {
        if (playlistId.startsWith("LOCAL_")) return@withContext true
        if (isSystemShelf(playlistId)) return@withContext false
        return@withContext database.playlistQueries.playlistById(playlistId)
            .executeAsOneOrNull()?.isEditable != 0L
    }

    /**
     * El `browseId` de YouTube para una playlist local, o null si no está vinculada a una playlist
     * real de YT. Dos rutas independientes llegan aquí: la extracción de SavedPlaylists de [SyncUtils]
     * escribe una fila `Playlist` con una columna explícita de `browseId`; el flujo normal de "guardar
     * esta playlist de YouTube" ([savePlaylistWithSongs], mediante el botón de marcador de la pantalla
     * de playlist) solo escribe en `SavedPlaylist` y nunca toca `Playlist` — para esos casos, el propio
     * `id` de la playlist ES el browseId (así es como el resto de la app maneja los ids de playlists no locales).
     *
     * También excluye estanterías generadas automáticamente que YouTube no permite editar: "LM" (Música
     * que te gusta, impulsada por likes, no una lista real de elementos de playlist), "SE" (episodios
     * guardados) y Mezclas/Radios (ids "RD...") — enviar una adición/eliminación a una de estas no es
     * una operación válida.
     */
    suspend fun getBrowseId(playlistId: String): String? = withContext(Dispatchers.IO) {
        database.playlistQueries.playlistById(playlistId).executeAsOneOrNull()?.browseId
            ?: playlistId.takeIf { !hasNoBrowseId(it) }
    }

    /** Marca/desmarca Me gusta a nivel local (bandera `liked`), creando la fila si no existe. */
    suspend fun setSongLiked(song: SongItem, liked: Boolean) = withContext(Dispatchers.IO) {
        if (!database.songQueries.songExists(song.id).executeAsOne()) {
            database.songQueries.insertSongIfNotExists(
                id = song.id,
                title = song.title,
                duration = song.duration?.toLong() ?: -1L,
                thumbnailUrl = song.thumbnail,
                albumId = song.album?.id,
                albumName = song.album?.name,
                explicit = if (song.explicit) 1L else 0L,
                year = null,
                date = null,
                dateModified = null,
                liked = if (liked) 1L else 0L,
                likedDate = if (liked) System.currentTimeMillis() else null,
                totalPlayTime = 0L,
                inLibrary = null,
                dateDownload = null,
                isLocal = 0L,
                libraryAddToken = null,
                libraryRemoveToken = null,
                lyricsOffset = 0L,
                romanizeLyrics = 1L,
                isAgeRestricted = 0L,
                isDownloaded = 0L,
                isUploaded = 0L,
                isVideo = if (song.isVideoSong) 1L else 0L
            )
        }
        database.songQueries.updateSongLike(
            if (liked) 1L else 0L,
            if (liked) System.currentTimeMillis() else null,
            song.id
        )
    }

    suspend fun getSavedAt(playlistId: String): Long? = withContext(Dispatchers.IO) {
        database.savedPlaylistQueries.selectById(playlistId).executeAsOneOrNull()?.savedAt
    }

    /**
     * Renombra localmente (caché + fila vinculada si existe).
     */
    suspend fun renamePlaylist(playlistId: String, newTitle: String) = withContext(Dispatchers.IO) {
        database.transaction {
            database.savedPlaylistQueries.updateTitle(newTitle, playlistId)
            database.playlistQueries.updatePlaylistName(newTitle, playlistId)
        }
    }

    fun observeAutoSync(playlistId: String): Flow<Boolean> =
        database.playlistQueries.playlistById(playlistId)
            .asFlow()
            .mapToOneOrNull(Dispatchers.IO)
            .map { it?.isAutoSync == 1L }

    suspend fun isAutoSyncEnabled(playlistId: String): Boolean = withContext(Dispatchers.IO) {
        database.playlistQueries.playlistById(playlistId).executeAsOneOrNull()?.isAutoSync == 1L
    }

    fun privatePlaylistIds(): Flow<Set<String>> =
        database.accountSyncedQueries.selectPrivateIds()
            .asFlow()
            .mapToList(Dispatchers.IO)
            .map { it.toSet() }

    suspend fun isPlaylistPrivate(playlistId: String): Boolean = withContext(Dispatchers.IO) {
        database.accountSyncedQueries.isPrivatePlaylist(playlistId).executeAsOne()
    }

    suspend fun recordPlaylistPrivacy(playlistId: String, privacy: PlaylistPrivacy?) = withContext(Dispatchers.IO) {
        updatePrivacyMarker(playlistId, privacy)
    }

    private fun updatePrivacyMarker(playlistId: String, privacy: PlaylistPrivacy?) {
        when (privacy) {
            PlaylistPrivacy.PRIVATE -> database.accountSyncedQueries.markPrivatePlaylist(playlistId)
            PlaylistPrivacy.PUBLIC, PlaylistPrivacy.UNLISTED ->
                database.accountSyncedQueries.clearPrivatePlaylist(playlistId)
            PlaylistPrivacy.UNKNOWN, null -> Unit
        }
    }

    /**
     * Vincula una playlist local con su espejo remoto (creado por el mirror de ytm-sync).
     * A partir de aquí la fila cuenta como vinculada: el push va directo al remoto y el
     * job de auto-sync la incluye en el pull.
     */
    suspend fun linkLocalToRemote(localId: String, remoteId: String): Boolean = withContext(Dispatchers.IO) {
        if (!localId.startsWith("LOCAL_")) return@withContext false
        val saved = database.savedPlaylistQueries.selectById(localId).executeAsOneOrNull()
        database.playlistQueries.insertPlaylist(
            id = localId,
            name = saved?.title ?: localId,
            browseId = remoteId,
            createdAt = saved?.savedAt,
            lastUpdateTime = System.currentTimeMillis(),
            isEditable = 1L,
            bookmarkedAt = null,
            remoteSongCount = 0L,
            playEndpointParams = null,
            thumbnailUrl = saved?.thumbnail,
            shuffleEndpointParams = null,
            radioEndpointParams = null,
            isLocal = 1L,
            isAutoSync = 1L
        )
        true
    }

    fun observeMirrorRemoteIds(): Flow<Set<String>> =
        database.playlistQueries.mirrorBrowseIds()
            .asFlow()
            .mapToList(Dispatchers.IO)
            .map { it.filterNotNull().toSet() }

    /**
     * Activa/desactiva la sincronización automática de una playlist vinculada. Si aún no hay
     * fila `Playlist` (p. ej. guardada por marcador sin sincronización completa), la crea con
     * los datos del guardado para que el job de auto-sync la recoja. Devuelve false si la
     * playlist no está vinculada a ninguna real de YouTube.
     */
    suspend fun setAutoSync(playlistId: String, enabled: Boolean): Boolean = withContext(Dispatchers.IO) {
        val existing = database.playlistQueries.playlistById(playlistId).executeAsOneOrNull()
        if (existing != null) {
            database.playlistQueries.updateAutoSync(if (enabled) 1L else 0L, playlistId)
            return@withContext true
        }
        val browseId = getBrowseId(playlistId) ?: return@withContext false
        val saved = database.savedPlaylistQueries.selectById(playlistId).executeAsOneOrNull()
        database.playlistQueries.insertPlaylist(
            id = playlistId,
            name = saved?.title ?: playlistId,
            browseId = browseId,
            createdAt = saved?.savedAt,
            lastUpdateTime = System.currentTimeMillis(),
            isEditable = 1L,
            bookmarkedAt = null,
            remoteSongCount = 0L,
            playEndpointParams = null,
            thumbnailUrl = saved?.thumbnail,
            shuffleEndpointParams = null,
            radioEndpointParams = null,
            isLocal = 0L,
            isAutoSync = if (enabled) 1L else 0L
        )
        true
    }

    suspend fun createPlaylist(playlist: Playlist) {
        database.transaction {
            database.playlistQueries.insertPlaylist(
                id = playlist.id,
                name = playlist.name,
                browseId = playlist.browseId,
                createdAt = playlist.createdAt,
                lastUpdateTime = System.currentTimeMillis(),
                isEditable = 1L,
                bookmarkedAt = null,
                remoteSongCount = 0L,
                playEndpointParams = null,
                thumbnailUrl = null,
                shuffleEndpointParams = null,
                radioEndpointParams = null,
                isLocal = 1L,
                isAutoSync = 0L
            )
        }
    }

    fun getSavedPlaylists(): Flow<List<SavedPlaylist>> {
        return combine(
            database.savedPlaylistQueries.selectAll().asFlow().mapToList(Dispatchers.IO),
            database.playlistQueries.selectAllPlaylists().asFlow().mapToList(Dispatchers.IO),
        ) { saved, playlists ->
            saved.mapNotNull { entry ->
                if (entry.id == "LM" || entry.id == "SE") return@mapNotNull null
                val local = playlists.firstOrNull { it.id == entry.id || it.browseId == entry.id }
                val title = entry.title.takeIf { it.isNotBlank() } ?: local?.name?.takeIf { it.isNotBlank() }
                if (title == null) return@mapNotNull null
                entry.copy(
                    title = title,
                    thumbnail = entry.thumbnail?.takeIf { it.isNotBlank() } ?: local?.thumbnailUrl,
                    songCountText = entry.songCountText.takeUnless {
                        entry.title.isBlank() && it?.trim()?.startsWith("0") == true
                    },
                )
            }
        }
    }

    fun isPlaylistSaved(id: String): Flow<Boolean> {
        return database.savedPlaylistQueries.exists(id)
            .asFlow()
            .mapToOneOrNull(Dispatchers.IO)
            .map { it ?: false }
    }

    suspend fun isPlaylistSavedOnce(id: String): Boolean = withContext(Dispatchers.IO) {
        database.savedPlaylistQueries.exists(id).executeAsOneOrNull() ?: false
    }

    suspend fun savePlaylist(playlist: PlaylistItem) = withContext(Dispatchers.IO) {
        val existing = database.savedPlaylistQueries.selectById(playlist.id).executeAsOneOrNull()
        val title = playlist.title.takeIf { it.isNotBlank() } ?: existing?.title?.takeIf { it.isNotBlank() }
            ?: return@withContext
        database.savedPlaylistQueries.insert(
            id = playlist.id,
            title = title,
            authorName = playlist.author?.name?.takeIf { it.isNotBlank() } ?: existing?.authorName,
            authorId = playlist.author?.id ?: existing?.authorId,
            songCountText = playlist.songCountText.takeIf { playlist.title.isNotBlank() } ?: existing?.songCountText,
            thumbnail = playlist.thumbnail?.takeIf { it.isNotBlank() } ?: existing?.thumbnail,
            savedAt = System.currentTimeMillis()
        )
        updatePrivacyMarker(playlist.id, playlist.privacy)
    }

    suspend fun removePlaylist(id: String) = withContext(Dispatchers.IO) {
        database.transaction {
            database.savedPlaylistQueries.delete(id)
            database.playlistQueries.deletePlaylist(id)
            database.playlistSongMapQueries.deletePlaylistSongMapsByPlaylist(id)
            database.accountSyncedQueries.clearPrivatePlaylist(id)
        }
    }

    /** Limpia filas locales de playlists que ya se borraron de la biblioteca. */
    suspend fun cleanupOrphanLocalPlaylists() = withContext(Dispatchers.IO) {
        database.playlistQueries.deleteOrphanLocalPlaylists()
    }

    /**
     * Quita la playlist de la biblioteca: siempre limpia la copia local (fila, canciones
     * cacheadas y marcadores) y, si es remota o es el espejo remoto de una local, intenta
     * eliminarla de la cuenta o quitarla de la biblioteca de YouTube sin bloquear la UI.
     */
    suspend fun removePlaylistFromLibrary(id: String) = withContext(Dispatchers.IO) {
        val row = database.playlistQueries.playlistById(id).executeAsOneOrNull()
        val isLocal = id.startsWith("LOCAL_") || row?.isLocal == 1L
        val mirrorBrowseId = if (isLocal) {
            row?.browseId?.takeIf { it.isNotBlank() && it != id }
        } else {
            null
        }
        removePlaylist(id)

        if (!AccountManager.isLoggedIn) return@withContext
        if (!isLocal) {
            // Sin fila local (p. ej. una playlist que acaba de aparecer en la biblioteca
            // remota) intentamos borrarla si es propia; la API rechaza el intento si no lo es.
            removeRemotePlaylistBestEffort(id, editable = row == null || row.isEditable == 1L)
        }
        mirrorBrowseId?.let { remoteId ->
            removeRemotePlaylistBestEffort(remoteId, editable = true)
        }
    }

    private suspend fun removeRemotePlaylistBestEffort(playlistId: String, editable: Boolean) {
        if (editable) {
            val deleted = YouTube.deletePlaylist(playlistId)
            if (deleted.isSuccess) return
            Napier.w("No se pudo eliminar la playlist remota $playlistId: " + (deleted.exceptionOrNull()?.message ?: ""))
        }
        YouTube.likePlaylist(playlistId, false)
            .onFailure { Napier.w("No se pudo quitar la playlist remota de la biblioteca $playlistId: " + (it.message ?: "")) }
    }

    /**
     * Elimina de la copia local una playlist que YouTube confirmó que ya no existe.
     * No borra canciones descargadas ni playlists locales (LOCAL_); solo su fila
     * sincronizada, el marcador de guardada y la caché de canciones asociada.
     */
    suspend fun removeUnavailableRemotePlaylist(playlistId: String, browseId: String?) =
        withContext(Dispatchers.IO) {
            val relatedIds = listOfNotNull(playlistId, browseId?.takeIf { it != playlistId })
            database.transaction {
                relatedIds.forEach { id ->
                    database.playlistQueries.deletePlaylist(id)
                    database.savedPlaylistQueries.delete(id)
                    database.playlistSongMapQueries.deletePlaylistSongMapsByPlaylist(id)
                    database.accountSyncedQueries.clearPrivatePlaylist(id)
                }
            }
        }

    suspend fun savePlaylistWithSongs(playlist: PlaylistItem, songs: List<SongItem>) = withContext(Dispatchers.IO) {
        database.transaction {
            val existing = database.savedPlaylistQueries.selectById(playlist.id).executeAsOneOrNull()
            val title = playlist.title.takeIf { it.isNotBlank() } ?: existing?.title?.takeIf { it.isNotBlank() }
                ?: database.playlistQueries.playlistById(playlist.id).executeAsOneOrNull()?.name?.takeIf { it.isNotBlank() }
                ?: return@transaction
            database.savedPlaylistQueries.insert(
                id = playlist.id,
                title = title,
                authorName = playlist.author?.name?.takeIf { it.isNotBlank() } ?: existing?.authorName,
                authorId = playlist.author?.id ?: existing?.authorId,
                songCountText = playlist.songCountText.takeIf { playlist.title.isNotBlank() } ?: existing?.songCountText,
                thumbnail = playlist.thumbnail?.takeIf { it.isNotBlank() } ?: existing?.thumbnail,
                savedAt = System.currentTimeMillis()
            )
            updatePrivacyMarker(playlist.id, playlist.privacy)

            database.playlistSongMapQueries.deletePlaylistSongMapsByPlaylist(playlist.id)

            songs.forEachIndexed { index, song ->
                database.songQueries.insertSongIfNotExists(
                    id = song.id,
                    title = song.title,
                    duration = song.duration?.toLong() ?: -1L,
                    thumbnailUrl = song.thumbnail,
                    albumId = song.album?.id,
                    albumName = song.album?.name,
                    explicit = if (song.explicit) 1L else 0L,
                    year = null,
                    date = null,
                    dateModified = null,
                    liked = 0L,
                    likedDate = null,
                    totalPlayTime = 0L,
                    inLibrary = null,
                    dateDownload = null,
                    isLocal = 0L,
                    libraryAddToken = null,
                    libraryRemoveToken = null,
                    lyricsOffset = 0L,
                    romanizeLyrics = 1L,
                    isAgeRestricted = 0L,
                    isDownloaded = 0L,
                    isUploaded = 0L,
                    isVideo = if (song.isVideoSong) 1L else 0L
                )

                song.artists.forEachIndexed { artistIdx, artist ->
                    val artistId = artist.id ?: return@forEachIndexed
                    database.artistQueries.insertArtistIfNotExists(
                        id = artistId,
                        name = artist.name,
                        thumbnailUrl = null,
                        channelId = null,
                        lastUpdateTime = 0L,
                        bookmarkedAt = null,
                        isLocal = 0L
                    )
                    database.songArtistMapQueries.insertSongArtistMap(
                        songId = song.id,
                        artistId = artistId,
                        position = artistIdx.toLong()
                    )
                }

                database.playlistSongMapQueries.insertPlaylistSongMap(
                    playlistId = playlist.id,
                    songId = song.id,
                    position = index.toLong(),
                    setVideoId = song.setVideoId
                )
            }

            database.savedPlaylistQueries.updateSongCountText("${songs.size} canciones", playlist.id)
        }
    }

    suspend fun addSongToPlaylist(playlistId: String, song: SongItem) = withContext(Dispatchers.IO) {
        // Las estanterías del sistema no admiten añadidos manuales ("LM" va por likes, ver
        // LibraryPlaylistsViewModel). Salir sin escribir evita snapshots locales fantasma que
        // nunca se sincronizarían.
        if (isSystemShelf(playlistId)) return@withContext

        val alreadyExists = database.playlistSongMapQueries.selectByPlaylist(playlistId).executeAsList()
            .any { it.songId == song.id }
        if (alreadyExists) return@withContext

        val currentCount = database.playlistSongMapQueries.countByPlaylist(playlistId).executeAsOne()

        database.songQueries.insertSongIfNotExists(
            id = song.id,
            title = song.title,
            duration = song.duration?.toLong() ?: -1L,
            thumbnailUrl = song.thumbnail,
            albumId = song.album?.id,
            albumName = song.album?.name,
            explicit = if (song.explicit) 1L else 0L,
            year = null,
            date = null,
            dateModified = null,
            liked = 0L,
            likedDate = null,
            totalPlayTime = 0L,
            inLibrary = null,
            dateDownload = null,
            isLocal = 0L,
            libraryAddToken = null,
            libraryRemoveToken = null,
            lyricsOffset = 0L,
            romanizeLyrics = 1L,
            isAgeRestricted = 0L,
            isDownloaded = 0L,
            isUploaded = 0L,
            isVideo = if (song.isVideoSong) 1L else 0L
        )

        song.artists.forEachIndexed { artistIdx, artist ->
            val artistId = artist.id ?: return@forEachIndexed
            database.artistQueries.insertArtistIfNotExists(
                id = artistId,
                name = artist.name,
                thumbnailUrl = null,
                channelId = null,
                lastUpdateTime = 0L,
                bookmarkedAt = null,
                isLocal = 0L
            )
            database.songArtistMapQueries.insertSongArtistMap(
                songId = song.id,
                artistId = artistId,
                position = artistIdx.toLong()
            )
        }

        database.playlistSongMapQueries.insertPlaylistSongMap(
            playlistId = playlistId,
            songId = song.id,
            position = currentCount,
            setVideoId = null
        )

        database.savedPlaylistQueries.selectById(playlistId).executeAsOneOrNull()?.let {
            database.savedPlaylistQueries.updateSongCountTextAndThumbnail(
                songCountText = "${currentCount + 1} canciones",
                thumbnail = song.thumbnail,
                id = playlistId
            )
        }

        // Enviar a la playlist de YouTube vinculada — controlado por "Sincronizar con YouTube Music"
        // (experimental, activado por el usuario) ya que esto escribe en la cuenta real del usuario.
        // Mejor esfuerzo: el estado local ya se guardó arriba, así que un error de red aquí no
        // pierde la acción del usuario, simplemente deja la playlist sin sincronizar.
        val browseId = getBrowseId(playlistId)
        if (browseId != null && userPreferences.ytmSyncEnabled.first()) {
            retryWithBackoff { YouTube.addToPlaylist(browseId, song.id) }
                .onSuccess { setVideoId ->
                    if (setVideoId != null) updateSetVideoId(playlistId, song.id, setVideoId)
                }
                .onFailure { Napier.w("Failed to push added song ${song.id} to playlist $browseId: ${it.message}") }
        }
    }

    /** Persiste el `setVideoId` de YTM para una canción ya existente en una playlist local (usado para sincronización remota). */
    suspend fun updateSetVideoId(playlistId: String, songId: String, setVideoId: String) = withContext(Dispatchers.IO) {
        database.playlistSongMapQueries.updateSetVideoId(setVideoId, playlistId, songId)
    }

        /** Reescribe las posiciones de una playlist local en el orden dado (reorden manual). */
    suspend fun reorderPlaylistSongs(playlistId: String, orderedSongIds: List<String>) = withContext(Dispatchers.IO) {
        if (!playlistId.startsWith("LOCAL_")) return@withContext
        val rows = database.playlistSongMapQueries.selectByPlaylist(playlistId).executeAsList()
        if (rows.isEmpty()) return@withContext
        // Por ocurrencias: con associateBy, una canción repetida colapsaba
        // sus filas en una y las no tocadas cambiaban de posición.
        val pool = rows.toMutableList()
        val orderedRows = orderedSongIds.mapNotNull { songId ->
            val idx = pool.indexOfFirst { it.songId == songId }
            if (idx >= 0) pool.removeAt(idx) else null
        } + pool
        database.transaction {
            orderedRows.forEachIndexed { index, row ->
                database.playlistSongMapQueries.updatePlaylistSongPosition(index.toLong(), row.id)
            }
        }
    }

/** El `setVideoId` de YTM almacenado para una canción en una playlist local, o null. */
    suspend fun getSetVideoId(playlistId: String, songId: String): String? = withContext(Dispatchers.IO) {
        database.playlistSongMapQueries.selectByPlaylist(playlistId).executeAsList()
            .firstOrNull { it.songId == songId }?.setVideoId
    }

    suspend fun removeSongFromPlaylist(playlistId: String, songId: String) = withContext(Dispatchers.IO) {
        val rows = database.playlistSongMapQueries.selectByPlaylist(playlistId).executeAsList()
        val row = rows.firstOrNull { it.songId == songId } ?: return@withContext
        database.playlistSongMapQueries.deletePlaylistSongMap(row.id)

        // Enviar la eliminación a la playlist de YouTube vinculada (misma condición/justificación que al agregar).
        // Sin un setVideoId almacenado (por ejemplo, la canción se agregó antes de que existiera esta
        // función de sincronización) no hay forma de identificar el elemento ante la API de YouTube,
        // así que simplemente omitimos la llamada remota.
        val browseId = getBrowseId(playlistId)
        val setVideoId = row.setVideoId
        if (browseId != null && setVideoId != null && userPreferences.ytmSyncEnabled.first()) {
            retryWithBackoff { YouTube.removeFromPlaylist(browseId, songId, setVideoId) }
                .onFailure { Napier.w("Failed to push removed song $songId from playlist $browseId: ${it.message}") }
        }

        val remaining = database.playlistSongMapQueries.countByPlaylist(playlistId).executeAsOne()
        database.savedPlaylistQueries.selectById(playlistId).executeAsOneOrNull()?.let {
            val fallbackThumbnail = database.playlistSongMapQueries.songsByPlaylist(playlistId)
                .executeAsList()
                .lastOrNull()
                ?.thumbnailUrl
            database.savedPlaylistQueries.updateSongCountTextAndThumbnail(
                songCountText = "$remaining canciones",
                thumbnail = fallbackThumbnail,
                id = playlistId
            )
        }
    }

    suspend fun getCachedPlaylistSongs(playlistId: String): List<SongItem>? = withContext(Dispatchers.IO) {
        val isSaved = database.savedPlaylistQueries.exists(playlistId).executeAsOne()
        if (!isSaved) return@withContext null

        val count = database.playlistSongMapQueries.countByPlaylist(playlistId).executeAsOne()
        if (count == 0L) return@withContext null

        val songs = database.playlistSongMapQueries.songsByPlaylist(playlistId).executeAsList()

        val artistRows = database.songArtistMapQueries.artistsForPlaylistSongs(playlistId).executeAsList()
        val artistsBySong: Map<String, List<Artist>> = artistRows
            .groupBy { it.songId }
            .mapValues { (_, rows) -> rows.map { row -> Artist(name = row.name, id = row.id) } }

        return@withContext songs.map { song ->
            dbSongToSongItem(song, artistsBySong[song.id] ?: emptyList())
        }
    }

    fun getCachedPlaylistItem(playlistId: String): PlaylistItem? {
        val saved = database.savedPlaylistQueries.selectById(playlistId).executeAsOneOrNull()
            ?: return null
        return savedPlaylistToPlaylistItem(saved)
    }
}
