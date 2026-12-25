package example.nucleus.lyrics

/** A single word with its sung time window (karaoke fill). */
data class LyricWord(val text: String, val startMs: Long, val endMs: Long)

enum class LyricVoice { LEAD, COUNTER }

/** A timestamped lyric line, optionally with per-word timings for karaoke highlighting. */
data class LyricLine(
    val timeMs: Long,
    val text: String,
    val words: List<LyricWord> = emptyList(),
    val isBackground: Boolean = false,
    val voice: LyricVoice = LyricVoice.LEAD,
)

/** Backing voices have their own time, but do not take focus from the lead verse. */
fun activePrimaryLyricIndex(lines: List<LyricLine>, positionMs: Long): Int {
    for (i in lines.indices.reversed()) {
        if (!lines[i].isBackground && lines[i].timeMs <= positionMs) return i
    }
    return -1
}

/**
 * A timed lane is usable only when it covers the visible phrase. Some providers
 * send timings for just part of a line; rendering only their words would silently
 * drop the rest of the lyric. Such lines use the full-text line sweep instead.
 */
fun LyricLine.timedWordSegments(): List<String>? {
    if (words.isEmpty()) return null
    val segments = ArrayList<String>(words.size)
    var cursor = 0
    words.forEachIndexed { index, word ->
        if (word.endMs <= word.startMs ||
            (index > 0 && word.startMs < words[index - 1].startMs)
        ) return null

        val token = word.text.trim()
        if (token.isEmpty()) return null
        val start = text.indexOf(token, cursor)
        if (start < 0 || text.substring(cursor, start).any { !it.isWhitespace() }) return null
        val end = start + token.length
        val next = words.getOrNull(index + 1)?.text?.trim()
        val nextStart = if (next == null) text.length else text.indexOf(next, end)
        if (nextStart < end || text.substring(end, nextStart).any { !it.isWhitespace() }) return null
        // Keep exactly the spaces in the visible lyric (including none for CJK).
        segments.add(text.substring(start, nextStart))
        cursor = nextStart
    }
    return segments
}

fun LyricLine.hasUsableWordTimings(): Boolean = timedWordSegments() != null

/**
 * Parser for (enriched) LRC produced by [TTMLParser.toLRC] or plain `[mm:ss.xx]` LRC.
 * Word timings appear on a `<word:startSec:endSec|…>` line right after their timed line.
 */
object SyncedLyrics {
    private val timeRegex = Regex("""\[(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?]""")
    private val tagRegex = Regex("""\{[^}]*}""")
    private val agentRegex = Regex("""\{agent:([^}]+)}""")
    private val voicePrefixRegex = Regex("""^[vV](\d+):\s*""")
    private val offsetRegex = Regex("""^\[offset:\s*([+-]?\d+)\s*]\s*$""", RegexOption.IGNORE_CASE)

    fun isSynced(lrc: String): Boolean = timeRegex.containsMatchIn(lrc)

    fun parse(lrc: String): List<LyricLine> {
        val out = mutableListOf<LyricLine>()
        val rawLines = lrc.split('\n')
        var i = 0
        var hasLead = false
        var offsetMs = 0L
        while (i < rawLines.size) {
            val raw = rawLines[i].trimEnd()
            i++
            val offsetMatch = offsetRegex.matchEntire(raw.trim())
            if (offsetMatch != null) {
                offsetMs += offsetMatch.groupValues[1].toLongOrNull() ?: 0L
                continue
            }
            if (raw.isBlank() || raw.trimStart().startsWith("<")) continue

            val matches = timeRegex.findAll(raw).toList()
            if (matches.isEmpty()) continue

            val taggedText = raw.substring(matches.last().range.last + 1)
            val explicitBackground = taggedText.contains("{bg}")
            val agent = agentRegex.find(taggedText)?.groupValues?.get(1)?.trim()?.lowercase()
            val hasAgentTag = agent != null
            val explicitLeadTag = taggedText.contains("{lead}")
            var text = tagRegex.replace(taggedText, "").trim()
            var voice = when (agent) {
                null, "v1", "1000", "v1000" -> LyricVoice.LEAD
                else -> LyricVoice.COUNTER
            }
            // Apple Music exports can carry the singer as a "v2:" text prefix.
            val prefix = voicePrefixRegex.find(text)
            if (prefix != null) {
                val singer = prefix.groupValues[1]
                if (singer != "1" && singer != "1000") voice = LyricVoice.COUNTER
                text = text.substring(prefix.range.last + 1).trim()
            }
            // Plain LRC has no voice metadata. A complete parenthetical aside
            // following a lead is a backing lane, not the next main verse.
            val parenthetical = text.startsWith("(") && text.endsWith(")") && text.length > 2
            val parentheticalAside = hasLead && !hasAgentTag && !explicitLeadTag && parenthetical
            val isBackground = explicitBackground || parentheticalAside
            if (isBackground) voice = LyricVoice.LEAD

            // An optional word-timing line may follow this timed line.
            var words = emptyList<LyricWord>()
            if (i < rawLines.size && rawLines[i].trimStart().startsWith("<")) {
                words = parseWordLine(rawLines[i].trim())
                i++
            }

            if (text.isEmpty() && words.isEmpty()) continue
            val inline = if (isBackground) null else splitInlineParenthetical(text, words)
            val mainText = inline?.mainText ?: text
            val mainWords = inline?.mainWords ?: words
            for (m in matches) {
                val timeMs = timeMsOf(m)
                out.add(LyricLine(timeMs, mainText, mainWords, isBackground, voice))
                inline?.backgrounds?.forEach { background ->
                    out.add(background.copy(timeMs = timeMs))
                }
            }
            if (!isBackground) hasLead = true
        }
        val sorted = out.sortedBy { it.timeMs }
        if (offsetMs == 0L) return sorted
        // Convención LRC: un offset positivo adelanta las letras.
        val shift = -offsetMs
        return sorted.map { line ->
            val timeMs = (line.timeMs + shift).coerceAtLeast(0L)
            line.copy(
                timeMs = timeMs,
                words = line.words.map { word ->
                    val start = (word.startMs + shift).coerceAtLeast(0L)
                    val end = (word.endMs + shift).coerceAtLeast(start)
                    word.copy(startMs = start, endMs = end)
                },
            )
        }
    }

