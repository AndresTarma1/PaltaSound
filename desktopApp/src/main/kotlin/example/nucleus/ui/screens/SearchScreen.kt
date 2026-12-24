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
import example.nucleus.ui.themes.LocalContentEndInset
import example.nucleus.ui.themes.LocalContentStartInset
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
import example.nucleus.innertube.YouTube
import example.nucleus.innertube.models.AlbumItem
import example.nucleus.innertube.models.ArtistItem
import example.nucleus.innertube.models.EpisodeItem
import example.nucleus.innertube.models.PlaylistItem
import example.nucleus.innertube.models.PodcastItem
import example.nucleus.innertube.models.SongItem
import example.nucleus.innertube.models.YTItem
import example.nucleus.innertube.pages.ChartsPage
import example.nucleus.innertube.pages.ExplorePage
import example.nucleus.innertube.pages.MoodAndGenres
import example.nucleus.generated.resources.*
import example.nucleus.ui.components.CustomLabeledCard
import example.nucleus.ui.components.HorizontalGridLikeRow
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.jewel.foundation.modifier.onHover
import org.jetbrains.jewel.foundation.modifier.thenIf

data class SearchScreenState(
    val uiState: SearchState = SearchState.Idle,
    val query: String = "",
    val suggestions: List<String> = emptyList(),
    val filter: YouTube.SearchFilter? = null,
    val searchHistory: List<SearchHistoryEntry> = emptyList(),
    val charts: ChartsPage? = null,
    val explore: ExplorePage? = null,
    val moodAndGenres: List<MoodAndGenres> = emptyList(),
    val categoryCovers: Map<String, String> = emptyMap(),
    val songsOnly: Boolean = false,
)

data class SearchActions(
    val onQueryChange: (String) -> Unit,
    val onSearch: () -> Unit,
    val onFilterChange: (YouTube.SearchFilter?) -> Unit,
    val onLoadMore: () -> Unit,
    val onNavigate: (ScreenConfig) -> Unit,
    val onDeleteHistoryEntry: (String) -> Unit,
    val onClearHistory: () -> Unit,
    val onLoadCategoryCover: (MoodAndGenres.Item) -> Unit = {},
)

@Composable
fun SearchScreenRoute(
    viewModel: SearchViewModel,
    onNavigate: (ScreenConfig) -> Unit,
) {
    val playerViewModel = LocalPlayerViewModel.current

    val uiState by viewModel.uiState.collectAsState()
    val query by viewModel.searchQuery.collectAsState()
    val suggestions by viewModel.suggestions.collectAsState()
    val filter by viewModel.filter.collectAsState()
    val songsOnly by viewModel.songsOnly.collectAsState()
    // Si Solo canciones está activo y había un filtro de Videos, se vuelve a "Todo".
    LaunchedEffect(songsOnly) {
        if (songsOnly && filter == YouTube.SearchFilter.FILTER_VIDEO) viewModel.onFilterChange(null)
    }
    val searchHistory by viewModel.searchHistory.collectAsState()
    val charts by viewModel.charts.collectAsState()
    val explore by viewModel.explore.collectAsState()
    val moodAndGenres by viewModel.moodAndGenres.collectAsState()
    val categoryCovers by viewModel.categoryCovers.collectAsState()

    val state = SearchScreenState(
        songsOnly = songsOnly,
        uiState = uiState,
        query = query,
        suggestions = suggestions,
        filter = filter,
        searchHistory = searchHistory,
        charts = charts,
        explore = explore,
        moodAndGenres = moodAndGenres,
        categoryCovers = categoryCovers,
    )

    val actions = remember(viewModel, onNavigate) {
        SearchActions(
            onQueryChange = { viewModel.onQueryChange(it) },
            onSearch = { viewModel.search() },
            onFilterChange = { viewModel.onFilterChange(it) },
            onLoadMore = { viewModel.searchContinuation() },
            onNavigate = onNavigate,
            onDeleteHistoryEntry = { viewModel.deleteHistoryEntry(it) },
            onClearHistory = { viewModel.clearHistory() },
            onLoadCategoryCover = { viewModel.loadCategoryCover(it) },
        )
    }

    SearchScreen(
        state = state,
        actions = actions,
        playerViewModel = playerViewModel,
    )
}

