package example.nucleus.ui.screens.playlist

import example.nucleus.ui.themes.contentSpring
import example.nucleus.ui.themes.uiSpring
import example.nucleus.utils.LocalAnimationsEnabled

import example.nucleus.ui.components.common.PButtonIcon
import example.nucleus.ui.components.common.PButtonTonal

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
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
import example.nucleus.navigation.ScreenConfig
import example.nucleus.ui.components.LoadingMoreSongsItem
import example.nucleus.ui.components.images.MusicPlayerImage
import example.nucleus.ui.components.images.PlaceholderType
import example.nucleus.ui.components.dialogs.DownloadConfirmationDialog
import example.nucleus.ui.components.layout.AppVerticalScrollbar
import example.nucleus.ui.components.layout.VerticalScrollEdgeFades
import example.nucleus.ui.components.layout.appScrollContentPadding
import example.nucleus.ui.helpers.playlistCoverElement
import example.nucleus.ui.themes.LocalContentEndInset
import example.nucleus.ui.themes.LocalContentStartInset
import example.nucleus.ui.screens.PlaylistActions
import example.nucleus.ui.screens.PlaylistScreenState
import example.nucleus.ui.screens.shared.CollectionCompactBreakpoint
import example.nucleus.ui.screens.shared.CollectionAmbientWash
import example.nucleus.ui.screens.shared.CollectionCompactCoverSize
import example.nucleus.ui.screens.shared.CollectionDescription
import example.nucleus.ui.screens.shared.CollectionHeroActionRow
import example.nucleus.ui.screens.shared.CollectionListHeader
import example.nucleus.ui.screens.shared.CollectionHeroIconButton
import example.nucleus.ui.screens.shared.CollectionStickyHeaderBar
import example.nucleus.ui.screens.shared.CollectionWideCoverSize
import example.nucleus.ui.screens.shared.CollectionWideGap
import example.nucleus.ui.screens.shared.CollectionWideHeroWidth
import example.nucleus.ui.screens.shared.CollectionWidePaddingBottom
import example.nucleus.ui.screens.shared.CollectionWidePaddingStart
import example.nucleus.ui.screens.shared.CollectionWidePaddingTop
import example.nucleus.ui.utils.circleAwareShape
import example.nucleus.ui.themes.AppShapes
import example.nucleus.ui.themes.collectionTitle
import example.nucleus.ui.themes.ctaLabel
import example.nucleus.utils.LocalDownloadViewModel
import example.nucleus.innertube.models.SongItem
import example.nucleus.ui.components.menu.AppMenu
import example.nucleus.viewmodels.PlaylistSortMode
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import example.nucleus.innertube.pages.PlaylistPage
import example.nucleus.generated.resources.Res
import example.nucleus.generated.resources.*
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun PlaylistLayout(
    playlistPage: PlaylistPage,
    state: PlaylistScreenState,
    actions: PlaylistActions
) {
    val downloadViewModel = LocalDownloadViewModel.current

    val songIds = remember(state.songs) { state.songs.map { it.id } }

    val isAnyDownloading by remember(songIds, downloadViewModel) {
        downloadViewModel.isAnyDownloadingFlow(songIds)
    }.collectAsState(initial = false)

    val isFullyDownloaded by remember(songIds, downloadViewModel) {
        downloadViewModel.isFullyDownloadedFlow(songIds)
    }.collectAsState(initial = false)

    var showDeleteDialog by remember { mutableStateOf(false) }
    var selectedSongIds by remember(state.songs) { mutableStateOf<Set<String>>(emptySet()) }
    val selectedSongs = remember(state.songs, selectedSongIds) {
        state.songs.filter { it.id in selectedSongIds }
    }

    if (showDeleteDialog) {
        DownloadConfirmationDialog(
            onConfirm = { downloadViewModel.removeDownloads(songIds) },
            onDismiss = { showDeleteDialog = false }
        )
    }

    val onDownloadClick = {
        val isDownloadsPlaylist = playlistPage.playlist.id == "LOCAL_DOWNLOADS"
        if (isFullyDownloaded && !isDownloadsPlaylist) showDeleteDialog = true
        else if (!isAnyDownloading) actions.onDownloadPlaylist()
    }

    val controls = PlaylistInfoPanelControls(
        isSaved = state.isSaved,
        isSaving = state.isSaving,
        isLoadingForPlay = state.isLoadingForPlay,
        syncBadge = state.syncBadge,
        autoSyncEnabled = state.autoSyncEnabled,
        showAutoSync = state.showAutoSync,
        onToggleAutoSync = actions.onToggleAutoSync,
        canRename = state.canRename,
        showSettings = state.showSettings,
        sortMode = state.sortMode,
        onSortChange = actions.onSortChange,
    )

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        if (maxWidth < CollectionCompactBreakpoint) {
            PlaylistCompactLayout(
                playlistPage = playlistPage,
                state = state,
                actions = actions,
                controls = controls,
                selectedSongIds = selectedSongIds,
                selectedSongs = selectedSongs,
                isAnyDownloading = { isAnyDownloading },
                isFullyDownloaded = { isFullyDownloaded },
                onDownloadClick = onDownloadClick,
                onSelectionChange = { id, selected ->
                    selectedSongIds = if (selected) selectedSongIds + id else selectedSongIds - id
                },
                onClearSelection = { selectedSongIds = emptySet() },
                onSongPlay = { index -> actions.onPlaySong(index) }
            )
        } else {
            PlaylistWideLayout(
                playlistPage = playlistPage,
                state = state,
                actions = actions,
                controls = controls,
                selectedSongIds = selectedSongIds,
                selectedSongs = selectedSongs,
                isAnyDownloading = { isAnyDownloading },
                isFullyDownloaded = { isFullyDownloaded },
                onDownloadClick = onDownloadClick,
                onSelectionChange = { id, selected ->
                    selectedSongIds = if (selected) selectedSongIds + id else selectedSongIds - id
                },
                onClearSelection = { selectedSongIds = emptySet() },
                onSongPlay = { index -> actions.onPlaySong(index) }
            )
        }
    }
}

