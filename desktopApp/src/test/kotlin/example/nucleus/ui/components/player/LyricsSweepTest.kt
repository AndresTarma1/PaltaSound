package example.nucleus.ui.components.player

import androidx.compose.ui.graphics.Color
import example.nucleus.lyrics.LyricLine
import example.nucleus.lyrics.LyricWord
import example.nucleus.ui.components.artwork.ArtworkColors
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LyricsSweepTest {
    @Test
    fun softEdgeCollapsesAtWordBoundaries() {
        assertEquals(0f to 0f, lyricsSweepEdge(0f, 0.15f))
        assertEquals(1f to 1f, lyricsSweepEdge(1f, 0.15f))
        assertEquals(0.35f to 0.65f, lyricsSweepEdge(0.5f, 0.15f))
        assertEquals(0f to 0.1f, lyricsSweepEdge(0.05f, 0.15f))
    }

    @Test
    fun fastWordIsPacedInsteadOfFlashingPast() {
        val line = LyricLine(
            timeMs = 0,
            text = "slow fast slow",
            words = listOf(
                LyricWord("slow", 0, 1_000),
                LyricWord("fast", 1_000, 1_100),
                LyricWord("slow", 1_100, 2_100),
            ),
        )
        val pace = lyricsPaceLimit(listOf(line))
        assertEquals(10f, pace)

        val paced = pacedLyricsWindows(line.timeMs, line.words, pace)
        assertEquals(400L, paced[1].second - paced[1].first)
        assertTrue(paced[1].second <= line.words[1].endMs + LYRICS_PACE_LAG_MS)
    }

    @Test
    fun normalWordKeepsItsOriginalWindow() {
        val line = LyricLine(
            timeMs = 0,
            text = "Hello world",
            words = listOf(
                LyricWord("Hello", 0, 700),
                LyricWord("world", 700, 1_400),
            ),
        )
        val paced = pacedLyricsWindows(line.timeMs, line.words, lyricsPaceLimit(listOf(line)))
        assertEquals(0L to 700L, paced[0])
        assertEquals(700L to 1_400L, paced[1])
    }

    @Test
    fun wordRiseStartsWithSweepAndKeepsTravelling() {
        assertEquals(0f, lyricsWordRise(1_000, 1_200, 999f))
        assertEquals(0f, lyricsWordRise(1_000, 1_200, 1_000f))
        val early = lyricsWordRise(1_000, 1_200, 1_200f)
        val completing = lyricsWordRise(1_000, 1_200, 1_500f)
        assertEquals(1f, lyricsWordRise(1_000, 1_200, 3_000f))
        assertTrue(early > 0f && early < completing)
        assertTrue(completing < 1f)
    }

    @Test
    fun accentFromArtworkIsAdjustedOnlyWhenContrastIsLow() {
        val dark = Color(0xFF101010)
        val white = Color(0xFFF5F5F5)
        val brightArtwork = ArtworkColors(
            dominant = Color(0xFFE0A020),
            vibrant = Color(0xFFFFD24A),
            muted = Color(0xFF806020),
            darkMuted = Color(0xFF403010),
            isLight = true,
        )
        assertEquals(
            brightArtwork.vibrant,
            lyricsAccentColor(brightArtwork, Color.Red, white, dark),
        )
        val darkArtwork = brightArtwork.copy(vibrant = Color(0xFF1B1540))
        val adjusted = lyricsAccentColor(darkArtwork, Color.Red, white, dark)
        assertTrue(lyricsContrastRatio(adjusted, dark) >= LYRICS_ACCENT_CONTRAST)
        assertTrue(lyricsAccentColor(ArtworkColors.Default, Color(0xFFAA3355), white, dark) != Color.Red)
    }

    @Test
    fun flowTokensDoNotCarryTrailingSpacesIntoWrapLayout() {
        assertEquals(listOf("Hello,", "world!"), lyricsFlowTokens(listOf("Hello, ", "world!")))
        assertEquals(listOf("你好", "世界"), lyricsFlowTokens(listOf("你好", "世界")))
    }

    @Test
    fun wrappedPhraseLeadingStaysCompactWhilePhraseGapCanGrow() {
        assertEquals(27f * 1.15f, lyricsWrappedLineHeightSp(27f, 1.25f), 0.001f)
        assertEquals(27f * 1.15f, lyricsWrappedLineHeightSp(27f, 2f), 0.001f)
        assertEquals(27f, lyricsWrappedLineHeightSp(27f, 1f), 0.001f)
        assertTrue(lyricsPhraseTopPaddingSp(27f, 2f) > lyricsPhraseTopPaddingSp(27f, 1.25f))
    }

    @Test
    fun plainTokensSweepWrappedLinesInReadingOrder() {
        val tokens = lyricsPlainFlowTokens("No ando en película, no ando en paquete")
        assertEquals(listOf("No", "ando", "en", "película,", "no", "ando", "en", "paquete"), tokens)
        val fractions = lyricsPlainTokenFractions(tokens)
        assertEquals(0f, fractions.first().first)
        assertEquals(1f, fractions.last().second)
        fractions.zipWithNext().forEach { (left, right) ->
            assertTrue(left.first < left.second)
            assertTrue(left.second <= right.first)
        }
    }
}
