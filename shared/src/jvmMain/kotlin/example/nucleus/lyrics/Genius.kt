package example.nucleus.lyrics

import example.nucleus.network.AppHttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonPrimitive

/**
 * Genius: catálogo anotado por la comunidad. Sin timestamps; el texto se lee
 * del script embed.js que Genius sirve para incrustar la canción.
 */
object Genius {
    private const val SEARCH = "https://genius.com/api/search/song"
    private const val SITE = "https://genius.com"
    private const val USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    private const val PAYLOAD = "JSON.parse('"
    private const val BODY = "class=\"rg_embed_body\""
    private val client = AppHttpClient.client
    private val json = Json { isLenient = true; ignoreUnknownKeys = true }

    @Serializable
    private data class SearchAnswer(val response: SearchBody? = null)

    @Serializable
    private data class SearchBody(val sections: List<Section> = emptyList())

    @Serializable
    private data class Section(val hits: List<Hit> = emptyList())

    @Serializable
    private data class Hit(
        @SerialName("type") val kind: String = "",
        val result: Song? = null,
    )

    @Serializable
    private data class Song(
        val id: Long = 0,
        val title: String = "",
        @SerialName("primary_artist_names") val primaryArtistNames: String = "",
        @SerialName("artist_names") val artistNames: String = "",
        val path: String = "",
        val instrumental: Boolean = false,
    ) {
        val artist: String
            get() = primaryArtistNames.ifEmpty { artistNames }

        val safePath: Boolean
            get() = path.startsWith("/") && !path.startsWith("//")
    }

    suspend fun getLyrics(
        title: String,
        artist: String,
        duration: Int,
        album: String? = null,
    ): String? = runCatching {
        val response = client.get(SEARCH) {
            header("User-Agent", USER_AGENT)
            header("Accept", "application/json")
            parameter("q", "$title $artist")
            parameter("per_page", "8")
        }
        if (!response.status.isSuccess()) error("Genius status ${response.status}")
        val songs = response.body<SearchAnswer>()
            .response
            ?.sections
            .orEmpty()
            .flatMap { it.hits }
            .filter { it.kind == "song" }
            .mapNotNull { it.result }
        val picked = songs
            .filter { song ->
                song.safePath && lyricsQueryMatches(
                    queryTitle = title,
                    queryArtist = artist,
                    queryDurationSeconds = null,
                    candidateTitle = song.title,
                    candidateArtist = song.artist,
                    candidateDurationSeconds = null,
                )
            }
            .distinctBy { it.path }
            .take(MAX_CANDIDATES)
        for (song in picked) {
            if (song.instrumental || song.id == 0L) continue
            val script = fetchEmbed(song.id) ?: continue
            extractLyrics(script)?.takeIf { it.isNotBlank() }?.let { return@runCatching it }
        }
        null
    }.getOrElse { logLyricsFetchFailure("Genius", it) }

    private suspend fun fetchEmbed(id: Long): String? = runCatching {
        val response = client.get("$SITE/songs/$id/embed.js") {
            header("User-Agent", USER_AGENT)
            header("Accept", "text/javascript")
        }
        if (!response.status.isSuccess()) error("Genius embed status ${response.status}")
        response.bodyAsText()
    }.getOrElse { logLyricsFetchFailure("Genius", it) }

    internal fun extractLyrics(script: String): String? {
        val markup = markup(script) ?: return null
        val body = body(markup) ?: return null
        val text = plainText(body)
        return text.takeIf { it.isNotBlank() }
    }

    private fun markup(script: String): String? {
        val startIndex = script.indexOf(PAYLOAD)
        if (startIndex < 0) return null
        val raw = StringBuilder()
        var i = startIndex + PAYLOAD.length
        var closed = false
        while (i < script.length) {
            val ch = script[i++]
            if (ch == '\'') {
                closed = true
                break
            }
            if (ch != '\\') {
                raw.append(ch)
                continue
            }
            if (i >= script.length) return null
            val esc = script[i++]
            raw.append(
                when (esc) {
                    'n' -> '\n'
                    'r' -> '\r'
                    't' -> '\t'
                    'b' -> '\u0008'
                    'f' -> '\u000C'
                    'v' -> '\u000B'
                    '0' -> '\u0000'
                    'x' -> {
                        val value = hexChar(script, i, 2) ?: return null
                        i += 2
                        value
                    }
                    'u' -> {
                        val value = hexChar(script, i, 4) ?: return null
                        i += 4
                        value
                    }
                    else -> esc
                },
            )
        }
        if (!closed) return null
        return runCatching {
            json.parseToJsonElement(raw.toString()).jsonPrimitive.content
        }.getOrNull()
    }