@Composable
fun SearchScreen(
    state: SearchScreenState,
    actions: SearchActions,
    playerViewModel: PlayerViewModel,
) {
    var active by remember { mutableStateOf(false) }

    // El contenido es la fuente del difuminado; buscador y filtros flotan
    // encima con blur progresivo mientras los resultados scrollean debajo.
    val contentHaze = rememberHazeState()
    val density = LocalDensity.current
    var topBarHeight by remember { mutableStateOf(0.dp) }
    val miniPlayerTopInset = LocalMiniPlayerTopInset.current
    val showFilters = state.uiState !is SearchState.Idle

    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(contentHaze),
        ) {
            ResultsList(
                onNavigate = actions.onNavigate,
                uiState = state.uiState,
                charts = state.charts,
                explore = state.explore,
                moodAndGenres = state.moodAndGenres,
                categoryCovers = state.categoryCovers,
                onLoadCategoryCover = actions.onLoadCategoryCover,
                filter = state.filter,
                playerViewModel = playerViewModel,
                onItemClick = { item -> onYTItemClick(item, actions.onNavigate, playerViewModel) },
                onMoodClick = { browseId, params -> actions.onNavigate(ScreenConfig.YouTubeBrowse(browseId, params)) },
                onFilterChange = actions.onFilterChange,
                onLoadMore = actions.onLoadMore,
                onRetry = actions.onSearch,
                topInset = topBarHeight,
            )
        }

        // Difuminado progresivo detrás de la barra (solo con el buscador
        // colapsado; expandido tapa la pantalla y no aporta).
        ProgressiveBlurBackdrop(
            hazeState = contentHaze,
            height = if (active) 0.dp else topBarHeight,
            modifier = Modifier.align(Alignment.TopCenter),
        )

        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                // Player flotante arriba: la barra arranca debajo de el.
                .padding(top = miniPlayerTopInset)
                // La medicion va tras el padding: se suma el inset del player
                // flotante arriba o el titulo de la primera seccion queda
                // detras de la barra de busqueda.
                .onSizeChanged { topBarHeight = with(density) { it.height.toDp() } + miniPlayerTopInset },
        ) {
            SearchSection(
                query = state.query,
                active = active,
                suggestions = state.suggestions,
                searchHistory = state.searchHistory,
                onActiveChange = { active = it },
                onQueryChange = actions.onQueryChange,
                onSearch = {
                    actions.onSearch()
                    active = false
                },
                onDeleteHistoryEntry = actions.onDeleteHistoryEntry,
                onClearHistory = actions.onClearHistory,
            )

            if (showFilters) {
                FilterRow(
                    selectedFilter = state.filter,
                    onFilterSelected = actions.onFilterChange,
                    hideVideos = state.songsOnly,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchSection(
    query: String,
    active: Boolean,
    suggestions: List<String>,
    searchHistory: List<SearchHistoryEntry>,
    onActiveChange: (Boolean) -> Unit,
    onQueryChange: (String) -> Unit,
    onSearch: (String) -> Unit,
    onDeleteHistoryEntry: (String) -> Unit,
    onClearHistory: () -> Unit,
)  {
    val contentStartInset = LocalContentStartInset.current
    val contentEndInset = LocalContentEndInset.current
    SearchBar(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.Transparent)
            .padding(
                start = contentStartInset + if (active) 0.dp else 16.dp,
                end = contentEndInset + if (active) 0.dp else 16.dp,
            )
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown && event.key == Key.Escape) {
                    onActiveChange(false)
                    true
                } else {
                    false
                }
            },
        inputField = {
            SearchBarDefaults.InputField(
                // Escape debe cerrar el buscador SIN navegar atrás: el handler del
                // SearchBar no recibe la tecla cuando el foco está en el campo.
                modifier = Modifier.onPreviewKeyEvent { event ->
                    if (event.type == KeyEventType.KeyDown && event.key == Key.Escape) {
                        onActiveChange(false)
                        true
                    } else {
                        false
                    }
                },
                query = query,
                onQueryChange = onQueryChange,
                onSearch = { onSearch(query) },
                expanded = active,
                onExpandedChange = onActiveChange,
                placeholder = {
                    Text(
                        stringResource(Res.string.search_placeholder),
                        style = MaterialTheme.typography.bodyLarge.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    )
                },
                leadingIcon = {
                    Icon(
                        Icons.Default.Search,
                        contentDescription = null,
                        tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        PButtonIcon(onClick = { onQueryChange("") }) {
                            Icon(Icons.Default.Close, contentDescription = stringResource(Res.string.cd_clear))
                        }
                    }
                }
            )
        },
        // Sin insets del sistema: safeDrawing infla el expandido en desktop.
        windowInsets = WindowInsets(0.dp, 0.dp, 0.dp, 0.dp),
        expanded = active,
        onExpandedChange = onActiveChange,
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = appScrollContentPadding(
                start = 16.dp,
                end = 16.dp,
                top = 16.dp,
                bottom = 16.dp,
                includeMiniPlayerTopInset = false,
                includeRailInset = false,
            ),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (query.isEmpty()) {
                if (searchHistory.isNotEmpty()) {
                    item {
                        SectionHeaderRow(
                            title = stringResource(Res.string.recent_searches),
                            actionLabel = stringResource(Res.string.clear_all),
                            horizontalStart = false,
                            onAction = onClearHistory,
                            modifier = Modifier.padding(bottom = 12.dp,end = 12.dp),
                        )
                    }

                    items(searchHistory, key = { it.query }) { entry ->
                        HistoryListItem(
                            query = entry.query,
                            onClick = {
                                onQueryChange(entry.query)
                                onSearch(entry.query)
                            },
                            onDelete = { onDeleteHistoryEntry(entry.query) },
                        )
                    }
                } else {
                    item { SectionHeaderRow(title = stringResource(Res.string.recent_searches)) }
                    item { EmptyStateText() }
                }
            } else {
                item { SectionHeaderRow(title = stringResource(Res.string.suggestions_title)) }

                items(suggestions.take(8), key = { it }) { suggestion ->
                    SuggestionListItem(
                        suggestion = suggestion,
                        onClick = {
                            onQueryChange(suggestion)
                            onSearch(suggestion)
                        },
                    )
                }

                if (suggestions.isEmpty() && query.length >= 2) {
                    item {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(32.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularWavyProgressIndicator(
                                modifier = Modifier.size(28.dp),
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun EmptyStateView(icon: ImageVector, message: String) {
    ExpressiveEmptyState(
        icon = icon,
        title = message,
    )
}
