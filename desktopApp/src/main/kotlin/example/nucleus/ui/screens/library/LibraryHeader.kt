@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package example.nucleus.ui.screens.library
import example.nucleus.ui.themes.expressiveFadeTween
import example.nucleus.ui.themes.expressiveLayoutTween
import example.nucleus.utils.LocalAnimationsEnabled

import example.nucleus.ui.components.common.PButtonIcon

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlexBox
import androidx.compose.foundation.layout.FlexDirection
import androidx.compose.foundation.layout.FlexWrap
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SplitButtonDefaults
import androidx.compose.material3.SplitButtonLayout
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.ToggleButtonShapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import example.nucleus.data.repository.LibraryViewMode
import example.nucleus.generated.resources.Res
import example.nucleus.generated.resources.cd_create_playlist
import example.nucleus.generated.resources.cd_import_csv
import example.nucleus.generated.resources.filter_all
import example.nucleus.generated.resources.library_clear_search
import example.nucleus.generated.resources.library_filter_sort
import example.nucleus.generated.resources.library_search_hint
import example.nucleus.generated.resources.library_section_sort
import example.nucleus.generated.resources.library_source_title
import example.nucleus.generated.resources.library_view_grid
import example.nucleus.generated.resources.library_view_list
import example.nucleus.generated.resources.sort_ascending
import example.nucleus.generated.resources.sort_descending
import example.nucleus.generated.resources.could_not_load_content
import example.nucleus.generated.resources.refresh_ytm
import example.nucleus.generated.resources.retry
import example.nucleus.generated.resources.stats_title
import example.nucleus.generated.resources.tab_albums
import example.nucleus.generated.resources.tab_artists
import example.nucleus.generated.resources.tab_playlists
import example.nucleus.generated.resources.tab_podcasts
import example.nucleus.generated.resources.tab_songs
import example.nucleus.ui.components.glass.GlassDropdownMenu
import example.nucleus.ui.components.menu.AppMenu
import example.nucleus.ui.components.glass.GlassFilterChip
import example.nucleus.ui.components.layout.HorizontalScrollableRow
import example.nucleus.ui.components.shimmerBackground
import example.nucleus.ui.screens.shared.displayName
import example.nucleus.ui.themes.AppShapes
import example.nucleus.viewmodels.LibrarySortField
import example.nucleus.viewmodels.LibraryTab
import example.nucleus.viewmodels.LibrarySourceFilter
import example.nucleus.viewmodels.ascending
import example.nucleus.viewmodels.field
import example.nucleus.viewmodels.withDirection
import example.nucleus.viewmodels.withField
import example.nucleus.viewmodels.YtmLibraryState
import org.jetbrains.compose.resources.stringResource

/**
 * Cabecera de la biblioteca: pestañas, orden, búsqueda, filtros y vista.
 * Va como primer elemento del scroll de cada pestaña (no fija arriba).
 */
