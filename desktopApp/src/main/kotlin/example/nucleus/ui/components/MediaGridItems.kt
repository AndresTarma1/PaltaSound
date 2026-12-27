package example.nucleus.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import example.nucleus.data.repository.UiDensity
import example.nucleus.generated.resources.Res
import example.nucleus.generated.resources.options
import example.nucleus.generated.resources.play_item
import example.nucleus.innertube.models.ArtistItem
import example.nucleus.innertube.models.SongItem
import example.nucleus.innertube.models.YTItem
import example.nucleus.ui.components.context.CollectionContextMenuPopup
import example.nucleus.ui.components.images.MusicPlayerImage
import example.nucleus.ui.components.images.PlaceholderType
import example.nucleus.ui.components.player.LiveBadge
import example.nucleus.ui.helpers.animateDesktopPressScale
import example.nucleus.ui.themes.LocalUiDensity
import example.nucleus.ui.themes.expressiveFadeTween
import example.nucleus.ui.themes.mediaItemTitle
import example.nucleus.utils.thumbnailAspectRatio
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.jewel.foundation.modifier.onHover

/**
 * Card de rejilla única de la app (Home, Search, Library, Artist, Album…).
 *
 * Antes existían dos implementaciones paralelas (`YouTubeGridItem` y
 * `MediaGridItem`) que duplicaban cover, hover, scrim, botones de acción, menú y
 * tipografía y ya habían divergido. Toda la parte visual/interactiva vive aquí;
 * los adaptadores solo traducen un `YTItem` o una entrada sintética de Library
 * a estos parámetros.
 */
