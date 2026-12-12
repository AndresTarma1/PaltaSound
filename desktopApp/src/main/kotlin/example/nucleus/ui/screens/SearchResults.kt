@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package example.nucleus.ui.screens

import example.nucleus.ui.components.common.PButton
import example.nucleus.ui.components.common.PButtonOutline
import example.nucleus.ui.components.common.PButtonIcon

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.NorthWest
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import example.nucleus.ui.components.glass.GlassFilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SearchBar
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import example.nucleus.ui.components.glass.ProgressiveBlurBackdrop
import example.nucleus.db.entities.SearchHistoryEntry
import example.nucleus.navigation.ScreenConfig
import example.nucleus.ui.components.ExpressiveEmptyState
import example.nucleus.ui.components.SectionHeaderRow
import example.nucleus.ui.components.layout.AppScreenContentHorizontal
import example.nucleus.ui.components.layout.AppVerticalScrollbar
import example.nucleus.ui.components.ChipRowSkeleton
import example.nucleus.ui.components.layout.HorizontalScrollableRow
import example.nucleus.ui.components.layout.appScrollContentPadding
import androidx.compose.foundation.layout.WindowInsets
import example.nucleus.ui.themes.LocalMiniPlayerTopInset
import example.nucleus.ui.components.SongSkeleton
import example.nucleus.ui.components.context.CollectionContextMenuPopup
import example.nucleus.ui.components.context.SongContextMenuPopup
import example.nucleus.ui.components.images.MusicPlayerImage
import example.nucleus.ui.components.images.PlaceholderType
import example.nucleus.ui.components.resizeThumbnailUrl
import example.nucleus.ui.components.song.AddToPlaylistDialog
import example.nucleus.ui.screens.shared.SectionGridItem
import example.nucleus.ui.screens.shared.SectionListItem
import example.nucleus.ui.screens.shared.onYTItemClick
import example.nucleus.ui.screens.shared.playYTItem
import example.nucleus.ui.screens.shared.shuffleYTItem
import example.nucleus.ui.utils.circleAwareShape
import example.nucleus.utils.LocalPlaylistsViewModel
import example.nucleus.ui.themes.AppShapes
import example.nucleus.utils.LocalPlayerViewModel
import example.nucleus.utils.LocalAnimationsEnabled
import example.nucleus.viewmodels.PlayerViewModel
import example.nucleus.viewmodels.SearchState
import example.nucleus.viewmodels.SearchViewModel
import com.metrolist.innertube.YouTube
import com.metrolist.innertube.models.AlbumItem
import com.metrolist.innertube.models.ArtistItem
import com.metrolist.innertube.models.EpisodeItem
import com.metrolist.innertube.models.PlaylistItem
import com.metrolist.innertube.models.PodcastItem
import com.metrolist.innertube.models.SongItem
import com.metrolist.innertube.models.YTItem
import com.metrolist.innertube.pages.ChartsPage
import com.metrolist.innertube.pages.ExplorePage
import com.metrolist.innertube.pages.MoodAndGenres
import example.nucleus.generated.resources.*
import example.nucleus.ui.components.CustomLabeledCard
import example.nucleus.ui.components.HorizontalGridLikeRow
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.jewel.foundation.modifier.onHover
import org.jetbrains.jewel.foundation.modifier.thenIf

