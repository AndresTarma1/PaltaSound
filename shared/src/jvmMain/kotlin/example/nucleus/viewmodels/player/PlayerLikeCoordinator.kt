package example.nucleus.viewmodels

import example.nucleus.data.account.AccountManager
import example.nucleus.db.DatabaseDao
import example.nucleus.db.entities.ArtistEntity
import example.nucleus.innertube.YouTube
import example.nucleus.innertube.models.SongItem
import example.nucleus.models.MediaMetadata
import example.nucleus.models.toMediaMetadata
import example.nucleus.utils.PendingAction
import example.nucleus.utils.PendingSyncQueue
import example.nucleus.utils.retryWithBackoff
import io.github.aakira.napier.Napier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Me gusta local + sincronización diferida con YouTube. */
internal class PlayerLikeCoordinator(
    private val uiState: MutableStateFlow<PlayerUiState>,
    private val scope: CoroutineScope,
    private val databaseDao: DatabaseDao,
    private val pendingSyncQueue: PendingSyncQueue,
) {
    fun toggleLike() {
        val song = uiState.value.currentSong ?: return
        doToggleLike(song)
    }

    fun toggleLikeForSong(song: SongItem) {
        scope.launch(Dispatchers.IO) {
            val entity = databaseDao.songById(song.id).firstOrNull()
            val newLiked: Boolean
            if (entity != null) {
                newLiked = !entity.liked
                databaseDao.insertSong(entity.localToggleLike())
            } else {
                newLiked = true
                databaseDao.insertSong(song.toMediaMetadata().toSongEntity().localToggleLike())
                song.artists.forEachIndexed { i, artist ->
                    artist.id?.let { id ->
                        val artistEntity = ArtistEntity(
                            id = id,
                            name = artist.name,
                            lastUpdateTime = java.time.LocalDateTime.now()
                        )
                        databaseDao.insertArtist(artistEntity)
                        databaseDao.insertSongArtistMap(song.id, id, i)
                    }
                }
                song.album?.let { album ->
                    databaseDao.insertSongAlbumMap(song.id, album.id, 0)
                }
            }
            if (AccountManager.isLoggedIn) {
                retryWithBackoff { YouTube.likeVideo(song.id, newLiked) }
                    .onFailure {
                        Napier.w("Failed to push like state for ${song.id}: ${it.message}")
                        pendingSyncQueue.enqueue(PendingAction.LikeSong(song.id, newLiked))
                    }
            }
        }
    }

    private fun doToggleLike(song: MediaMetadata) {
        val newLiked = !song.liked
        val newLikedDate = if (newLiked) java.time.LocalDateTime.now() else null

        uiState.update { state ->
            state.currentSong?.let { current ->
                state.copy(currentSong = current.copy(liked = newLiked, likedDate = newLikedDate))
            } ?: state
        }

        scope.launch(Dispatchers.IO) {
            val entity = databaseDao.songById(song.id).firstOrNull()
            if (entity != null) {
                databaseDao.insertSong(entity.localToggleLike())
            } else {
                databaseDao.insertSong(song.toSongEntity().localToggleLike())
                song.artists.forEachIndexed { i, artist ->
                    artist.id?.let { id ->
                        val artistEntity = ArtistEntity(
                            id = id,
                            name = artist.name,
                            lastUpdateTime = java.time.LocalDateTime.now()
                        )
                        databaseDao.insertArtist(artistEntity)
                        databaseDao.insertSongArtistMap(song.id, id, i)
                    }
                }
                song.album?.let { album ->
                    databaseDao.insertSongAlbumMap(song.id, album.id, 0)
                }
            }

            if (AccountManager.isLoggedIn) {
                retryWithBackoff { YouTube.likeVideo(song.id, newLiked) }
                    .onFailure {
                        Napier.w("Failed to push like state for ${song.id}: ${it.message}")
                        pendingSyncQueue.enqueue(PendingAction.LikeSong(song.id, newLiked))
                    }
            }
        }
    }
}
