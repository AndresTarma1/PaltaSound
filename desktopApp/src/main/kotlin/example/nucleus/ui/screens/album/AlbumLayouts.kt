package example.nucleus.ui.screens.album
import example.nucleus.ui.themes.contentSpring
import example.nucleus.ui.themes.uiSpring
import example.nucleus.utils.LocalAnimationsEnabled

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Explicit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import example.nucleus.ui.components.dialogs.DownloadConfirmationDialog
import example.nucleus.navigation.ScreenConfig
import example.nucleus.ui.components.context.isBrowsableArtistId
import example.nucleus.ui.components.layout.AppVerticalScrollbar
import example.nucleus.ui.components.layout.VerticalScrollEdgeFades
import example.nucleus.ui.components.layout.appScrollContentPadding
import example.nucleus.ui.themes.LocalContentEndInset
import example.nucleus.ui.themes.LocalContentStartInset
import example.nucleus.ui.components.LoadingMoreSongsItem
import example.nucleus.ui.components.images.MusicPlayerImage
import example.nucleus.ui.helpers.albumCoverElement
import example.nucleus.ui.components.images.PlaceholderType
import example.nucleus.ui.utils.circleAwareShape
import example.nucleus.ui.screens.playlist.MultiSongSelectionBar
import example.nucleus.ui.screens.playlist.SongListItem
import example.nucleus.ui.screens.shared.SectionGridItem
import example.nucleus.ui.components.layout.HorizontalScrollableRow
import example.nucleus.ui.screens.shared.CollectionCompactBreakpoint
import example.nucleus.ui.screens.shared.CollectionAmbientWash
import example.nucleus.ui.screens.shared.CollectionCompactCoverSize
import example.nucleus.ui.screens.shared.CollectionDescription
import example.nucleus.ui.screens.shared.CollectionHeroActionRow
import example.nucleus.ui.screens.shared.CollectionListHeader
import example.nucleus.ui.screens.shared.CollectionStickyHeaderBar
import example.nucleus.ui.screens.shared.CollectionWideCoverSize
import example.nucleus.ui.screens.shared.CollectionWideGap
import example.nucleus.ui.screens.shared.CollectionWideHeroWidth
import example.nucleus.ui.screens.shared.CollectionWidePaddingBottom
import example.nucleus.ui.screens.shared.CollectionWidePaddingStart
import example.nucleus.ui.screens.shared.CollectionWidePaddingTop
import example.nucleus.ui.screens.shared.calculateTotalDuration
import example.nucleus.ui.themes.AppShapes
import example.nucleus.ui.themes.collectionTitle
import example.nucleus.ui.themes.ctaLabel
import example.nucleus.utils.LocalDownloadViewModel
import example.nucleus.utils.LocalPlayerViewModel
import example.nucleus.innertube.models.SongItem
import example.nucleus.innertube.pages.AlbumPage
import example.nucleus.generated.resources.Res
import example.nucleus.generated.resources.*
import org.jetbrains.compose.resources.stringResource


