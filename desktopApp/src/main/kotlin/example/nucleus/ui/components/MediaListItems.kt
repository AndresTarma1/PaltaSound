package example.nucleus.ui.components

import example.nucleus.ui.components.common.PButtonIcon
import example.nucleus.ui.components.common.PButtonItemAction

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Alignment.Horizontal
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import example.nucleus.ui.components.layout.HorizontalScrollableRow
import example.nucleus.navigation.ScreenConfig
import example.nucleus.ui.components.context.SongContextMenuPopup
import example.nucleus.ui.components.context.ArtistContextMenuPopup
import example.nucleus.ui.components.context.CollectionContextMenuPopup
import example.nucleus.ui.components.context.isBrowsableArtistId
import example.nucleus.ui.components.glass.LocalContentHaze
import example.nucleus.ui.components.glass.LocalLiquidGlass
import example.nucleus.ui.components.glass.LocalRailHaze
import example.nucleus.ui.components.images.MusicPlayerImage
import example.nucleus.ui.components.images.PlaceholderType
import example.nucleus.ui.helpers.animateDesktopPressScale
import example.nucleus.ui.helpers.CollectionKind
import example.nucleus.ui.helpers.RegisterCollectionPreview
import example.nucleus.ui.helpers.albumCoverElement
import example.nucleus.ui.helpers.contextMenuArea
import example.nucleus.ui.helpers.desktopInteractiveSurface
import example.nucleus.ui.helpers.playlistCoverElement
import example.nucleus.ui.themes.AppShapes
import example.nucleus.data.repository.UiDensity
import example.nucleus.ui.themes.LocalDimens
import example.nucleus.ui.themes.LocalUiDensity
import example.nucleus.ui.themes.expressiveFadeTween
import example.nucleus.ui.themes.mediaItemTitle
import example.nucleus.ui.utils.circleAwareShape
import example.nucleus.ui.utils.isCircleLikeShape
import example.nucleus.utils.thumbnailAspectRatio
import example.nucleus.utils.LocalPlaylistsViewModel
import example.nucleus.utils.LocalSnackbarHostState
import example.nucleus.utils.LocalSnackbarScope
import kotlinx.coroutines.launch
import example.nucleus.innertube.models.AlbumItem
import example.nucleus.innertube.models.ArtistItem
import example.nucleus.innertube.models.EpisodeItem
import example.nucleus.innertube.models.PlaylistItem
import example.nucleus.innertube.models.PodcastItem
import example.nucleus.innertube.models.SongItem
import example.nucleus.innertube.models.YTItem
import example.nucleus.generated.resources.Res
import example.nucleus.generated.resources.*
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.jewel.foundation.modifier.onHover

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
     * Linea divisoria bajo la fila. Solo tiene sentido en listas de una columna; en el
     * grid de dos filas de Home las lineas cairian dentro de cada columna.
     */
    dividerBelow: Boolean = false,
) {
    val dimens = LocalDimens.current
    val shape = when (item) {
        is ArtistItem -> circleAwareShape()
        is PlaylistItem -> RoundedCornerShape(dimens.itemCorner)
        is PodcastItem -> RoundedCornerShape(dimens.itemCorner)
        else -> RoundedCornerShape(dimens.itemCorner - 2.dp)
    }

    val compact = LocalUiDensity.current == UiDensity.COMPACT
    val imageSize = if (compact) 48.dp else 56.dp
    val rowHorizontalPadding = if (compact) 6.dp else 8.dp
    val rowVerticalPadding = if (compact) 1.dp else 2.dp

    var showMenu by remember { mutableStateOf(false) }
    var isHovered by remember { mutableStateOf(false) }

    val isCollectionItem = item is AlbumItem || item is PlaylistItem || item is PodcastItem
    val isEpisodeItem = item is EpisodeItem
    val rowShape = AppShapes.large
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
    val rowInteraction = remember { MutableInteractionSource() }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = rowHorizontalPadding, vertical = rowVerticalPadding)
            // State layer de hover + cursor de mano, sin el feedback de escala: la fila se
            // "inflaba" al pasar el ratón y era lo único que sobraba.
            .desktopInteractiveSurface(shape = rowShape, showHandCursor = true, scaleOnHover = false, interactionSource = rowInteraction)
            .clickable(interactionSource = rowInteraction) { onClick(item) }
            .contextMenuArea(
                enabled = item is SongItem || isEpisodeItem || isCollectionItem || item is ArtistItem,
                onHoverChange = { isHovered = it },
                onMenuAction = {
                    showMenu = true
                },
            )
            // Evita que hover/menú se dibujen por encima del gutter del scrollbar padre.
            .padding(end = 2.dp)
    ) {
        ListItem(
            modifier = Modifier.fillMaxWidth(),
            colors = androidx.compose.material3.ListItemDefaults.colors(containerColor = Color.Transparent),
            headlineContent = {
                Text(
                    text = item.title,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.mediaItemTitle,
                )
            },
            supportingContent = {
                val subtitle = when (item) {
                    is SongItem -> {
                        val artists = item.artists.joinToString { it.name }
                        val album = item.album?.name?.let { " • $it" } ?: ""
                        "$artists$album"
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {

                    Text(
                        text = subtitle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            leadingContent = {
                MusicPlayerImage(
                    url = item.thumbnail.resizeThumbnailUrl(160),
                    contentDescription = item.title,
                    modifier = coverSharedModifier.size(imageSize),
                    shape = shape,
                    placeholderType = when (item) {
                        is ArtistItem -> PlaceholderType.ARTIST
                        is AlbumItem -> PlaceholderType.ALBUM
                        is PlaylistItem -> PlaceholderType.PLAYLIST
                        is PodcastItem -> PlaceholderType.PLAYLIST
                        else -> PlaceholderType.SONG
                    },
                    contentScale = ContentScale.Crop,
                    iconSize = if (item is PlaylistItem || item is PodcastItem) 28.dp else 24.dp,
                )
            },
            trailingContent = {
                if (item is SongItem || isEpisodeItem || isCollectionItem || item is ArtistItem) {
                    PButtonItemAction(
                        onClick = { showMenu = true },
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = stringResource(Res.string.more_options),
                    )
                }
            }
        )

        if (dividerBelow) {
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.22f),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(start = 8.dp, end = 8.dp),
            )
        }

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
    }
}
