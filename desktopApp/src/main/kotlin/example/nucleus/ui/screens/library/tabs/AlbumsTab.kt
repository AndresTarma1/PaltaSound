package example.nucleus.ui.screens.library.tabs

import androidx.compose.foundation.layout.Arrangement
import example.nucleus.generated.resources.Res
import example.nucleus.generated.resources.*
import org.jetbrains.compose.resources.stringResource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import example.nucleus.navigation.ScreenConfig
import example.nucleus.ui.components.ItemContentSource
import example.nucleus.ui.components.MediaGridItem
import example.nucleus.utils.copyTextToClipboard
import example.nucleus.ui.components.layout.LibraryGridScrollbar
import example.nucleus.ui.components.layout.VerticalScrollEdgeFades
import example.nucleus.innertube.models.AlbumItem

@Composable
fun AlbumsTab(
    albums: List<AlbumItem>,
    ytmAlbums: List<AlbumItem> = emptyList(),
    isLoadingYtm: Boolean = false,
    onNavigate: (ScreenConfig) -> Unit,
    onRemove: (String) -> Unit,
    onQuickPlayAlbum: (browseId: String, playlistId: String?, title: String, onFallback: () -> Unit) -> Unit,
    onQuickShuffleAlbum: (browseId: String, playlistId: String?, title: String, onFallback: () -> Unit) -> Unit,
    viewMode: example.nucleus.data.repository.LibraryViewMode = example.nucleus.data.repository.LibraryViewMode.GRID,
    playerViewModel: example.nucleus.viewmodels.PlayerViewModel? = null,
    header: @Composable () -> Unit = {},
    searchQuery: String = "",
) {
    if (isLoadingYtm && ytmAlbums.isEmpty() && albums.isEmpty()) {
        Column(modifier = Modifier.fillMaxSize()) {
            LibraryLoadingHeader(header)
            LibraryGridSkeleton(count = 8)
        }
        return
    }

    // `albums` ya viene fusionado (local+remoto), filtrado y ordenado del
    // ViewModel; la lista cruda de YTM solo aporta la insignia de origen para
    // lo que aún no llegó a la lista preparada (ventana del debounce).
    val mergedAlbums = remember(albums, ytmAlbums) {
        val seenIds = mutableSetOf<String>()
        buildList {
            albums.forEach { seenIds.add(it.id); add(it to ItemContentSource.LOCAL) }
            ytmAlbums.forEach { album ->
                if (album.id !in seenIds) {
                    seenIds.add(album.id)
                    add(album to ItemContentSource.YOUTUBE)
                }
            }
        }
    }

    if (mergedAlbums.isEmpty()) {
        // Con búsqueda activa el header debe seguir visible: si no, no hay
        // forma de limpiar el filtro ni de cambiar de pestaña.
        if (searchQuery.isNotBlank()) {
            LibraryEmptyWithHeader(header, Icons.Default.Search, stringResource(Res.string.no_results), "\"$searchQuery\"")
        } else {
            LibraryEmptyWithHeader(header, Icons.Default.Album, stringResource(Res.string.no_saved_albums), stringResource(Res.string.save_albums_hint))
        }
        return
    }

    if (viewMode == example.nucleus.data.repository.LibraryViewMode.LIST && playerViewModel != null) {
        val sourcesById = remember(mergedAlbums) { mergedAlbums.associate { (a, s) -> a.id to s } }
        LibraryListRows(
            header = header,
            items = mergedAlbums.map { it.first },
            onNavigate = onNavigate,
            playerViewModel = playerViewModel,
            sourceFor = { sourcesById[it.id] ?: ItemContentSource.YOUTUBE },
            onRemoveCollection = { item ->
                (item as? example.nucleus.innertube.models.AlbumItem)?.let { onRemove(it.browseId) }
            },
        )
        return
    }

    val gridState = rememberLazyGridState()
    Box(modifier = Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Adaptive(minSize = LibraryGridMinCellWidth),
            contentPadding = libraryGridContentPadding(includeMiniPlayerInset = false),
            horizontalArrangement = Arrangement.spacedBy(LibraryGridSpacing),
            verticalArrangement = Arrangement.spacedBy(LibraryGridSpacing)
        ) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "library_header") { header() }
            items(
                items = mergedAlbums,
                key = { (album, source) -> "${source.name.lowercase()}_${album.browseId}" }
            ) { (album, source) ->
                MediaGridItem(
                    item = album,
                    onClick = { onNavigate(ScreenConfig.collection(album.browseId)) },
                    onPlay = {
                        onQuickPlayAlbum(album.browseId, album.playlistId, album.title) {
                            onNavigate(ScreenConfig.collection(album.browseId))
                        }
                    },
                    onShuffle = {
                        onQuickShuffleAlbum(album.browseId, album.playlistId, album.title) {
                            onNavigate(ScreenConfig.collection(album.browseId))
                        }
                    },
                    onShare = { copyTextToClipboard(album.shareLink) },
                    onRemove = { onRemove(album.browseId) },
                    isRemovable = source == ItemContentSource.LOCAL,
                    source = source,
                    modifier = libraryAnimatedItem()
                )
            }
            libraryBottomSpacer()
        }
        VerticalScrollEdgeFades(state = gridState)

        LibraryGridScrollbar(
            state = gridState,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
        )
    }
}