@Composable
internal fun AlbumScreenLayout(
    albumPage: AlbumPage,
    state: AlbumScreenState,
    actions: AlbumScreenActions,
) {
    val playerViewModel = LocalPlayerViewModel.current
    val downloadViewModel = LocalDownloadViewModel.current
    val onSurfaceColor = MaterialTheme.colorScheme.onSurface
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant

    val songIds = remember(state.songs) { state.songs.map { it.id } }
    val isFullyDownloadedState = remember(songIds, downloadViewModel) {
        downloadViewModel.isFullyDownloadedFlow(songIds)
    }.collectAsState(initial = false)
    val isAnyDownloadingState = remember(songIds, downloadViewModel) {
        downloadViewModel.isAnyDownloadingFlow(songIds)
    }.collectAsState(initial = false)

    var showDeleteDialog by remember { mutableStateOf(false) }

    val onDownloadClick = {
        if (isFullyDownloadedState.value) {
            showDeleteDialog = true
        } else if (!isAnyDownloadingState.value) {
            downloadViewModel.downloadAll(state.songs)
        }
    }

    if (showDeleteDialog) {
        DownloadConfirmationDialog(
            onConfirm = {
                downloadViewModel.removeDownloads(songIds)
            },
            onDismiss = { showDeleteDialog = false }
        )
    }

    val controls = AlbumInfoPanelControls(
        isSaved = state.isSaved,
        isSaving = state.isSaving,
        isLoadingForPlay = state.isLoadingForPlay,
    )

    // Estado de selección múltiple
    var selectedSongIds by remember(state.songs) { mutableStateOf<Set<String>>(emptySet()) }
    val selectedSongs = remember(state.songs, selectedSongIds) {
        state.songs.filter { it.id in selectedSongIds }
    }
    val onSelectionChange: (String, Boolean) -> Unit = { id, selected ->
        selectedSongIds = if (selected) selectedSongIds + id else selectedSongIds - id
    }
    val onClearSelection = { selectedSongIds = emptySet<String>() }
    val onSongClick: (Int) -> Unit = { index ->
        if (selectedSongIds.isNotEmpty()) {
            selectedSongIds = if (state.songs[index].id in selectedSongIds) {
                selectedSongIds - state.songs[index].id
            } else {
                selectedSongIds + state.songs[index].id
            }
        } else {
            playerViewModel.playAlbum(state.songs, index, albumPage.album.browseId, albumPage.album.title)
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        if (maxWidth < CollectionCompactBreakpoint) {
            AlbumCompactLayout(
                albumPage = albumPage,
                songs = state.songs,
                hasMore = state.hasMore,
                controls = controls,
                isAnyDownloading = isAnyDownloadingState.value,
                isFullyDownloaded = isFullyDownloadedState.value,
                onDownloadClick = onDownloadClick,
                selectedSongIds = selectedSongIds,
                selectedSongs = selectedSongs,
                onSelectionChange = onSelectionChange,
                onClearSelection = onClearSelection,
                onSurfaceColor = onSurfaceColor,
                onSurfaceVariant = onSurfaceVariant,
                onLoadMore = actions.onLoadMore,
                onSongClick = onSongClick,
                onToggleSave = actions.onToggleSave,
                onPlayAll = actions.onPlayAll,
                onShuffle = actions.onShuffle,
                onNavigate = actions.onNavigate,
            )
        } else {
            AlbumWideLayout(
                albumPage = albumPage,
                songs = state.songs,
                hasMore = state.hasMore,
                controls = controls,
                isAnyDownloading = isAnyDownloadingState.value,
                isFullyDownloaded = isFullyDownloadedState.value,
                onDownloadClick = onDownloadClick,
                selectedSongIds = selectedSongIds,
                selectedSongs = selectedSongs,
                onSelectionChange = onSelectionChange,
                onClearSelection = onClearSelection,
                onSurfaceColor = onSurfaceColor,
                onSurfaceVariant = onSurfaceVariant,
                onLoadMore = actions.onLoadMore,
                onSongClick = onSongClick,
                onToggleSave = actions.onToggleSave,
                onPlayAll = actions.onPlayAll,
                onShuffle = actions.onShuffle,
                onNavigate = actions.onNavigate,
            )
        }
    }
}


@Composable
internal fun AlbumWideLayout(
    albumPage: AlbumPage,
    songs: List<SongItem>,
    hasMore: Boolean,
    controls: AlbumInfoPanelControls,
    isAnyDownloading: Boolean,
    isFullyDownloaded: Boolean,
    onDownloadClick: () -> Unit,
    selectedSongIds: Set<String>,
    selectedSongs: List<SongItem>,
    onSelectionChange: (String, Boolean) -> Unit,
    onClearSelection: () -> Unit,
    onSurfaceColor: Color,
    onSurfaceVariant: Color,
    onLoadMore: () -> Unit,
    onSongClick: (index: Int) -> Unit,
    onToggleSave: () -> Unit,
    onPlayAll: () -> Unit,
    onShuffle: () -> Unit,
    onNavigate: (ScreenConfig) -> Unit,
) {
    val listState = rememberLazyListState()
    val railStartInset = LocalContentStartInset.current
    val railEndInset = LocalContentEndInset.current

    // Scrollbar al borde derecho de la pantalla (misma geometría que playlist).
    Box(Modifier.fillMaxSize()) {
        // Resplandor a pantalla completa detrás de todo: se expande en
        // horizontal desde el panel (wide).

        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    start = CollectionWidePaddingStart + railStartInset,
                    end = railEndInset,
                    top = CollectionWidePaddingTop,
                    bottom = CollectionWidePaddingBottom,
                ),
            horizontalArrangement = Arrangement.spacedBy(CollectionWideGap),
        ) {
            Column(
                modifier = Modifier
                    .width(CollectionWideHeroWidth)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                AlbumInfoPanel(
                    albumPage = albumPage,
                    songs = songs,
                    onSurfaceColor = onSurfaceColor,
                    onSurfaceVariant = onSurfaceVariant,
                    coverSize = CollectionWideCoverSize,
                    controls = controls,
                    isAnyDownloading = isAnyDownloading,
                    isFullyDownloaded = isFullyDownloaded,
                    onDownloadClick = onDownloadClick,
                    onToggleSave = onToggleSave,
                    onPlayAll = onPlayAll,
                    onShuffle = onShuffle,
                    onNavigate = onNavigate,
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                CollectionListHeader(
                    songCountText = stringResource(
                        Res.string.songs_duration,
                        songs.size,
                        calculateTotalDuration(songs),
                    ),
                )
                AlbumSongList(
                    onNavigate = onNavigate,
                    modifier = Modifier.weight(1f),
                    listState = listState,
                    songs = songs,
                    otherVersions = albumPage.otherVersions,
                    relatedSections = albumPage.sections,
                    hasMore = hasMore,
                    selectedSongIds = selectedSongIds,
                    onSelectionChange = onSelectionChange,
                    onClearSelection = onClearSelection,
                    selectedSongs = selectedSongs,
                    onLoadMore = onLoadMore,
                    onSongClick = onSongClick,
                )
            }
        }

        AppVerticalScrollbar(
            state = listState,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight(),
        )
    }
}


