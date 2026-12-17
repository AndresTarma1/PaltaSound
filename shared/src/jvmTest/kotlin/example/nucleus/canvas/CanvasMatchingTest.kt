package example.nucleus.canvas

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CanvasMatchingTest {
    @Test
    fun appleMatchesCleanedYouTubeTitleAndPrimaryArtist() {
        assertTrue(
            matchesAppleMusicTrack(
                title = "Song (Official Video)",
                artist = "Artist",
                album = "Album",
                foundTitle = "Song",
                foundArtist = "Artist feat. Guest",
                foundAlbum = "Album (Deluxe)",
            ),
        )
        assertFalse(
            matchesAppleMusicTrack(
                title = "Song",
                artist = "Artist",
                album = null,
                foundTitle = "Other Song",
                foundArtist = "Artist",
                foundAlbum = null,
            ),
        )
    }

    @Test
    fun spotifyMatchesPrimaryArtistAndRejectsWrongDuration() {
        assertTrue(
            matchesSpotifyTrack(
                title = "Song",
                artist = "Artist",
                album = "Album",
                durationMs = 180_000L,
                foundTitle = "Song (Remastered)",
                foundArtists = listOf("Artist", "Guest"),
                foundAlbum = "Album",
                foundDurationMs = 181_000L,
                primaryArtist = "Artist",
            ),
        )
        assertFalse(
            matchesSpotifyTrack(
                title = "Song",
                artist = "Artist",
                album = null,
                durationMs = 180_000L,
                foundTitle = "Song",
                foundArtists = listOf("Artist"),
                foundAlbum = null,
                foundDurationMs = 210_000L,
                primaryArtist = "Artist",
            ),
        )
        assertFalse(
            matchesSpotifyTrack(
                title = "Song",
                artist = "Artist",
                album = null,
                durationMs = 180_000L,
                foundTitle = "Song",
                foundArtists = listOf("Someone Else"),
                foundAlbum = null,
                foundDurationMs = 180_000L,
                primaryArtist = "Artist",
            ),
        )
    }

    @Test
    fun trustedHostsAreStrict() {
        assertTrue(isTrustedSpotifyCanvasUrl("https://canvas.scdn.co/track.mp4"))
        assertFalse(isTrustedSpotifyCanvasUrl("https://scdn.co.evil.com/track.mp4"))
        assertFalse(isTrustedSpotifyCanvasUrl("http://canvas.scdn.co/track.mp4"))
        assertFalse(isTrustedSpotifyCanvasUrl("https://canvas.scdn.co:8443/track.mp4"))
        assertTrue(isTrustedAppleArtworkUrl("https://is1-ssl.mzstatic.com/a.mp4"))
        assertTrue(isTrustedAppleArtworkUrl("https://audio-ssl.itunes.apple.com/x.m3u8"))
        assertFalse(isTrustedAppleArtworkUrl("https://evilapple.com/a.mp4"))
    }

    @Test
    fun resolvesRelativePlaylistVariant() {
        assertEquals(
            "https://example.apple.com/a/b/v.m3u8",
            resolvePlaylistUrl("https://example.apple.com/a/b/master.m3u8", "v.m3u8"),
        )
        assertEquals(
            "https://example.apple.com/root.m3u8",
            resolvePlaylistUrl("https://example.apple.com/a/b/master.m3u8", "/root.m3u8"),
        )
    }
}
