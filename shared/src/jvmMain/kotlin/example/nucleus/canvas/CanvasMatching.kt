package example.nucleus.canvas

import java.net.URI
import java.text.Normalizer
import java.util.Locale
import kotlin.math.abs

private val TITLE_CLEANUP_PATTERNS = listOf(
    Regex(
        """\s*\([^)]*?(?:official|video|music|audio|lyric|lyrics|visualizer|hd|hq|4k|remaster|live|acoustic|version|edit|extended|radio|clean|explicit)[^)]*\)""",
        RegexOption.IGNORE_CASE,
    ),
    Regex(
        """\s*\[[^\]]*?(?:official|video|music|audio|lyric|lyrics|visualizer|hd|hq|4k|remaster|live|acoustic|version|edit|extended|radio|clean|explicit)[^\]]*]""",
        RegexOption.IGNORE_CASE,
    ),
    Regex("""\s*\|\s*.*$"""),
    Regex(
        """\s*-\s*(?:official|video|music|audio|lyric|lyrics|visualizer|hd|hq|4k|remaster|live|acoustic|version|edit|extended|radio|clean|explicit).*$""",
        RegexOption.IGNORE_CASE,
    ),
    Regex("""\s*\([^)]*\d{4}[^)]*\)""", RegexOption.IGNORE_CASE),
)

private val NOISE_WORDS = setOf(
    "feat", "ft", "featuring", "official", "video", "audio", "lyric", "lyrics",
    "visualizer", "music", "hd", "hq", "4k",
)

private val SMART_QUOTES = Regex("""[\u2018\u2019\u201C\u201D]""")
private val COMBINING_MARKS = Regex("\\p{M}+")
private val NON_WORD = Regex("[^\\p{L}\\p{N}']+")
private val SPACES = Regex("\\s+")

/** Limpia sufijos típicos de YouTube ("Official Video", "Remastered", …) antes de buscar. */
internal fun cleanCanvasTitle(title: String): String {
    var cleaned = title.trim()
    for (pattern in TITLE_CLEANUP_PATTERNS) {
        cleaned = cleaned.replace(pattern, "")
    }
    cleaned = cleaned.replace(SPACES, " ").trim()
    return cleaned.ifBlank { title.trim() }
}

internal fun normalizeCanvasText(value: String?): String =
    Normalizer.normalize(value.orEmpty(), Normalizer.Form.NFKD)
        .replace(COMBINING_MARKS, "")
        .replace(SMART_QUOTES, "'")
        .lowercase(Locale.ROOT)
        .replace(NON_WORD, " ")
        .replace("'", "")
        .replace(SPACES, " ")
        .trim()

internal fun canvasWords(value: String?): Set<String> =
    normalizeCanvasText(value)
        .split(' ')
        .filter { it.isNotBlank() && it !in NOISE_WORDS }
        .toSet()

internal fun canvasSimilarity(left: String?, right: String?): Double {
    val a = canvasWords(left)
    val b = canvasWords(right)
    if (a.isEmpty() || b.isEmpty()) return 0.0
    return a.intersect(b).size.toDouble() / maxOf(a.size, b.size)
}

/** Clave del artista principal, tolerando "A & B", "A feat. B", "A, B", etc. */
internal fun normalizeCanvasArtistKey(artist: String?): String {
    val raw = artist.orEmpty()
        .trim()
        .lowercase(Locale.ROOT)
        .replace(" & ", ", ")
        .replace(" and ", ", ")
        .replace(" feat. ", ", ")
        .replace(" ft. ", ", ")
        .replace(" featuring ", ", ")
        .replace(" with ", ", ")
        .replace(" x ", ", ")
        .split(',')
        .firstOrNull()
        .orEmpty()
    val cleaned = canvasWords(raw).joinToString(" ")
    return cleaned.ifBlank { canvasWords(artist).joinToString(" ") }
}

internal fun canvasArtistsMatch(requested: String?, found: String?): Boolean {
    val a = normalizeCanvasArtistKey(requested)
    val b = normalizeCanvasArtistKey(found)
    return a.isNotEmpty() && a == b
}