    private data class InlineSplit(
        val mainText: String,
        val mainWords: List<LyricWord>,
        val backgrounds: List<LyricLine>,
    )

    /**
     * Las aclaraciones entre parentesis de una linea principal (ecos, coros, gritos)
     * no deben alargar el barrido ni competir por el foco. Se separan como una linea
     * de fondo, igual que las voces `x-bg` de TTML.
     */
    private fun splitInlineParenthetical(text: String, words: List<LyricWord>): InlineSplit? {
        val ranges = parentheticalRanges(text)
        if (ranges.isEmpty()) return null
        val mainText = removeRangesAndCollapseSpaces(text, ranges)
        if (mainText.isEmpty()) return null
        val backgroundTexts = ranges.mapNotNull { range ->
            text.substring(range.first + 1, range.last).trim().takeIf { it.isNotEmpty() }
        }
        if (backgroundTexts.isEmpty()) return null
        val (mainWords, backgroundWords) = if (words.isEmpty()) {
            emptyList<LyricWord>() to emptyList()
        } else {
            splitWordsByRanges(text, words, ranges)
        }
        return InlineSplit(
            mainText = mainText,
            mainWords = mainWords,
            backgrounds = listOf(
                LyricLine(
                    timeMs = 0L,
                    text = backgroundTexts.joinToString(" "),
                    words = backgroundWords,
                    isBackground = true,
                    voice = LyricVoice.LEAD,
                ),
            ),
        )
    }

    private fun parentheticalRanges(text: String): List<IntRange> {
        val ranges = mutableListOf<IntRange>()
        var depth = 0
        var start = -1
        for (i in text.indices) {
            when (text[i]) {
                '(', '（' -> {
                    if (depth == 0) start = i
                    depth++
                }
                ')', '）' -> if (depth > 0) {
                    depth--
                    if (depth == 0 && start >= 0) {
                        ranges.add(start..i)
                        start = -1
                    }
                }
            }
        }
        return ranges
    }

    private fun removeRangesAndCollapseSpaces(text: String, ranges: List<IntRange>): String {
        val builder = StringBuilder()
        var cursor = 0
        for (range in ranges) {
            if (range.first > cursor) builder.append(text, cursor, range.first)
            if (builder.isNotEmpty() && builder.last() != ' ') builder.append(' ')
            cursor = range.last + 1
        }
        if (cursor < text.length) builder.append(text, cursor, text.length)
        return builder.toString().replace(Regex("\\s+"), " ").trim()
    }

    private fun splitWordsByRanges(
        text: String,
        words: List<LyricWord>,
        ranges: List<IntRange>,
    ): Pair<List<LyricWord>, List<LyricWord>> {
        val main = mutableListOf<LyricWord>()
        val background = mutableListOf<LyricWord>()
        var cursor = 0
        for (word in words) {
            val token = word.text.trim()
            if (token.isEmpty()) continue
            val start = text.indexOf(token, cursor)
            if (start < 0) return words to emptyList()
            val end = start + token.length
            cursor = end
            val insideParenthetical = ranges.any { start >= it.first && end - 1 <= it.last }
            if (insideParenthetical) background.add(word) else main.add(word)
        }
        return main to background
    }

    private fun timeMsOf(m: MatchResult): Long {
        val min = m.groupValues[1].toLongOrNull() ?: 0L
        val sec = m.groupValues[2].toLongOrNull() ?: 0L
        val frac = m.groupValues[3]
        val fracMs = when (frac.length) {
            0 -> 0L
            1 -> frac.toLong() * 100
            2 -> frac.toLong() * 10
            else -> frac.take(3).toLong()
        }
        return (min * 60 + sec) * 1000 + fracMs
    }

    private fun parseWordLine(line: String): List<LyricWord> {
        val inner = line.removePrefix("<").removeSuffix(">")
        if (inner.isBlank()) return emptyList()
        return inner.split('|').mapNotNull { tok ->
            // text may itself contain ':', so split on the LAST two colons (start:end).
            val endSep = tok.lastIndexOf(':')
            if (endSep <= 0) return@mapNotNull null
            val startSep = tok.lastIndexOf(':', endSep - 1)
            if (startSep <= 0) return@mapNotNull null
            val text = tok.substring(0, startSep)
            val start = tok.substring(startSep + 1, endSep).toDoubleOrNull() ?: return@mapNotNull null
            val end = tok.substring(endSep + 1).toDoubleOrNull() ?: return@mapNotNull null
            LyricWord(text, (start * 1000).toLong(), (end * 1000).toLong())
        }
    }
}
