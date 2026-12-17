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
import example.nucleus.ui.components.player.LiveBadge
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
import com.metrolist.innertube.models.AlbumItem
import com.metrolist.innertube.models.ArtistItem
import com.metrolist.innertube.models.EpisodeItem
import com.metrolist.innertube.models.PlaylistItem
import com.metrolist.innertube.models.PodcastItem
import com.metrolist.innertube.models.SongItem
import com.metrolist.innertube.models.YTItem
import example.nucleus.generated.resources.Res
import example.nucleus.generated.resources.*
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.jewel.foundation.modifier.onHover

@Composable
private fun YTItem.mediaGridSubtitle(): String = when (this) {
    is AlbumItem -> artists?.firstOrNull()?.name ?: year?.toString() ?: stringResource(Res.string.item_album)
    is ArtistItem -> stringResource(Res.string.item_artist)
    is PlaylistItem -> author?.name ?: songCountText ?: stringResource(Res.string.item_playlist)
    is SongItem -> artists.firstOrNull()?.name ?: stringResource(Res.string.item_song)
    is PodcastItem -> author?.name ?: episodeCountText ?: stringResource(Res.string.item_podcast)
    is EpisodeItem -> podcast?.name ?: author?.name ?: stringResource(Res.string.item_episode)
}


private fun YTItem.mediaGridPlaceholderType(): PlaceholderType = when (this) {
    is AlbumItem -> PlaceholderType.ALBUM
    is ArtistItem -> PlaceholderType.ARTIST
    is PlaylistItem -> PlaceholderType.PLAYLIST
    is PodcastItem -> PlaceholderType.PLAYLIST
    is SongItem -> PlaceholderType.SONG
    is EpisodeItem -> PlaceholderType.SONG
}


@Composable
private fun YTItem.mediaGridShape(): Shape = when (this) {
    is ArtistItem -> circleAwareShape()
    else -> MaterialTheme.shapes.medium
}