internal fun matchesAppleMusicTrack(
    title: String,
    artist: String,
    album: String?,
    foundTitle: String,
    foundArtist: String,
    foundAlbum: String?,
): Boolean {
    if (!canvasArtistsMatch(artist, foundArtist)) return false
    val requestedTitle = cleanCanvasTitle(title)
    val actualTitle = cleanCanvasTitle(foundTitle)
    val titleMatches =
        normalizeCanvasText(requestedTitle) == normalizeCanvasText(actualTitle) ||
            canvasSimilarity(requestedTitle, actualTitle) >= 0.75
    if (!titleMatches) return false
    if (!album.isNullOrBlank() && !foundAlbum.isNullOrBlank() && canvasSimilarity(album, foundAlbum) < 0.5) {
        return false
    }
    return true
}

internal fun matchesSpotifyTrack(
    title: String,
    artist: String,
    album: String?,
    durationMs: Long?,
    foundTitle: String?,
    foundArtists: List<String>,
    foundAlbum: String?,
    foundDurationMs: Long?,
    primaryArtist: String? = null,
): Boolean {
    val requestedArtistWords = canvasWords(artist)
    val actualArtistWords = canvasWords(foundArtists.joinToString(", "))
    val requestedPrimary = normalizeCanvasArtistKey(primaryArtist ?: artist)
    val actualPrimary = normalizeCanvasArtistKey(foundArtists.firstOrNull())
    val completeMatch = requestedArtistWords.isNotEmpty() && requestedArtistWords == actualArtistWords
    val primaryMatch = requestedPrimary.isNotEmpty() && requestedPrimary == actualPrimary
    if (!(completeMatch || primaryMatch)) return false

    val requestedTitle = cleanCanvasTitle(title)
    val actualTitle = cleanCanvasTitle(foundTitle.orEmpty())
    val titleMatches =
        normalizeCanvasText(requestedTitle) == normalizeCanvasText(actualTitle) ||
            canvasSimilarity(requestedTitle, actualTitle) >= 0.75
    if (!titleMatches) return false

    if (
        durationMs != null && durationMs > 0L && foundDurationMs != null &&
        abs(durationMs - foundDurationMs) > 10_000L
    ) {
        return false
    }
    if (
        !album.isNullOrBlank() && !foundAlbum.isNullOrBlank() &&
        canvasSimilarity(album, foundAlbum) < 0.5
    ) {
        return false
    }
    return true
}

private fun isTrustedHttpsUrl(url: String?, hostAllowed: (String) -> Boolean): Boolean {
    if (url.isNullOrBlank()) return false
    val uri = runCatching { URI(url) }.getOrNull() ?: return false
    if (!uri.scheme.equals("https", ignoreCase = true)) return false
    if (!uri.rawUserInfo.isNullOrEmpty()) return false
    if (uri.port != -1 && uri.port != 443) return false
    val host = uri.host?.lowercase(Locale.ROOT) ?: return false
    return hostAllowed(host)
}

internal fun isTrustedSpotifyCanvasUrl(url: String?): Boolean =
    isTrustedHttpsUrl(url) { host -> host == "scdn.co" || host.endsWith(".scdn.co") }

internal fun isTrustedAppleArtworkUrl(url: String?): Boolean =
    isTrustedHttpsUrl(url) { host ->
        host == "itunes.apple.com" ||
            host.endsWith(".apple.com") ||
            host.endsWith(".mzstatic.com") ||
            host.endsWith(".akamaized.net")
    }

internal fun resolvePlaylistUrl(masterUrl: String, variant: String): String? {
    if (variant.startsWith("https://")) return variant
    val master = runCatching { URI(masterUrl) }.getOrNull() ?: return null
    val origin = "${master.scheme}://${master.rawAuthority}"
    if (variant.startsWith("/")) return origin + variant
    val basePath = master.path.orEmpty().substringBeforeLast('/', "")
    return "$origin$basePath/$variant"
}
