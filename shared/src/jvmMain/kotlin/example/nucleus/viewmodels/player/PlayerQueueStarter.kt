package example.nucleus.viewmodels

import example.nucleus.data.remote.ApiService
import example.nucleus.innertube.YouTube
import example.nucleus.innertube.models.SongItem
import example.nucleus.innertube.models.WatchEndpoint
import example.nucleus.models.MediaMetadata
import example.nucleus.models.toMediaMetadata
import example.nucleus.player.LocalQueue
import example.nucleus.player.PlaybackState
import example.nucleus.player.Queue
import example.nucleus.player.QueueManager
import example.nucleus.player.YouTubePlaylistQueueImpl
import example.nucleus.viewmodels.queues.YouTubePlaylistQueue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.logging.Logger

/** Construye la cola de reproducción para canciones, álbumes, playlists y endpoints. */
internal class PlayerQueueStarter(
    private val scope: CoroutineScope,
    private val uiState: MutableStateFlow<PlayerUiState>,
    private val queueManager: QueueManager,
    private val apiService: ApiService,
    private val autoplay: PlayerAutoplayCoordinator,
    private val log: Logger,
    private val isGuest: () -> Boolean,
    private val onPlay: (MediaMetadata) -> Unit,
) {
    private var currentQueue: Queue? = null

    fun playSingle(song: SongItem) = playSingle(song.toMediaMetadata())

    /**
     * Encola una sola canción e inicia la reproducción inmediatamente.
     *
     * La cola relacionada (para reproducción automática/siguiente) se carga en segundo plano
     * y no bloquea el inicio de la reproducción.
     */
    fun playSingle(song: MediaMetadata) {
        val queue = LocalQueue(QueueSource.Single(song.id), listOf(song), 0)
        currentQueue = queue
        val uiStateSnapshot = queueManager.buildUiState(queue, false)

        uiState.update { current ->
            current.copy(
                currentSong = uiStateSnapshot.currentSong,
                queue = uiStateSnapshot.queue,
                currentIndex = uiStateSnapshot.currentIndex,
                queueSource = uiStateSnapshot.queueSource,
                error = null,
                isShuffled = uiStateSnapshot.isShuffled,
                queueSession = uiStateSnapshot.queueSession,
            )
        }
        // Reproducir inmediatamente; la cola de radio se carga en segundo plano y nunca bloquea.
        onPlay(song)
        if (!isGuest()) autoplay.fetchRelatedQueue(song, uiState.value.queueSession)
    }

    fun playAlbumFromBrowseId(
        browseId: String,
        playlistId: String? = null,
        title: String,
        startIndex: Int = 0,
        shuffle: Boolean = false,
        onEmpty: (() -> Unit)? = null
    ) {
        scope.launch {
            val songs = apiService.getAlbum(browseId).getOrNull()?.songs.orEmpty()
            if (songs.isNotEmpty()) {
                playAlbum(songs, startIndex, browseId, title, shuffle)
                autoplay.appendAlbumSuggestionsIfEnabled(browseId, playlistId, title, songs)
            } else {
                onEmpty?.invoke()
            }
        }
    }

    /** Play de álbum desde la pantalla: mismas sugerencias/autoplay que el menú contextual. */
    fun playAlbumWithSuggestions(
        songs: List<SongItem>,
        browseId: String,
        playlistId: String?,
        title: String,
        shuffle: Boolean = false,
    ) {
        if (songs.isEmpty()) return
        scope.launch {
            playAlbum(songs, startIndex = 0, browseId = browseId, title = title, shuffle = shuffle)
            autoplay.appendAlbumSuggestionsIfEnabled(browseId, playlistId, title, songs)
        }
    }

    fun playPlaylistFromId(
        playlistId: String,
        endpoint: WatchEndpoint? = null,
        title: String,
        startIndex: Int = 0,
        shuffle: Boolean = false,
        onEmpty: (() -> Unit)? = null
    ) {
        scope.launch {
            val page = YouTube.playlist(playlistId).getOrNull()
            if (page == null || page.songs.isEmpty()) {
                onEmpty?.invoke()
                return@launch
            }

            val queue = YouTubePlaylistQueue(
                playlistId = playlistId,
                playlistTitle = title,
                initialSongs = page.songs,
                initialContinuation = page.songsContinuation?.takeIf { it.isNotBlank() },
                startIndex = startIndex,
            )
            playPlaylistWithQueue(queue, shuffle)
        }
    }

    @JvmName("playAlbumFromSongItems")
    fun playAlbum(songs: List<SongItem>, startIndex: Int = 0, browseId: String, title: String, shuffle: Boolean = false) =
        playAlbum(songs.map { it.toMediaMetadata() }, startIndex, browseId, title, shuffle)

    fun playAlbum(songs: List<MediaMetadata>, startIndex: Int = 0, browseId: String, title: String, shuffle: Boolean = false) {
        if (songs.isEmpty()) return
        val queue = LocalQueue(QueueSource.Album(browseId, title), songs, startIndex)
        currentQueue = queue
        // Shufflear ANTES de construir el estado y arrancar onPlay: hacerlo
        // después cambiaba currentSong/letras sin reiniciar el audio real.
        val built = queueManager.buildUiState(queue, shuffle)

        uiState.update { current ->
            current.copy(
                currentSong = built.currentSong,
                queue = built.queue,
                currentIndex = built.currentIndex,
                queueSource = built.queueSource,
                error = null,
                isShuffled = built.isShuffled,
                queueSession = built.queueSession,
            )
        }
        built.currentSong?.let(onPlay)
    }

    @JvmName("playPlaylistFromSongItems")
    fun playPlaylist(songs: List<SongItem>, startIndex: Int = 0, playlistId: String, title: String, shuffle: Boolean = false) =
        playPlaylist(songs.map { it.toMediaMetadata() }, startIndex, playlistId, title, shuffle)

    fun playPlaylist(songs: List<MediaMetadata>, startIndex: Int = 0, playlistId: String, title: String, shuffle: Boolean = false) {
        if (songs.isEmpty()) return
        val queue = LocalQueue(QueueSource.Playlist(playlistId, title), songs, startIndex)
        currentQueue = queue
        val built = queueManager.buildUiState(queue, shuffle)

        uiState.update { current ->
            current.copy(
                currentSong = built.currentSong,
                queue = built.queue,
                currentIndex = built.currentIndex,
                queueSource = built.queueSource,
                error = null,
                isShuffled = built.isShuffled,
                queueSession = built.queueSession,
            )
        }
        built.currentSong?.let(onPlay)
    }

    fun playPlaylistWithQueue(queue: YouTubePlaylistQueue, shuffle: Boolean = false) {
        if (queue.initialSongs.isEmpty()) return

        val implQueue = YouTubePlaylistQueueImpl(
            playlistId = queue.playlistId,
            playlistTitle = queue.playlistTitle,
            initialSongs = queue.initialSongs,
            initialContinuation = queue.initialContinuation,
            startIndex = queue.startIndex,
        )
        currentQueue = implQueue

        val built = queueManager.buildUiState(implQueue, shuffle)

        uiState.update { current ->
            current.copy(
                currentSong = built.currentSong,
                queue = built.queue,
                currentIndex = built.currentIndex,
                queueSource = built.queueSource,
                error = null,
                isShuffled = built.isShuffled,
                queueSession = built.queueSession,
            )
        }
        autoplay.checkAndFetchMoreSongs(uiState.value, uiState.value.currentIndex)
        uiState.value.currentSong?.let(onPlay)
    }

    @JvmName("playCustomFromSongItems")
    fun playCustom(songs: List<SongItem>, startIndex: Int = 0) =
        playCustom(songs.map { it.toMediaMetadata() }, startIndex)

    fun playCustom(songs: List<MediaMetadata>, startIndex: Int = 0) {
        if (songs.isEmpty()) return
        val queue = LocalQueue(QueueSource.Custom, songs, startIndex)
        currentQueue = queue
        val built = queueManager.buildUiState(queue, false)

        uiState.update { current ->
            current.copy(
                currentSong = built.currentSong,
                queue = built.queue,
                currentIndex = built.currentIndex,
                queueSource = built.queueSource,
                error = null,
                isShuffled = built.isShuffled,
                queueSession = built.queueSession,
            )
        }
        built.currentSong?.let(onPlay)
    }

    /**
     * Reproduce un endpoint con vista previa instantánea opcional mientras carga la cola.
     */
    fun playEndpoint(endpoint: WatchEndpoint, shuffle: Boolean = false, previewSong: MediaMetadata? = null) {
        scope.launch {
            uiState.update {
                it.copy(
                    currentSong = previewSong ?: it.currentSong,
                    playbackState = PlaybackState.LOADING,
                    error = null,
                )
            }
            val result = withContext(Dispatchers.IO) {
                YouTube.next(endpoint).getOrNull()
            }

            if (result != null && result.items.isNotEmpty()) {
                val autoplayEnabled = autoplay.isEnabledForPlayback()
                val baseItems = result.baseItems ?: result.items
                val baseSongs = baseItems.map { it.toMediaMetadata() }
                val suggestionSongs = if (autoplayEnabled) result.suggestions.map { it.toMediaMetadata() } else emptyList()
                val songs = baseSongs + suggestionSongs
                val startIdx = (result.currentIndex ?: 0).coerceIn(0, (baseSongs.size - 1).coerceAtLeast(0))
                val source = QueueSource.Playlist(endpoint.playlistId ?: endpoint.videoId ?: "", result.title ?: "Playlist")

                val session = PlayerQueueCoordinator.collectionSession(source, songs, startIdx)
                    .copy(
                        continuation = result.continuation,
                        endpoint = result.endpoint,
                        suggestionStart = if (suggestionSongs.isEmpty()) null else baseSongs.size,
                    )

                uiState.update { current ->
                    val base = current.copy(
                        currentSong = session.currentSong(),
                        queue = session.queueItems(),
                        currentIndex = session.currentIndex,
                        queueSource = source,
                        error = null,
                        isShuffled = false,
                        queueSession = session
                    )
                    if (shuffle) PlayerQueueCoordinator.shuffleFromStart(base) else base
                }
                uiState.value.currentSong?.let(onPlay)
            } else if (previewSong != null) {
                log.warning("next() failed for ${endpoint.videoId}; playing single song")
                playSingle(previewSong)
            } else {
                uiState.update { it.copy(playbackState = PlaybackState.IDLE, error = "No se pudieron cargar las canciones de la lista.") }
            }
        }
    }

    /** Carga más páginas de la cola actual tras un salto. */
    fun afterAdvance(nextIndex: Int) {
        val queue = currentQueue
        if (queue != null) {
            scope.launch(Dispatchers.IO) {
                val newItems = queueManager.checkAndLoadMore(
                    queue,
                    nextIndex,
                    uiState.value.queueSession.items.size,
                )
                if (newItems.isNotEmpty()) {
                    uiState.update { currentState ->
                        val currentSession = currentState.queueSession
                        val updatedItems = currentSession.items + newItems
                        val newOrder = currentSession.order +
                            newItems.indices.map { currentSession.items.size + it }
                        val updatedSession = currentSession.copy(
                            items = updatedItems,
                            order = newOrder,
                        )
                        currentState.copy(
                            queueSession = updatedSession,
                            queue = updatedSession.queueItems(),
                        )
                    }
                }
            }
        }
        if (queue == null) {
            autoplay.checkAndFetchMoreSongs(uiState.value, nextIndex)
        }
    }
}
