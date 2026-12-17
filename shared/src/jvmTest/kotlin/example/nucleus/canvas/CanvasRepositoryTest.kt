package example.nucleus.canvas

import example.nucleus.models.MediaMetadata
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CanvasRepositoryTest {
    private fun song(title: String = "Song (Official Video)") = MediaMetadata(
        id = "song-1",
        title = title,
        artists = listOf(MediaMetadata.Artist(id = "artist-1", name = "Artist")),
        duration = 180,
        album = MediaMetadata.Album(id = "album-1", title = "Album"),
        explicit = false,
    )

    @Test
    fun fallsBackToSecondProviderAndCachesHit() = runBlocking {
        var now = 1_000L
        val first = FakeProvider(CanvasSource.SPOTIFY_CANVAS) { null }
        val second = FakeProvider(CanvasSource.APPLE_MUSIC) { "https://is1-ssl.mzstatic.com/canvas.mp4" }
        val repository = CanvasRepository(listOf(first, second)) { now }

        val result = repository.resolve(song())
        assertEquals(CanvasSource.APPLE_MUSIC, result?.source)
        assertEquals("https://is1-ssl.mzstatic.com/canvas.mp4", result?.url)
        assertEquals(1, first.calls)
        assertEquals(1, second.calls)

        val cached = repository.resolve(song())
        assertEquals(result, cached)
        assertEquals(1, first.calls)
        assertEquals(1, second.calls)

        now += 30L * 24L * 3600L * 1000L + 1L
        repository.resolve(song())
        assertEquals(2, first.calls)
        assertEquals(2, second.calls)
    }

    @Test
    fun rejectsUntrustedUrlAndCachesMissFor60Seconds() = runBlocking {
        var now = 1_000L
        val bad = FakeProvider(CanvasSource.SPOTIFY_CANVAS) { "https://evil.example/canvas.mp4" }
        val repository = CanvasRepository(listOf(bad)) { now }

        assertNull(repository.resolve(song()))
        assertEquals(1, bad.calls)
        assertNull(repository.resolve(song()))
        assertEquals(1, bad.calls)

        now += 60_001L
        assertNull(repository.resolve(song()))
        assertEquals(2, bad.calls)
    }

    private class FakeProvider(
        override val source: CanvasSource,
        private val result: suspend () -> String?,
    ) : CanvasProvider {
        var calls = 0

        override suspend fun resolve(
            title: String,
            artist: String,
            primaryArtist: String,
            album: String?,
            durationMs: Long?,
            explicit: Boolean?,
        ): String? {
            calls++
            return result()
        }
    }
}