@Composable
internal fun PlaylistWideLayout(
    playlistPage: PlaylistPage,
    state: PlaylistScreenState,
    actions: PlaylistActions,
    controls: PlaylistInfoPanelControls,
    selectedSongIds: Set<String>,
    selectedSongs: List<SongItem>,
    isAnyDownloading: () -> Boolean,
    isFullyDownloaded: () -> Boolean,
    onDownloadClick: () -> Unit,
    onSelectionChange: (String, Boolean) -> Unit,
    onClearSelection: () -> Unit,
    onSongPlay: (Int) -> Unit,
) {
    val listState = rememberLazyListState()
    val railStartInset = LocalContentStartInset.current
    val railEndInset = LocalContentEndInset.current

    // Scrollbar anclado al borde derecho de la pantalla (no al final de la columna de la lista).
    Box(Modifier.fillMaxSize()) {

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
                PlaylistInfoPanel(
                    playlistPage = playlistPage,
                    coverSize = CollectionWideCoverSize,
                    controls = controls,
                    actions = actions,
                    isDownloadingAny = isAnyDownloading,
                    isFullyDownloaded = isFullyDownloaded,
                    onDownloadClick = onDownloadClick,
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                CollectionListHeader(
                    songCountText = stringResource(Res.string.n_songs, state.songs.size),
                    trailing = {
                        if (controls.onSortChange != null) {
                            PlaylistSortButton(
                                sortMode = controls.sortMode,
                                onSortChange = controls.onSortChange
                            )
                        }
                    },
                )
                PlaylistSongList(
                    modifier = Modifier.weight(1f),
                    listState = listState,
                    state = state,
                    selectedSongIds = selectedSongIds,
                    selectedSongs = selectedSongs,
                    actions = actions,
                    onSelectionChange = onSelectionChange,
                    onClearSelection = onClearSelection,
                    onSongPlay = onSongPlay,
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
internal fun PlaylistCompactLayout(
    playlistPage: PlaylistPage,
    state: PlaylistScreenState,
    actions: PlaylistActions,
    controls: PlaylistInfoPanelControls,
    selectedSongIds: Set<String>,
    selectedSongs: List<SongItem>,
    isAnyDownloading: () -> Boolean,
    isFullyDownloaded: () -> Boolean,
    onDownloadClick: () -> Unit,
    onSelectionChange: (String, Boolean) -> Unit,
    onClearSelection: () -> Unit,
    onSongPlay: (Int) -> Unit,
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
                        title = playlistPage.playlist.title,
                        onPlayClick = actions.onPlay,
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
                    PlaylistInfoPanel(
                        playlistPage = playlistPage,
                        coverSize = CollectionCompactCoverSize,
                        controls = controls,
                        actions = actions,
                        isDownloadingAny = isAnyDownloading,
                        isFullyDownloaded = isFullyDownloaded,
                        onDownloadClick = onDownloadClick,
                    )
                    Spacer(Modifier.height(12.dp))
                }
            }

            item(key = "playlist_list_header") {
                CollectionListHeader(
                    songCountText = stringResource(Res.string.n_songs, state.songs.size),
                    modifier = Modifier.padding(horizontal = 8.dp),
                    trailing = {
                        if (controls.onSortChange != null) {
                            PlaylistSortButton(
                                sortMode = controls.sortMode,
                                onSortChange = controls.onSortChange
                            )
                        }
                    },
                )
            }

            itemsIndexed(
                items = state.songs,
                key = { index, song -> "${song.id}_$index" }
            ) { index, song ->
                var rowFocused by remember { mutableStateOf(false) }
                SongListItem(
                    song = song,
                    onGoToArtist = { actions.onNavigate(ScreenConfig.Artist(it)) },
                    onGoToAlbum = { actions.onNavigate(ScreenConfig.collection(it)) },
                    onPlay = {
                        if (selectedSongIds.isNotEmpty()) {
                            onSelectionChange(song.id, song.id !in selectedSongIds)
                        } else {
                            onSongPlay(index)
                        }
                    },
                    isSelected = song.id in selectedSongIds,
                    selectionMode = selectedSongIds.isNotEmpty(),
                    onSelectionChange = { selected -> onSelectionChange(song.id, selected) },
                    isLocalPlaylist = actions.isLocalPlaylist,
                    onRemoveFromPlaylist = actions.onRemoveSongFromPlaylist,
                    onFocusChange = { rowFocused = it },
                    modifier = Modifier.animateItem(
                        // El foco mantiene esta fila medida fuera del viewport.
                        // Su scroll no es un reordenado: no debe perseguirlo.
                        placementSpec = if (rowFocused) null
                        else uiSpring(LocalAnimationsEnabled.current) { contentSpring() }
                    )
                )
            }

            if (state.hasMore) {
                item { LoadingMoreSongsItem(onLoadMore = actions.onLoadMore) }
            }

            if (state.suggestions.isNotEmpty() || state.relatedPlaylists.isNotEmpty()) {
                item(key = "playlist_extras") {
                    PlaylistExtrasSection(state = state, actions = actions)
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
            allSongIds = state.songs.map { it.id },
            isLocalPlaylist = actions.isLocalPlaylist,
            onClearSelection = onClearSelection,
            onSelectAll = { state.songs.forEach { onSelectionChange(it.id, true) } },
            onRemoveFromPlaylist = actions.onRemoveSongFromPlaylist,
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }
}

@Composable
private fun PlaylistSongList(
    modifier: Modifier,
    listState: LazyListState,
    state: PlaylistScreenState,
    selectedSongIds: Set<String>,
    selectedSongs: List<SongItem>,
    actions: PlaylistActions,
    onSelectionChange: (String, Boolean) -> Unit,
    onClearSelection: () -> Unit,
    onSongPlay: (Int) -> Unit,
) {
    // El arrastre solo existe en orden manual (y solo si la ruta lo cableó:
    // playlists locales). En compacto no se ofrece: su LazyColumn mezcla el
    // panel superior y los índices dejarían de ser los de la lista.
    val reorderEnabled = state.sortMode == PlaylistSortMode.MANUAL &&
            actions.onMoveSong != null && selectedSongIds.isEmpty()
    // Identidad estable por ocurrencia: la key NO puede incluir el índice,
    // o al mover un item su identidad se recrea y el arrastre se corta a un
    // paso (la cola usa el orden estable de su sesión). Canciones únicas:
    // "id#0" siempre; duplicadas: se distinguen por nº de ocurrencia.
    val itemKeys = remember(state.songs) {
        val counts = mutableMapOf<String, Int>()
        state.songs.map { song ->
            val occurrence = counts.getOrDefault(song.id, 0)
            counts[song.id] = occurrence + 1
            "${song.id}#$occurrence"
        }
    }
    val reorderableState = rememberReorderableLazyListState(listState) { from, to ->
        actions.onMoveSong?.invoke(from.key.toString(), to.key.toString())
    }
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = appScrollContentPadding(
                bottom = if (selectedSongIds.isNotEmpty()) 72.dp else 24.dp,
                // El Row padre de PlaylistWideLayout ya consume railStart/railEnd.
                includeRailInset = false,
            ),
        ) {
            itemsIndexed(
                items = state.songs,
                key = { index, _ -> itemKeys[index] },
            ) { index, song ->
                var rowFocused by remember { mutableStateOf(false) }
                if (reorderEnabled) {
                    ReorderableItem(
                        reorderableState,
                        key = itemKeys[index],
                        animateItemModifier = Modifier.animateItem(
                            placementSpec = if (rowFocused) null
                            else uiSpring(LocalAnimationsEnabled.current) { contentSpring() },
                        ),
                    ) { isDragging ->
                        var wasDragging by remember { mutableStateOf(false) }
                        LaunchedEffect(isDragging) {
                            if (wasDragging && !isDragging) {
                                // El press del handle enfoca la fila vía clickable;
                                // al soltar devolvemos el foco para no dejar su fondo.
                                focusManager.clearFocus()
                                actions.onReorderFinished?.invoke()
                            }
                            wasDragging = isDragging
                        }
                        SongListItem(
                            song = song,
                            onGoToArtist = { actions.onNavigate(ScreenConfig.Artist(it)) },
                            onGoToAlbum = { actions.onNavigate(ScreenConfig.collection(it)) },
                            onPlay = {
                                if (selectedSongIds.isNotEmpty()) {
                                    onSelectionChange(song.id, song.id !in selectedSongIds)
                                } else {
                                    onSongPlay(index)
                                }
                            },
                            isSelected = song.id in selectedSongIds,
                            selectionMode = selectedSongIds.isNotEmpty(),
                            onSelectionChange = { selected ->
                                onSelectionChange(
                                    song.id,
                                    selected
                                )
                            },
                            isLocalPlaylist = actions.isLocalPlaylist,
                            onRemoveFromPlaylist = actions.onRemoveSongFromPlaylist,
                            dragHandleModifier = Modifier.draggableHandle(
                                onDragStarted = { focusManager.clearFocus() },
                            ),
                            onFocusChange = { rowFocused = it },
                            modifier = if (isDragging) {
                                Modifier.background(
                                    MaterialTheme.colorScheme.surfaceContainerHigh,
                                    MaterialTheme.shapes.small
                                )
                            } else {
                                Modifier
                            },
                        )
                    }
                } else {
                    SongListItem(
                        song = song,
                        onGoToArtist = { actions.onNavigate(ScreenConfig.Artist(it)) },
                        onGoToAlbum = { actions.onNavigate(ScreenConfig.collection(it)) },
                        onPlay = {
                            if (selectedSongIds.isNotEmpty()) {
                                onSelectionChange(song.id, song.id !in selectedSongIds)
                            } else {
                                onSongPlay(index)
                            }
                        },
                        isSelected = song.id in selectedSongIds,
                        selectionMode = selectedSongIds.isNotEmpty(),
                        onSelectionChange = { selected -> onSelectionChange(song.id, selected) },
                        isLocalPlaylist = actions.isLocalPlaylist,
                        onRemoveFromPlaylist = actions.onRemoveSongFromPlaylist,
                        onFocusChange = { rowFocused = it },
                        modifier = Modifier.animateItem(
                            placementSpec = if (rowFocused) null
                            else uiSpring(LocalAnimationsEnabled.current) { contentSpring() },
                        ),
                    )
                }
            }

            if (state.hasMore) {
                item { LoadingMoreSongsItem(onLoadMore = actions.onLoadMore) }
            }

            if (state.suggestions.isNotEmpty() || state.relatedPlaylists.isNotEmpty()) {
                item(key = "playlist_extras") {
                    PlaylistExtrasSection(state = state, actions = actions)
                }
            }
        }

        VerticalScrollEdgeFades(state = listState)
        MultiSongSelectionBar(
            selectedSongs = selectedSongs,
            allSongIds = state.songs.map { it.id },
            isLocalPlaylist = actions.isLocalPlaylist,
            onClearSelection = onClearSelection,
            onSelectAll = { state.songs.forEach { onSelectionChange(it.id, true) } },
            onRemoveFromPlaylist = actions.onRemoveSongFromPlaylist,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}

internal data class PlaylistInfoPanelControls(
    val isSaved: Boolean,
    val isSaving: Boolean,
    val isLoadingForPlay: Boolean,
    val syncBadge: String? = null,
    val autoSyncEnabled: Boolean? = null,
    val showAutoSync: Boolean = false,
    val onToggleAutoSync: ((Boolean) -> Unit)? = null,
    val canRename: Boolean = false,
    val showSettings: Boolean = false,
    val sortMode: PlaylistSortMode = PlaylistSortMode.MANUAL,
    val onSortChange: ((PlaylistSortMode) -> Unit)? = null,
)

@Composable
private fun PlaylistSortMode.label(): String = stringResource(
    when (this) {
        PlaylistSortMode.TOP_RATED -> Res.string.playlist_sort_top_rated
        PlaylistSortMode.MANUAL -> Res.string.playlist_sort_manual
        PlaylistSortMode.RECENT_FIRST -> Res.string.playlist_sort_recent_first
        PlaylistSortMode.OLDEST_FIRST -> Res.string.playlist_sort_oldest_first
        PlaylistSortMode.TITLE -> Res.string.playlist_sort_title
        PlaylistSortMode.ARTIST -> Res.string.playlist_sort_artist
        PlaylistSortMode.ALBUM -> Res.string.playlist_sort_album
    }
)

@Composable
private fun PlaylistSortButton(
    sortMode: PlaylistSortMode,
    onSortChange: (PlaylistSortMode) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        // Botón etiquetado (patrón menu-button de M3): se ve el filtro actual
        // sin abrir el menú; la flecha anuncia el desplegable.
        PButtonTonal(
            onClick = { expanded = true },
            colors = ButtonDefaults.filledTonalButtonColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        ) {
            Icon(Icons.Filled.Sort, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(sortMode.label(), style = MaterialTheme.typography.labelLarge, maxLines = 1)
            Spacer(Modifier.width(4.dp))
            Icon(Icons.Filled.ArrowDropDown, null, Modifier.size(18.dp))
        }
        AppMenu(expanded = expanded, onDismissRequest = { expanded = false }, grouped = false) {
            PlaylistSortMode.entries.forEach { mode ->
                DropdownMenuItem(
                    text = { Text(mode.label()) },
                    onClick = { onSortChange(mode); expanded = false },
                    leadingIcon = {
                        if (mode == sortMode) Icon(Icons.Filled.Check, null)
                    },
                )
            }
        }
    }
}

@Composable
internal fun PlaylistInfoPanel(
    playlistPage: PlaylistPage,
    coverSize: Dp,
    controls: PlaylistInfoPanelControls,
    actions: PlaylistActions,
    isDownloadingAny: () -> Boolean,
    isFullyDownloaded: () -> Boolean,
    onDownloadClick: () -> Unit
) {
    // Autor: superficie estática (antes un AssistChip clicable sin acción).
    playlistPage.playlist.author?.let { author ->
        Surface(
            shape = AppShapes.large,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(circleAwareShape())
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                    contentAlignment = Alignment.Center
                ) {
                    MusicPlayerImage(
                        url = playlistPage.playlist.authorAvatarUrl,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        shape = circleAwareShape(),
                        contentScale = ContentScale.Crop,
                        placeholderType = PlaceholderType.ARTIST,
                        iconSize = 12.dp,
                        isLowRes = true,
                    )
                }
                Text(
                    text = author.name,
                    style = MaterialTheme.typography.ctaLabel,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
        Spacer(Modifier.height(16.dp))
    }

    // Cover — M3E soft radius + tonal elevation
    Card(
        modifier = Modifier
            .playlistCoverElement(playlistPage.playlist.id)
            .size(coverSize)
            .shadow(elevation = 16.dp, shape = AppShapes.xLarge, clip = false),
        shape = AppShapes.xLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            MusicPlayerImage(
                url = playlistPage.playlist.thumbnail,
                contentDescription = playlistPage.playlist.title,
                modifier = Modifier.fillMaxSize(),
                placeholderType = PlaceholderType.PLAYLIST,
                contentScale = ContentScale.Crop,
                iconSize = coverSize * 0.35f,
            )
        }
    }

    Spacer(Modifier.height(22.dp))

    var showSettings by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = playlistPage.playlist.title,
            style = MaterialTheme.typography.collectionTitle,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 40.dp),
        )
        // Configurar: renombrar, portada y sincronización. Solo si hay algo que ajustar.
        if (controls.showSettings) {
            PButtonIcon(
                onClick = { showSettings = true },
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .pointerHoverIcon(PointerIcon.Hand),
            ) {
                Icon(
                    imageVector = Icons.Default.Tune,
                    contentDescription = stringResource(Res.string.playlist_settings_title),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    if (showSettings) {
        PlaylistSettingsDialog(
            playlistTitle = playlistPage.playlist.title,
            coverUrl = playlistPage.playlist.thumbnail,
            showAutoSync = controls.showAutoSync,
            autoSyncEnabled = controls.autoSyncEnabled,
            onToggleAutoSync = controls.onToggleAutoSync,
            canRename = controls.canRename,
            onRename = { actions.onRenamePlaylist?.invoke(it) },
            onEditCover = actions.onEditCover,
            onDismiss = { showSettings = false },
        )
    }

    if (!playlistPage.playlist.description.isNullOrBlank()) {
        Spacer(Modifier.height(10.dp))
        CollectionDescription(playlistPage.playlist.description)
        Spacer(Modifier.height(20.dp))
    } else {
        Spacer(Modifier.height(28.dp))
    }

    CollectionHeroActionRow(
        isSaved = controls.isSaved,
        isSaving = controls.isSaving,
        onToggleSave = actions.onToggleSave,
        isLoadingForPlay = controls.isLoadingForPlay,
        onPlay = actions.onPlay,
        onShuffle = actions.onShuffle,
        isDownloading = isDownloadingAny(),
        isFullyDownloaded = isFullyDownloaded(),
        onDownloadClick = onDownloadClick,
    )


}