@Composable
internal fun AlbumCompactLayout(
    albumPage: AlbumPage,
    songs: List<SongItem>,
    hasMore: Boolean,
    controls: AlbumInfoPanelControls,
    isAnyDownloading: Boolean,
    isFullyDownloaded: Boolean,
    onDownloadClick: () -> Unit,
    selectedSongIds: Set<String>,
    selectedSongs: List<SongItem>,
    onSelectionChange: (String, Boolean) -> Unit,
    onClearSelection: () -> Unit,
    onSurfaceColor: Color,
    onSurfaceVariant: Color,
    onLoadMore: () -> Unit,
    onSongClick: (index: Int) -> Unit,
    onToggleSave: () -> Unit,
    onPlayAll: () -> Unit,
    onShuffle: () -> Unit,
    onNavigate: (ScreenConfig) -> Unit,
) {
    Box(Modifier.fillMaxSize()) {
        val lazyColumnState = rememberLazyListState()

        val showStickHeader by remember {
            derivedStateOf { lazyColumnState.firstVisibleItemIndex > 0 }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = lazyColumnState,
            contentPadding = appScrollContentPadding(
                bottom = if (selectedSongIds.isNotEmpty()) 72.dp else 24.dp,
            ),
        ) {
            if (showStickHeader) {
                stickyHeader {
                    CollectionStickyHeaderBar(
                        title = albumPage.album.title,
                        onPlayClick = onPlayAll,
                        playContentDescription = stringResource(Res.string.cd_play),
                    )
                }
            }

            // Info panel sin scroll propio: se desplaza con la Column
            item {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Spacer(Modifier.height(16.dp))
                    AlbumInfoPanel(
                        albumPage = albumPage,
                        songs = songs,
                        onSurfaceColor = onSurfaceColor,
                        onSurfaceVariant = onSurfaceVariant,
                        coverSize = CollectionCompactCoverSize,
                        controls = controls,
                        isAnyDownloading = isAnyDownloading,
                        isFullyDownloaded = isFullyDownloaded,
                        onDownloadClick = onDownloadClick,
                        onToggleSave = onToggleSave,
                        onPlayAll = onPlayAll,
                        onShuffle = onShuffle,
                        onNavigate = onNavigate,
                    )
                    Spacer(Modifier.height(12.dp))
                }
            }

            item(key = "album_list_header") {
                CollectionListHeader(
                    songCountText = stringResource(
                        Res.string.songs_duration,
                        songs.size,
                        calculateTotalDuration(songs),
                    ),
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
            }

            itemsIndexed(songs, key = { _, song -> song.id }) { index, song ->
                var rowFocused by remember { mutableStateOf(false) }
                SongListItem(
                    albumIndex = index + 1,
                    song = song,
                    onPlay = { onSongClick(index) },
                    onGoToArtist = { onNavigate(ScreenConfig.Artist(it)) },
                    onGoToAlbum = { onNavigate(ScreenConfig.collection(it)) },
                    isSelected = song.id in selectedSongIds,
                    selectionMode = selectedSongIds.isNotEmpty(),
                    onSelectionChange = { selected ->
                        onSelectionChange(song.id, selected)
                    },
                    isLocalPlaylist = false,
                    onRemoveFromPlaylist = null,
                    onFocusChange = { rowFocused = it },
                    modifier = Modifier.animateItem(
                        placementSpec = if (rowFocused) null
                        else uiSpring(LocalAnimationsEnabled.current) { contentSpring() }
                    )
                )
                if (index < songs.lastIndex) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.15f),
                        modifier = Modifier.padding(start = 48.dp)
                    )
                }
            }

            if (hasMore) item { LoadingMoreSongsItem(onLoadMore = onLoadMore) }
            if (albumPage.sections.isNotEmpty()) {
                albumPage.sections.forEachIndexed { sectionIndex, section ->
                    item(key = "album_section_$sectionIndex") {
                        AlbumRelatedSection(title = section.title, items = section.items, onNavigate = onNavigate)
                    }
                }
            } else if (albumPage.otherVersions.isNotEmpty()) {
                item(key = "album_other_versions") {
                    AlbumOtherVersionsSection(otherVersions = albumPage.otherVersions, onNavigate = onNavigate)
                }
            }
        }

        VerticalScrollEdgeFades(
            state = lazyColumnState,
            topFadeEnabled = !showStickHeader,
        )
        AppVerticalScrollbar(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight(),
            state = lazyColumnState,
        )

        MultiSongSelectionBar(
            selectedSongs = selectedSongs,
            allSongIds = songs.map { it.id },
            isLocalPlaylist = false,
            onClearSelection = onClearSelection,
            onSelectAll = { songs.forEach { onSelectionChange(it.id, true) } },
            onRemoveFromPlaylist = null,
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }
}


