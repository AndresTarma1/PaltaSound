@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package example.nucleus.ui.screens.home
import example.nucleus.ui.themes.contentSpring
import example.nucleus.ui.themes.uiSpring
import example.nucleus.utils.LocalAnimationsEnabled

import example.nucleus.ui.components.common.PButton

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.unit.dp
import example.nucleus.navigation.ScreenConfig
import example.nucleus.ui.components.ChipRowSkeleton
import example.nucleus.ui.components.ExpressiveEmptyState
import example.nucleus.ui.components.HorizontalGridLikeRow
import example.nucleus.ui.components.SectionHeaderRow
import example.nucleus.ui.components.SectionSkeleton
import example.nucleus.ui.components.layout.AppScreenContentHorizontal
import example.nucleus.ui.components.layout.AppVerticalScrollbar
import example.nucleus.ui.components.layout.HorizontalScrollableRow
import example.nucleus.ui.components.layout.VerticalScrollEdgeFades
import example.nucleus.ui.components.layout.appScrollContentPadding
import example.nucleus.ui.helpers.rememberSongDownloadState
import example.nucleus.ui.themes.AppShapes
import example.nucleus.data.repository.HOME_RECENT_SECTION_KEY
import example.nucleus.data.repository.UiDensity
import example.nucleus.ui.themes.LocalContentEndInset
import example.nucleus.ui.themes.LocalContentStartInset
import example.nucleus.ui.themes.LocalUiDensity
import example.nucleus.ui.themes.ctaLabel
import example.nucleus.utils.LocalDownloadViewModel
import example.nucleus.utils.LocalPlayerViewModel
import example.nucleus.utils.LocalUserPreferences
import example.nucleus.viewmodels.HomeState
import example.nucleus.viewmodels.HomeUiEvent
import example.nucleus.viewmodels.HomeViewModel
import example.nucleus.viewmodels.PlayerViewModel
import example.nucleus.innertube.models.SongItem
import example.nucleus.innertube.pages.HomePage
import example.nucleus.generated.resources.Res
import example.nucleus.generated.resources.*
import org.jetbrains.compose.resources.stringResource
import example.nucleus.ui.components.glass.GlassFilterChip
import example.nucleus.ui.screens.shared.SectionGridItem
import example.nucleus.ui.screens.shared.SectionListItem
import androidx.compose.foundation.lazy.itemsIndexed

@Composable
fun HomeScreenRoute(
    viewModel: HomeViewModel,
    onNavigate: (ScreenConfig) -> Unit,
) {
    val playerViewModel = LocalPlayerViewModel.current
    val uiState by viewModel.uiState.collectAsState()
    val recentSongs by viewModel.recentSongs.collectAsState()

    HomeScreen(
        uiState = uiState,
        recentSongs = recentSongs,
        onEvent = viewModel::onEvent,
        onNavigate = onNavigate,
        playerViewModel = playerViewModel,
    )
}

