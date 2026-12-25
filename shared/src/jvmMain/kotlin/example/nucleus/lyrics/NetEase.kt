package example.nucleus.lyrics

import example.nucleus.network.AppHttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.http.isSuccess
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.math.abs

/** NetEase Cloud Music: búsqueda por título/artista y letras YRC (palabra) o LRC. */
object NetEase {
    private const val SEARCH = "https://music.163.com/api/search/get"
    private const val LYRIC = "https://music.163.com/api/song/lyric/v1"
    private const val USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    private val client = AppHttpClient.client

    @Serializable
    private data class SearchAnswer(val result: SearchResult? = null)

    @Serializable
    private data class SearchResult(val songs: List<Song> = emptyList())

    @Serializable
    private data class Song(
        val id: Long = 0,
        val name: String = "",
        val duration: Long = 0,
        val artists: List<Named> = emptyList(),
        val album: Named? = null,
    ) {
        val artistNames: String
            get() = artists.mapNotNull { it.name }.joinToString(", ")
    }

    @Serializable
    private data class Named(val name: String? = null)

    @Serializable
    private data class Sheet(
        val lrc: Verse? = null,
        val yrc: Verse? = null,
        @SerialName("pureMusic") val pureMusic: Boolean = false,
    )

    @Serializable
    private data class Verse(val lyric: String? = null)

    suspend fun getLyrics(
        title: String,
        artist: String,
        duration: Int,
        album: String? = null,
    ): String? = runCatching {
        val wanted = "$title $artist"
        val response = client.get(SEARCH) {
            header("User-Agent", USER_AGENT)
            header("Referer", "https://music.163.com")
            parameter("s", wanted)
            parameter("type", 1)
            parameter("limit", 5)
        }
        if (!response.status.isSuccess()) error("NetEase status ${response.status}")
        val songs = response.body<SearchAnswer>().result?.songs.orEmpty()
        val queryDurationMs = duration.coerceAtLeast(0) * 1000L
        val candidates = songs
            .filter { song ->
                lyricsQueryMatches(
                    queryTitle = title,
                    queryArtist = artist,
                    queryDurationSeconds = duration.takeIf { it > 0 },
                    candidateTitle = song.name,
                    candidateArtist = song.artistNames,
                    candidateDurationSeconds = (song.duration / 1000L).toInt().takeIf { song.duration > 0 },
                )
            }
            .sortedBy { song ->
                if (queryDurationMs > 0 && song.duration > 0) abs(song.duration - queryDurationMs) else Long.MAX_VALUE
            }
            .take(MAX_CANDIDATES)
        for (song in candidates) {
            val sheet = fetchSheet(song.id) ?: continue
            val yrc = sheet.yrc?.lyric?.trim().orEmpty()
            if (yrc.isNotEmpty()) {
                parseYrc(yrc)?.takeIf { it.isNotBlank() }?.let { return@runCatching it }
            }
            val lrc = sheet.lrc?.lyric
                .orEmpty()
                .lineSequence()
                .filterNot { it.trimStart().startsWith("{") }
                .joinToString("\n")
                .trim()
            if (lrc.isNotEmpty() && !sheet.pureMusic) return@runCatching lrc
        }
        null
    }.getOrElse { logLyricsFetchFailure("NetEase", it) }

    private suspend fun fetchSheet(id: Long): Sheet? = runCatching {
        val response = client.get(LYRIC) {
            header("User-Agent", USER_AGENT)
            header("Referer", "https://music.163.com")
            parameter("id", id)
            parameter("cp", "false")
            parameter("lv", 0)
            parameter("tv", 0)
            parameter("rv", 0)
            parameter("kv", 0)
            parameter("yv", 0)
            parameter("ytv", 0)
            parameter("yrv", 0)
        }
        if (!response.status.isSuccess()) error("NetEase lyric status ${response.status}")
        response.body<Sheet>()
    }.getOrElse { logLyricsFetchFailure("NetEase", it) }

    /**
     * Convierte YRC ([inicio,duración](inicio,duración,0)palabra ...) al LRC
     * enriquecido que consume [SyncedLyrics]. Las líneas de créditos JSON se
     * ignoran; el texto cantado y los tiempos por palabra se conservan.
     */
    internal fun parseYrc(yrc: String): String? {
        val out = StringBuilder()
        val headerRegex = Regex("""^\[(\d+),(\d+)]""")
        for (raw in yrc.lineSequence()) {
            val line = raw.trimEnd()
            if (line.isEmpty() || line.startsWith("{")) continue
            val match = headerRegex.find(line) ?: continue
            val startMs = match.groupValues[1].toLongOrNull() ?: continue
            val rest = line.substring(match.range.last + 1)

            val text = StringBuilder()
            val words = ArrayList<Pair<String, LongRange>>()
            var lastWord = -1

            fun appendPlain(part: String) {
                if (part.isEmpty()) return
                text.append(part)
                if (lastWord >= 0) {
                    val (word, range) = words[lastWord]
                    words[lastWord] = (word + part) to range
                }
            }

            var cursor = 0
            while (cursor < rest.length) {
                val open = rest.indexOf('(', cursor)
                if (open < 0) {
                    appendPlain(rest.substring(cursor))
                    break
                }
                val close = rest.indexOf(')', open + 1)
                if (close < 0) {
                    appendPlain(rest.substring(cursor))
                    break
                }
                val inner = rest.substring(open + 1, close)
                val parts = inner.split(',')
                val at = parts.getOrNull(0)?.trim()?.toLongOrNull()
                val span = parts.getOrNull(1)?.trim()?.toLongOrNull()
                val third = parts.getOrNull(2)?.trim()?.toLongOrNull()
                if (at != null && span != null && third != null) {
                    appendPlain(rest.substring(cursor, open))
                    val nextOpen = rest.indexOf('(', close + 1).let { if (it < 0) rest.length else it }
                    val spoken = rest.substring(close + 1, nextOpen)
                    text.append(spoken)
                    words.add(spoken to (at..(at + span)))
                    lastWord = words.lastIndex
                    cursor = nextOpen
                } else {
                    appendPlain(rest.substring(cursor, close + 1))
                    cursor = close + 1
                }
            }

            val lineText = text.toString().trim()
            if (lineText.isEmpty()) continue
            out.append(lrcTimestamp(startMs)).append("{lead}").append(lineText).append('\n')
            val cleanedWords = words
                .map { (word, range) -> word.trim() to range }
                .filter { it.first.isNotEmpty() }
            if (cleanedWords.isNotEmpty()) {
                out.append('<')
                cleanedWords.forEachIndexed { index, (word, range) ->
                    out.append(word.replace('|', ' '))
                    out.append(':').append(seconds(range.first))
                    out.append(':').append(seconds(range.last))
                    if (index < cleanedWords.lastIndex) out.append('|')
                }
                out.append(">\n")
            }
        }
        return out.toString().trim().takeIf { it.isNotEmpty() }
    }

    private fun lrcTimestamp(ms: Long): String {
        val safe = ms.coerceAtLeast(0)
        val minutes = safe / 60_000
        val secs = (safe % 60_000) / 1000
        val centis = (safe % 1000) / 10
        return "[" + minutes.toString().padStart(2, '0') + ":" +
            secs.toString().padStart(2, '0') + "." +
            centis.toString().padStart(2, '0') + "]"
    }

    private fun seconds(ms: Long): String = (ms / 1000.0).toString()

    private const val MAX_CANDIDATES = 3
}
