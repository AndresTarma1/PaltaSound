package example.nucleus.lyrics

import example.nucleus.network.AppHttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.http.HttpStatusCode
import io.ktor.http.isSuccess
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * lrc.red: catálogo público de letras TTML de Apple Music.
 * Sus términos piden identificarse con enlace y correo en el User-Agent.
 */
object LrcRed {
    private const val BASE_URL = "https://lrc.red/api/v1"
    private const val USER_AGENT =
        "PaltaSound/0.1 (+https://github.com/AndresTarma1/PaltaSound; andrestormenta1@gmail.com)"
    private val client = AppHttpClient.client

    @Serializable
    private data class SearchResponse(val results: List<Match> = emptyList())

    @Serializable
    private data class Match(
        @SerialName("track_name") val trackName: String = "",
        @SerialName("artist_name") val artistName: String = "",
        @SerialName("album_name") val albumName: String? = null,
        val duration: Int? = null,
        @SerialName("timing_type") val timingType: String? = null,
        @SerialName("lyricsUrl") val lyricsUrl: String? = null,
    ) {
        val worded: Boolean
            get() = timingType.equals("word", ignoreCase = true) ||
                timingType.equals("syllable", ignoreCase = true)
    }

    suspend fun getLyrics(
        title: String,
        artist: String,
        duration: Int,
        album: String? = null,
    ): String? {
        val withAlbum = if (!album.isNullOrBlank()) find(title, artist, duration, album) else emptyList()
        val found = withAlbum.ifEmpty { find(title, artist, duration, album = null) }
        val candidates = found
            .filter { it.lyricsUrl?.startsWith("https://") == true }
            .sortedWith(
                compareByDescending<Match> { it.worded }
                    .thenBy { candidate ->
                        if (duration > 0 && candidate.duration != null) {
                            kotlin.math.abs(candidate.duration - duration)
                        } else {
                            Int.MAX_VALUE
                        }
                    },
            )
            .take(MAX_CANDIDATES)
        for (candidate in candidates) {
            val sheet = fetchSheet(candidate.lyricsUrl ?: continue) ?: continue
            val parsed = TTMLParser.parseTTML(sheet)
            if (parsed.isNotEmpty()) return TTMLParser.toLRC(parsed)
        }
        return null
    }

    private suspend fun find(
        title: String,
        artist: String,
        duration: Int,
        album: String?,
    ): List<Match> = runCatching {
        val response = client.get(BASE_URL) {
            header("User-Agent", USER_AGENT)
            header("Accept", "application/json")
            parameter("track", title)
            parameter("artist", artist)
            if (!album.isNullOrBlank()) parameter("album", album)
            if (duration > 0) parameter("duration", duration)
        }
        if (response.status == HttpStatusCode.NotFound) return@runCatching emptyList()
        if (!response.status.isSuccess()) error("lrc.red status ${response.status}")
        response.body<SearchResponse>().results
            .filter { candidate ->
                lyricsQueryMatches(
                    queryTitle = title,
                    queryArtist = artist,
                    queryDurationSeconds = duration.takeIf { it > 0 },
                    candidateTitle = candidate.trackName,
                    candidateArtist = candidate.artistName,
                    candidateDurationSeconds = candidate.duration?.takeIf { it > 0 },
                )
            }
    }.getOrElse { logLyricsFetchFailure("lrc.red", it); emptyList() }

    private suspend fun fetchSheet(url: String): String? = runCatching {
        val response = client.get(url) {
            header("User-Agent", USER_AGENT)
            header("Accept", "application/ttml+xml, text/plain, */*")
        }
        if (!response.status.isSuccess()) error("lrc.red sheet status ${response.status}")
        response.body<String>()
    }.getOrElse { logLyricsFetchFailure("lrc.red", it) }

    private const val MAX_CANDIDATES = 3
}
