package example.nucleus.viewmodels

/**
 * Puente del reproductor de vídeo de YouTube hacia el reproductor principal.
 * Mientras hay vídeo presentado (integrado o fullscreen), los controles externos
 * (thumbar de Windows, SMTC/MPRIS y bandeja) deben dirigirse al vídeo y no
 * reanudar el audio de mpv en paralelo.
 */
internal interface VideoPlaybackController {
    fun isPresented(): Boolean

    fun snapshot(): VideoPlaybackSnapshot

    fun togglePlayPause()

    fun next()

    fun previous()

    fun seekTo(positionMs: Long)

    fun stop()
}

internal data class VideoPlaybackSnapshot(
    val isPlaying: Boolean,
    val isLoading: Boolean,
    val isBuffering: Boolean,
    val hasError: Boolean,
    val positionMs: Long,
    val durationMs: Long,
)