@Composable
private fun AlbumSongList(
    onNavigate: (ScreenConfig) -> Unit,
    modifier: Modifier,
    listState: LazyListState,
    songs: List<SongItem>,
    otherVersions: List<example.nucleus.innertube.models.AlbumItem> = emptyList(),
    relatedSections: List<example.nucleus.innertube.pages.AlbumSection> = emptyList(),
    hasMore: Boolean,
    selectedSongIds: Set<String>,
    onSelectionChange: (String, Boolean) -> Unit,
    onClearSelection: () -> Unit,
    selectedSongs: List<SongItem>,
    onLoadMore: () -> Unit,
    onSongClick: (index: Int) -> Unit,
) {
    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = appScrollContentPadding(
                bottom = if (selectedSongIds.isNotEmpty()) 72.dp else 24.dp,
                // El Row padre de AlbumWideLayout ya consume railStart/railEnd.
                includeRailInset = false,
            ),
        ) {
            itemsIndexed(songs, key = { _, song -> song.id }) { index, song ->
                var rowFocused by remember { mutableStateOf(false) }
                SongListItem(
                    albumIndex = index + 1,
                    song = song,
                    onPlay = { onSongClick(index) },
                    onGoToArtist = { onNavigate(ScreenConfig.Artist(it)) },
                    onGoToAlbum = { onNavigate(ScreenConfig.collection(it)) },
                    isSelected = song.id in selectedSongIds,
                    selectionMode = selectedSongIds.isNotEmpty(),
                    onSelectionChange = { selected ->
                        onSelectionChange(song.id, selected)
                    },
                    isLocalPlaylist = false,
                    onRemoveFromPlaylist = null,
                    onFocusChange = { rowFocused = it },
                    modifier = Modifier.animateItem(
                        placementSpec = if (rowFocused) null
                        else uiSpring(LocalAnimationsEnabled.current) { contentSpring() },
                    ),
                )
                if (index < songs.lastIndex) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.15f),
                        modifier = Modifier.padding(start = 48.dp),
                    )
                }
            }

            if (hasMore) item { LoadingMoreSongsItem(onLoadMore = onLoadMore) }
            if (relatedSections.isNotEmpty()) {
                relatedSections.forEachIndexed { sectionIndex, section ->
                    item(key = "album_section_$sectionIndex") {
                        AlbumRelatedSection(title = section.title, items = section.items, onNavigate = onNavigate)
                    }
                }
            } else if (otherVersions.isNotEmpty()) {
                item(key = "album_other_versions") {
                    AlbumOtherVersionsSection(otherVersions = otherVersions, onNavigate = onNavigate)
                }
            }
        }

        VerticalScrollEdgeFades(state = listState)
        MultiSongSelectionBar(
            selectedSongs = selectedSongs,
            allSongIds = songs.map { it.id },
            isLocalPlaylist = false,
            onClearSelection = onClearSelection,
            onSelectAll = { songs.forEach { onSelectionChange(it.id, true) } },
            onRemoveFromPlaylist = null,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}


@Composable
private fun AlbumRelatedSection(
    title: String,
    items: List<example.nucleus.innertube.models.YTItem>,
    onNavigate: (ScreenConfig) -> Unit,
) {
    val playerViewModel = LocalPlayerViewModel.current
    Column(modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp)) {
        if (title.isNotBlank()) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMediumEmphasized,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }
        HorizontalScrollableRow(
            state = rememberLazyListState(),
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(items, key = { it.id }) { item ->
                SectionGridItem(item = item, onNavigate = onNavigate, playerViewModel = playerViewModel)
            }
        }
    }
}