@Composable
internal fun MediaGridCard(
    title: String,
    subtitle: String,
    thumbnailUrl: String?,
    placeholderType: PlaceholderType,
    imageShape: Shape,
    aspectRatio: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    horizontalAlignment: Alignment.Horizontal = Alignment.Start,
    titleAlign: TextAlign = TextAlign.Start,
    centerPlayVisible: Boolean = false,
    contextMenuEnabled: Boolean = true,
    onContextMenuAction: (() -> Unit)? = null,
    onMoreClick: (() -> Unit)? = null,
    quickPlay: CornerQuickPlayConfig? = null,
    onClickSubtitle: (() -> Unit)? = null,
    live: Boolean = false,
    coverSharedModifier: Modifier = Modifier,
    topStartOverlay: (@Composable BoxScope.() -> Unit)? = null,
    overlayContent: @Composable BoxScope.() -> Unit = {},
) {
    val compact = LocalUiDensity.current == UiDensity.COMPACT
    val cardHeight = if (compact) 156.dp else 180.dp
    val cardWidth = cardHeight * aspectRatio
    val contentPadding = if (compact) 7.dp else 10.dp
    val isArtist = placeholderType == PlaceholderType.ARTIST
    // El tamaño de decodificación debe ir en píxeles reales (dp × densidad),
    // no en un valor fijo: en pantallas con escalado 125-200 % un bitmap de
    // 192 px se estira y se ve borroso. Se mantiene 384 px como suelo para no
    // perder calidad respecto al comportamiento anterior en pantallas 1x.
    val coverDecodePx = maxOf(
        384,
        (with(LocalDensity.current) { maxOf(cardWidth, cardHeight).toPx() } * 1.15f).toInt(),
    )

    // Fuente propia para la pulsación: las tarjetas de rejilla tienen feedback de
    // hover/press de escritorio (escala suave) además del scrim.
    val focusManager = LocalFocusManager.current
    val pressSource = remember { MutableInteractionSource() }
    val isPressed by pressSource.collectIsPressedAsState()
    val isFocused by pressSource.collectIsFocusedAsState()
    var isHovered by remember { mutableStateOf(false) }

    val coverScale by animateDesktopPressScale(pressed = isPressed, hovered = isHovered)

    // Un solo fundido de hover para scrim, acciones y título.
    val hoverAlpha by animateFloatAsState(
        targetValue = if (isHovered) 1f else 0f,
        animationSpec = expressiveFadeTween(),
        label = "gridHover",
    )
    val scrimAlpha = hoverAlpha * 0.30f
    val actionAlpha = hoverAlpha
    val playAlpha = if (centerPlayVisible) hoverAlpha else 0f
    val quickPlayAlpha = if (quickPlay != null) hoverAlpha else 0f
    val titleAlpha = 1f - 0.3f * hoverAlpha

    Box(modifier = modifier.width(cardWidth + contentPadding * 2).padding(contentPadding)) {
        Column(horizontalAlignment = horizontalAlignment) {
            BoxForContainerContextMenuItem(
                modifier = Modifier
                    .then(coverSharedModifier)
                    .aspectRatio(aspectRatio)
                    .graphicsLayer {
                        scaleX = coverScale
                        scaleY = coverScale
                    }
                    .clip(imageShape)
                    .clickable(
                        interactionSource = pressSource,
                        indication = null,
                    ) {
                        focusManager.clearFocus()
                        onClick()
                    }
                    .pointerHoverIcon(PointerIcon.Hand),
                enabled = contextMenuEnabled,
                onMenuAction = onContextMenuAction.let { action -> { action?.invoke() } },
            ) { menuButtonModifier, openMenuFromButton ->
                // El hover se actualiza aquí (no en el modifier) para que el botón de
                // menú pueda mantener la tarjeta "hovered" mientras el puntero está encima.
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .onHover { isHovered = it }
                ) {
                    MusicPlayerImage(
                        url = thumbnailUrl,
                        contentDescription = title,
                        modifier = Modifier.fillMaxSize(),
                        shape = imageShape,
                        placeholderType = placeholderType,
                        iconSize = if (isArtist) 56.dp else 40.dp,
                        contentScale = ContentScale.Crop,
                        alignment = if (isArtist) Alignment.TopCenter else Alignment.Center,
                        coilSizeOverride = coverDecodePx,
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
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Rounded.PlayArrow,
                                stringResource(Res.string.play_item),
                                tint = Color.White,
                                modifier = Modifier
                                    .size(56.dp)
                                    .alpha(playAlpha),
                            )
                        }
                    }

                    if (onContextMenuAction != null) {
                        HoverCornerActionButton(
                            icon = Icons.Rounded.MoreVert,
                            contentDescription = stringResource(Res.string.options),
                            onClick = { onMoreClick?.invoke() ?: openMenuFromButton() },
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(6.dp)
                                .alpha(actionAlpha),
                            buttonModifier = menuButtonModifier,
                            visible = isHovered,
                            onButtonHoverChange = { if (it) isHovered = true },
                        )
                    }

                    if (live) {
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
                            onButtonHoverChange = { if (it) isHovered = true },
                        )
                    }

                    topStartOverlay?.invoke(this)
                }
            }

            Spacer(Modifier.height(10.dp))

            Text(
                text = title,
                style = MaterialTheme.typography.mediaItemTitle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .alpha(titleAlpha),
                textAlign = titleAlign,
            )

            if (subtitle.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                var subtitleHover by remember { mutableStateOf(false) }
                // Solo promete navegación si hay destino: sin onClickSubtitle
                // no hay subrayado, mano ni click.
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
                    textAlign = titleAlign,
                )
            }
        }

        overlayContent()
    }
}

/**
 * Adaptador canónico para items de YouTube Music. Los wrappers de sección
 * (`SongGridItem`, `AlbumGridItem`, …) y Library pasan por esta misma card.
 */
@Composable
fun YouTubeGridItem(
    item: YTItem,
    onClick: (YTItem) -> Unit,
    centerPlayVisible: Boolean,
    contextMenuEnabled: Boolean,
    onContextMenuAction: (() -> Unit)? = null,
    onMoreClick: (() -> Unit)? = null,
    quickPlay: CornerQuickPlayConfig? = null,
    onClickSubtitle: (() -> Unit)? = null,
    topStartOverlay: (@Composable BoxScope.() -> Unit)? = null,
    overlayContent: @Composable BoxScope.() -> Unit = {},
    modifier: Modifier = Modifier,
    horizontalAlignment: Alignment.Horizontal = Alignment.Start,
    titleAlign: TextAlign = TextAlign.Start,
) {
    RegisterYTItemCollectionPreview(item)
    val isArtist = item is ArtistItem
    MediaGridCard(
        title = item.title,
        subtitle = item.mediaSubtitle(),
        thumbnailUrl = item.thumbnail,
        placeholderType = item.mediaPlaceholderType(),
        imageShape = item.mediaShape(),
        aspectRatio = item.thumbnailAspectRatio(),
        onClick = { onClick(item) },
        modifier = modifier,
        horizontalAlignment = horizontalAlignment,
        titleAlign = titleAlign,
        centerPlayVisible = centerPlayVisible,
        contextMenuEnabled = contextMenuEnabled,
        onContextMenuAction = onContextMenuAction,
        onMoreClick = onMoreClick,
        quickPlay = quickPlay,
        onClickSubtitle = onClickSubtitle,
        live = item is SongItem && item.isLive,
        coverSharedModifier = item.coverSharedModifier(),
        topStartOverlay = topStartOverlay,
        overlayContent = overlayContent,
    )
}