@Composable
fun YouTubeGridItem(
    item: YTItem,
    onClick: (YTItem) -> Unit,
    imageShape: Shape,
    alignment: Horizontal,
    titleAlign: TextAlign,
    placeholderType: PlaceholderType,
    centerPlayVisible: Boolean,
    contextMenuEnabled: Boolean,
    onContextMenuAction: (() -> Unit)? = null,
    onMoreClick: (() -> Unit)? = null,
    quickPlay: CornerQuickPlayConfig? = null,
    onClickSubtitle: (() -> Unit)? = null,
    subtitle: String,
    topStartOverlay: (@Composable BoxScope.() -> Unit)? = null,
    overlayContent: @Composable BoxScope.() -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val isArtist = item is ArtistItem
    val compact = LocalUiDensity.current == UiDensity.COMPACT
    val cardHeight = if (compact) 156.dp else 180.dp
    val aspectRatio = item.thumbnailAspectRatio()
    val cardWidth = cardHeight * aspectRatio
    val contentPadding = if (compact) 7.dp else 10.dp

    // Fuente propia para la pulsacion: las tarjetas de rejilla no tenian feedback de
    // hover/press de escritorio (escala suave), solo el salto de opacidad del scrim.
    val pressSource = remember { MutableInteractionSource() }
    val isPressed by pressSource.collectIsPressedAsState()
    var isHovered by remember { mutableStateOf(false) }

    val coverScale by animateDesktopPressScale(pressed = isPressed, hovered = isHovered)

    // Scrim y acciones de portada se abren con fade al pasar el raton por el item.
    val scrimAlpha by animateFloatAsState(
        targetValue = if (isHovered) 0.30f else 0f,
        animationSpec = expressiveFadeTween(),
        label = "gridScrim",
    )
    val actionAlpha by animateFloatAsState(
        targetValue = if (isHovered) 1f else 0f,
        animationSpec = expressiveFadeTween(),
        label = "gridActions",
    )
    val playAlpha by animateFloatAsState(
        targetValue = if (isHovered && centerPlayVisible) 1f else 0f,
        animationSpec = expressiveFadeTween(),
        label = "gridPlay",
    )
    val quickPlayAlpha by animateFloatAsState(
        targetValue = if (isHovered && quickPlay != null) 1f else 0f,
        animationSpec = expressiveFadeTween(),
        label = "gridQuickPlay",
    )
    // El titulo se atenua con el raton encima: refuerza que la imagen es el blanco del
    // click y evita que el texto compita con los iconos de accion.
    val titleAlpha by animateFloatAsState(
        targetValue = if (isHovered) 0.7f else 1f,
        animationSpec = expressiveFadeTween(),
        label = "gridTitleAlpha",
    )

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

    Box(modifier = modifier.width(cardWidth + contentPadding * 2).padding(contentPadding)) {
        Column(horizontalAlignment = alignment) {
            BoxForContainerContextMenuItem(
                modifier = Modifier
                    .then(coverSharedModifier)
                    .aspectRatio(aspectRatio)
                    .graphicsLayer {
                        scaleX = coverScale
                        scaleY = coverScale
                    }
                    .clip(imageShape)
                    .onHover { isHovered = it }
                    .clickable(
                        interactionSource = pressSource,
                        indication = null,
                    ) { onClick(item) }
                    .pointerHoverIcon(PointerIcon.Hand),
                enabled = contextMenuEnabled,
                onMenuAction = onContextMenuAction.let { { it?.invoke() } }
            ) { menuButtonModifier, openMenuFromButton ->
                MusicPlayerImage(
                    url = item.thumbnail,
                    contentDescription = item.title,
                    modifier = Modifier.fillMaxSize(),
                    shape = imageShape,
                    placeholderType = placeholderType,
                    iconSize = if (isArtist) 56.dp else 40.dp,
                    contentScale = ContentScale.Crop,
                    alignment = if (isArtist) Alignment.TopCenter else Alignment.Center,
                )

                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .alpha(scrimAlpha)
                        .background(Color.Black)
                )

                if (centerPlayVisible) {
                    Box(
                        modifier = Modifier.matchParentSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.PlayArrow,
                            stringResource(Res.string.play_item),
                            tint = Color.White,
                            modifier = Modifier
                                .size(56.dp)
                                .alpha(playAlpha)
                        )
                    }
                }

                if (onContextMenuAction != null) {
                    // Como el play: solo con el raton sobre el item, para no saturar la
                    // rejilla de iconos en reposo.
                    HoverCornerActionButton(
                        icon = Icons.Rounded.MoreVert,
                        contentDescription = stringResource(Res.string.options),
                        onClick = { onMoreClick?.invoke() ?: openMenuFromButton() },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                            .alpha(actionAlpha),
                        // El contenedor de la portada ya fija `PointerIcon.Hand`: repetirlo
                        // aqui creaba un segundo nodo de cursor para el mismo puntero.
                        buttonModifier = menuButtonModifier,
                        visible = isHovered,
                        onButtonHoverChange = { if (it) isHovered = true }
                    )
                }


                if (item is SongItem && item.isLive) {
                    LiveBadge(
                        compact = true,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(6.dp),
                    )
                }

                if (quickPlay != null) {
                    HoverCornerActionButton(
                        icon = Icons.Rounded.PlayArrow,
                        contentDescription = stringResource(Res.string.play_item),
                        onClick = quickPlay.onClick,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(6.dp)
                            .alpha(quickPlayAlpha),
                        visible = isHovered,
                        size = quickPlay.size,
                        iconSize = quickPlay.iconSize,
                        onButtonHoverChange = { if (it) isHovered = true }
                    )
                }

                topStartOverlay?.invoke(this)
            }

            Spacer(Modifier.height(10.dp))

            Text(
                text = item.title,
                style = MaterialTheme.typography.mediaItemTitle,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .alpha(titleAlpha),
                textAlign = titleAlign
            )

            if (subtitle.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                var subtitleHover by remember { mutableStateOf(false) }
                // Solo promete navegación si hay destino: sin onClickSubtitle
                // no hay subrayado, mano ni click (antes era un hover muerto).
                val subtitleClickable = onClickSubtitle != null
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(
                        textDecoration = if (subtitleHover && subtitleClickable) TextDecoration.Underline else TextDecoration.None,
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (subtitleClickable) Modifier.pointerHoverIcon(PointerIcon.Hand) else Modifier)
                        .onHover { subtitleHover = it }
                        .clickable(enabled = subtitleClickable) { onClickSubtitle?.invoke() },
                    textAlign = titleAlign
                )
            }
        }

        overlayContent()
    }
}



