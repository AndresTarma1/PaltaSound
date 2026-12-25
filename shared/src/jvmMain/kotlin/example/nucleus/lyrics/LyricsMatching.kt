package example.nucleus.lyrics

/** Tolerancia de duración al emparejar una letra con la canción que suena. */
internal const val LYRICS_DURATION_TOLERANCE_SECONDS = 10

private val VARIATION_SELECTORS = setOf('\uFE0E', '\uFE0F')

internal fun lyricsQueryMatches(
    queryTitle: String,
    queryArtist: String,
    queryDurationSeconds: Int?,
    candidateTitle: String,
    candidateArtist: String,
    candidateDurationSeconds: Int?,
): Boolean {
    if (!lyricsNamesAlike(queryTitle, candidateTitle)) return false
    if (!lyricsArtistsAlike(queryArtist, candidateArtist)) return false
    if (queryDurationSeconds != null && queryDurationSeconds > 0 &&
        candidateDurationSeconds != null && candidateDurationSeconds > 0
    ) {
        return kotlin.math.abs(queryDurationSeconds - candidateDurationSeconds) <= LYRICS_DURATION_TOLERANCE_SECONDS
    }
    return true
}

internal fun lyricsNamesAlike(left: String, right: String): Boolean {
    val a = undecoratedLyricsName(left)
    val b = undecoratedLyricsName(right)
    if (a.isEmpty() || b.isEmpty()) return false
    if (a == b) return true
    val (short, long) = if (a.length <= b.length) a to b else b to a
    return long.contains(short) && short.length * 2 >= long.length
}

internal fun lyricsArtistsAlike(left: String, right: String): Boolean {
    if (lyricsNamesAlike(left, right)) return true
    val leftNames = splitLyricsArtists(left)
    val rightNames = splitLyricsArtists(right)
    return leftNames.any { l -> rightNames.any { r -> lyricsNamesAlike(l, r) } }
}

private fun splitLyricsArtists(artists: String): List<String> =
    artists.split(',', '&', ';').map { it.trim() }.filter { it.isNotEmpty() }

/**
 * Título o artista normalizado para comparar: minúsculas alfanuméricas fuera de
 * paréntesis/corchetes y antes de un sufijo " - ". Si todo está entre paréntesis
 * conserva el texto interior; si no hay letras ni números conserva los símbolos.
 */
internal fun undecoratedLyricsName(text: String): String {
    val base = text.substringBefore(" - ")
    var depth = 0
    val nested = ArrayList<Pair<Int, Char>>(base.length)
    for (letter in base) {
        when (letter) {
            '(', '[' -> depth++
            ')', ']' -> if (depth > 0) depth--
            else -> nested.add(depth to letter)
        }
    }
    val shallowest = nested
        .filter { !it.second.isWhitespace() && it.second !in VARIATION_SELECTORS }
        .minOfOrNull { it.first } ?: 0
    val bare = nested.filter { it.first == shallowest }.map { it.second }
    val letters = buildString {
        for (letter in bare) {
            if (letter.isLetterOrDigit()) append(letter.lowercaseChar())
        }
    }
    if (letters.isNotEmpty()) return letters
    return bare.filter { !it.isWhitespace() && it !in VARIATION_SELECTORS }.joinToString("")
}