/**
 * Entrada sintética de Library (Descargas, playlists/álbumes descargados) que no
 * tiene un `YTItem` remoto pero se pinta con la misma card que el resto.
 */
@Composable
fun MediaGridItem(
    title: String,
    subtitle: String,
    thumbnailUrl: String?,
    placeholderType: PlaceholderType,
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
    var showMenu by remember { mutableStateOf(false) }
    val isArtist = placeholderType == PlaceholderType.ARTIST

    MediaGridCard(
        title = title,
        subtitle = subtitle,
        thumbnailUrl = thumbnailUrl,
        placeholderType = placeholderType,
        imageShape = mediaPlaceholderShape(placeholderType),
        aspectRatio = 1f,
        onClick = onClick,
        modifier = modifier,
        horizontalAlignment = if (isArtist) Alignment.CenterHorizontally else Alignment.Start,
        titleAlign = if (isArtist) TextAlign.Center else TextAlign.Start,
        centerPlayVisible = false,
        contextMenuEnabled = true,
        onContextMenuAction = { showMenu = true },
        quickPlay = onPlay?.let { action ->
            CornerQuickPlayConfig(size = 40.dp, iconSize = 20.dp, onClick = action)
        },
        coverSharedModifier = Modifier,
        overlayContent = {
            CollectionContextMenuPopup(
                expanded = showMenu,
                onDismiss = { showMenu = false },
                title = title,
                isPlaylist = placeholderType == PlaceholderType.PLAYLIST,
                isArtist = isArtist,
                onOpen = onClick,
                onPlay = onPlay,
                onShuffle = onShuffle,
                onRadio = onRadio,
                onShare = onShare,
                onRemoveFromLibrary = if (isRemovable) onRemove else null,
                onExport = onExport,
                queueTarget = null,
            )
        },
    )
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
    var showMenu by remember { mutableStateOf(false) }
    RegisterYTItemCollectionPreview(item)
    val isArtist = item is ArtistItem

    MediaGridCard(
        title = item.title,
        subtitle = item.mediaSubtitle(),
        thumbnailUrl = item.thumbnail,
        placeholderType = item.mediaPlaceholderType(),
        imageShape = item.mediaShape(),
        aspectRatio = item.thumbnailAspectRatio(),
        onClick = onClick,
        modifier = modifier,
        horizontalAlignment = if (isArtist) Alignment.CenterHorizontally else Alignment.Start,
        titleAlign = if (isArtist) TextAlign.Center else TextAlign.Start,
        centerPlayVisible = false,
        contextMenuEnabled = true,
        onContextMenuAction = { showMenu = true },
        quickPlay = onPlay?.let { action ->
            CornerQuickPlayConfig(size = 40.dp, iconSize = 20.dp, onClick = action)
        },
        live = item is SongItem && item.isLive,
        coverSharedModifier = item.coverSharedModifier(),
        overlayContent = {
            CollectionContextMenuPopup(
                expanded = showMenu,
                onDismiss = { showMenu = false },
                title = item.title,
                isPlaylist = item.mediaPlaceholderType() == PlaceholderType.PLAYLIST,
                isArtist = isArtist,
                onOpen = onClick,
                onPlay = onPlay,
                onShuffle = onShuffle,
                onRadio = onRadio,
                onShare = onShare,
                onRemoveFromLibrary = if (isRemovable) onRemove else null,
                onExport = onExport,
                queueTarget = item,
            )
        },
    )
}
