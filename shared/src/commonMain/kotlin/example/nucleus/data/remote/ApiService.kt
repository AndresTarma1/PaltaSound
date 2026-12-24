package example.nucleus.data.remote

import example.nucleus.innertube.YouTube
import example.nucleus.innertube.pages.AlbumPage
import example.nucleus.innertube.pages.ArtistPage
import example.nucleus.innertube.pages.HomePage
import example.nucleus.innertube.pages.LibraryPage
import example.nucleus.innertube.pages.PlaylistPage
import example.nucleus.innertube.pages.SearchResult
import example.nucleus.innertube.pages.SearchSummaryPage

/**
 * Capa de abstracción sobre la API de YouTube (innertube).
 * Actúa como la única fuente de datos remota de la aplicación.
 */
class ApiService {

    suspend fun getHome(params: String? = null, continuation: String? = null): Result<HomePage> {
        return if (continuation != null) {
            YouTube.home(continuation = continuation)
        } else {
            YouTube.home(params = params)
        }
    }

    suspend fun getAlbum(browseId: String): Result<AlbumPage> {
        return YouTube.album(browseId)
    }

    suspend fun getArtist(browseId: String): Result<ArtistPage> {
        return YouTube.artist(browseId)
    }

    suspend fun getPlaylist(playlistId: String): Result<PlaylistPage> {
        return YouTube.playlist(playlistId)
    }

    suspend fun search(query: String, filter: YouTube.SearchFilter): Result<SearchResult> {
        return YouTube.search(query, filter)
    }

    suspend fun searchSummary(query: String): Result<SearchSummaryPage> {
        return YouTube.searchSummary(query)
    }

    suspend fun searchSuggestions(query: String): Result<example.nucleus.innertube.models.SearchSuggestions> {
        return YouTube.searchSuggestions(query)
    }

    suspend fun searchContinuation(token: String): Result<SearchResult> {
        return YouTube.searchContinuation(token)
    }

    suspend fun getLibraryWithFilter(filter: YouTube.LibraryFilter): Result<LibraryPage> {
        return YouTube.libraryRecentActivity()
    }

    suspend fun getLibraryByBrowseId(browseId: String, tabIndex: Int = 0): Result<LibraryPage> {
        return YouTube.library(browseId, tabIndex = tabIndex)
    }
}