@Composable
fun HomeScreen(
    uiState: HomeState,
    recentSongs: List<SongItem> = emptyList(),
    onEvent: (HomeUiEvent) -> Unit,
    onNavigate: (ScreenConfig) -> Unit,
    playerViewModel: PlayerViewModel,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
    ) {
        when (uiState) {

            is HomeState.Loading -> HomeScreenLoading(
                modifier = Modifier.padding(top = 16.dp)
            )

            is HomeState.Success -> {
                // Sin secciones ni canciones recientes la lista saldria vacia: se muestra
                // el estado vacio en su lugar.
                if (uiState.page.sections.isEmpty() && recentSongs.isEmpty()) {
                    HomeScreenEmpty(onRetry = { onEvent(HomeUiEvent.Retry) })
                } else {
                    HomeScreenContent(
                        page = uiState.page,
                        recentSongs = recentSongs,
                        selectedParams = uiState.selectedParams,
                        isLoadingMore = uiState.isLoadingMore,
                        onChipClick = { params -> onEvent(HomeUiEvent.ChipSelected(params)) },
                        onScrollNearEnd = { onEvent(HomeUiEvent.LoadMore) },
                        onNavigate = onNavigate,
                        playerViewModel = playerViewModel,
                        contentPadding = appScrollContentPadding(
                            top = 16.dp,
                            bottom = 16.dp,
                            // Las filas horizontales sangran por debajo del rail
                            // superpuesto; cada header/fila suma su inset abajo.
                            includeRailInset = false,
                        ),
                    )
                }
            }

            is HomeState.Error -> HomeScreenError(
                message = uiState.message,
                isOffline = uiState.isOffline,
                onRetry = { onEvent(HomeUiEvent.Retry) },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private sealed interface HomeEntry {
    val key: String
    data object Recent : HomeEntry {
        override val key: String = HOME_RECENT_SECTION_KEY
    }
    data class SectionEntry(val section: HomePage.Section) : HomeEntry {
        override val key: String get() = section.title
    }
}

@Composable
fun HomeScreenContent(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues,
    page: HomePage,
    recentSongs: List<SongItem> = emptyList(),
    selectedParams: String?,
    isLoadingMore: Boolean,
    onChipClick: (String?) -> Unit,
    onScrollNearEnd: () -> Unit,
    onNavigate: (ScreenConfig) -> Unit,
    playerViewModel: PlayerViewModel,
) {
    val listState = rememberLazyListState()
    val prefs = LocalUserPreferences.current
    val hiddenSections by remember(prefs) { prefs.homeHiddenSections }.collectAsState(emptySet())
    val sectionOrder by remember(prefs) { prefs.homeSectionOrder }.collectAsState(emptyList())
    LaunchedEffect(page.sections) {
        prefs.rememberHomeSections(page.sections.map { it.title })
    }
    val orderedEntries = remember(page.sections, recentSongs.isNotEmpty(), hiddenSections, sectionOrder) {
        val base = buildList {
            if (recentSongs.isNotEmpty()) add(HomeEntry.Recent)
            addAll(page.sections.map { HomeEntry.SectionEntry(it) })
        }.filterNot { it.key in hiddenSections }
        if (sectionOrder.isEmpty()) {
            base
        } else {
            val orderIndex = sectionOrder.withIndex().associate { (index, key) -> key to index }
            base.withIndex()
                .sortedWith(compareBy({ orderIndex[it.value.key] ?: Int.MAX_VALUE }, { it.index }))
                .map { it.value }
        }
    }

    LaunchedEffect(listState, page.sections.size, page.continuation, isLoadingMore) {
        snapshotFlow {
            val layoutInfo = listState.layoutInfo
            val lastVisibleIndex = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            Triple(lastVisibleIndex, layoutInfo.totalItemsCount, listState.canScrollForward)
        }.collect { (lastVisibleIndex, totalItemsCount, canScrollForward) ->
            val isNearEnd = totalItemsCount > 0 && lastVisibleIndex >= totalItemsCount - 2
            // If the first response does not fill the viewport, there is no user scroll
            // event to trigger pagination. Request the next page until the list can scroll.
            val viewportNeedsMore = totalItemsCount > 0 && !canScrollForward
            if ((isNearEnd || viewportNeedsMore) && !isLoadingMore && page.continuation != null) {
                onScrollNearEnd()
            }
        }
    }

    Box(
        modifier = Modifier.fillMaxSize()
    ) {

        LazyColumn(
            state = listState,
            modifier = modifier.fillMaxSize(),
            contentPadding = contentPadding
        ) {
            // 4. Una sola fila para todos los chips
            if (!page.chips.isNullOrEmpty()) {
                item {
                    ChipFilterRow(
                        chips = page.chips!!,
                        selectedParams = selectedParams,
                        onChipClick = onChipClick,
                    )
                }
            }

            itemsIndexed(
                orderedEntries,
                // Continuation pages may contain shelves with the same title as an
                // earlier page. The title alone is not a stable unique key.
                key = { index, entry -> when (entry) {
                    HomeEntry.Recent -> "recent"
                    is HomeEntry.SectionEntry -> "$index:${entry.section.title}"
                } },
            ) { _, entry ->
                when (entry) {
                    HomeEntry.Recent -> QuickPicksSection(
                        songs = recentSongs,
                        playerViewModel = playerViewModel,
                        onNavigate = onNavigate,
                    )
                    is HomeEntry.SectionEntry -> HomeSectionRow(
                        section = entry.section,
                        onNavigate = onNavigate,
                        playerViewModel = playerViewModel,
                    )
                }
            }

            item {
                Spacer(modifier = Modifier.height(24.dp))
            }

            if (isLoadingMore) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(32.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        LoadingIndicator(
                            // Antes con fillMaxSize() el indicador se estiraba a todo el
                            // alto del Box; LoadingIndicator controla su propio tamano.
                            modifier = Modifier.size(32.dp),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }

        VerticalScrollEdgeFades(state = listState)
        AppVerticalScrollbar(
            state = listState,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight(),
        )
    }
}

// Sub-composables tontos — solo renderizan, no deciden
@Composable
private fun ChipFilterRow(
    chips: List<HomePage.Chip>,
    selectedParams: String?,
    onChipClick: (String?) -> Unit,
) {
    val lazyListState = rememberLazyListState()
    val startInset = LocalContentStartInset.current
    val endInset = LocalContentEndInset.current
    val compact = LocalUiDensity.current == UiDensity.COMPACT
    Column {
        HorizontalScrollableRow(
            modifier = Modifier.padding(vertical = if (compact) 4.dp else 8.dp).padding(end = endInset),
            state = lazyListState,
            contentPadding = PaddingValues(
                start = AppScreenContentHorizontal + startInset,
                end = AppScreenContentHorizontal,
            ),
            horizontalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 8.dp),
            leftFadeBehindRail = true,
        ) {
            items(chips.size) { index ->
                val chip = chips[index]
                val isSelected = chip.endpoint?.params == selectedParams
                GlassFilterChip(
                    selected = isSelected,
                    onClick = { onChipClick(chip.endpoint?.params) },
                    shape = AppShapes.extraLarge,
                    label = {
                        Text(
                            text = chip.title,
                            style = MaterialTheme.typography.labelLargeEmphasized,
                        )
                    },
                    modifier = Modifier.pointerHoverIcon(PointerIcon.Hand),
                    leadingIcon = {
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = stringResource(Res.string.selected),
                                modifier = Modifier.size(FilterChipDefaults.IconSize),
                            )
                        }
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        selectedLeadingIconColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    ),
                )
            }
        }
    }
}

@Composable
private fun HomeSectionRow(
    section: HomePage.Section,
    onNavigate: (ScreenConfig) -> Unit,
    playerViewModel: PlayerViewModel,
) {
    val startInset = LocalContentStartInset.current
    val endInset = LocalContentEndInset.current
    val compact = LocalUiDensity.current == UiDensity.COMPACT
    Column(modifier = Modifier.padding(vertical = if (compact) 8.dp else 12.dp)) {
        SectionHeaderRow(
            title = section.title,
            modifier = Modifier.padding(start = startInset, end = endInset, bottom = if (compact) 4.dp else 6.dp),
        )

        val rows = section.numItemsPerColumn ?: 1
        if (rows > 1) {
            // Por si YouTube nos da una sección de 2 filas, renderizamos un grid-like horizontal con 2 o mas filas
            HorizontalGridLikeRow(
                items = section.items,
                rows = rows,
                modifier = Modifier.fillMaxWidth().padding(end = endInset),
                contentPadding = PaddingValues(
                    start = AppScreenContentHorizontal + startInset,
                    end = AppScreenContentHorizontal,
                    top = if (compact) 2.dp else 4.dp,
                    bottom = if (compact) 2.dp else 4.dp,
                ),
                columnWidth = if (compact) 292.dp else 320.dp,
                rowSpacing = if (compact) 6.dp else 8.dp,
                columnSpacing = if (compact) 8.dp else 12.dp,
                itemKey = { it.id },
                leftFadeBehindRail = true,
            ) { item ->
                SectionListItem(
                    item = item,
                    onNavigate = onNavigate,
                    playerViewModel = playerViewModel,
                )
            }
        } else {
            val sectionScrollState = rememberLazyListState()
            HorizontalScrollableRow(
                modifier = Modifier.fillMaxWidth().padding(end = endInset),
                state = sectionScrollState,
                contentPadding = PaddingValues(
                    start = AppScreenContentHorizontal + startInset,
                    end = AppScreenContentHorizontal,
                    top = if (compact) 2.dp else 4.dp,
                    bottom = if (compact) 2.dp else 4.dp,
                ),
                horizontalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 12.dp),
                leftFadeBehindRail = true,
            ) {
                items(
                    count = section.items.size,
                    key = { index -> section.items[index].id }
                ) { index ->
                    SectionGridItem(
                        item = section.items[index],
                        onNavigate = onNavigate,
                        playerViewModel = playerViewModel,
                        modifier = Modifier.animateItem(
                            placementSpec = uiSpring(LocalAnimationsEnabled.current) { contentSpring() }
                        ),
                    )
                }
            }
        }
    }
}


/**
 * Renderizar la sección de "Quick Picks" (canciones recientes) en la pantalla de inicio.
 *
 * Sin contenedor: las secciones se leen como bandas planas sobre el fondo, sin cajas.
 *
 * @param songs Los sonidos que nos devuelven.
 */
@Composable
private fun QuickPicksSection(
    songs: List<SongItem>,
    playerViewModel: PlayerViewModel,
    onNavigate: ((ScreenConfig) -> Unit)? = null,
) {
    val rowCount = 2
    val compact = LocalUiDensity.current == UiDensity.COMPACT
    val itemHeight = if (compact) 54.dp else 64.dp
    val rowSpacing = if (compact) 6.dp else 8.dp
    val columnWidth = if (compact) 292.dp else 320.dp
    val startInset = LocalContentStartInset.current
    val endInset = LocalContentEndInset.current

    Column(modifier = Modifier.fillMaxWidth().padding(vertical = if (compact) 8.dp else 12.dp)) {
        SectionHeaderRow(
            title = stringResource(Res.string.recently_played),
            modifier = Modifier.padding(start = startInset, end = endInset, bottom = if (compact) 2.dp else 4.dp),
        )
        HorizontalGridLikeRow(
            items = songs,
            rows = rowCount,
            modifier = Modifier.fillMaxWidth().padding(end = endInset),
            contentPadding = PaddingValues(
                start = AppScreenContentHorizontal + startInset,
                end = AppScreenContentHorizontal,
                top = if (compact) 6.dp else 8.dp,
                bottom = if (compact) 6.dp else 8.dp,
            ),
            columnWidth = columnWidth,
            rowSpacing = rowSpacing,
            columnSpacing = if (compact) 8.dp else 12.dp,
            itemKey = { it.id },
            leftFadeBehindRail = true,
        ) { song ->

            SectionListItem(
                item = song,
                onNavigate = onNavigate,
                playerViewModel = playerViewModel,
                modifier = Modifier.fillMaxWidth().height(itemHeight)
            )
        }
    }
}

// Loading / Error — sin cambios de lógica
@Composable
fun HomeScreenLoading(
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        ChipRowSkeleton()
        repeat(3) { SectionSkeleton() }
    }
}