@Composable
internal fun LibraryHeader(
    state: LibraryScreenState,
    actions: LibraryActions,
    onCreatePlaylistClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showSortMenu by remember { mutableStateOf(false) }
    var showFilterMenu by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var showSearch by remember(state.searchQuery) { mutableStateOf(state.searchQuery.isNotBlank()) }

    Column(modifier = modifier.fillMaxWidth()) {
        LibraryTabRow(
            selectedTab = state.selectedTab,
            onTabSelected = actions.onTabSelected,
        )
        // Controles con scroll horizontal: al encoger la ventana se
        // desplazan en vez de solaparse.

        HorizontalScrollableRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 20.dp),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
            state = rememberLazyListState(),
        ) {
            item {
                // Búsqueda expansible en la misma fila: el icono crece a la derecha.
                ExpandingSearchField(
                    expanded = showSearch,
                    onExpandedChange = { showSearch = it },
                    query = state.searchQuery,
                    onQueryChange = actions.onSearchQueryChange,
                    onClear = actions.onClearSearch,
                    modifier = Modifier.weight(1f),
                )
            }
            item {
                Box {
                    val sortField = state.sortOrder.field
                    val ascending = state.sortOrder.ascending
                    val fieldLabel = sortField.displayName()

                    val directionLabel = stringResource(
                        if (ascending) Res.string.sort_ascending
                        else Res.string.sort_descending
                    )

                    SplitButtonLayout(
                        leadingButton = {
                            SplitButtonDefaults.LeadingButton(
                                onClick = { showSortMenu = !showSortMenu },
                                modifier = Modifier.pointerHoverIcon(PointerIcon.Hand),
                            ) {
                                Text(fieldLabel)
                            }
                        },
                        trailingButton = {
                            SplitButtonDefaults.TrailingButton(
                                checked = ascending,
                                onCheckedChange = {
                                    actions.onSortOrderChange(
                                        state.sortOrder.withDirection(it)
                                    )
                                },
                                modifier = Modifier
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .semantics {
                                        stateDescription = directionLabel
                                        contentDescription = directionLabel
                                    },
                            ) {
                                val rotation by animateFloatAsState(
                                    targetValue = if (ascending) 180f else 0f,
                                    label = "Sort Direction Rotation",
                                )

                                Icon(
                                    imageVector = Icons.Default.ArrowDownward,
                                    modifier = Modifier
                                        .size(SplitButtonDefaults.TrailingIconSize)
                                        .graphicsLayer {
                                            rotationZ = rotation
                                        },
                                    contentDescription = null,
                                )
                            }
                        },
                    )

                    AppMenu(
                        expanded = showSortMenu,
                        onDismissRequest = { showSortMenu = false },
                        grouped = false,
                    ) {
                        Text(
                            text = stringResource(Res.string.library_section_sort),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(
                                horizontal = 16.dp,
                                vertical = 8.dp,
                            ),
                        )

                        LibrarySortField.entries.forEach { field ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = field.displayName(),
                                        fontWeight = if (sortField == field)
                                            FontWeight.Bold
                                        else
                                            FontWeight.Normal,
                                    )
                                },
                                onClick = {
                                    actions.onSortOrderChange(
                                        state.sortOrder.withField(field)
                                    )
                                    showSortMenu = false
                                },
                                leadingIcon = {
                                    if (sortField == field) {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                },
                            )
                        }
                    }
                }
            }

            item {
                // Filtros YTM.
                Box {
                    PButtonIcon(
                        onClick = { showFilterMenu = true },
                        modifier = Modifier.pointerHoverIcon(PointerIcon.Hand),
                    ) {
                        Icon(
                            Icons.Default.Tune,
                            contentDescription = stringResource(Res.string.library_filter_sort),
                            tint = if (state.sourceFilter != LibrarySourceFilter.ALL) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    AppMenu(
                        expanded = showFilterMenu,
                        onDismissRequest = { showFilterMenu = false },
                        grouped = false,
                    ) {
                        Text(
                            stringResource(Res.string.library_source_title),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                        LibrarySourceFilter.entries.forEach { source ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        source.displayName(),
                                        fontWeight = if (state.sourceFilter == source) FontWeight.Bold else FontWeight.Normal
                                    )
                                },
                                onClick = {
                                    actions.onSourceFilterChange(source); showFilterMenu = false
                                },
                                leadingIcon = {
                                    if (state.sourceFilter == source) Icon(
                                        Icons.Default.Check,
                                        null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            )
                        }
                    }
                }
            }

            item {
                // Más acciones (antes en el TopBar).
                Box {
                    PButtonIcon(
                        onClick = { showMoreMenu = true },
                        modifier = Modifier.pointerHoverIcon(PointerIcon.Hand),
                    ) {
                        Icon(Icons.Default.MoreVert, contentDescription = null)
                    }
                    AppMenu(
                        expanded = showMoreMenu,
                        onDismissRequest = { showMoreMenu = false },
                        grouped = false,
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(Res.string.stats_title)) },
                            leadingIcon = { Icon(Icons.Default.BarChart, null) },
                            onClick = { actions.onOpenStats(); showMoreMenu = false },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(Res.string.cd_import_csv)) },
                            leadingIcon = { Icon(Icons.Default.FileOpen, null) },
                            onClick = { actions.onImportCsv(); showMoreMenu = false },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(Res.string.cd_create_playlist)) },
                            leadingIcon = { Icon(Icons.AutoMirrored.Filled.PlaylistAdd, null) },
                            onClick = { onCreatePlaylistClick(); showMoreMenu = false },
                        )
                        if (state.ytmState !is YtmLibraryState.Idle) {
                            DropdownMenuItem(
                                text = { Text(stringResource(Res.string.refresh_ytm)) },
                                leadingIcon = {
                                    if (state.ytmState is YtmLibraryState.Loading) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(20.dp),
                                            strokeWidth = 2.dp
                                        )
                                    } else {
                                        Icon(Icons.Default.Refresh, null)
                                    }
                                },
                                enabled = state.ytmState !is YtmLibraryState.Loading,
                                onClick = { actions.onRefreshYtm(); showMoreMenu = false },
                            )
                        }
                    }
                }
            }
            // Vista lista / parrilla como segmented buttons de solo icono: sin
            // hueco de texto como dejaba toggleableItem con label vacía.
            item {
                val listActive = state.viewMode == LibraryViewMode.LIST
                val listLabel = stringResource(Res.string.library_view_list)
                val gridLabel = stringResource(Res.string.library_view_grid)


                FlexBox(
                    modifier = Modifier.padding(horizontal= 8.dp),
                    config = {
                        direction(FlexDirection.Row)
                        wrap(FlexWrap.Wrap)
                        columnGap(ButtonGroupDefaults.ConnectedSpaceBetween)
                        rowGap(2.dp)
                    }
                ){
                    ToggleButton(
                        checked = listActive,
                        onCheckedChange = { actions.onViewModeChange(LibraryViewMode.LIST) },
                        shapes = ButtonGroupDefaults.connectedLeadingButtonShapes(),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        modifier = Modifier.width(48.dp).height(40.dp).semantics { role = Role.RadioButton },
                    ){
                        Icon(imageVector = Icons.AutoMirrored.Filled.ViewList, contentDescription = listLabel)
                    }

                    ToggleButton(
                        checked = !listActive,
                        onCheckedChange = { actions.onViewModeChange(LibraryViewMode.GRID) },
                        shapes = ButtonGroupDefaults.connectedTrailingButtonShapes(),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        modifier = Modifier.width(48.dp).height(40.dp).semantics { role = Role.RadioButton },
                    ){
                        Icon(imageVector = Icons.Default.GridView, contentDescription = gridLabel)
                    }

                }
//                ButtonGroup(
//                    overflowIndicator = { ButtonGroupDefaults.OverflowIndicator(menuState = it) },
//                    expandedRatio = 0f,
//                    horizontalArrangement = Arrangement.spacedBy(4.dp),
//                    verticalAlignment = Alignment.CenterVertically,
//                    modifier = Modifier.pointerHoverIcon(PointerIcon.Hand),
//                ) {
//                    customItem(
//                        buttonGroupContent = {
//                            PButtonIcon(
//                                onClick = { actions.onViewModeChange(LibraryViewMode.LIST) },
//                                imageVector = Icons.AutoMirrored.Filled.ViewList,
//                                contentDescription = listLabel,
//                                contentTint = if (listActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
//                            )
//                        },
//                        menuContent = {},
//                    )
//                    customItem(
//                        buttonGroupContent = {
//                            PButtonIcon(
//                                onClick = { actions.onViewModeChange(LibraryViewMode.GRID) },
//                                imageVector = Icons.Default.GridView,
//                                contentDescription = gridLabel,
//                                contentTint = if (!listActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
//                            )
//                        },
//                        menuContent = {},
//                    )
//                }
            }

            item {
                state.sourceFilter.takeIf { it != LibrarySourceFilter.ALL }?.let { filter ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        GlassFilterChip(
                            selected = true,
                            onClick = { actions.onSourceFilterChange(LibrarySourceFilter.ALL) },
                            label = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(filter.displayName())
                                    Icon(
                                        Icons.Default.Close,
                                        contentDescription = stringResource(Res.string.library_clear_search),
                                    )
                                }
                            },
                            shape = AppShapes.control,
                            showBorder = false,
                        )
                    }

                }
            }
        }

        // Si falló la carga de la biblioteca remota, avisar y ofrecer reintento
        // en vez de dejar las pestañas como si estuvieran vacías.
        (state.ytmState as? YtmLibraryState.Error)?.let { error ->
            Surface(
                onClick = actions.onRefreshYtm,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp)
                    .pointerHoverIcon(PointerIcon.Hand),
                shape = AppShapes.large,
                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.72f),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.ErrorOutline,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onErrorContainer,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(Res.string.could_not_load_content),
                            style = MaterialTheme.typography.titleSmallEmphasized,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                        if (error.message.isNotBlank()) {
                            Text(
                                text = error.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.8f),
                                maxLines = 2,
                            )
                        }
                    }
                    Text(
                        text = stringResource(Res.string.retry),
                        style = MaterialTheme.typography.labelLargeEmphasized,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
            }
        }
    }
}

