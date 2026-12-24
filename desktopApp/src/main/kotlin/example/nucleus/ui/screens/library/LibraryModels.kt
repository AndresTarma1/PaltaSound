@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package example.nucleus.ui.screens.library

import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import example.nucleus.innertube.models.AlbumItem
import example.nucleus.innertube.models.ArtistItem
import example.nucleus.innertube.models.PlaylistItem
import example.nucleus.innertube.models.PodcastItem
import example.nucleus.innertube.models.SongItem
import example.nucleus.innertube.models.WatchEndpoint
import example.nucleus.data.repository.LibraryViewMode
import example.nucleus.navigation.ScreenConfig
import example.nucleus.viewmodels.LibrarySortOrder
import example.nucleus.viewmodels.LibraryTab
import example.nucleus.viewmodels.LibrarySourceFilter
import example.nucleus.viewmodels.YtmLibraryState

data class LibraryScreenState(
    val selectedTab: LibraryTab? = null,
    val searchQuery: String = "",
    val sortOrder: LibrarySortOrder = LibrarySortOrder.NAME_ASC,
    val sourceFilter: LibrarySourceFilter = LibrarySourceFilter.ALL,
    val viewMode: LibraryViewMode = LibraryViewMode.GRID,
    val songs: List<SongItem> = emptyList(),
    val albums: List<AlbumItem> = emptyList(),
    val artists: List<ArtistItem> = emptyList(),
    val playlists: List<PlaylistItem> = emptyList(),
    val podcasts: List<PodcastItem> = emptyList(),
    val ytmState: YtmLibraryState = YtmLibraryState.Idle,
    /** Fecha de guardado (epoch ms) por clave de la parrilla mixta. Ver LibraryViewModel.libraryAddedDates. */
    val addedDates: Map<String, Long> = emptyMap(),
)

data class LibraryActions(
    val onTabSelected: (LibraryTab) -> Unit,
    val onNavigate: (ScreenConfig) -> Unit,
    val onOpenStats: () -> Unit,
    val onRemoveAlbum: (String) -> Unit,
    val onRemoveArtist: (String) -> Unit,
    val onRemovePlaylist: (String) -> Unit,
    val onQuickPlayAlbum: (browseId: String, playlistId: String?, title: String, onFallback: () -> Unit) -> Unit,
    val onQuickShuffleAlbum: (browseId: String, playlistId: String?, title: String, onFallback: () -> Unit) -> Unit,
    val onQuickPlayPlaylist: (playlistId: String, endpoint: WatchEndpoint?, title: String, onFallback: () -> Unit) -> Unit,
    val onQuickShufflePlaylist: (playlistId: String, endpoint: WatchEndpoint?, title: String, onFallback: () -> Unit) -> Unit,
    val onRefreshYtm: () -> Unit,
    val onCreatePlaylist: (String) -> Unit,
    val onImportCsv: () -> Unit,
    val onSearchQueryChange: (String) -> Unit,
    val onClearSearch: () -> Unit,
    val onSortOrderChange: (LibrarySortOrder) -> Unit,
    val onSourceFilterChange: (LibrarySourceFilter) -> Unit,
    val onViewModeChange: (LibraryViewMode) -> Unit,
)
