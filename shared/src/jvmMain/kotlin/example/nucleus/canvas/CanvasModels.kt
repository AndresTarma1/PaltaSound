package example.nucleus.canvas

/** Fuente de un Canvas animado para la carátula de Now Playing. */
enum class CanvasSource {
    SPOTIFY_CANVAS,
    APPLE_MUSIC,
}

/** Resultado de resolver una canción a un vídeo de Canvas reproducible con libmpv. */
data class CanvasMedia(
    val source: CanvasSource,
    val url: String,
)

internal interface CanvasProvider {
    val source: CanvasSource

    suspend fun resolve(
        title: String,
        artist: String,
        primaryArtist: String,
        album: String?,
        durationMs: Long?,
        explicit: Boolean?,
    ): String?
}
