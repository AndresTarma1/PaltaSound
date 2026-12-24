package example.nucleus.innertube.pages

import example.nucleus.innertube.YouTube
import example.nucleus.innertube.models.AlbumItem
import example.nucleus.innertube.models.Artist
import example.nucleus.innertube.models.PlaylistItem
import example.nucleus.innertube.models.PodcastItem
import example.nucleus.innertube.models.SongItem
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchFilterMatchingTest {
    private val album = AlbumItem(
        browseId = "MPREb_album",
        playlistId = "OLAK5uy_album",
        title = "Man's Best Friend",
        artists = listOf(Artist("Sabrina Carpenter", "UC_artist")),
        thumbnail = "https://example.com/album.jpg",
    )
    private val playlist = PlaylistItem(
        id = "PL_playlist",
        title = "Playlist",
        author = Artist("Author", null),
        songCountText = "20 canciones",
        thumbnail = null,
        playEndpoint = null,
        shuffleEndpoint = null,
        radioEndpoint = null,
    )
    private val podcast = PodcastItem(
        id = "MPSP_podcast",
        title = "Podcast",
        author = null,
        episodeCountText = null,
        thumbnail = null,
        playEndpoint = null,
        shuffleEndpoint = null,
    )
    private val song = SongItem(
        id = "song",
        title = "Song",
        artists = listOf(Artist("Artist", null)),
        thumbnail = "https://example.com/song.jpg",
    )

    @Test
    fun `playlist filter keeps playlists and rejects albums and podcasts`() {
        val filter = YouTube.SearchFilter.FILTER_COMMUNITY_PLAYLIST
        assertTrue(playlist.matchesSearchFilter(filter))
        assertFalse(album.matchesSearchFilter(filter))
        assertFalse(podcast.matchesSearchFilter(filter))
        assertFalse(song.matchesSearchFilter(filter))
    }

    @Test
    fun `album filter rejects playlists`() {
        val filter = YouTube.SearchFilter.FILTER_ALBUM
        assertTrue(album.matchesSearchFilter(filter))
        assertFalse(playlist.matchesSearchFilter(filter))
    }
}
