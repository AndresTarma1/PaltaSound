@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package example.nucleus.ui.screens.library.tabs

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridItemScope
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import example.nucleus.ui.themes.LocalMiniPlayerInset
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import example.nucleus.data.repository.UiDensity
import example.nucleus.ui.components.ExpressiveEmptyState
import example.nucleus.ui.components.SectionHeaderRow
import example.nucleus.ui.components.glass.LocalProgressiveTopInset
import example.nucleus.ui.components.layout.AppVerticalScrollbar
import example.nucleus.ui.components.layout.LibraryGridScrollbar
import example.nucleus.ui.components.layout.VerticalScrollEdgeFades
import example.nucleus.ui.themes.AppShapes
import example.nucleus.ui.themes.LocalContentEndInset
import example.nucleus.ui.themes.LocalContentStartInset
import example.nucleus.ui.themes.LocalUiDensity
import example.nucleus.navigation.ScreenConfig
import example.nucleus.ui.components.ItemContentSource
import example.nucleus.ui.screens.playlist.SongListItem
import example.nucleus.ui.screens.shared.SectionListItem
import example.nucleus.viewmodels.PlayerViewModel
import example.nucleus.innertube.models.SongItem
import example.nucleus.innertube.models.YTItem
import example.nucleus.ui.utils.circleAwareShape
import example.nucleus.utils.LocalAnimationsEnabled
import example.nucleus.ui.themes.contentSpring
import example.nucleus.ui.themes.uiSpring
import example.nucleus.ui.components.layout.appScrollContentPadding

internal val LibraryGridMinCellWidth: Dp @Composable get() =
    if (LocalUiDensity.current == UiDensity.COMPACT) 126.dp else 150.dp
internal val LibraryGridSpacing: Dp @Composable get() =
    if (LocalUiDensity.current == UiDensity.COMPACT) 8.dp else 12.dp

/**
 * Desplazamiento suave compartido de la Library: al filtrar, ordenar o
 * encoger la lista los items se deslizan (sin rebote) y funden en vez de
 * teletransportarse. Llamar dentro del scope del item (`items { ... }`).
 */
@Composable
private fun libraryPlacementSpec() =
    uiSpring<androidx.compose.ui.unit.IntOffset>(LocalAnimationsEnabled.current) { contentSpring() }

@Composable
internal fun LazyItemScope.libraryAnimatedItem(focused: Boolean = false): Modifier =
    Modifier.animateItem(placementSpec = if (focused) null else libraryPlacementSpec())

@Composable
internal fun LazyGridItemScope.libraryAnimatedItem(focused: Boolean = false): Modifier =
    Modifier.animateItem(placementSpec = if (focused) null else libraryPlacementSpec())

/**
 * Cabecera de Library en estados de carga: en las listas normales el header va
 * dentro del LazyGrid/LazyColumn y hereda su contentPadding (20dp + rail inset).
 * Cuando se compone fuera de la lista, replicamos ese mismo inset para no
 * colocarlo debajo del rail superpuesto.
 */
@Composable
internal fun LibraryLoadingHeader(header: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = 20.dp + LocalContentStartInset.current,
                end = 20.dp + LocalContentEndInset.current,
            ),
    ) {
        header()
    }
}

@Composable
internal fun libraryGridContentPadding(includeMiniPlayerInset: Boolean = true): PaddingValues = appScrollContentPadding(
    start = 20.dp,
    // Las barras fijas (título + tabs) flotan sobre el contenido: el top inset
    // hace que la primera fila arranque debajo y que al scrollear el contenido
    // pase por detrás del difuminado.
    top = 8.dp + LocalProgressiveTopInset.current,
    // Aire estándar al final; el inset del player (overlay flotante/acoplado +
    // FAB) se suma vía appScrollContentPadding para las listas. Las cuadrículas
    // usan includeMiniPlayerInset = false + libraryBottomSpacer(): el drag del
    // scrollbar del LazyVerticalGrid no tiene en cuenta el contentPadding
    // inferior, pero sí un item real, así el thumb llega a la última fila.
    bottom = 16.dp,
    includeMiniPlayerInset = includeMiniPlayerInset,
)

/**
 * Espaciador final full-span para las cuadrículas de Library. El adapter oficial
 * del scrollbar mapea el drag a índices de items e ignora el contentPadding
 * inferior: sin este item real, arrastrar el thumb deja la última fila debajo
 * del mini player (con la rueda sí se llega porque scrollea píxeles). Al ser un
 * item más, el thumb al fondo = espaciador visible = última fila por encima del
 * overlay, en flotante y en acoplado.
 */
internal fun LazyGridScope.libraryBottomSpacer() {
    item(span = { GridItemSpan(maxLineSpan) }, key = "library_bottom_spacer") {
        Spacer(Modifier.height(LocalMiniPlayerInset.current))
    }
}