@Composable
fun MediaGridItem(
    title: String,
    subtitle: String,
    thumbnailUrl: String?,
    placeholderType: PlaceholderType,
    shape: Shape,
    onClick: () -> Unit,
    onPlay: (() -> Unit)? = null,
    onShuffle: (() -> Unit)? = null,
    onRemove: () -> Unit = {},
    isRemovable: Boolean = true,
    source: ItemContentSource = ItemContentSource.LOCAL,
    onExport: (() -> Unit)? = null,
    onRadio: (() -> Unit)? = null,
    onShare: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    playlistId: String? = null,
    albumId: String? = null,
) {
    val coverSharedModifier = when {
        playlistId != null -> Modifier.playlistCoverElement(playlistId)
        albumId != null -> Modifier.albumCoverElement(albumId)
        else -> Modifier
    }
    val compact = LocalUiDensity.current == UiDensity.COMPACT
    val cardPadding = if (compact) 6.dp else 8.dp
    val isCircle = isCircleLikeShape(shape)
    val alignment = if (isCircle) Alignment.CenterHorizontally else Alignment.Start
    val textAlign = if (isCircle) TextAlign.Center else TextAlign.Start
    var isImageHovered by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    val showImageActions = placeholderType == PlaceholderType.ALBUM ||
        placeholderType == PlaceholderType.PLAYLIST ||
        placeholderType == PlaceholderType.ARTIST

    // Mismo tratamiento que YouTubeGridItem: scrim y acciones con fade, y escala de
    // hover/press en la portada.
    val pressSource = remember { MutableInteractionSource() }
    val isPressed by pressSource.collectIsPressedAsState()
    val coverScale by animateDesktopPressScale(pressed = isPressed, hovered = isImageHovered)

    val actionsVisible = isImageHovered && showImageActions
    val overlayAlpha by animateFloatAsState(
        targetValue = if (actionsVisible) 0.30f else 0f,
        animationSpec = expressiveFadeTween(),
        label = "mediaScrim",
    )
    val playAlpha by animateFloatAsState(
        targetValue = if (actionsVisible && onPlay != null) 1f else 0f,
        animationSpec = expressiveFadeTween(),
        label = "mediaPlay",
    )
    // El menu de tres puntos solo aparece con el raton encima, como el play.
    val menuAlpha by animateFloatAsState(
        targetValue = if (actionsVisible) 1f else 0f,
        animationSpec = expressiveFadeTween(),
        label = "mediaMenu",
    )

    Box(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.medium)
                .padding(cardPadding),
            horizontalAlignment = alignment
        ) {
            BoxForContainerContextMenuItem(
                modifier = Modifier
                    .pointerHoverIcon(PointerIcon.Hand),
                enabled = showImageActions,
                onHoverChange = { isImageHovered = it },
                onMenuAction = {
                    showMenu = true
                }
            ) { menuButtonModifier, openMenuFromButton ->
                Box(
                    modifier = Modifier
                        .then(coverSharedModifier)
                        .graphicsLayer {
                            scaleX = coverScale
                            scaleY = coverScale
                        }
                        .clickable(
                            interactionSource = pressSource,
                            indication = null,
                            onClick = onClick,
                        )
                        .onHover { isImageHovered = it }
                ) {
                    MusicPlayerImage(
                        url = thumbnailUrl,
                        contentDescription = title,
                        modifier = Modifier.aspectRatio(1f).fillMaxWidth(),
                        shape = shape,
                        placeholderType = placeholderType,
                        iconSize = 40.dp,
                        contentScale = ContentScale.Crop,
                        alignment = if (isCircle) Alignment.TopCenter else Alignment.Center,
                        // Cards de grid se pintan a ~200-260dp: 192px basta y reduce el bitmap
                        // nativo (192^2x4 = 144 KB vs 256 KB a 256px) en pantallas con muchos covers.
                        coilSizeOverride = 192,
                    )

                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(
                                Color.Black.copy(alpha = overlayAlpha),
                                shape
                            )
                            .clip(shape)
                    )

                    if (showImageActions) {
                        // Lente sobre la portada en modo cristal; scrim clásico si no.
                        PButtonItemAction(
                            onClick = openMenuFromButton,
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = stringResource(Res.string.options),
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(6.dp)
                                .alpha(menuAlpha),
                            size = 32.dp,
                            iconSize = 18.dp,
                            contentTint = Color.White,
                            fallbackContainer = Color.Black.copy(alpha = 0.40f),
                        )
                    }

                    if (onPlay != null && showImageActions) {
                        PButtonItemAction(
                            onClick = onPlay,
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = stringResource(Res.string.play_item),
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(6.dp)
                                .alpha(playAlpha),
                            size = 34.dp,
                            iconSize = 20.dp,
                            contentTint = Color.White,
                            fallbackContainer = Color.Black.copy(alpha = 0.55f),
                        )
                    }
                }
            }

            CollectionContextMenuPopup(
                expanded = showMenu,
                onDismiss = { showMenu = false },
                title = title,
                isPlaylist = placeholderType == PlaceholderType.PLAYLIST,
                isArtist = placeholderType == PlaceholderType.ARTIST,
                onOpen = onClick,
                onPlay = onPlay,
                onShuffle = onShuffle,
                onRadio = onRadio,
                onShare = onShare,
                onRemoveFromLibrary = if (isRemovable) onRemove else null,
                onExport = onExport,
            )
            Spacer(Modifier.height(if (compact) 7.dp else 10.dp))
            Text(
                title,
                style = MaterialTheme.typography.mediaItemTitle,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
                textAlign = textAlign
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
                textAlign = textAlign
            )
        }
    }
}


@Composable
fun MediaGridItem(
    item: YTItem,
    onClick: () -> Unit,
    onPlay: (() -> Unit)? = null,
    onShuffle: (() -> Unit)? = null,
    onRemove: () -> Unit = {},
    isRemovable: Boolean = true,
    source: ItemContentSource = ItemContentSource.LOCAL,
    onExport: (() -> Unit)? = null,
    onRadio: (() -> Unit)? = null,
    onShare: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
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
    MediaGridItem(
        title = item.title,
        subtitle = item.mediaGridSubtitle(),
        thumbnailUrl = item.thumbnail,
        placeholderType = item.mediaGridPlaceholderType(),
        shape = item.mediaGridShape(),
        onClick = onClick,
        onPlay = onPlay,
        onShuffle = onShuffle,
        onRemove = onRemove,
        isRemovable = isRemovable,
        onExport = onExport,
        onRadio = onRadio,
        onShare = onShare,
        source = source,
        modifier = modifier,
        playlistId = (item as? PlaylistItem)?.id,
        albumId = (item as? AlbumItem)?.browseId,
    )
}
