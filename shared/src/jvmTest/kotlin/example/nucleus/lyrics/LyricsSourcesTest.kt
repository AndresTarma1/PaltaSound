package example.nucleus.lyrics

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LyricsSourcesTest {
    @Test
    fun preferredOrderSurvivesAndNewSourcesLandNearTheirDefaultNeighbours() {
        val saved = listOf(LyricsSource.UNISON, LyricsSource.LRCLIB)
        val order = normalizeLyricsSourceOrder(saved)
        assertEquals(LyricsSource.entries.toSet(), order.toSet())
        assertTrue(order.indexOf(LyricsSource.UNISON) < order.indexOf(LyricsSource.LRCLIB))
        assertEquals(LyricsSource.BETTER_LYRICS, order.first())
        assertEquals(LyricsSource.GENIUS, order.last())
    }

    @Test
    fun matchingAcceptsDecoratedTitlesAndSharedArtistsButRejectsLongDrift() {
        assertTrue(
            lyricsQueryMatches(
                queryTitle = "Bohemian Rhapsody - Remastered 2011",
                queryArtist = "Queen, David Bowie",
                queryDurationSeconds = 355,
                candidateTitle = "Bohemian Rhapsody",
                candidateArtist = "Queen",
                candidateDurationSeconds = 357,
            ),
        )
        assertFalse(
            lyricsQueryMatches(
                queryTitle = "Bohemian Rhapsody",
                queryArtist = "Queen",
                queryDurationSeconds = 355,
                candidateTitle = "Bohemian Rhapsody",
                candidateArtist = "Queen",
                candidateDurationSeconds = 420,
            ),
        )
        assertFalse(lyricsNamesAlike("Bohemian Rhapsody", "Another Song"))
        assertTrue(lyricsArtistsAlike("Queen, Adam Lambert", "Queen"))
        assertTrue(lyricsNamesAlike("[Intro]", "(Intro)"))
    }
}
