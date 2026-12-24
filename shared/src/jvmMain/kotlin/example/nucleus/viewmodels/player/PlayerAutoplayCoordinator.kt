package example.nucleus.viewmodels

import example.nucleus.data.repository.UserPreferencesRepository
import example.nucleus.innertube.YouTube
import example.nucleus.innertube.models.SongItem
import example.nucleus.innertube.models.WatchEndpoint
import example.nucleus.models.MediaMetadata
import example.nucleus.models.toMediaMetadata
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.logging.Logger

/**
 * AutoPlay reactivo: activa/retira sugerencias de la cola actual, pagina la
 * continuación y carga la radio de una canción individual.
 */
internal class PlayerAutoplayCoordinator(
    private val scope: CoroutineScope,
    private val uiState: MutableStateFlow<PlayerUiState>,
    private val userPreferences: UserPreferencesRepository,
    private val log: Logger,
    private val isGuest: () -> Boolean,
) {
    private var fetchMoreJob: Job? = null
    private var playlistPageJob: Job? = null
    private var relatedQueueJob: Job? = null
    private var autoplayRefreshJob: Job? = null
    @Volatile private var autoplayActive = true
    @Volatile private var autoplayGeneration = 0L
    private var appliedAutoplay: Boolean? = null

    val isActive: Boolean get() = autoplayActive

    suspend fun isEnabledForPlayback(): Boolean =
        autoplayActive && userPreferences.autoplayEnabled.first()

    fun observeAfterRestored(queueRestored: StateFlow<Boolean>) {
        scope.launch {
            queueRestored.filter { it }.first()
            userPreferences.autoplayEnabled.distinctUntilChanged().collect(::applyAutoplay)
        }
    }

    fun setAutoplayEnabled(enabled: Boolean) {
        scope.launch { userPreferences.setAutoplayEnabled(enabled) }
    }

    private fun applyAutoplay(enabled: Boolean) {
        if (appliedAutoplay == enabled) return
        appliedAutoplay = enabled
        autoplayActive = enabled
        autoplayGeneration++
        if (!enabled) {
            autoplayRefreshJob?.cancel()
            relatedQueueJob?.cancel()
            fetchMoreJob?.cancel()
            uiState.update(PlayerAutoplayQueue::withoutSuggestions)
        } else {
            refreshAutoplaySuggestions()
        }
    }

    /** Habilitar AutoPlay carga sugerencias para la cola actual sin reiniciar la pista. */
    private fun refreshAutoplaySuggestions() {
        if (isGuest()) return
        val seed = uiState.value
        if (seed.queueSession.suggestionStart != null) return
        val playing = seed.currentSong ?: return
        val session = seed.queueSession
        if (session.order.isEmpty()) return
        val generation = autoplayGeneration
        val endpoint = session.endpoint ?: WatchEndpoint(videoId = playing.id)
        val originalIds = session.order.mapNotNull { session.items.getOrNull(it)?.id }.toSet()
        autoplayRefreshJob?.cancel()
        autoplayRefreshJob = scope.launch(Dispatchers.IO) {
            try {
                val result = YouTube.next(endpoint).getOrNull() ?: return@launch
                if (!autoplayActive || generation != autoplayGeneration) return@launch
                val songsOnly = userPreferences.hideVideoSongs.first()
                val suggestions = result.suggestions
                    .ifEmpty { result.items }
                    .map { it.toMediaMetadata() }
                    .filter { it.id !in originalIds }
                    .let { if (songsOnly) it.filterNot(MediaMetadata::isVideoSong) else it }
                    .distinctBy { it.id }
                if (suggestions.isEmpty()) return@launch
                uiState.update { state ->
                    if (!autoplayActive || generation != autoplayGeneration ||
                        state.currentSong?.id != playing.id ||
                        state.queueSession.source != session.source ||
                        state.queueSession.suggestionStart != null
                    ) return@update state
                    val current = state.queueSession
                    val known = current.order.mapNotNull { current.items.getOrNull(it)?.id }.toSet()
                    val additions = suggestions.filter { it.id !in known }
                    if (additions.isEmpty()) return@update state
                    val updated = current.copy(
                        items = current.items + additions,
                        order = current.order + additions.indices.map { current.items.size + it },
                        suggestionStart = current.order.size,
                        continuation = result.continuation,
                        endpoint = result.endpoint,
                    )
                    state.copy(queueSession = updated, queue = updated.queueItems())
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log.warning("Error refreshing autoplay suggestions: ${e.message}")
            }
        }
    }

    suspend fun appendAlbumSuggestionsIfEnabled(
        browseId: String,
        playlistId: String?,
        title: String,
        songs: List<SongItem>,
    ) {
        if (playlistId.isNullOrBlank()) return
        val queueSource = QueueSource.Album(browseId, title)
        val albumEndpoint = WatchEndpoint(playlistId = playlistId)
        // Incluso con AutoPlay apagado guardamos el endpoint, para que activarlo
        // después consulte las sugerencias del álbum y no las de una pista suelta.
        uiState.update { state ->
            if (state.queueSource != queueSource || state.queueSession.endpoint != null) state
            else state.copy(queueSession = state.queueSession.copy(endpoint = albumEndpoint))
        }
        if (!autoplayActive || !userPreferences.autoplayEnabled.first()) return
        val generation = autoplayGeneration
        val result = withContext(Dispatchers.IO) {
            YouTube.next(albumEndpoint).getOrNull()
        } ?: return
        val knownIds = songs.map { it.id }.toSet()
        val suggestions = result.suggestions
            .ifEmpty { result.items.filter { it.id !in knownIds } }
            .filter { it.id !in knownIds }
            .map { it.toMediaMetadata() }
        if (suggestions.isEmpty() || !autoplayActive || generation != autoplayGeneration) return
        uiState.update { state ->
            if (!autoplayActive || generation != autoplayGeneration ||
                state.queueSource != queueSource || state.queueSession.suggestionStart != null
            ) return@update state
            val session = state.queueSession
            val baseIndex = session.items.size
            val startOrder = session.order.size
            val items = session.items + suggestions
            val order = session.order + (baseIndex until items.size).toList()
            val updated = session.copy(
                items = items,
                order = order,
                suggestionStart = startOrder,
                continuation = result.continuation,
                endpoint = result.endpoint,
            )
            state.copy(queueSession = updated, queue = updated.queueItems())
        }
    }

    fun checkAndFetchMoreSongs(state: PlayerUiState, nextIndex: Int) {
        if (isGuest()) return
        val session = state.queueSession

        if (session.playlistQueue != null && session.playlistQueue.hasNextPage() && nextIndex >= session.order.size - 3) {
            // Paginación explícita de playlist: no depende de AutoPlay.
            playlistPageJob?.cancel()
            playlistPageJob = scope.launch(Dispatchers.IO) {
                try {
                    val newSongs = session.playlistQueue.loadNextPage()
                    if (newSongs.isNotEmpty()) {
                        val newMetadata = newSongs.map { it.toMediaMetadata() }
                        uiState.update { currentState ->
                            val currentSession = currentState.queueSession
                            val updatedItems = currentSession.items + newMetadata
                            val newOrder = currentSession.order + newMetadata.indices.map { currentSession.items.size + it }
                            val updatedSession = currentSession.copy(
                                items = updatedItems,
                                order = newOrder,
                                playlistQueue = session.playlistQueue,
                            )
                            currentState.copy(
                                queueSession = updatedSession,
                                queue = updatedSession.queueItems()
                            )
                        }
                    }
                } catch (e: Exception) {
                    log.warning("Error fetching more playlist songs: ${e.message}")
                }
            }
            return
        }

        val suggestionStart = session.suggestionStart?.coerceIn(0, session.order.size)
        val baseEnd = suggestionStart ?: session.order.size
        if (!autoplayActive) return
        if (session.continuation != null && session.endpoint != null &&
            nextIndex >= baseEnd - 3 && fetchMoreJob?.isActive != true
        ) {
            val generation = autoplayGeneration
            // No modificar la cola ni consumir la continuación antes de recibir
            // una página válida: así apagar AutoPlay a mitad de petición todavía
            // retira las sugerencias y un fallo permite reintentar.
            val currentContinuation = session.continuation
            val mergeSuggestions = suggestionStart != null
            fetchMoreJob = scope.launch(Dispatchers.IO) {
                try {
                    if (!autoplayActive || generation != autoplayGeneration ||
                        !userPreferences.autoplayEnabled.first()
                    ) return@launch
                    val result = YouTube.next(session.endpoint, currentContinuation).getOrNull()
                    if (!autoplayActive || generation != autoplayGeneration) return@launch
                    if (result != null && result.items.isNotEmpty()) {
                        // "Solo canciones": los MV no entran a la cola por continuación.
                        val songsOnly = userPreferences.hideVideoSongs.first()
                        val newSongs = result.items
                            .map { it.toMediaMetadata() }
                            .let { if (songsOnly) it.filterNot(MediaMetadata::isVideoSong) else it }
                        if (newSongs.isEmpty()) return@launch

                        uiState.update { currentState ->
                            if (!autoplayActive || generation != autoplayGeneration) return@update currentState
                            val currentSession = currentState.queueSession
                            if (currentSession.source != session.source ||
                                currentSession.endpoint != session.endpoint
                            ) return@update currentState
                            val newBoundary = currentSession.order.size
                            val updatedItems = currentSession.items + newSongs
                            val newOrder = currentSession.order + newSongs.indices.map { currentSession.items.size + it }

                            val updatedSession = currentSession.copy(
                                items = updatedItems,
                                order = newOrder,
                                suggestionStart = if (mergeSuggestions) newBoundary else currentSession.suggestionStart,
                                continuation = result.continuation,
                                endpoint = result.endpoint,
                            )

                            currentState.copy(
                                queueSession = updatedSession,
                                queue = updatedSession.queueItems()
                            )
                        }
                    } else if (autoplayActive && generation == autoplayGeneration && result?.continuation != null) {
                        uiState.update { state2 ->
                            if (state2.queueSession.source != session.source ||
                                state2.queueSession.endpoint != session.endpoint
                            ) state2
                            else state2.copy(queueSession = state2.queueSession.copy(continuation = result.continuation))
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    log.warning("Error al obtener más canciones: ${e.message}")
                }
            }
        }
    }

    fun fetchRelatedQueue(song: MediaMetadata, sessionSeed: QueueSession) {
        if (isGuest()) return
        val generation = autoplayGeneration
        relatedQueueJob?.cancel()
        relatedQueueJob = scope.launch(Dispatchers.IO) {
            try {
                if (!autoplayActive || !userPreferences.autoplayEnabled.first()) return@launch
                val endpoint = WatchEndpoint(videoId = song.id)
                val result = YouTube.next(endpoint).getOrNull() ?: return@launch
                if (!autoplayActive || generation != autoplayGeneration) return@launch
                val originalSongId = song.id

                uiState.update { state ->
                    if (!autoplayActive || generation != autoplayGeneration ||
                        state.currentSong?.id != originalSongId || sessionSeed.source !is QueueSource.Single ||
                        state.queueSession.suggestionStart != null
                    ) return@update state

                    val suggestedCurrent = result.items.find { it.id == originalSongId }?.toMediaMetadata()
                    val songsOnly = userPreferences.hideVideoSongs.first()
                    val related = result.items
                        .filter { it.id != originalSongId }
                        .map { it.toMediaMetadata() }
                        .let { if (songsOnly) it.filterNot(MediaMetadata::isVideoSong) else it }
                    val current = state.currentSong ?: return@update state
                    val suggestionItems = result.suggestions
                        .ifEmpty { result.items.filter { it.id != originalSongId } }
                        .filter { it.id != originalSongId }
                        .map { it.toMediaMetadata() }
                        .let { if (songsOnly) it.filterNot(MediaMetadata::isVideoSong) else it }
                    val enrichedCurrent = if (suggestedCurrent != null) {
                        var updated = current
                        if (updated.musicVideoType == null && suggestedCurrent.musicVideoType != null) {
                            updated = updated.copy(musicVideoType = suggestedCurrent.musicVideoType)
                        }
                        if (!updated.isLive && suggestedCurrent.isLive) {
                            updated = updated.copy(isLive = true)
                        }
                        if (updated.duration <= 0 && suggestedCurrent.duration > 0) {
                            updated = updated.copy(duration = suggestedCurrent.duration)
                        }
                        updated
                    } else {
                        current
                    }
                    val items = listOf(enrichedCurrent) + suggestionItems
                    val order = items.indices.toList()

                    state.copy(
                        currentSong = items.firstOrNull(),
                        queue = items,
                        currentIndex = 0,
                        queueSource = QueueSource.Single(originalSongId),
                        isShuffled = false,
                        queueSession = QueueSession(
                            source = QueueSource.Single(originalSongId),
                            items = items,
                            order = order,
                            currentIndex = 0,
                            continuation = result.continuation,
                            endpoint = result.endpoint,
                            suggestionStart = if (suggestionItems.isEmpty()) null else 1,
                        )
                    )
                }
            } catch (_: Exception) {
            }
        }
    }

    fun cancel() {
        fetchMoreJob?.cancel()
        playlistPageJob?.cancel()
        relatedQueueJob?.cancel()
        autoplayRefreshJob?.cancel()
    }
}