@Composable
private fun AlbumOtherVersionsSection(
    otherVersions: List<example.nucleus.innertube.models.AlbumItem>,
    onNavigate: (ScreenConfig) -> Unit,
) {
    AlbumRelatedSection(
        title = stringResource(Res.string.other_versions),
        items = otherVersions,
        onNavigate = onNavigate,
    )
}

internal data class AlbumInfoPanelControls(
    val isSaved: Boolean,
    val isSaving: Boolean,
    val isLoadingForPlay: Boolean,
)

@Composable
internal fun AlbumInfoPanel(
    albumPage: AlbumPage,
    songs: List<SongItem>,
    onSurfaceColor: Color,
    onSurfaceVariant: Color,
    coverSize: Dp,
    controls: AlbumInfoPanelControls,
    isAnyDownloading: Boolean,
    isFullyDownloaded: Boolean,
    onDownloadClick: () -> Unit,
    onToggleSave: () -> Unit,
    onPlayAll: () -> Unit,
    onShuffle: () -> Unit,
    onNavigate: (ScreenConfig) -> Unit,
) {
    val firstArtist = albumPage.album.artists?.firstOrNull()
    val firstArtistBrowsable = firstArtist?.id.isBrowsableArtistId()

    if (firstArtist != null) {
        Surface(
            shape = AppShapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier
                .clip(AppShapes.extraLarge)
                .clickable(enabled = firstArtistBrowsable) {
                    firstArtist.id?.takeIf { it.isBrowsableArtistId() }?.let { onNavigate(ScreenConfig.Artist(it)) }
                }
                .pointerHoverIcon(if (firstArtistBrowsable) PointerIcon.Hand else PointerIcon.Default)
        ) {
            Row(
                modifier = Modifier.padding(start = 6.dp, end = 14.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                    contentAlignment = Alignment.Center,
                ) {
                    MusicPlayerImage(
                        url = albumPage.artistAvatarUrl,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        shape = CircleShape,
                        placeholderType = PlaceholderType.ARTIST,
                        iconSize = 16.dp,
                        contentScale = ContentScale.Crop,
                        isLowRes = true,
                    )
                }
                Text(
                    text = firstArtist.name,
                    style = MaterialTheme.typography.ctaLabel,
                    color = onSurfaceColor,
                )
            }
        }
    }

    Spacer(Modifier.height(16.dp))

    Card(
        modifier = Modifier
            .albumCoverElement(albumPage.album.browseId)
            .size(coverSize)
            .shadow(16.dp, AppShapes.xLarge, clip = false),
        shape = AppShapes.xLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        MusicPlayerImage(
            url = albumPage.album.thumbnail,
            contentDescription = albumPage.album.title,
            modifier = Modifier.fillMaxSize(),
            placeholderType = PlaceholderType.ALBUM,
            contentScale = ContentScale.Crop,
            iconSize = coverSize * 0.33f,
        )
    }

    Spacer(Modifier.height(22.dp))

    Text(
        text = albumPage.album.title,
        style = MaterialTheme.typography.collectionTitle,
        textAlign = TextAlign.Center,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        color = onSurfaceColor,
        modifier = Modifier.padding(horizontal = 16.dp),
    )

    Spacer(Modifier.height(6.dp))

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (albumPage.album.explicit) {
            Icon(Icons.Default.Explicit, null, modifier = Modifier.size(16.dp), tint = onSurfaceVariant)
            Spacer(Modifier.width(4.dp))
        }
        Text(
            "${stringResource(Res.string.album_label)} • ${albumPage.album.year ?: ""}",
            style = MaterialTheme.typography.bodyMedium,
            color = onSurfaceVariant
        )
    }

    if (!albumPage.description.isNullOrBlank()) {
        Spacer(Modifier.height(10.dp))
        CollectionDescription(albumPage.description)
        Spacer(Modifier.height(20.dp))
    } else {
        Spacer(Modifier.height(28.dp))
    }

    CollectionHeroActionRow(
        isSaved = controls.isSaved,
        isSaving = controls.isSaving,
        onToggleSave = onToggleSave,
        isLoadingForPlay = controls.isLoadingForPlay,
        onPlay = onPlayAll,
        onShuffle = onShuffle,
        isDownloading = isAnyDownloading,
        isFullyDownloaded = isFullyDownloaded,
        onDownloadClick = onDownloadClick,
    )
}
