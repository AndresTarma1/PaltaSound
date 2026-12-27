package example.nucleus.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import example.nucleus.data.repository.UiDensity
import example.nucleus.generated.resources.Res
import example.nucleus.generated.resources.more_options
import example.nucleus.innertube.models.AlbumItem
import example.nucleus.innertube.models.ArtistItem
import example.nucleus.innertube.models.EpisodeItem
import example.nucleus.innertube.models.PlaylistItem
import example.nucleus.innertube.models.PodcastItem
import example.nucleus.innertube.models.SongItem
import example.nucleus.innertube.models.YTItem
import example.nucleus.navigation.ScreenConfig
import example.nucleus.ui.components.common.PButtonItemAction
import example.nucleus.ui.components.context.ArtistContextMenuPopup
import example.nucleus.ui.components.context.CollectionContextMenuPopup
import example.nucleus.ui.components.context.SongContextMenuPopup
import example.nucleus.ui.components.context.isBrowsableArtistId
import example.nucleus.ui.components.images.MusicPlayerImage
import example.nucleus.ui.helpers.contextMenuArea
import example.nucleus.ui.helpers.desktopInteractiveSurface
import example.nucleus.ui.helpers.onHover
import example.nucleus.ui.themes.AppShapes
import example.nucleus.ui.themes.LocalUiDensity
import example.nucleus.ui.themes.mediaItemTitle
import example.nucleus.utils.LocalPlaylistsViewModel
import example.nucleus.utils.LocalSnackbarHostState
import example.nucleus.utils.LocalSnackbarScope
import org.jetbrains.compose.resources.stringResource

/** Tamaño canónico de la carátula de fila según la densidad de UI. */
@Composable
internal fun mediaListThumbnailSize(compact: Boolean? = null): Dp =
    if (compact ?: (LocalUiDensity.current == UiDensity.COMPACT)) 46.dp else 56.dp

/**
 * Fila de lista única de la app para items multimedia.
 *
 * `YoutubeListItem` y `SongListItem` (playlists/álbumes) la usan como shell
 * común: forma, densidad, thumbnail, tipografía, hover, selección, menú
 * contextual y slots de contenido. Antes cada una tenía su propio layout y
 * métricas; ahora un cambio de fila se hace una sola vez.
 */
@Composable
internal fun MediaListRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leadingContent: @Composable (isHovered: Boolean) -> Unit,
    badgeContent: @Composable RowScope.() -> Unit = {},
    trailingContent: @Composable RowScope.(openMenu: () -> Unit, isHovered: Boolean) -> Unit = { _, _ -> },
    menuContent: @Composable BoxScope.() -> Unit = {},
    onClick: (() -> Unit)? = null,
    onMenuAction: (() -> Unit)? = null,
    onHoverChange: ((Boolean) -> Unit)? = null,
    onFocusChange: ((Boolean) -> Unit)? = null,
    isSelected: Boolean = false,
    available: Boolean = true,
    dividerBelow: Boolean = false,
    compact: Boolean? = null,
) {
    val isCompact = compact ?: (LocalUiDensity.current == UiDensity.COMPACT)
    val rowHeight = if (isCompact) 60.dp else 72.dp
    val rowHorizontalPadding = if (isCompact) 6.dp else 8.dp
    val rowVerticalPadding = if (isCompact) 1.dp else 2.dp
    val thumbPadding = if (isCompact) 4.dp else 6.dp
    val rowShape = AppShapes.large
    val rowInteraction = remember { MutableInteractionSource() }
    val focusManager = LocalFocusManager.current
    var isHovered by remember { mutableStateOf(false) }

    val selectedModifier = if (isSelected) {
        Modifier.background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f), rowShape)
    } else Modifier
    val interactive = available && (onClick != null || onMenuAction != null)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = rowHorizontalPadding, vertical = rowVerticalPadding)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(rowHeight)
                .then(selectedModifier)
                // State layer de hover + cursor de mano, sin feedback de escala.
                .desktopInteractiveSurface(
                    shape = rowShape,
                    enabled = interactive,
                    showHandCursor = interactive && onClick != null,
                    scaleOnHover = false,
                    interactionSource = rowInteraction,
                )
                .onFocusChanged { onFocusChange?.invoke(it.hasFocus) }
                .then(
                    if (interactive && onClick != null) {
                        Modifier.clickable(interactionSource = rowInteraction) {
                            // clickable de escritorio pide foco al pulsar; si se queda
                            // en la fila, el state layer de foco pinta un fondo permanente
                            // y LazyList mantiene la fila medida fuera del viewport (el
                            // scroll/reorden la persigue). Devolver el foco al contenedor
                            // raíz tras el click evita ambos efectos.
                            focusManager.clearFocus()
                            onClick()
                        }
                    } else Modifier
                )
                .then(
                    if (onMenuAction != null) {
                        Modifier.contextMenuArea(
                            onHoverChange = {
                                isHovered = it
                                onHoverChange?.invoke(it)
                            },
                            onMenuAction = onMenuAction,
                        )
                    } else {
                        Modifier.onHover {
                            isHovered = it
                            onHoverChange?.invoke(it)
                        }
                    }
                )
                // Evita que hover/menú se dibujen por encima del gutter del scrollbar padre.
                .padding(end = 2.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier.padding(thumbPadding),
                    contentAlignment = Alignment.Center,
                ) {
                    leadingContent(isHovered)
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 14.dp),
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.mediaItemTitle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = if (available) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)
                        },
                    )

                    if (!subtitle.isNullOrEmpty()) {
                        Spacer(Modifier.height(4.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            badgeContent()
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.End,
                ) {
                    trailingContent({ onMenuAction?.invoke() }, isHovered)
                }
            }
        }

        menuContent()

        if (dividerBelow) {
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.22f),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(start = 8.dp, end = 8.dp),
            )
        }
    }
}

