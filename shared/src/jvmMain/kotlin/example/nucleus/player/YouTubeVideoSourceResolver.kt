package example.nucleus.player

import example.youtube.model.YouTubeDashStream
import example.youtube.model.YouTubeVideoDetails
import io.github.aakira.napier.Napier

/**
 * Resuelve la fuente de vídeo de una canción de YouTube Music.
 *
 * Comparte la construcción del manifiesto DASH local con el modo YouTube:
 * el vídeo y el audio se sirven por separado a través del proxy local con
 * rangos, de modo que libmpv puede hacer seek sobre un único timeline.
 */
object YouTubeVideoSourceResolver {
    data class DashPlayback(
        val manifestUrl: String,
        val cleanupUrls: List<String>,
    )

    /**
     * Elige la mejor representación de vídeo MP4 que libmpv puede reproducir
     * con el perfil SegmentBase: prioriza H.264 (avc1) hasta 1080p y recurre
     * a cualquier MP4 disponible si no hay avc1.
     */
    fun selectVideoStream(
        details: YouTubeVideoDetails,
        maxHeight: Int = 1080,
    ): YouTubeDashStream? {
        val limit = maxHeight.coerceAtLeast(144)
        val mp4Video = details.videoStreams
            .filter { it.height != null && it.mimeType.startsWith("video/mp4") }
        val underLimit = mp4Video.filter { (it.height ?: 0) <= limit }
        val pool = underLimit.ifEmpty { mp4Video }
        val preferred = pool.filter {
            it.codecs?.startsWith("avc1", ignoreCase = true) == true
        }.ifEmpty { pool }
        return preferred.maxWithOrNull(
            compareBy<YouTubeDashStream> { it.height ?: 0 }
                .thenBy { it.bandwidth },
        )
    }

    /**
     * Elige el audio MP4/AAC de mayor bitrate, prefiriendo la pista original
     * cuando YouTube ofrece doblajes.
     */
    fun selectAudioStream(details: YouTubeVideoDetails): YouTubeDashStream? {
        val audioCandidates = details.audioStreams
            .filter { it.mimeType.startsWith("audio/mp4") }
        if (audioCandidates.isEmpty()) return null
        return audioCandidates
            .filter { it.isOriginalAudio }
            .ifEmpty { audioCandidates }
            .maxByOrNull { it.bandwidth }
    }

    /**
     * Construye un único MPD local con AdaptationSets separados de vídeo y
     * audio. Devuelve también las URLs del proxy que hay que desregistrar al
     * terminar.
     */
    fun buildDashPlayback(
        details: YouTubeVideoDetails,
        maxHeight: Int = 1080,
    ): DashPlayback? {
        if (details.video.durationSeconds <= 0L) return null
        val video = selectVideoStream(details, maxHeight) ?: return null
        val audio = selectAudioStream(details) ?: return null

        return runCatching {
            val videoProxy = DirectStreamProxyServer.register(video.url)
            val audioProxy = DirectStreamProxyServer.register(audio.url)
            try {
                val manifest = DashManifestBuilder.build(
                    video = video.copy(url = videoProxy),
                    audio = audio.copy(url = audioProxy),
                    durationMs = details.video.durationSeconds * 1000L,
                )
                val manifestUrl = DirectStreamProxyServer.registerManifest(manifest)
                Napier.i(
                    "[SongVideo] DASH video=${video.height}p/${video.codecs} " +
                        "audio=${audio.codecs}/${audio.bandwidth}",
                )
                DashPlayback(manifestUrl, listOf(videoProxy, audioProxy))
            } catch (t: Throwable) {
                DirectStreamProxyServer.unregister(videoProxy)
                DirectStreamProxyServer.unregister(audioProxy)
                throw t
            }
        }.getOrElse { error ->
            Napier.w("[SongVideo] no se pudo construir el DASH local: ${error.message}")
            null
        }
    }
}
