package example.nucleus.viewmodels

import example.nucleus.innertube.models.AlbumItem
import example.nucleus.innertube.models.PlaylistItem
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

class LibraryPresentationTest {

    private fun album(id: String, title: String) = AlbumItem(
        browseId = id,
        playlistId = "PL$id",
        title = title,
        artists = emptyList(),
        thumbnail = "",
    )

    private fun playlist(id: String, title: String) = PlaylistItem(
        id = id,
        title = title,
        author = null,
        songCountText = null,
        thumbnail = null,
        playEndpoint = null,
        shuffleEndpoint = null,
        radioEndpoint = null,
    )

    private fun input(
        albums: List<AlbumItem> = emptyList(),
        playlists: List<PlaylistItem> = emptyList(),
        query: String = "",
        order: LibrarySortOrder = LibrarySortOrder.NAME_ASC,
        dates: Map<String, Long> = emptyMap(),
    ) = LibraryPresentationInput(
        albums = albums,
        artists = emptyList(),
        playlists = playlists,
        songs = emptyList(),
        podcasts = emptyList(),
        query = query,
        sortOrder = order,
        addedDates = dates,
    )

    @Test
    fun nameSortFiltersByQuery() = runBlocking {
        val presentation = LibraryPresentation()
        val result = presentation.prepare(
            input(
                albums = listOf(album("1", "Zebra"), album("2", "Alpha"), album("3", "Albatros")),
                query = "alb",
            ),
        )
        assertEquals(listOf("Albatros"), result.albums.map { it.title })
    }

    @Test
    fun dateSortPutsRemoteLastBothDirections() = runBlocking {
        val presentation = LibraryPresentation()
        val albums = listOf(album("old", "Old"), album("new", "New"), album("remote", "Remote"))
        val dates = mapOf("alb_old" to 1000L, "alb_new" to 2000L)

        val asc = presentation.prepare(input(albums = albums, order = LibrarySortOrder.DATE_ADDED, dates = dates))
        assertEquals(listOf("Old", "New", "Remote"), asc.albums.map { it.title })

        val desc = presentation.prepare(input(albums = albums, order = LibrarySortOrder.DATE_ADDED_DESC, dates = dates))
        assertEquals(listOf("New", "Old", "Remote"), desc.albums.map { it.title })
    }

    @Test
    fun cachedInputReturnsSameInstance() = runBlocking {
        val presentation = LibraryPresentation()
        val same = input(albums = listOf(album("1", "A")))
        val first = presentation.prepare(same)
        val second = presentation.prepare(same)
        assertSame(first, second)
    }

    @Test
    fun playlistsSortByName() = runBlocking {
        val presentation = LibraryPresentation()
        val result = presentation.prepare(
            input(
                playlists = listOf(playlist("2", "Beta"), playlist("1", "Alpha")),
                order = LibrarySortOrder.NAME_DESC,
            ),
        )
        assertEquals(listOf("Beta", "Alpha"), result.playlists.map { it.title })
    }
}