@Composable
internal fun LibraryGridSkeleton(count: Int = 4, isCircle: Boolean = false) {
    val animationsEnabled = LocalAnimationsEnabled.current
    val infiniteTransition = rememberInfiniteTransition(label = "shimmer")
    val animAlpha = if (animationsEnabled) {
        infiniteTransition.animateFloat(
            initialValue = 0.25f,
            targetValue = 0.6f,
            animationSpec = infiniteRepeatable(
                animation = tween(900, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "shimmerAlpha"
        )
    } else {
        null
    }
    val alpha = animAlpha?.value ?: 0.42f
    val color = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha * 0.15f)
    val shape = if (isCircle) circleAwareShape() else AppShapes.large

    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 160.dp),
        contentPadding = appScrollContentPadding(
            start = 20.dp,
            top = 8.dp,
            bottom = 16.dp,
            includeMiniPlayerTopInset = false,
        ),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        items(count) {
            Column(horizontalAlignment = if (isCircle) Alignment.CenterHorizontally else Alignment.Start) {
                Box(
                    Modifier
                        .aspectRatio(1f)
                        .fillMaxWidth()
                        .background(color, shape)
                )
                Spacer(Modifier.height(8.dp))
                Box(Modifier.fillMaxWidth(0.7f).height(13.dp).background(color, MaterialTheme.shapes.small))
                Spacer(Modifier.height(4.dp))
                Box(Modifier.fillMaxWidth(0.45f).height(10.dp).background(color, MaterialTheme.shapes.extraSmall))
            }
        }
    }
}

@Composable
internal fun LibraryEmptyState(
    icon: ImageVector,
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    ExpressiveEmptyState(
        icon = icon,
        title = title,
        subtitle = subtitle,
        actionLabel = actionLabel,
        onAction = onAction,
    )
}

/**
 * Estado vacío que conserva la cabecera (pestañas + búsqueda): sin ella el
 * usuario quedaba atrapado al filtrar sin resultados, sin forma de cambiar
 * de pestaña ni de limpiar la búsqueda (solo reiniciando la app).
 */
@Composable
internal fun LibraryEmptyWithHeader(
    header: @Composable () -> Unit,
    icon: ImageVector,
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = libraryGridContentPadding(),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            item(key = "library_header") { header() }
            item(key = "library_empty") {
                LibraryEmptyState(icon = icon, title = title, subtitle = subtitle, actionLabel = actionLabel, onAction = onAction)
            }
        }
    }
}

/**
 * Contenedor único de las cuadrículas de Library: header sticky como item
 * full-span, padding/insets, fades, scrollbar y spacer inferior del mini player.
 * Antes cada pestaña repetía este andamiaje.
 */
@Composable
internal fun LibraryGridLayout(
    header: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    content: LazyGridScope.() -> Unit,
) {
    val gridState = rememberLazyGridState()
    Box(modifier = modifier.fillMaxSize()) {
        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Adaptive(minSize = LibraryGridMinCellWidth),
            contentPadding = libraryGridContentPadding(includeMiniPlayerInset = false),
            horizontalArrangement = Arrangement.spacedBy(LibraryGridSpacing),
            verticalArrangement = Arrangement.spacedBy(LibraryGridSpacing),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "library_header") { header() }
            content()
            libraryBottomSpacer()
        }
        VerticalScrollEdgeFades(state = gridState)
        LibraryGridScrollbar(
            state = gridState,
            modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight(),
        )
    }
}

/** Contenedor único de las listas de Library (modo LISTA). */
@Composable
internal fun LibraryListLayout(
    header: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    content: LazyListScope.() -> Unit,
) {
    val listState = rememberLazyListState()
    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            contentPadding = libraryGridContentPadding(),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            item(key = "library_header") { header() }
            content()
        }
        VerticalScrollEdgeFades(state = listState)
        AppVerticalScrollbar(
            state = listState,
            modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight(),
        )
    }
}

/**
 * Filas de lista para las pestañas de biblioteca (modo LISTA). Reutiliza las
 * filas de sección con navegación, reproducir, aleatorio y eliminar.
 */
@Composable
internal fun LibraryListRows(
    items: List<YTItem>,
    onNavigate: (ScreenConfig) -> Unit,
    playerViewModel: PlayerViewModel,
    sourceFor: ((YTItem) -> ItemContentSource)? = null,
    onRemoveCollection: ((YTItem) -> Unit)? = null,
    header: @Composable () -> Unit = {},
) {
    LibraryListLayout(header = header) {
        items(items = items, key = { it.id }) { item ->
            var rowFocused by remember { mutableStateOf(false) }
            LibraryListItemRow(
                item = item,
                onNavigate = onNavigate,
                playerViewModel = playerViewModel,
                source = sourceFor?.invoke(item) ?: ItemContentSource.YOUTUBE,
                onRemoveCollection = onRemoveCollection,
                onFocusChange = { rowFocused = it },
                modifier = libraryAnimatedItem(focused = rowFocused),
            )
        }
    }
}

/**
 * Fila de un item de Library en modo lista. Las canciones usan la misma fila
 * rica (`SongListItem`) que playlists y álbumes; el resto delega en la fila
 * genérica de `SectionListItem`.
 */
@Composable
internal fun LibraryListItemRow(
    item: YTItem,
    onNavigate: (ScreenConfig) -> Unit,
    playerViewModel: PlayerViewModel,
    source: ItemContentSource = ItemContentSource.YOUTUBE,
    onRemoveCollection: ((YTItem) -> Unit)? = null,
    onFocusChange: ((Boolean) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    if (item is SongItem) {
        SongListItem(
            song = item,
            onPlay = { playerViewModel.playSingle(item) },
            onGoToArtist = { onNavigate(ScreenConfig.Artist(it)) },
            onGoToAlbum = { onNavigate(ScreenConfig.collection(it)) },
            isLocalPlaylist = false,
            onRemoveFromPlaylist = null,
            onFocusChange = onFocusChange,
            modifier = modifier,
        )
    } else {
        SectionListItem(
            item = item,
            onNavigate = onNavigate,
            playerViewModel = playerViewModel,
            source = source,
            onRemoveCollection = onRemoveCollection,
            onFocusChange = onFocusChange,
            modifier = modifier,
        )
    }
}