/**
 * Lupa que se expande en la misma fila hacia la derecha: al pulsar el icono
 * el campo crece con animación en vez de abrirse en la fila de abajo.
 */
@Composable
private fun ExpandingSearchField(
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    query: String,
    onQueryChange: (String) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val focusRequester = remember { FocusRequester() }
    val animationsEnabled = LocalAnimationsEnabled.current
    LaunchedEffect(expanded) {
        if (expanded) focusRequester.requestFocus()
    }
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PButtonIcon(
            onClick = { onExpandedChange(!expanded) },
            modifier = Modifier.pointerHoverIcon(PointerIcon.Hand),
        ) {
            Icon(
                Icons.Default.Search,
                contentDescription = stringResource(Res.string.library_search_hint),
                tint = if (expanded || query.isNotBlank()) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        AnimatedVisibility(
            visible = expanded || query.isNotBlank(),
            enter = if (animationsEnabled) {
                expandHorizontally(animationSpec = expressiveLayoutTween(), expandFrom = Alignment.Start) + fadeIn(expressiveFadeTween())
            } else fadeIn(),
            exit = if (animationsEnabled) {
                shrinkHorizontally(animationSpec = expressiveLayoutTween(), shrinkTowards = Alignment.Start) + fadeOut(expressiveFadeTween())
            } else fadeOut(),
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 8.dp)
                    .focusRequester(focusRequester),
                placeholder = { Text(stringResource(Res.string.library_search_hint)) },
                trailingIcon = {
                    if (query.isNotBlank()) {
                        PButtonIcon(onClick = onClear) {
                            Icon(
                                Icons.Default.Close,
                                stringResource(Res.string.library_clear_search)
                            )
                        }
                    }
                },
                singleLine = true,
                shape = AppShapes.control,
            )
        }
    }
}
