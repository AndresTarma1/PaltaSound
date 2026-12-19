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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.NorthWest
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import example.nucleus.ui.components.glass.GlassFilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp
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
import example.nucleus.ui.helpers.CollectionKind
import example.nucleus.ui.helpers.RegisterCollectionPreview
import example.nucleus.ui.helpers.albumCoverElement
import example.nucleus.ui.helpers.playlistCoverElement
import example.nucleus.ui.screens.shared.SectionGridItem
import example.nucleus.ui.screens.shared.SectionListItem
import example.nucleus.ui.screens.shared.onYTItemClick
import example.nucleus.ui.screens.shared.playYTItem
import example.nucleus.ui.screens.shared.radioArtistItem
import example.nucleus.ui.screens.shared.shuffleYTItem
import example.nucleus.ui.utils.circleAwareShape
import example.nucleus.utils.LocalPlaylistsViewModel
import example.nucleus.ui.themes.AppShapes
import example.nucleus.ui.themes.LocalContentEndInset
import example.nucleus.ui.themes.LocalContentStartInset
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
import com.metrolist.innertube.pages.coverKey
import example.nucleus.generated.resources.*
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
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

    val startInset = LocalContentStartInset.current
    val endInset = LocalContentEndInset.current
    HorizontalScrollableRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .padding(end = endInset),
        state = rememberLazyListState(),
        contentPadding = PaddingValues(
            start = AppScreenContentHorizontal + startInset,
            end = AppScreenContentHorizontal,
        ),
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
    categoryCovers: Map<String, String> = emptyMap(),
    onLoadCategoryCover: (MoodAndGenres.Item) -> Unit = {},
    playerViewModel: PlayerViewModel,
    onItemClick: (YTItem) -> Unit,
    onNavigate: ((ScreenConfig) -> Unit)? = null,
    onMoodClick: (String, String?) -> Unit = { _, _ -> },
    filter: YouTube.SearchFilter?,
    onFilterChange: (YouTube.SearchFilter?) -> Unit,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit = {},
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
    val railStartInset = LocalContentStartInset.current
    val railEndInset = LocalContentEndInset.current
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                uiState is SearchState.Idle -> {
                    SearchChartsContent(
                        charts = charts,
                        explore = explore,
                        moodAndGenres = moodAndGenres,
                        categoryCovers = categoryCovers,
                        onLoadCategoryCover = onLoadCategoryCover,
                        playerViewModel = playerViewModel,
                        onItemClick = onItemClick,
                        onMoodClick = onMoodClick,
                        topInset = topInset,
                    )
                }

                uiState is SearchState.Error -> {
                    ExpressiveEmptyState(
                        icon = Icons.Default.ErrorOutline,
                        title = stringResource(Res.string.something_went_wrong),
                        subtitle = uiState.message.takeIf { it.isNotBlank() },
                        actionLabel = stringResource(Res.string.retry),
                        onAction = onRetry,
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
                    val isSummary = uiState is SearchState.SummarySuccess

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        state = listState,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        contentPadding = appScrollContentPadding(
                            top = topInset,
                            bottom = 12.dp,
                            includeMiniPlayerTopInset = false,
                            // Las filas horizontales del resumen sangran por debajo
                            // del rail; el inset va en cada item/fila.
                            includeRailInset = false,
                        ),
                    ) {
                        if (isLoading) {
                            items(10, key = { "skeleton_$it" }) { SongSkeleton() }
                        } else if (isSummary) {
                            // "Todos" (SearchSummaryPage): secciones con filas lazy de
                            // tarjetas del mismo tamaño que las de HomeScreen.
                            summaries.forEachIndexed { index, summary ->
                                val topItem = summary.items.firstOrNull().takeIf { summary.isTopResult }
                                if (topItem != null) {
                                    item(key = "top_result") {
                                        Column {
                                            TopResultCard(
                                                item = topItem,
                                                sideItems = summary.items.drop(1).take(3),
                                                playerViewModel = playerViewModel,
                                                onItemClick = onItemClick,
                                                onNavigate = onNavigate,
                                                modifier = Modifier.padding(
                                                    start = AppScreenContentHorizontal + railStartInset,
                                                    end = AppScreenContentHorizontal + railEndInset,
                                                    top = 4.dp,
                                                    bottom = 4.dp,
                                                ),
                                            )
                                            val rest = summary.items.drop(4)
                                            if (rest.isNotEmpty()) {
                                                SummaryItemsRow(
                                                    items = rest,
                                                    sectionIndex = index,
                                                    onNavigate = onNavigate ?: {},
                                                    playerViewModel = playerViewModel,
                                                )
                                            }
                                        }
                                    }
                                } else {
                                    item(key = "section_$index") {
                                        SummaryItemsRow(
                                            title = summary.title,
                                            items = summary.items,
                                            sectionIndex = index,
                                            onNavigate = onNavigate ?: {},
                                            playerViewModel = playerViewModel,
                                        )
                                    }
                                }
                            }
                        } else {
                            // Filtros específicos: lista clásica.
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
private fun SummaryItemsRow(
    items: List<YTItem>,
    sectionIndex: Int,
    onNavigate: (ScreenConfig) -> Unit,
    playerViewModel: PlayerViewModel,
    title: String? = null,
) {
    val railStartInset = LocalContentStartInset.current
    val railEndInset = LocalContentEndInset.current
    Column(modifier = Modifier.fillMaxWidth()) {
        if (!title.isNullOrBlank()) {
            EyebrowHeader(
                title = title,
                modifier = Modifier.padding(end = railEndInset),
                horizontalPadding = AppScreenContentHorizontal + railStartInset,
            )
        }
        HorizontalScrollableRow(
            modifier = Modifier.fillMaxWidth().padding(end = railEndInset),
            state = rememberLazyListState(),
            contentPadding = PaddingValues(
                start = AppScreenContentHorizontal + railStartInset,
                end = AppScreenContentHorizontal,
                top = 4.dp,
                bottom = 4.dp,
            ),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(
                items = items,
                key = { "${sectionIndex}_${it.id}" },
            ) { item ->
                SectionGridItem(
                    item = item,
                    onNavigate = onNavigate,
                    playerViewModel = playerViewModel,
                )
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
    val railStartInset = LocalContentStartInset.current
    val railEndInset = LocalContentEndInset.current
    SectionListItem(
        item = item,
        onNavigate = onNavigate,
        playerViewModel = playerViewModel,
        modifier = Modifier.padding(
            start = AppScreenContentHorizontal - 8.dp + railStartInset,
            end = AppScreenContentHorizontal - 8.dp + railEndInset,
        ),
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
    sideItems: List<YTItem> = emptyList(),
    modifier: Modifier = Modifier,
) {
    val nav: (ScreenConfig) -> Unit = onNavigate ?: {}
    when (item) {
        is PlaylistItem -> RegisterCollectionPreview(
            kind = CollectionKind.PLAYLIST,
            id = item.id,
            title = item.title,
            thumbnail = item.thumbnail,
            authorName = item.author?.name,
        )
        is AlbumItem -> RegisterCollectionPreview(
            kind = CollectionKind.ALBUM,
            id = item.browseId,
            title = item.title,
            thumbnail = item.thumbnail,
            authorName = item.artists?.firstOrNull()?.name,
        )
        else -> Unit
    }
    val coverSharedModifier = when (item) {
        is PlaylistItem -> Modifier.playlistCoverElement(item.id)
        is AlbumItem -> Modifier.albumCoverElement(item.browseId)
        else -> Modifier
    }
    var showMenu by remember { mutableStateOf(false) }
    var showSaveDialog by remember { mutableStateOf(false) }
    val saveSong: SongItem? = when (item) {
        is SongItem -> item
        is EpisodeItem -> item.asSongItem()
        else -> null
    }
    // Igual que las filas: el ⋮ solo existe para canciones, episodios y colecciones.
    val hasMenu = saveSong != null || item is AlbumItem || item is PlaylistItem || item is PodcastItem
    val scheme = MaterialTheme.colorScheme
    val cardShape = MaterialTheme.shapes.extraLarge
    val coverShape = if (item is ArtistItem) circleAwareShape() else RoundedCornerShape(20.dp)

    Surface(
        modifier = modifier.widthIn(max = 980.dp),
        shape = cardShape,
        color = scheme.surfaceContainerHigh,
        tonalElevation = 0.dp,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(cardShape)
                .padding(12.dp),
        ) {
            Row(
                modifier = Modifier.height(IntrinsicSize.Max),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MusicPlayerImage(
                    url = item.thumbnail.resizeThumbnailUrl(360),
                    contentDescription = item.title,
                    modifier = Modifier
                        .then(coverSharedModifier)
                        .size(if (item is ArtistItem) 84.dp else 112.dp)
                        .border(1.dp, scheme.onSurface.copy(alpha = 0.08f), coverShape)
                        .then(
                            if (item is ArtistItem) {
                                Modifier.clickable { nav(ScreenConfig.Artist(item.id)) }
                            } else {
                                Modifier
                            },
                        ),
                    shape = coverShape,
                    placeholderType = when (item) {
                        is ArtistItem -> PlaceholderType.ARTIST
                        is AlbumItem -> PlaceholderType.ALBUM
                        is PlaylistItem, is PodcastItem -> PlaceholderType.PLAYLIST
                        else -> PlaceholderType.SONG
                    },
                    contentScale = ContentScale.Crop,
                )
                Spacer(Modifier.width(20.dp))
                Column(Modifier.weight(1f)) {
                    Spacer(Modifier.height(2.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.titleMediumEmphasized,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .then(
                                    if (item is ArtistItem) {
                                        Modifier.clickable { nav(ScreenConfig.Artist(item.id)) }
                                    } else {
                                        Modifier
                                    },
                                ),
                        )
                        if (item is ArtistItem) {
                            IconButton(onClick = { nav(ScreenConfig.Artist(item.id)) }) {
                                Icon(
                                    imageVector = Icons.Filled.ChevronRight,
                                    contentDescription = null,
                                    tint = scheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    TopResultSubtitleText(item = item, onNavigate = nav)
                    Spacer(Modifier.height(12.dp))
                    val playPillButton: @Composable () -> Unit = {
                        PButton(
                            onClick = { playYTItem(item, nav, playerViewModel, onItemClick) },
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                stringResource(Res.string.play),
                                style = MaterialTheme.typography.labelLargeEmphasized,
                            )
                        }
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (item is ArtistItem) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                PButton(
                                    onClick = { shuffleYTItem(item, playerViewModel, onItemClick) },
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Shuffle,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        stringResource(Res.string.shuffle),
                                        style = MaterialTheme.typography.labelLargeEmphasized,
                                    )
                                }
                                PButtonOutline(
                                    onClick = {
                                        radioArtistItem(item, playerViewModel) { onItemClick(item) }
                                    },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Radio,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        stringResource(Res.string.artist_mix),
                                        style = MaterialTheme.typography.labelLargeEmphasized,
                                    )
                                }
                            }
                        } else {
                            playPillButton()
                            if (saveSong != null) {
                                PButtonOutline(
                                    onClick = { showSaveDialog = true },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.PlaylistAdd,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        stringResource(Res.string.btn_save),
                                        style = MaterialTheme.typography.labelLargeEmphasized,
                                    )
                                }
                            }
                        }
                        if (hasMenu) {
                            PButtonIcon(
                                onClick = { showMenu = true },
                                modifier = Modifier.size(44.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.MoreVert,
                                    contentDescription = stringResource(Res.string.more_options),
                                    tint = scheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
                if (sideItems.isNotEmpty()) {
                    Spacer(Modifier.width(12.dp))
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .fillMaxHeight()
                            .background(scheme.outlineVariant.copy(alpha = 0.35f)),
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(
                        modifier = Modifier.widthIn(min = 300.dp, max = 420.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        sideItems.forEach { sideItem ->
                            SectionListItem(
                                item = sideItem,
                                onNavigate = onNavigate,
                                playerViewModel = playerViewModel,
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
private fun TopResultSubtitleText(
    item: YTItem,
    onNavigate: (ScreenConfig) -> Unit,
) {
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    val style = MaterialTheme.typography.bodyMedium

    @Composable
    fun ArtistNames(artists: List<com.metrolist.innertube.models.Artist>) {
        artists.forEachIndexed { index, artist ->
            val artistId = artist.id
            Text(
                text = artist.name,
                style = style,
                color = color,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = if (artistId != null) {
                    Modifier.clickable { onNavigate(ScreenConfig.Artist(artistId)) }
                } else {
                    Modifier
                },
            )
            if (index < artists.lastIndex) {
                Text(" • ", style = style, color = color, maxLines = 1)
            }
        }
    }

    when (item) {
        is SongItem -> {
            val type = if (item.isVideoSong) {
                stringResource(Res.string.item_video)
            } else {
                stringResource(Res.string.item_song)
            }
            FlowRow() {
                Text("$type • ", style = style, color = color, maxLines = 1)
                ArtistNames(item.artists)
                item.album?.name?.let { album ->
                    Text(" • $album", style = style, color = color, maxLines = 1)
                }
            }
        }
        is AlbumItem -> {
            val artists = item.artists
            if (artists.isNullOrEmpty()) {
                Text(
                    text = topResultSubtitle(item),
                    style = style,
                    color = color,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            } else {
                FlowRow() {
                    Text(
                        stringResource(Res.string.item_album) + " • ",
                        style = style,
                        color = color,
                        maxLines = 1,
                    )
                    ArtistNames(artists)
                }
            }
        }
        else -> Text(
            text = topResultSubtitle(item),
            style = style,
            color = color,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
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
    categoryCovers: Map<String, String> = emptyMap(),
    onLoadCategoryCover: (MoodAndGenres.Item) -> Unit = {},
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
        val chartsScroll = rememberLazyGridState()
        val railStartInset = LocalContentStartInset.current
        val railEndInset = LocalContentEndInset.current
        LazyVerticalGrid(
            state = chartsScroll,
            columns = GridCells.Adaptive(minSize = 300.dp),
            modifier = Modifier.fillMaxSize(),
            contentPadding = appScrollContentPadding(
                start = 34.dp + railStartInset,
                end = 34.dp + railEndInset,
                top = 16.dp + topInset,
                bottom = 16.dp,
                includeMiniPlayerTopInset = false,
                includeRailInset = false,
            ),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            explore?.newReleaseAlbums?.let { albums ->
                if (albums.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "new_releases") {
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
                    item(span = { GridItemSpan(maxLineSpan) }, key = "categories_header") {
                        SearchCategoriesHeader()
                    }
                    items(items = moods, key = { it.coverKey }) { mood ->
                        SearchCategoryCard(
                            mood = mood,
                            coverUrl = categoryCovers[mood.coverKey],
                            onLoadCover = onLoadCategoryCover,
                            onClick = { onMoodClick(mood.endpoint.browseId, mood.endpoint.params) },
                        )
                    }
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
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Default.Album, null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.size(8.dp))
            Text(title, style = MaterialTheme.typography.headlineSmallEmphasized)
        }
        Spacer(Modifier.height(8.dp))
        HorizontalScrollableRow(
            state = rememberLazyListState(),
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(
                start = 8.dp,
                end = 8.dp,
                top = 6.dp,
                bottom = 6.dp,
            ),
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
private fun SearchCategoriesHeader() {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Icon(
            imageVector = Icons.Default.Explore,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.size(8.dp))
        Text(
            text = stringResource(Res.string.explore_categories),
            style = MaterialTheme.typography.headlineSmallEmphasized,
        )
    }
}


@Composable
private fun SearchCategoryCard(
    mood: MoodAndGenres.Item,
    coverUrl: String?,
    onLoadCover: (MoodAndGenres.Item) -> Unit,
    onClick: () -> Unit,
) {
    val key = mood.coverKey
    LaunchedEffect(key) { onLoadCover(mood) }

    val tint = remember(mood.stripeColor) { Color(mood.stripeColor) }
    val imageUrl = remember(coverUrl) { coverUrl?.resizeThumbnailUrl(1080) }
    val fallbackBrush = remember(tint) {
        Brush.linearGradient(
            listOf(
                lerp(tint, Color.White, 0.08f),
                lerp(tint, Color.Black, 0.38f),
            )
        )
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(16.dp))
            .background(fallbackBrush)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(onClick = onClick),
    ) {
        if (coverUrl != null) {
            AsyncImage(
                model = ImageRequest.Builder(LocalPlatformContext.current)
                    .data(imageUrl)
                    .build(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                colorFilter = ColorFilter.tint(tint, BlendMode.Color),
                modifier = Modifier.fillMaxSize(),
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.5f to Color.Transparent,
                        1f to Color.Black.copy(alpha = 0.6f),
                    )
                )
        )
        Text(
            text = mood.title,
            color = Color.White,
            style = MaterialTheme.typography.titleLargeEmphasized,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(horizontal = 16.dp, vertical = 12.dp),
        )
    }
}
