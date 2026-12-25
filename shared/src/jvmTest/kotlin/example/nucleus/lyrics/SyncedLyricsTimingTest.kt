package example.nucleus.lyrics

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SyncedLyricsTimingTest {
    @Test
    fun completeTimedPhraseIsUsable() {
        val line = LyricLine(1_000, "Hello, world!", listOf(
            LyricWord("Hello,", 1_000, 1_700),
            LyricWord("world!", 1_700, 2_400),
        ))
        assertTrue(line.hasUsableWordTimings())
        assertEquals(listOf("Hello, ", "world!"), line.timedWordSegments())
    }

    @Test
    fun incompleteOrInvalidTimedPhraseFallsBackToFullLine() {
        val partial = LyricLine(1_000, "Hello, world!", listOf(LyricWord("Hello,", 1_000, 1_700)))
        assertFalse(partial.hasUsableWordTimings())
        assertFalse(partial.copy(words = listOf(
            LyricWord("Hello,", 1_000, 1_700),
            LyricWord("world!", 1_700, 1_700),
        )).hasUsableWordTimings())
        assertFalse(partial.copy(words = listOf(
            LyricWord("Hello,", 1_700, 1_900),
            LyricWord("world!", 1_000, 1_700),
        )).hasUsableWordTimings())
    }

    @Test
    fun enrichedLyricsKeepPhraseAndWordTimings() {
        val parsed = SyncedLyrics.parse(
            "[00:01.00]Hello, world!\n<Hello,:1.0:1.7|world!:1.7:2.4>\n" +
                "[00:03.00]Full phrase here\n<Full:3.0:3.5|phrase:3.5:4.0>\n"
        )
        assertEquals(2, parsed.size)
        assertTrue(parsed[0].hasUsableWordTimings())
        assertFalse(parsed[1].hasUsableWordTimings())
        assertEquals("Full phrase here", parsed[1].text)
    }

    @Test
    fun unspacedScriptsKeepTheirWordTimings() {
        val line = LyricLine(0, "你好世界", listOf(
            LyricWord("你好", 0, 500),
            LyricWord("世界", 500, 1_000),
        ))
        assertTrue(line.hasUsableWordTimings())
        assertEquals(listOf("你好", "世界"), line.timedWordSegments())
    }

    @Test
    fun lrcOffsetTagShiftsLinesAndWords() {
        val earlier = SyncedLyrics.parse(
            "[offset:+500]\n[00:02.00]Line\n<Line:2.0:2.4>\n"
        ).single()
        assertEquals(1_500, earlier.timeMs)
        assertEquals(1_500, earlier.words.single().startMs)
        assertEquals(1_900, earlier.words.single().endMs)

        val later = SyncedLyrics.parse(
            "[offset:-500]\n[00:02.00]Line\n"
        ).single()
        assertEquals(2_500, later.timeMs)

        val clamped = SyncedLyrics.parse(
            "[offset:5000]\n[00:01.00]Line\n"
        ).single()
        assertEquals(0, clamped.timeMs)
    }

    @Test
    fun backingVoicesDoNotAdvanceTheMainVerse() {
        val lines = SyncedLyrics.parse(
            "[00:01.00]Lead phrase\n" +
                "[00:01.40](Background echo)\n" +
                "[00:01.70](Another echo)\n" +
                "[00:02.00]Next lead\n"
        )
        assertEquals(listOf(false, true, true, false), lines.map { it.isBackground })
        assertEquals(0, activePrimaryLyricIndex(lines, 1_900))
        assertEquals(3, activePrimaryLyricIndex(lines, 2_000))
        assertEquals(-1, activePrimaryLyricIndex(lines, 500))
        assertEquals(listOf("Lead phrase", "(Background echo)", "(Another echo)", "Next lead"), lines.map { it.text })
    }

    @Test
    fun inlineParentheticalBackgroundDoesNotDelayMainLineSweep() {
        val lines = SyncedLyrics.parse(
            "[00:01.00]Lead phrase (background shout) (echo)\n" +
                "[00:03.00]Next lead\n"
        )
        assertEquals(listOf(false, true, false), lines.map { it.isBackground })
        assertEquals("Lead phrase", lines[0].text)
        assertEquals("background shout echo", lines[1].text)
        assertEquals(0, activePrimaryLyricIndex(lines, 2_500))
        assertEquals(2, activePrimaryLyricIndex(lines, 3_000))
    }

    @Test
    fun inlineBackgroundSplitsTimedWordsWithoutBreakingMainKaraoke() {
        val lines = SyncedLyrics.parse(
            "[00:01.00]Hello (echo) world\n" +
                "<Hello:1.0:1.2|(echo):1.2:1.4|world:1.4:1.6>\n" +
                "[00:03.00]Next\n" +
                "<Next:3.0:3.5>\n"
        )
        val main = lines.first()
        assertEquals("Hello world", main.text)
        assertEquals(listOf("Hello", "world"), main.words.map { it.text.trim() })
        assertTrue(main.hasUsableWordTimings())
        assertEquals(listOf("Hello ", "world"), main.timedWordSegments())
        assertTrue(lines[1].isBackground)
        assertEquals("echo", lines[1].text)
    }

    @Test
    fun taggedBackgroundsAndLeadWorkWithoutParentheses() {
        val lines = SyncedLyrics.parse(
            "[00:01.00]{lead}Lead\n" +
                "[00:01.10]{bg}Echo one\n" +
                "[00:01.20]{bg}Echo two\n" +
                "[00:01.30]{lead}Next\n"
        )
        assertEquals(listOf(false, true, true, false), lines.map { it.isBackground })
        assertEquals(0, activePrimaryLyricIndex(lines, 1_250))
        assertEquals(3, activePrimaryLyricIndex(lines, 1_300))
    }

    @Test
    fun standaloneParentheticalBeforeAnyLeadIsPreservedAsPrimary() {
        val lines = SyncedLyrics.parse("[00:01.00](spoken introduction)\n")
        assertFalse(lines.single().isBackground)
        assertEquals(0, activePrimaryLyricIndex(lines, 1_000))
    }

    @Test
    fun ttmlBackgroundRoleSurvivesSerialization() {
        val lead = TTMLParser.ParsedLine(
            text = "Lead phrase", startTime = 1.0, words = emptyList(),
            backgroundLines = listOf(
                TTMLParser.ParsedLine("Echo one", 1.2, emptyList(), isBackground = true),
                TTMLParser.ParsedLine("Echo two", 1.4, emptyList(), isBackground = true),
            ),
        )
        val next = TTMLParser.ParsedLine("Next lead", 1.6, emptyList())
        val lines = SyncedLyrics.parse(TTMLParser.toLRC(listOf(lead, next)))
        assertEquals(listOf(false, true, true, false), lines.map { it.isBackground })
        assertEquals(0, activePrimaryLyricIndex(lines, 1_500))
        assertEquals(3, activePrimaryLyricIndex(lines, 1_600))
    }

    @Test
    fun agentsAndApplePrefixesSeparateLeadAndCounterVoices() {
        val lines = SyncedLyrics.parse(
            "[00:01.00]{agent:v1}Lead line\n" +
                "[00:01.20]{agent:v2}Counter line\n" +
                "[00:01.40]{agent:v1000}Group line\n" +
                "[00:01.60]v2:Prefixed counter\n"
        )
        assertEquals(
            listOf(LyricVoice.LEAD, LyricVoice.COUNTER, LyricVoice.LEAD, LyricVoice.COUNTER),
            lines.map { it.voice },
        )
        assertEquals(
            listOf("Lead line", "Counter line", "Group line", "Prefixed counter"),
            lines.map { it.text },
        )
        assertEquals(listOf(false, false, false, false), lines.map { it.isBackground })
    }

    @Test
    fun counterParentheticalWithAgentIsNotSwallowedAsBacking() {
        val lines = SyncedLyrics.parse(
            "[00:01.00]{agent:v1}Lead\n" +
                "[00:01.20]{agent:v2}(Counter aside)\n"
        )
        assertFalse(lines[1].isBackground)
        assertEquals(LyricVoice.COUNTER, lines[1].voice)
    }

    @Test
    fun ttmlMultipleSingersKeepTheirVoiceAlignment() {
        val lead = TTMLParser.ParsedLine("First", 1.0, emptyList(), agent = "v1")
        val answer = TTMLParser.ParsedLine("Answer", 1.5, emptyList(), agent = "v2")
        val group = TTMLParser.ParsedLine("Everyone", 2.0, emptyList(), agent = "v1000")
        val lines = SyncedLyrics.parse(TTMLParser.toLRC(listOf(lead, answer, group)))
        assertEquals(
            listOf(LyricVoice.LEAD, LyricVoice.COUNTER, LyricVoice.LEAD),
            lines.map { it.voice },
        )
        assertEquals(listOf("First", "Answer", "Everyone"), lines.map { it.text })
    }

    @Test
    fun ttmlSyllableSpansBecomeCompleteTimedWords() {
        val ttml = "<tt xmlns=\"http://www.w3.org/ns/ttml\" xmlns:ttm=\"http://www.w3.org/ns/ttml#metadata\"><body><div begin=\"0:20.395\" end=\"0:22.316\"><p begin=\"0:20.395\" end=\"0:22.316\" ttm:agent=\"v1\"><span begin=\"0:20.395\" end=\"0:20.456\">No</span> <span begin=\"0:20.456\" end=\"0:20.575\">an</span><span begin=\"0:20.575\" end=\"0:20.669\">do</span> <span begin=\"0:20.669\" end=\"0:20.770\">en</span> <span begin=\"0:20.770\" end=\"0:21.155\">pelícu</span><span begin=\"0:21.155\" end=\"0:21.222\">la,</span> <span begin=\"0:21.222\" end=\"0:21.402\">no</span> <span begin=\"0:21.402\" end=\"0:21.436\">an</span><span begin=\"0:21.436\" end=\"0:21.636\">do</span> <span begin=\"0:21.636\" end=\"0:21.756\">en</span> <span begin=\"0:21.756\" end=\"0:21.816\">pa</span><span begin=\"0:21.816\" end=\"0:22.116\">que</span><span begin=\"0:22.116\" end=\"0:22.316\">te</span></p></div></body></tt>"
        val lines = SyncedLyrics.parse(TTMLParser.toLRC(TTMLParser.parseTTML(ttml)))
        val line = lines.single()
        assertEquals("No ando en película, no ando en paquete", line.text)
        assertTrue(line.hasUsableWordTimings())
        assertEquals(8, line.words.size)
        assertEquals("ando" to 20_456L, line.words[1].text to line.words[1].startMs)
        assertEquals("paquete" to 22_316L, line.words.last().text to line.words.last().endMs)
    }
}