@Composable
fun FilterRow(
    selectedFilter: YouTube.SearchFilter?,
    onFilterSelected: (YouTube.SearchFilter?) -> Unit,
    hideVideos: Boolean = false,
) {
    val filters = listOf(
        stringResource(Res.string.filter_all) to null,
        *if (!hideVideos) arrayOf(stringResource(Res.string.filter_videos) to YouTube.SearchFilter.FILTER_VIDEO) else emptyArray(),
        stringResource(Res.string.filter_songs) to YouTube.SearchFilter.FILTER_SONG,
        stringResource(Res.string.filter_albums) to YouTube.SearchFilter.FILTER_ALBUM,
        stringResource(Res.string.filter_artists) to YouTube.SearchFilter.FILTER_ARTIST,
        stringResource(Res.string.filter_playlists) to YouTube.SearchFilter.FILTER_COMMUNITY_PLAYLIST,
        stringResource(Res.string.filter_podcasts) to YouTube.SearchFilter.FILTER_PODCAST,
        stringResource(Res.string.filter_episodes) to YouTube.SearchFilter.FILTER_EPISODE,
    )

    HorizontalScrollableRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        state = rememberLazyListState(),
        contentPadding = PaddingValues(horizontal = AppScreenContentHorizontal),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(filters) { (label, f) ->
            val isSelected = selectedFilter == f
            GlassFilterChip(
                selected = isSelected,
                onClick = { onFilterSelected(f) },
                label = {
                    Text(
                        label,
                        style = if (isSelected) {
                            MaterialTheme.typography.labelLargeEmphasized
                        } else {
                            MaterialTheme.typography.labelLarge
                        },
                    )
                },
                shape = AppShapes.extraLarge,
            )
        }
    }
}