@Composable
fun YoutubeListItem(
    item: YTItem,
    source: ItemContentSource,
    onClick: (YTItem) -> Unit,
    onPlay: (YTItem) -> Unit,
    onShuffle: (YTItem) -> Unit,
    onNavigate: ((ScreenConfig) -> Unit)? = null,
    onRemoveCollection: ((YTItem) -> Unit)? = null,
    onRadio: ((YTItem) -> Unit)? = null,
    onShare: ((YTItem) -> Unit)? = null,
    modifier: Modifier = Modifier,
    /**
     * Línea divisoria bajo la fila. Solo tiene sentido en listas de una columna; en el
     * grid de dos filas de Home las líneas caerían dentro de cada columna.
     */
    dividerBelow: Boolean = false,
    onFocusChange: ((Boolean) -> Unit)? = null,
) {
    var showMenu by remember { mutableStateOf(false) }
    val thumbSize = mediaListThumbnailSize()
    val isCollectionItem = item is AlbumItem || item is PlaylistItem || item is PodcastItem
    val isEpisodeItem = item is EpisodeItem
    val canOpenMenu = item is SongItem || isEpisodeItem || isCollectionItem || item is ArtistItem
    RegisterYTItemCollectionPreview(item)
    val coverSharedModifier = item.coverSharedModifier()

    MediaListRow(
        title = item.title,
        subtitle = item.mediaListSubtitle(),
        modifier = modifier,
        dividerBelow = dividerBelow,
        onClick = { onClick(item) },
        onMenuAction = if (canOpenMenu) ({ showMenu = true }) else null,
        onFocusChange = onFocusChange,
        leadingContent = {
            MusicPlayerImage(
                url = item.thumbnail.resizeThumbnailUrl(160),
                contentDescription = item.title,
                modifier = coverSharedModifier.size(thumbSize),
                shape = item.mediaShape(),
                placeholderType = item.mediaPlaceholderType(),
                contentScale = ContentScale.Crop,
                iconSize = if (item is PlaylistItem || item is PodcastItem) 28.dp else 24.dp,
            )
        },
        trailingContent = { openMenu, _ ->
            if (canOpenMenu) {
                PButtonItemAction(
                    onClick = openMenu,
                    imageVector = Icons.Default.MoreVert,
                    contentDescription = stringResource(Res.string.more_options),
                )
            }
        },
        menuContent = {
            if (item is SongItem) {
                SongContextMenuPopup(
                    expanded = showMenu,
                    onDismiss = { showMenu = false },
                    song = item,
                    onGoToArtist = onNavigate?.let { nav -> { id: String -> nav(ScreenConfig.Artist(id)) } },
                    onGoToAlbum = onNavigate?.let { nav -> { id: String -> nav(ScreenConfig.collection(id)) } },
                )
            } else if (item is EpisodeItem) {
                SongContextMenuPopup(
                    expanded = showMenu,
                    onDismiss = { showMenu = false },
                    song = item.asSongItem()
                )
            } else if (item is ArtistItem) {
                ArtistContextMenuPopup(
                    expanded = showMenu,
                    onDismiss = { showMenu = false },
                    title = item.title,
                    isSaved = false,
                    onOpen = { onClick(item) },
                    onPlay = { onPlay(item) },
                    onShuffle = { onShuffle(item) },
                    onRadio = onRadio?.let { radio -> { radio(item) } },
                    onShare = onShare?.let { share -> { share(item) } },
                    onRemoveFromLibrary = onRemoveCollection?.let { rm -> { rm(item) } },
                    queueTarget = item,
                )
            } else if (item is AlbumItem || item is PlaylistItem || item is PodcastItem) {
                val playlistsViewModel = LocalPlaylistsViewModel.current
                val scope = LocalSnackbarScope.current
                val snackbar = LocalSnackbarHostState.current
                CollectionContextMenuPopup(
                    expanded = showMenu,
                    onDismiss = { showMenu = false },
                    title = item.title,
                    isPlaylist = item is PlaylistItem,
                    onOpen = { onClick(item) },
                    onPlay = {
                        onPlay(item)
                    },
                    onShuffle = {
                        onShuffle(item)
                    },
                    onShare = onShare?.let { share -> { share(item) } },
                    onGoToArtist = (item as? AlbumItem)?.artists?.firstOrNull()?.id
                        ?.takeIf { it.isBrowsableArtistId() }
                        ?.let { artistId -> onNavigate?.let { nav -> { nav(ScreenConfig.Artist(artistId)) } } },
                    onRemoveFromLibrary = onRemoveCollection?.let { rm -> { rm(item) } },
                    onExport = if (item is PlaylistItem) ({
                        exportPlaylistWithFeedback(scope, snackbar) { onResult ->
                            playlistsViewModel.exportPlaylist(item.id, onResult)
                        }
                    }) else null,
                    queueTarget = item,
                )
            }
        },
    )
}