    private fun hexChar(script: String, start: Int, digits: Int): Char? {
        if (start + digits > script.length) return null
        val code = script.substring(start, start + digits).toIntOrNull(16) ?: return null
        return code.toChar()
    }

    private fun body(markup: String): String? {
        val marker = markup.indexOf(BODY)
        if (marker < 0) return null
        val gt = markup.indexOf('>', marker)
        if (gt < 0) return null
        val start = gt + 1
        var depth = 1
        var at = start
        while (true) {
            val lt = markup.indexOf('<', at)
            if (lt < 0) return null
            val tag = markup.substring(lt + 1)
            if (tag.startsWith("/div")) {
                depth--
                if (depth == 0) return markup.substring(start, lt)
            } else if (tag.startsWith("div")) {
                depth++
            }
            at = lt + 1
        }
    }

    private fun plainText(body: String): String {
        val flat = StringBuilder()
        var rest = body
        while (true) {
            val lt = rest.indexOf('<')
            if (lt < 0) {
                words(flat, rest)
                break
            }
            words(flat, rest.substring(0, lt))
            val gt = rest.indexOf('>', lt)
            if (gt < 0) break
            val tag = rest.substring(lt + 1, gt).trimStart()
            val closing = tag.startsWith("/")
            val name = tag.removePrefix("/").trimStart()
                .takeWhile { !it.isWhitespace() && it != '/' }
                .lowercase()
            if (!closing && name == "br") {
                flat.append('\n')
            } else if (closing && name == "p") {
                flat.append("\n\n")
            }
            rest = rest.substring(gt + 1)
        }

        val sheet = StringBuilder()
        var blank = true
        for (rawLine in flat.toString().lines()) {
            val line = rawLine.trim()
            if (line.isEmpty()) {
                blank = true
                continue
            }
            if (sheet.isNotEmpty()) sheet.append(if (blank) "\n\n" else "\n")
            sheet.append(line)
            blank = false
        }
        return sheet.toString()
    }

    private fun words(out: StringBuilder, raw: String) {
        var space = false
        val run = StringBuilder()
        for (letter in raw) {
            if (letter.isWhitespace()) {
                space = true
            } else {
                if (space) {
                    run.append(' ')
                    space = false
                }
                run.append(letter)
            }
        }
        if (space) run.append(' ')
        out.append(decodeEntities(run.toString()))
    }

    private fun decodeEntities(text: String): String {
        if ('&' !in text) return text
        val out = StringBuilder(text.length)
        var rest = text
        while (true) {
            val pos = rest.indexOf('&')
            if (pos < 0) {
                out.append(rest)
                break
            }
            out.append(rest, 0, pos)
            val after = rest.substring(pos + 1)
            val end = after.take(32).indexOf(';')
            if (end < 0) {
                out.append('&')
                rest = after
                continue
            }
            val decoded = decodeReference(after.substring(0, end))
            if (decoded == null) {
                out.append('&')
                rest = after
            } else {
                out.append(decoded)
                rest = after.substring(end + 1)
            }
        }
        return out.toString()
    }

    private fun decodeReference(entity: String): String? {
        if (entity.startsWith("#")) {
            val number = entity.substring(1)
            val code = if (number.startsWith("x", ignoreCase = true)) {
                number.substring(1).toIntOrNull(16)
            } else {
                number.toIntOrNull()
            } ?: return null
            if (!Character.isValidCodePoint(code)) return null
            return String(Character.toChars(code))
        }
        return when (entity) {
            "amp" -> "&"
            "lt" -> "<"
            "gt" -> ">"
            "quot" -> "\""
            "apos" -> "'"
            "nbsp" -> "\u00A0"
            "ndash" -> "\u2013"
            "mdash" -> "\u2014"
            "hellip" -> "\u2026"
            "lsquo" -> "\u2018"
            "rsquo" -> "\u2019"
            "ldquo" -> "\u201C"
            "rdquo" -> "\u201D"
            else -> null
        }
    }

    private const val MAX_CANDIDATES = 3
}
