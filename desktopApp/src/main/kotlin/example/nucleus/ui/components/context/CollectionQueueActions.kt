package example.nucleus.ui.components.context

import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import example.nucleus.innertube.YouTube
import example.nucleus.innertube.models.AlbumItem
import example.nucleus.innertube.models.ArtistItem
import example.nucleus.innertube.models.PlaylistItem
import example.nucleus.innertube.models.PodcastItem
import example.nucleus.innertube.models.SongItem
import example.nucleus.innertube.models.YTItem
import example.nucleus.innertube.models.WatchEndpoint
import example.nucleus.models.toMediaMetadata
import example.nucleus.data.repository.PlaylistRepository
import example.nucleus.generated.resources.Res
import example.nucleus.generated.resources.snackbar_added_to_queue
import example.nucleus.generated.resources.snackbar_play_next
import example.nucleus.utils.LocalPlayerViewModel
import example.nucleus.utils.LocalSnackbarHostState
import example.nucleus.utils.LocalSnackbarScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

internal data class CollectionQueueCallbacks(
    val onPlayNext: () -> Unit,
    val onAddToQueue: () -> Unit,
)

private suspend fun resolveCollectionQueueSongs(
    item: YTItem,
    playlistRepository: PlaylistRepository,
): List<SongItem> = when (item) {
    is AlbumItem -> YouTube.album(item.browseId).getOrNull()?.songs.orEmpty()
    is PlaylistItem -> if (item.id.startsWith("LOCAL_") || item.id == "LOCAL_DOWNLOADS") {
        playlistRepository.getCachedPlaylistSongs(item.id).orEmpty()
    } else {
        YouTube.playlist(item.id).getOrNull()?.songs.orEmpty()
    }
    is PodcastItem -> YouTube.playlist(item.id).getOrNull()?.songs.orEmpty()
    is ArtistItem -> {
        val page = YouTube.artist(item.id).getOrNull()
        val fromSongsSection = page?.sections
            ?.firstOrNull { section -> section.items.any { it is SongItem } }
            ?.items
            ?.filterIsInstance<SongItem>()
            .orEmpty()
        fromSongsSection.ifEmpty {
            page?.sections
                ?.flatMap { it.items }
                ?.filterIsInstance<SongItem>()
                ?.distinctBy { it.id }
                .orEmpty()
        }
    }
    else -> emptyList()
}

/**
 * Callbacks "Añadir siguiente" / "Añadir a la cola" para una colección.
 * Resuelve las canciones de forma diferida (solo al pulsar) y las encola sin
 * interrumpir la reproducción actual.
 */
@Composable
internal fun rememberCollectionQueueCallbacks(
    target: YTItem?,
    title: String,
): CollectionQueueCallbacks? {
    if (target == null) return null
    val playerViewModel = LocalPlayerViewModel.current
    val snackbar = LocalSnackbarHostState.current
    val scope = LocalSnackbarScope.current
    val playlistRepository: PlaylistRepository = koinInject()
    val addedMessage = stringResource(Res.string.snackbar_added_to_queue, title)
    val nextMessage = stringResource(Res.string.snackbar_play_next, title)
    return CollectionQueueCallbacks(
        onPlayNext = {
            scope.launch {
                val songs = withContext(Dispatchers.IO) {
                    runCatching { resolveCollectionQueueSongs(target, playlistRepository) }.getOrDefault(emptyList())
                }
                if (songs.isNotEmpty()) {
                    playerViewModel.playNext(songs)
                    snackbar.showSnackbar(nextMessage)
                }
            }
        },
        onAddToQueue = {
            scope.launch {
                val songs = withContext(Dispatchers.IO) {
                    runCatching { resolveCollectionQueueSongs(target, playlistRepository) }.getOrDefault(emptyList())
                }
                if (songs.isNotEmpty()) {
                    playerViewModel.addToQueue(songs)
                    snackbar.showSnackbar(addedMessage)
                }
            }
        },
    )
}

/**
 * Acción "Radio" de respaldo para colecciones cuando el caller no la aporta:
 * Playlist usa su radioEndpoint (o lo resuelve al vuelo), Álbum arranca radio
 * desde su primera pista y Artista usa el radioEndpoint de su página.
 */
@Composable
internal fun rememberCollectionRadioCallback(target: YTItem?): (() -> Unit)? {
    if (target == null) return null
    val playerViewModel = LocalPlayerViewModel.current
    val scope = rememberCoroutineScope()
    return {
        scope.launch {
            withContext(Dispatchers.IO) {
                when (target) {
                    is PlaylistItem -> target.radioEndpoint
                        ?: YouTube.playlist(target.id).getOrNull()?.playlist?.radioEndpoint
                    is AlbumItem -> {
                        val first = YouTube.album(target.browseId).getOrNull()?.songs?.firstOrNull()
                        val endpoint = first?.endpoint ?: first?.let { WatchEndpoint(videoId = it.id) }
                        if (first != null && endpoint != null) {
                            withContext(Dispatchers.Main) {
                                playerViewModel.playEndpoint(endpoint, previewSong = first.toMediaMetadata())
                            }
                        }
                        null
                    }
                    is ArtistItem -> YouTube.artist(target.id).getOrNull()?.artist?.radioEndpoint
                        ?: YouTube.artist(target.id).getOrNull()?.artist?.playEndpoint
                    else -> null
                }?.let { endpoint ->
                    withContext(Dispatchers.Main) { playerViewModel.playEndpoint(endpoint) }
                }
            }
        }
    }
}