@Composable
fun ResultsList(
    uiState: SearchState,
    charts: ChartsPage?,
    explore: ExplorePage? = null,
    moodAndGenres: List<MoodAndGenres> = emptyList(),
    playerViewModel: PlayerViewModel,
    onItemClick: (YTItem) -> Unit,
    onNavigate: ((ScreenConfig) -> Unit)? = null,
    onMoodClick: (String, String?) -> Unit = { _, _ -> },
    filter: YouTube.SearchFilter?,
    onFilterChange: (YouTube.SearchFilter?) -> Unit,
    onLoadMore: () -> Unit,
    topInset: Dp = 0.dp,
) {
    val listState = rememberLazyListState()

    // ---- Datos derivados (una sola vez por cambio de estado) ----
    // Los perfiles de usuario (isProfile) no son artistas abribles: no tienen
    // página ni avatar, así que se excluyen para no mostrar filas muertas.
    val items = remember(uiState) {
        (uiState as? SearchState.Success)?.items.orEmpty().distinctBy { it.id }
            .filterNot { (it as? ArtistItem)?.isProfile == true }
    }
    val summaries = remember(uiState) {
        (uiState as? SearchState.SummarySuccess)?.summary?.summaries.orEmpty()
            .map { s ->
                s.copy(items = s.items.filterNot { (it as? ArtistItem)?.isProfile == true })
            }
            .filter { it.items.isNotEmpty() }
    }
    val hasItems = items.isNotEmpty() || summaries.isNotEmpty()

    // ---- Volver arriba al cambiar de filtro o al llegar una búsqueda nueva ----
    // Se clavea por el primer id para no resetear al paginar.
    val contentKey = items.firstOrNull()?.id
        ?: summaries.firstOrNull()?.items?.firstOrNull()?.id
    LaunchedEffect(filter, contentKey) {
        listState.scrollToItem(0)
    }

    // ---- Paginación ----
    val currentState by rememberUpdatedState(uiState)
    val shouldLoadMore by remember {
        derivedStateOf {
            val state = currentState
            if (state !is SearchState.Success) return@derivedStateOf false

            val info = listState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: 0

            lastVisible >= info.totalItemsCount - 3 &&
                    !state.isLoadingMore &&
                    state.continuation != null
        }
    }
    LaunchedEffect(shouldLoadMore) {
        if (shouldLoadMore) onLoadMore()
    }

    // ---- UI ----
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                uiState is SearchState.Idle -> {
                    SearchChartsContent(
                        charts = charts,
                        explore = explore,
                        moodAndGenres = moodAndGenres,
                        playerViewModel = playerViewModel,
                        onItemClick = onItemClick,
                        onMoodClick = onMoodClick,
                        topInset = topInset,
                    )
                }

                uiState is SearchState.Error -> {
                    EmptyStateView(
                        icon = Icons.Default.ErrorOutline,
                        message = stringResource(Res.string.something_went_wrong),
                    )
                }

                uiState !is SearchState.Loading && !hasItems -> {
                    EmptyStateView(
                        icon = Icons.Default.Search,
                        message = stringResource(Res.string.no_results),
                    )
                }

                else -> {
                    val isLoading = uiState is SearchState.Loading

                    // Un solo LazyColumn para Loading y resultados: mismo padding,
                    // sin saltos visuales al pasar de uno a otro.
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        state = listState,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        contentPadding = appScrollContentPadding(
                            top = topInset,
                            bottom = 12.dp,
                            includeMiniPlayerTopInset = false,
                        ),
                    ) {
                        if (isLoading) {
                            items(10, key = { "skeleton_$it" }) { SongSkeleton() }
                        } else {
                            summaries.forEachIndexed { index, summary ->
                                // La sección del card shelf es el resultado destacado:
                                // tarjeta héroe (portada + Reproducir/Guardar) en vez
                                // de una fila más de la lista.
                                val topItem = summary.items.firstOrNull().takeIf { summary.isTopResult }
                                if (topItem != null) {
                                    item(key = "top_result") {
                                        TopResultCard(
                                            item = topItem,
                                            playerViewModel = playerViewModel,
                                            onItemClick = onItemClick,
                                            onNavigate = onNavigate,
                                        )
                                    }
                                } else {
                                    item(key = "header_$index") {
                                        EyebrowHeader(summary.title)
                                    }
                                }
                                items(
                                    items = if (topItem != null) summary.items.drop(1) else summary.items,
                                    // La misma canción puede salir en dos secciones,
                                    // por eso la key incluye la sección.
                                    key = { "${index}_${it.id}" },
                                ) { item ->
                                    ResultRow(item, playerViewModel, onItemClick, onNavigate)
                                }
                            }

                            items(items = items, key = { it.id }) { item ->
                                ResultRow(item, playerViewModel, onItemClick, onNavigate)
                            }

                            if (uiState is SearchState.Success && uiState.isLoadingMore) {
                                item(key = "loading_more") {
                                    Box(
                                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        LoadingIndicator(
                                            modifier = Modifier.size(32.dp),
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (!isLoading) {
                        AppVerticalScrollbar(
                            state = listState,
                            modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight(),
                        )
                    }
                }
            }
        }
    }
}


@Composable
private fun ResultRow(
    item: YTItem,
    playerViewModel: PlayerViewModel,
    onItemClick: (YTItem) -> Unit,
    onNavigate: ((ScreenConfig) -> Unit)? = null,
) {
    SectionListItem(
        item = item,
        onNavigate = onNavigate,
        playerViewModel = playerViewModel,
        modifier = Modifier.padding(horizontal = AppScreenContentHorizontal - 8.dp),
        dividerBelow = true,
    )
}


/**
 * Resultado destacado del resumen, con el diseño de YouTube Music: portada
 * grande + título + subtítulo y botones (Reproducir / Guardar / ⋮), en vez
 * de parecer una fila más de la lista.
 */
@Composable
fun TopResultCard(
    item: YTItem,
    playerViewModel: PlayerViewModel,
    onItemClick: (YTItem) -> Unit,
    onNavigate: ((ScreenConfig) -> Unit)? = null,
) {
    val nav: (ScreenConfig) -> Unit = onNavigate ?: {}
    var showMenu by remember { mutableStateOf(false) }
    var showSaveDialog by remember { mutableStateOf(false) }
    val saveSong: SongItem? = when (item) {
        is SongItem -> item
        is EpisodeItem -> item.asSongItem()
        else -> null
    }
    // Igual que las filas: el ⋮ solo existe para canciones, episodios y colecciones.
    val hasMenu = saveSong != null || item is AlbumItem || item is PlaylistItem || item is PodcastItem

    Surface(
        onClick = { onItemClick(item) },
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppScreenContentHorizontal, vertical = 10.dp),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        tonalElevation = 2.dp,
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MusicPlayerImage(
                url = item.thumbnail.resizeThumbnailUrl(240),
                contentDescription = item.title,
                modifier = Modifier.size(112.dp),
                shape = if (item is ArtistItem) circleAwareShape() else RoundedCornerShape(12.dp),
                placeholderType = when (item) {
                    is ArtistItem -> PlaceholderType.ARTIST
                    is AlbumItem -> PlaceholderType.ALBUM
                    is PlaylistItem, is PodcastItem -> PlaceholderType.PLAYLIST
                    else -> PlaceholderType.SONG
                },
                contentScale = ContentScale.Crop,
            )
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = stringResource(Res.string.top_result_label),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = topResultSubtitle(item),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PButton(onClick = { playYTItem(item, nav, playerViewModel, onItemClick) }) {
                        Icon(imageVector = Icons.Default.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(Res.string.play))
                    }
                    if (saveSong != null) {
                        PButtonOutline(onClick = { showSaveDialog = true }) {
                            Icon(imageVector = Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(Res.string.btn_save))
                        }
                    }
                    if (hasMenu) {
                        PButtonIcon(onClick = { showMenu = true }) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = stringResource(Res.string.more_options),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
    if (showSaveDialog && saveSong != null) {
        AddToPlaylistDialog(
            song = saveSong,
            playlistsViewModel = LocalPlaylistsViewModel.current,
            onDismiss = { showSaveDialog = false },
        )
    }
    when (item) {
        is SongItem -> SongContextMenuPopup(
            expanded = showMenu,
            onDismiss = { showMenu = false },
            song = item,
            onGoToArtist = onNavigate?.let { nav2 -> { id: String -> nav2(ScreenConfig.Artist(id)) } },
            onGoToAlbum = onNavigate?.let { nav2 -> { id: String -> nav2(ScreenConfig.collection(id)) } },
        )
        is EpisodeItem -> SongContextMenuPopup(
            expanded = showMenu,
            onDismiss = { showMenu = false },
            song = item.asSongItem(),
        )
        is AlbumItem, is PlaylistItem, is PodcastItem -> CollectionContextMenuPopup(
            expanded = showMenu,
            onDismiss = { showMenu = false },
            title = item.title,
            isPlaylist = item is PlaylistItem,
            onOpen = { onItemClick(item) },
            onPlay = { playYTItem(item, nav, playerViewModel, onItemClick) },
            onShuffle = { shuffleYTItem(item, playerViewModel, onItemClick) },
        )
        else -> Unit
    }
}


@Composable
private fun topResultSubtitle(item: YTItem): String =
    when (item) {
        is SongItem -> {
            val type = if (item.isVideoSong) {
                stringResource(Res.string.item_video)
            } else {
                stringResource(Res.string.item_song)
            }
            val artists = item.artists.joinToString { it.name }
            val album = item.album?.name?.let { " • $it" } ?: ""
            "$type • $artists$album"
        }
        is AlbumItem -> {
            val artists = item.artists?.joinToString { it.name } ?: stringResource(Res.string.item_album)
            "${stringResource(Res.string.item_album)} • $artists"
        }
        is ArtistItem -> stringResource(Res.string.item_artist)
        is PlaylistItem -> {
            val author = item.author?.name?.let { " • $it" } ?: ""
            "${stringResource(Res.string.item_playlist)}$author"
        }
        is PodcastItem -> {
            val author = item.author?.name?.let { " • $it" } ?: ""
            val count = item.episodeCountText?.let { " • $it" } ?: ""
            "${stringResource(Res.string.item_podcast)}$author$count"
        }
        is EpisodeItem -> {
            val podcast = item.podcast?.name ?: item.author?.name ?: ""
            val date = item.publishDateText?.let { " • $it" } ?: ""
            "${stringResource(Res.string.item_episode)} • $podcast$date"
        }
    }


@Composable
fun SearchChartsContent(
    charts: ChartsPage?,
    explore: ExplorePage? = null,
    moodAndGenres: List<MoodAndGenres> = emptyList(),
    playerViewModel: PlayerViewModel,
    onItemClick: (YTItem) -> Unit,
    onMoodClick: (String, String?) -> Unit = { _, _ -> },
    topInset: Dp = 0.dp,
) {
    if (charts == null && explore == null && moodAndGenres.isEmpty()) {
        EmptyStateView(Icons.AutoMirrored.Filled.TrendingUp, stringResource(Res.string.explore_trends))
        return
    }

    Box(Modifier.fillMaxSize()) {
    val chartsScroll = rememberLazyListState()
    LazyColumn(
        state = chartsScroll,
        modifier = Modifier.fillMaxSize(),
        contentPadding = appScrollContentPadding(
            start = AppScreenContentHorizontal,
            end = AppScreenContentHorizontal,
            top = 16.dp + topInset,
            bottom = 16.dp,
            includeMiniPlayerTopInset = false,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {

        explore?.newReleaseAlbums?.let { albums ->
            if (albums.isNotEmpty()) {
                item {
                    SearchAlbumGrid(
                        title = stringResource(Res.string.new_releases),
                        albums = albums,
                        playerViewModel = playerViewModel,
                        onItemClick = onItemClick,
                    )
                }
            }
        }

        explore?.moodAndGenres?.let { moods ->
            if (moods.isNotEmpty()) {
                item { SearchMoodGrid(moods = moods, onMoodClick = onMoodClick) }
            }
        }
    }

        AppVerticalScrollbar(
            state = chartsScroll,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight(),
        )
    }
}


@Composable
private fun SearchAlbumGrid(
    title: String,
    albums: List<AlbumItem>,
    playerViewModel: PlayerViewModel,
    onItemClick: (YTItem) -> Unit,
) {

    Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Album, null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.size(8.dp))
            Text(title, style = MaterialTheme.typography.headlineSmallEmphasized)
        }
        Spacer(Modifier.height(8.dp))
        HorizontalScrollableRow(
            state = rememberLazyListState(),
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
        ) {

            items(albums, key = { it.id }) { album ->
                SectionGridItem(
                    item = album,
                    onNavigate = { onItemClick(album) },
                    playerViewModel = playerViewModel,
                )
            }
        }
    }
}



@Composable
private fun SearchMoodGrid(
    moods: List<MoodAndGenres.Item>,
    onMoodClick: (String, String?) -> Unit = { _, _ -> },
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 16.dp) // Alineación opcional para el título
        ) {
            Icon(
                Icons.AutoMirrored.Filled.TrendingUp,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.size(8.dp))
            Text(
                text = stringResource(Res.string.moods_genres),
                style = MaterialTheme.typography.headlineSmallEmphasized,
            )
        }

        Spacer(Modifier.height(12.dp))

        // Misma mecánica que Quick Picks del Home: LazyRow con columnas agrupadas +
        // scrollbar nativo estilizado (HorizontalScrollableRow). Los CustomLabeledCard
        // miden 260x80dp, así que 4 filas dan la misma altura que antes sin recortes.
        HorizontalGridLikeRow(
            items = moods,
            rows = 4,
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp),
            columnWidth = 260.dp,
            rowSpacing = 12.dp,
            columnSpacing = 16.dp,
            itemKey = { it.title },
        ) { mood ->
            CustomLabeledCard(
                text = mood.title,
                borderColor = Color(mood.stripeColor),
                onClick = { onMoodClick(mood.endpoint.browseId, mood.endpoint.params) },
            )
        }
    }
}
