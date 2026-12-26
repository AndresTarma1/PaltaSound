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
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import example.nucleus.navigation.ScreenConfig
import example.nucleus.ui.components.ItemContentSource
import example.nucleus.ui.components.MediaGridItem
import example.nucleus.ui.screens.shared.playArtistItem
import example.nucleus.ui.screens.shared.radioArtistItem
import example.nucleus.utils.copyTextToClipboard
import example.nucleus.ui.components.layout.LibraryGridScrollbar
import example.nucleus.ui.components.layout.VerticalScrollEdgeFades
import example.nucleus.innertube.models.ArtistItem

@Composable
fun ArtistsTab(
    artists: List<ArtistItem>,
    ytmArtists: List<ArtistItem> = emptyList(),
    isLoadingYtm: Boolean = false,
    onNavigate: (ScreenConfig) -> Unit,
    onRemove: (String) -> Unit,
    viewMode: example.nucleus.data.repository.LibraryViewMode = example.nucleus.data.repository.LibraryViewMode.GRID,
    playerViewModel: example.nucleus.viewmodels.PlayerViewModel? = null,
    header: @Composable () -> Unit = {},
    searchQuery: String = "",
) {
    if (isLoadingYtm && ytmArtists.isEmpty() && artists.isEmpty()) {
        Column(modifier = Modifier.fillMaxSize()) {
            LibraryLoadingHeader(header)
            LibraryGridSkeleton(count = 8, isCircle = true)
        }
        return
    }

    // `artists` ya viene fusionado (local+remoto), filtrado y ordenado del
    // ViewModel; la lista cruda de YTM solo aporta la insignia de origen para
    // lo que aún no llegó a la lista preparada (ventana del debounce).
    val mergedArtists = remember(artists, ytmArtists) {
        val seenIds = mutableSetOf<String>()
        buildList {
            // Perfiles fuera: no son artistas abribles (sin página ni avatar).
            artists.filterNot { it.isProfile }.forEach { seenIds.add(it.id); add(it to ItemContentSource.LOCAL) }
            ytmArtists.filterNot { it.isProfile }.forEach { artist ->
                if (artist.id !in seenIds) {
                    seenIds.add(artist.id)
                    add(artist to ItemContentSource.YOUTUBE)
                }
            }
        }
    }

    if (mergedArtists.isEmpty()) {
        // Con búsqueda activa el header debe seguir visible: si no, no hay
        // forma de limpiar el filtro ni de cambiar de pestaña.
        if (searchQuery.isNotBlank()) {
            LibraryEmptyWithHeader(header, Icons.Default.Search, stringResource(Res.string.no_results), "\"$searchQuery\"")
        } else {
            LibraryEmptyWithHeader(header, Icons.Default.Person, stringResource(Res.string.no_saved_artists), stringResource(Res.string.save_artists_hint))
        }
        return
    }

        if (viewMode == example.nucleus.data.repository.LibraryViewMode.LIST && playerViewModel != null) {
        val sourcesById = remember(mergedArtists) { mergedArtists.associate { (a, s) -> a.id to s } }
        LibraryListRows(
            header = header,
            items = mergedArtists.map { it.first },
            onNavigate = onNavigate,
            playerViewModel = playerViewModel,
            sourceFor = { sourcesById[it.id] ?: ItemContentSource.YOUTUBE },
            onRemoveCollection = { item ->
                (item as? example.nucleus.innertube.models.ArtistItem)?.let { onRemove(it.id) }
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
                items = mergedArtists,
                key = { (artist, source) -> "${source.name.lowercase()}_${artist.id}" }
            ) { (artist, source) ->
                MediaGridItem(
                    item = artist,
                    modifier = libraryAnimatedItem(),
                    onClick = { if (!artist.isProfile) onNavigate(ScreenConfig.Artist(artist.id)) },
                    onPlay = playerViewModel?.let { vm ->
                        { playArtistItem(artist, vm) { if (!artist.isProfile) onNavigate(ScreenConfig.Artist(artist.id)) } }
                    },
                    onShuffle = playerViewModel?.let { vm ->
                        { playArtistItem(artist, vm, shuffle = true) { if (!artist.isProfile) onNavigate(ScreenConfig.Artist(artist.id)) } }
                    },
                    onRadio = playerViewModel?.let { vm ->
                        { radioArtistItem(artist, vm) { if (!artist.isProfile) onNavigate(ScreenConfig.Artist(artist.id)) } }
                    },
                    onShare = { copyTextToClipboard(artist.shareLink) },
                    onRemove = { onRemove(artist.id) },
                    isRemovable = source == ItemContentSource.LOCAL,
                    source = source,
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
