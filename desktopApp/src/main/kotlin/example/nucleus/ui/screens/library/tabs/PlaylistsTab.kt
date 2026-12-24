package example.nucleus.ui.screens.library.tabs
import example.nucleus.ui.themes.AppShapes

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import example.nucleus.navigation.ScreenConfig
import example.nucleus.ui.components.ItemContentSource
import example.nucleus.ui.components.MediaGridItem
import example.nucleus.utils.copyTextToClipboard
import example.nucleus.ui.components.exportPlaylistWithFeedback
import example.nucleus.ui.components.images.PlaceholderType
import example.nucleus.ui.components.layout.LibraryGridScrollbar
import example.nucleus.utils.LocalDownloadViewModel
import example.nucleus.viewmodels.PlayerViewModel
import example.nucleus.innertube.models.PlaylistItem
import example.nucleus.innertube.models.WatchEndpoint
import example.nucleus.innertube.models.YTItem

@Composable
fun PlaylistsTab(
    playlists: List<PlaylistItem>,
    ytmPlaylists: List<PlaylistItem> = emptyList(),
    isLoadingYtm: Boolean = false,
    onNavigate: (ScreenConfig) -> Unit,
    onRemove: (String) -> Unit,
    playerViewModel: PlayerViewModel? = null,
    header: @Composable () -> Unit = {},
    onQuickPlayPlaylist: (playlistId: String, endpoint: WatchEndpoint?, title: String, onFallback: () -> Unit) -> Unit,
    onQuickShufflePlaylist: (playlistId: String, endpoint: WatchEndpoint?, title: String, onFallback: () -> Unit) -> Unit,
    viewMode: example.nucleus.data.repository.LibraryViewMode = example.nucleus.data.repository.LibraryViewMode.GRID,
    searchQuery: String = "",
) {
    val downloadViewModel = LocalDownloadViewModel.current
    val playlistsViewModel = org.koin.compose.koinInject<example.nucleus.viewmodels.LibraryPlaylistsViewModel>()
    // Remotos que son espejo de una local ya mostrada arriba: ocultarlos para no duplicar
    // (el mirror de ytm-sync crea la playlist remota con otro id).
    val mirrorRemoteIds by playlistsViewModel.mirrorRemoteIds.collectAsState()
    val snackbar = example.nucleus.utils.LocalSnackbarHostState.current
    val scope = example.nucleus.utils.LocalSnackbarScope.current
    val downloadedSongs by downloadViewModel.downloadedSongs.collectAsState()
    val downloadedCount by downloadViewModel.downloadedCount.collectAsState()
    val fullyDownloadedAlbums by downloadViewModel.fullyDownloadedAlbums.collectAsState()
    val fullyDownloadedPlaylists by downloadViewModel.fullyDownloadedPlaylists.collectAsState()

    if (isLoadingYtm && ytmPlaylists.isEmpty() && playlists.isEmpty()) {
        // Carga unificada: la cabecera de la biblioteca sigue visible; no hay
        // una sección aparte de YouTube Music.
        Column(modifier = Modifier.fillMaxSize()) {
            LibraryLoadingHeader(header)
            LibraryGridSkeleton(count = 8)
        }
        return
    }

    // Resolved here (composable context) since remember{}'s calculation lambda below can't call
    // @Composable stringResource() itself. n_songs keeps its raw "%1$d ..." template so the count
    // can still be substituted per-item inside the list build.
    val playlistLabel = stringResource(Res.string.item_playlist)
    val downloadsLabel = stringResource(Res.string.downloads)
    val nSongsTemplate = stringResource(Res.string.n_songs)

    data class PlaylistGridEntry(
        val key: String,
        val item: YTItem? = null,
        val title: String,
        val subtitle: String,
        val thumbnailUrl: String?,
        val placeholderType: PlaceholderType,
        val shape: Shape,
        val onClick: () -> Unit,
        val onPlay: (() -> Unit)? = null,
        val onShuffle: (() -> Unit)? = null,
        val isRemovable: Boolean,
        val onRemove: () -> Unit = {},
        val source: ItemContentSource,
        val onExport: (() -> Unit)? = null,
    )

    val entryShape = AppShapes.medium

    val mergedPlaylists = remember(
        playlists,
        ytmPlaylists,
        mirrorRemoteIds,
        downloadedSongs,
        downloadedCount,
        fullyDownloadedPlaylists,
        fullyDownloadedAlbums,
    ) {
        val seenIds = mutableSetOf<String>()
        // `playlists` ya viene fusionada, filtrada y ordenada del ViewModel
        // (con debounce); el suplemento de YTM cubre la ventana del debounce y
        // respeta los espejos de playlists locales.
        buildList {
            playlists.forEach { playlist ->
                seenIds.add(playlist.id)
                add(
                    PlaylistGridEntry(
                        key = "local_${playlist.id}",
                        item = playlist,
                        title = playlist.title,
                        subtitle = playlist.songCountText ?: playlist.author?.name ?: playlistLabel,
                        thumbnailUrl = playlist.thumbnail,
                        placeholderType = PlaceholderType.PLAYLIST,
                        shape = entryShape,
                        onClick = { onNavigate(ScreenConfig.Playlist(playlist.id)) },
                        onPlay = {
                            onQuickPlayPlaylist(playlist.id, playlist.playEndpoint, playlist.title) {
                                onNavigate(ScreenConfig.Playlist(playlist.id))
                            }
                        },
                        onShuffle = {
                            onQuickShufflePlaylist(playlist.id, playlist.shuffleEndpoint ?: playlist.playEndpoint, playlist.title) {
                                onNavigate(ScreenConfig.Playlist(playlist.id))
                            }
                        },
                        isRemovable = true,
                        onRemove = { onRemove(playlist.id) },
                        source = ItemContentSource.LOCAL,
                        onExport = {
                            exportPlaylistWithFeedback(scope, snackbar) { onResult ->
                                playlistsViewModel.exportPlaylist(playlist.id, onResult)
                            }
                        },
                    )
                )
            }

            ytmPlaylists.forEach { playlist ->
                if (playlist.id !in seenIds && playlist.id !in mirrorRemoteIds) {
                    seenIds.add(playlist.id)
                    add(
                        PlaylistGridEntry(
                            key = "ytm_${playlist.id}",
                            item = playlist,
                            title = playlist.title,
                            subtitle = playlist.songCountText ?: playlist.author?.name ?: playlistLabel,
                            thumbnailUrl = playlist.thumbnail,
                            placeholderType = PlaceholderType.PLAYLIST,
                            shape = entryShape,
                            onClick = { onNavigate(ScreenConfig.Playlist(playlist.id)) },
                            onPlay = {
                                onQuickPlayPlaylist(playlist.id, playlist.playEndpoint, playlist.title) {
                                    onNavigate(ScreenConfig.Playlist(playlist.id))
                                }
                            },
                            onShuffle = {
                                onQuickShufflePlaylist(playlist.id, playlist.shuffleEndpoint ?: playlist.playEndpoint, playlist.title) {
                                    onNavigate(ScreenConfig.Playlist(playlist.id))
                                }
                            },
                            isRemovable = true,
                            onRemove = { onRemove(playlist.id) },
                            source = ItemContentSource.YOUTUBE,
                        )
                    )
                }
            }

            if (downloadedCount > 0) {
                add(
                    PlaylistGridEntry(
                        key = "downloads_all",
                        title = downloadsLabel,
                        subtitle = String.format(nSongsTemplate, downloadedCount),
                        thumbnailUrl = downloadedSongs.firstOrNull()?.thumbnail,
                        placeholderType = PlaceholderType.DOWNLOADS,
                        shape = entryShape,
                        onClick = { onNavigate(ScreenConfig.Playlist("LOCAL_DOWNLOADS")) },
                        onPlay = {
                            if (downloadedSongs.isNotEmpty()) {
                                playerViewModel?.playCustom(downloadedSongs, 0)
                            } else {
                                onNavigate(ScreenConfig.Playlist("LOCAL_DOWNLOADS"))
                            }
                        },
                        onShuffle = {
                            if (downloadedSongs.isNotEmpty()) {
                                playerViewModel?.playCustom(downloadedSongs, 0)
                                playerViewModel?.toggleShuffle()
                            } else {
                                onNavigate(ScreenConfig.Playlist("LOCAL_DOWNLOADS"))
                            }
                        },
                        isRemovable = false,
                        source = ItemContentSource.LOCAL,
                    )
                )
            }

            fullyDownloadedPlaylists.forEach { playlistInfo ->
                add(
                    PlaylistGridEntry(
                        key = "dlpl_${playlistInfo.playlistId}",
                        title = playlistInfo.playlistName,
                        subtitle = String.format(nSongsTemplate, playlistInfo.downloadedSongCount),
                        thumbnailUrl = playlistInfo.thumbnail,
                        placeholderType = PlaceholderType.PLAYLIST,
                        shape = entryShape,
                        onClick = { onNavigate(ScreenConfig.Playlist(playlistInfo.playlistId)) },
                        onPlay = {
                            onQuickPlayPlaylist(playlistInfo.playlistId, null, playlistInfo.playlistName) {
                                onNavigate(ScreenConfig.Playlist(playlistInfo.playlistId))
                            }
                        },
                        onShuffle = {
                            onQuickShufflePlaylist(playlistInfo.playlistId, null, playlistInfo.playlistName) {
                                onNavigate(ScreenConfig.Playlist(playlistInfo.playlistId))
                            }
                        },
                        isRemovable = false,
                        source = ItemContentSource.LOCAL,
                    )
                )
            }

            fullyDownloadedAlbums.forEach { albumInfo ->
                add(
                    PlaylistGridEntry(
                        key = "dlal_${albumInfo.albumId}",
                        title = albumInfo.albumName,
                        subtitle = String.format(nSongsTemplate, albumInfo.songs.size),
                        thumbnailUrl = albumInfo.thumbnail,
                        placeholderType = PlaceholderType.ALBUM,
                        shape = entryShape,
                        onClick = { onNavigate(ScreenConfig.collection(albumInfo.albumId)) },
                        isRemovable = false,
                        source = ItemContentSource.LOCAL,
                    )
                )
            }
        }
    }

    if (mergedPlaylists.isEmpty()) {
        // Con búsqueda activa el header debe seguir visible: si no, no hay
        // forma de limpiar el filtro ni de cambiar de pestaña.
        if (searchQuery.isNotBlank()) {
            LibraryEmptyWithHeader(header, Icons.Default.Search, stringResource(Res.string.no_results), "\"$searchQuery\"")
        } else {
            LibraryEmptyWithHeader(header, Icons.AutoMirrored.Filled.PlaylistPlay, stringResource(Res.string.no_saved_playlists), stringResource(Res.string.save_playlists_hint))
        }
        return
    }

    if (viewMode == example.nucleus.data.repository.LibraryViewMode.LIST && playerViewModel != null) {
        val listRows = remember(mergedPlaylists, downloadedSongs) {
            mergedPlaylists.map { entry ->
                (entry.item ?: PlaylistItem(
                    // Las filas sintéticas (descargas, playlists y álbumes completos)
                    // deben tener ids únicos; antes todas caían en LOCAL_DOWNLOADS y
                    // LazyColumn reventaba al pasar de grid a lista.
                    id = when {
                        entry.key == "downloads_all" -> "LOCAL_DOWNLOADS"
                        entry.key.startsWith("dlpl_") -> entry.key.removePrefix("dlpl_")
                        entry.key.startsWith("dlal_") -> entry.key.removePrefix("dlal_")
                        else -> entry.key
                    },
                    title = entry.title,
                    author = null,
                    songCountText = entry.subtitle,
                    thumbnail = entry.thumbnailUrl,
                    playEndpoint = null,
                    shuffleEndpoint = null,
                    radioEndpoint = null,
                )) to entry.source
            }
        }
        val sourcesById = remember(listRows) { listRows.associate { (item, source) -> item.id to source } }
        val removablePlaylistIds = remember(mergedPlaylists) {
            mergedPlaylists.filter { it.isRemovable }.mapNotNull { it.item?.id }.toSet()
        }
        LibraryListRows(
            header = header,
            items = listRows.map { it.first },
            onNavigate = onNavigate,
            playerViewModel = playerViewModel,
            sourceFor = { sourcesById[it.id] ?: ItemContentSource.YOUTUBE },
            onRemoveCollection = { item ->
                if (item is PlaylistItem && item.id in removablePlaylistIds) onRemove(item.id)
            },
        )
        return
    }

    val hasNonDownloadItems = mergedPlaylists.any {
        !it.key.startsWith("downloads_") && !it.key.startsWith("dlpl_") && !it.key.startsWith("dlal_")
    }

    key(hasNonDownloadItems) {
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
                items(items = mergedPlaylists, key = { it.key }) { entry ->
                    if (entry.item != null) {
                        MediaGridItem(
                            item = entry.item,
                            modifier = libraryAnimatedItem(),
                            onClick = entry.onClick,
                            onPlay = entry.onPlay,
                            onShuffle = entry.onShuffle,
                            onRemove = entry.onRemove,
                            isRemovable = entry.isRemovable,
                            source = entry.source,
                            onExport = entry.onExport,
                            onShare = entry.item?.let { item -> { copyTextToClipboard(item.shareLink) } },
                        )
                    } else {
                        MediaGridItem(
                            title = entry.title,
                            modifier = libraryAnimatedItem(),
                            subtitle = entry.subtitle,
                            thumbnailUrl = entry.thumbnailUrl,
                            placeholderType = entry.placeholderType,
                            shape = entry.shape,
                            onClick = entry.onClick,
                            onPlay = entry.onPlay,
                            onShuffle = entry.onShuffle,
                            onRemove = entry.onRemove,
                            isRemovable = entry.isRemovable,
                            source = entry.source,
                            onExport = entry.onExport,
                        )
                    }
                }
                libraryBottomSpacer()
            }
            LibraryGridScrollbar(
                state = gridState,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
            )
        }
    }
}