@Composable
fun HomeScreenEmpty(modifier: Modifier = Modifier, onRetry: () -> Unit) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ExpressiveEmptyState(
            icon = Icons.Default.ErrorOutline,
            title = stringResource(Res.string.home_empty_title),
            subtitle = stringResource(Res.string.home_empty_message),
            modifier = Modifier.weight(1f, fill = false).heightIn(max = 280.dp),
        )
        Spacer(modifier = Modifier.height(8.dp))
        PButton(
            onClick = onRetry,
            modifier = Modifier.pointerHoverIcon(PointerIcon.Hand),
        ) {
            Text(
                stringResource(Res.string.home_retry),
                style = MaterialTheme.typography.ctaLabel,
            )
        }
    }
}

@Composable
fun HomeScreenError(message: String, isOffline: Boolean = false, onRetry: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ExpressiveEmptyState(
            icon = if (isOffline) Icons.Default.WifiOff else Icons.Default.ErrorOutline,
            title = stringResource(if (isOffline) Res.string.home_offline_title else Res.string.home_error),
            subtitle = if (isOffline) stringResource(Res.string.home_offline_message) else message,
            modifier = Modifier.weight(1f, fill = false).heightIn(max = 280.dp),
        )
        Spacer(modifier = Modifier.height(8.dp))
        PButton(
            onClick = onRetry,
            modifier = Modifier.pointerHoverIcon(PointerIcon.Hand),
        ) {
            Text(
                stringResource(Res.string.home_retry),
                style = MaterialTheme.typography.ctaLabel,
            )
        }
    }
}
