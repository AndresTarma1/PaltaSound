package example.nucleus.viewmodels

import example.nucleus.data.repository.AudioQuality
import example.nucleus.player.PlaybackData
import example.nucleus.player.PlaybackState
import example.nucleus.models.MediaMetadata
import example.nucleus.viewmodels.queues.YouTubePlaylistQueue
import example.nucleus.innertube.models.WatchEndpoint
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

/**
 * Describes how the queue was built.
 */
@Serializable
sealed class QueueSource {
    /** From an album — queue = album songs */
    @Serializable
    data class Album(val browseId: String, val title: String) : QueueSource()

    /** From a playlist — queue = playlist songs */
    @Serializable
    data class Playlist(val playlistId: String, val title: String) : QueueSource()

    /** From search / home — queue = related songs via YouTube.next() */
    @Serializable
    data class Single(val videoId: String) : QueueSource()

    /** Manually assembled (library, etc.) */
    @Serializable
    data object Custom : QueueSource()
}

@Serializable
data class QueueSession(
    val source: QueueSource = QueueSource.Custom,
    val items: List<MediaMetadata> = emptyList(),
    val order: List<Int> = emptyList(),
    val currentIndex: Int = -1,
    val continuation: String? = null,
    val endpoint: WatchEndpoint? = null,
    /** Indice en [order] donde empiezan las sugerencias (null = sin sugerencias). */
    val suggestionStart: Int? = null,
    @Transient val playlistQueue: YouTubePlaylistQueue? = null,
) {
    fun currentSong(): MediaMetadata? = order.getOrNull(currentIndex)?.let(items::getOrNull)

    fun queueItems(): List<MediaMetadata> = order.mapNotNull { items.getOrNull(it) }

    /** Clave estable por ocurrencia (base + id), invariante al reordenar. */
    fun occurrenceKeyAt(index: Int): String? {
        val base = order.getOrNull(index) ?: return null
        val song = items.getOrNull(base) ?: return null
        return "q$base:${song.id}"
    }

    fun naturalOrder(): List<Int> = items.indices.toList()
}

data class PlayerUiState(
    val currentSong: MediaMetadata? = null,
    val queue: List<MediaMetadata> = emptyList(),
    val currentIndex: Int = -1,
    val playbackState: PlaybackState = PlaybackState.IDLE,
    val queueSource: QueueSource? = null,
    val isShuffled: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val error: String? = null,
    val queueSession: QueueSession = QueueSession(),
    /** Última resolución in-proceso (cliente, formato e intentos) para el panel de información. */
    val lastPlaybackData: PlaybackData? = null,
    val lastResolvedAtEpochMs: Long = 0L,
    /** Calidad pedida en Ajustes al resolver (lo que eligió el usuario, no la etiqueta del formato). */
    val lastRequestedQuality: AudioQuality? = null,
)

/**
 * Estado de progreso separado: se emite cada segundo mientras reproduce.
 * Al tenerlo en un StateFlow distinto, los componentes que NO muestran
 * la barra de progreso (NavigationRail, listados, etc.) NO se recomponen
 * con cada tick del reproductor — esto elimina el principal culpable del
 * alto consumo de CPU/RAM (~800MB en CoroutineScheduler).
 */
data class PlayerProgressState(
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    /** Posición (ms) hasta la que mpv ya tiene datos en caché; 0 si no se conoce. */
    val bufferedUntilMs: Long = 0L,
)

enum class RepeatMode { OFF, ALL, ONE }
