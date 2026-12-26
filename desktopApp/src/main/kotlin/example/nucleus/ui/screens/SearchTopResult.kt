@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package example.nucleus.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import example.nucleus.generated.resources.Res
import example.nucleus.generated.resources.artist_mix
import example.nucleus.generated.resources.btn_save
import example.nucleus.generated.resources.item_album
import example.nucleus.generated.resources.item_artist
import example.nucleus.generated.resources.item_episode
import example.nucleus.generated.resources.item_playlist
import example.nucleus.generated.resources.item_podcast
import example.nucleus.generated.resources.item_song
import example.nucleus.generated.resources.item_video
import example.nucleus.generated.resources.more_options
import example.nucleus.generated.resources.play
import example.nucleus.generated.resources.shuffle
import example.nucleus.innertube.models.AlbumItem
import example.nucleus.innertube.models.Artist
import example.nucleus.innertube.models.ArtistItem
import example.nucleus.innertube.models.EpisodeItem
import example.nucleus.innertube.models.PlaylistItem
import example.nucleus.innertube.models.PodcastItem
import example.nucleus.innertube.models.SongItem
import example.nucleus.innertube.models.YTItem
import example.nucleus.navigation.ScreenConfig
import example.nucleus.ui.components.artwork.rememberArtworkColors
import example.nucleus.ui.components.common.PButton
import example.nucleus.ui.components.common.PButtonIcon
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
import example.nucleus.ui.screens.shared.SectionListItem
import example.nucleus.ui.screens.shared.playYTItem
import example.nucleus.ui.screens.shared.radioArtistItem
import example.nucleus.ui.screens.shared.shuffleYTItem
import example.nucleus.ui.themes.AppShapes
import example.nucleus.ui.utils.circleAwareShape
import example.nucleus.utils.LocalPlaylistsViewModel
import example.nucleus.viewmodels.PlayerViewModel
import org.jetbrains.compose.resources.stringResource

/**
 * Resultado principal de la búsqueda.
 *
 * Deliberadamente no es una tarjeta dentro de otra tarjeta: vive directamente
 * sobre el fondo de la pantalla, con la portada como ancla, tipografía de
 * titular y un halo muy suave tomado de la propia carátula. Los resultados
 * vecinos quedan al lado (o debajo en ventanas estrechas) como una lista
 * secundaria silenciosa, sin marcos ni divisores.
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
    val hasMenu = saveSong != null || item is AlbumItem || item is PlaylistItem || item is PodcastItem
    val coverShape = if (item is ArtistItem) circleAwareShape() else AppShapes.xLarge

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val stacked = maxWidth < 860.dp
        if (stacked) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                TopResultHero(
                    item = item,
                    coverSharedModifier = coverSharedModifier,
                    coverShape = coverShape,
                    saveSong = saveSong,
                    hasMenu = hasMenu,
                    compact = true,
                    playerViewModel = playerViewModel,
                    onItemClick = onItemClick,
                    onNavigate = nav,
                    onShowSave = { showSaveDialog = true },
                    onShowMenu = { showMenu = true },
                )
                if (sideItems.isNotEmpty()) {
                    TopResultSideList(
                        items = sideItems,
                        playerViewModel = playerViewModel,
                        onNavigate = onNavigate,
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TopResultHero(
                    item = item,
                    coverSharedModifier = coverSharedModifier,
                    coverShape = coverShape,
                    saveSong = saveSong,
                    hasMenu = hasMenu,
                    compact = false,
                    playerViewModel = playerViewModel,
                    onItemClick = onItemClick,
                    onNavigate = nav,
                    onShowSave = { showSaveDialog = true },
                    onShowMenu = { showMenu = true },
                    modifier = Modifier.weight(1f),
                )
                if (sideItems.isNotEmpty()) {
                    Spacer(Modifier.width(40.dp))
                    TopResultSideList(
                        items = sideItems,
                        playerViewModel = playerViewModel,
                        onNavigate = onNavigate,
                        modifier = Modifier.widthIn(min = 280.dp, max = 340.dp),
                    )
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
            queueTarget = item,
        )
        else -> Unit
    }
}

@Composable
private fun TopResultHero(
    item: YTItem,
    coverSharedModifier: Modifier,
    coverShape: Shape,
    saveSong: SongItem?,
    hasMenu: Boolean,
    compact: Boolean,
    playerViewModel: PlayerViewModel,
    onItemClick: (YTItem) -> Unit,
    onNavigate: (ScreenConfig) -> Unit,
    onShowSave: () -> Unit,
    onShowMenu: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val coverSize = if (compact) 132.dp else 164.dp
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TopResultArtwork(
            item = item,
            coverSize = coverSize,
            coverShape = coverShape,
            coverSharedModifier = coverSharedModifier,
            onOpenArtist = { onNavigate(ScreenConfig.Artist((item as ArtistItem).id)) },
        )
        Spacer(Modifier.width(if (compact) 14.dp else 20.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                style = if (compact) {
                    MaterialTheme.typography.headlineMediumEmphasized
                } else {
                    MaterialTheme.typography.headlineLargeEmphasized
                },
                color = scheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (item is ArtistItem) {
                            Modifier
                                .clip(AppShapes.small)
                                .clickable { onNavigate(ScreenConfig.Artist(item.id)) }
                                .pointerHoverIcon(PointerIcon.Hand)
                        } else {
                            Modifier
                        },
                    ),
            )
            Spacer(Modifier.height(6.dp))
            TopResultMeta(item = item, onNavigate = onNavigate, compact = compact)
            Spacer(Modifier.height(if (compact) 12.dp else 16.dp))
            TopResultActions(
                item = item,
                saveSong = saveSong,
                hasMenu = hasMenu,
                playerViewModel = playerViewModel,
                onItemClick = onItemClick,
                onNavigate = onNavigate,
                onShowSave = onShowSave,
                onShowMenu = onShowMenu,
            )
        }
    }
}

@Composable
private fun TopResultArtwork(
    item: YTItem,
    coverSize: androidx.compose.ui.unit.Dp,
    coverShape: Shape,
    coverSharedModifier: Modifier,
    onOpenArtist: () -> Unit,
) {
    val palette = rememberArtworkColors(item.thumbnail)
    val scheme = MaterialTheme.colorScheme
    val isDark = scheme.surface.luminance() < 0.5f
    val glow = if (palette.resolved) palette.vibrant else Color.Transparent
    val haloSize = coverSize + 40.dp
    Box(
        // El halo ocupa 20dp de más por lado, pero la portada debe quedar
        // alineada con el borde izquierdo del contenido de búsqueda.
        modifier = Modifier
            .offset(x = (-20).dp)
            .size(haloSize),
        contentAlignment = Alignment.Center,
    ) {
        if (glow != Color.Transparent) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .drawBehind {
                        val center = androidx.compose.ui.geometry.Offset(size.width / 2f, size.height / 2f)
                        val radius = minOf(size.width, size.height) / 2f
                        drawRect(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    glow.copy(alpha = if (isDark) 0.24f else 0.15f),
                                    glow.copy(alpha = if (isDark) 0.09f else 0.05f),
                                    Color.Transparent,
                                ),
                                center = center,
                                radius = radius,
                            ),
                        )
                    },
            )
        }
        MusicPlayerImage(
            url = item.thumbnail.resizeThumbnailUrl(480),
            contentDescription = item.title,
            modifier = Modifier
                .size(coverSize)
                .then(coverSharedModifier)
                .then(
                    if (item is ArtistItem) {
                        Modifier
                            .clickable(onClick = onOpenArtist)
                            .pointerHoverIcon(PointerIcon.Hand)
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
    }
}

@Composable
private fun TopResultMeta(
    item: YTItem,
    onNavigate: (ScreenConfig) -> Unit,
    compact: Boolean,
) {
    val scheme = MaterialTheme.colorScheme
    val secondary = scheme.onSurfaceVariant
    val primaryStyle = if (compact) {
        MaterialTheme.typography.bodyMedium
    } else {
        MaterialTheme.typography.bodyLarge
    }
    val metaStyle = MaterialTheme.typography.bodySmall

    @Composable
    fun ArtistLine(artists: List<Artist>) {
        FlowRow(verticalArrangement = Arrangement.Center) {
            artists.forEachIndexed { index, artist ->
                val artistId = artist.id
                Text(
                    text = artist.name,
                    style = primaryStyle,
                    color = secondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = if (artistId != null) {
                        Modifier
                            .clip(AppShapes.extraSmall)
                            .clickable { onNavigate(ScreenConfig.Artist(artistId)) }
                            .pointerHoverIcon(PointerIcon.Hand)
                    } else {
                        Modifier
                    },
                )
                if (index < artists.lastIndex) {
                    Text(", ", style = primaryStyle, color = secondary, maxLines = 1)
                }
            }
        }
    }

    @Composable
    fun MetaText(text: String) {
        Text(text = text, style = metaStyle, color = secondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }

    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        when (item) {
            is SongItem -> {
                if (item.artists.isNotEmpty()) ArtistLine(item.artists)
                val type = stringResource(if (item.isVideoSong) Res.string.item_video else Res.string.item_song)
                val album = item.album?.name?.takeIf { it.isNotBlank() }
                MetaText(if (album != null) "$type · $album" else type)
            }
            is AlbumItem -> {
                val artists = item.artists.orEmpty()
                if (artists.isNotEmpty()) {
                    ArtistLine(artists)
                    MetaText(stringResource(Res.string.item_album))
                } else {
                    MetaText(stringResource(Res.string.item_album))
                }
            }
            is ArtistItem -> MetaText(stringResource(Res.string.item_artist))
            is PlaylistItem -> {
                item.author?.name?.takeIf { it.isNotBlank() }?.let {
                    Text(text = it, style = primaryStyle, color = secondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                MetaText(stringResource(Res.string.item_playlist))
            }
            is PodcastItem -> {
                item.author?.name?.takeIf { it.isNotBlank() }?.let {
                    Text(text = it, style = primaryStyle, color = secondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                val type = stringResource(Res.string.item_podcast)
                val count = item.episodeCountText?.takeIf { it.isNotBlank() }
                MetaText(if (count != null) "$type · $count" else type)
            }
            is EpisodeItem -> {
                (item.podcast?.name ?: item.author?.name)?.takeIf { it.isNotBlank() }?.let {
                    Text(text = it, style = primaryStyle, color = secondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                val type = stringResource(Res.string.item_episode)
                val date = item.publishDateText?.takeIf { it.isNotBlank() }
                MetaText(if (date != null) "$type · $date" else type)
            }
        }
    }
}

@Composable
private fun TopResultActions(
    item: YTItem,
    saveSong: SongItem?,
    hasMenu: Boolean,
    playerViewModel: PlayerViewModel,
    onItemClick: (YTItem) -> Unit,
    onNavigate: (ScreenConfig) -> Unit,
    onShowSave: () -> Unit,
    onShowMenu: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val actionPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (item is ArtistItem) {
            PButton(
                onClick = { shuffleYTItem(item, playerViewModel, onItemClick) },
                contentPadding = actionPadding,
            ) {
                Icon(Icons.Filled.Shuffle, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(Res.string.shuffle),
                    style = MaterialTheme.typography.labelLargeEmphasized,
                )
            }
            val mixLabel = stringResource(Res.string.artist_mix)
            PButtonIcon(
                onClick = { radioArtistItem(item, playerViewModel) { onItemClick(item) } },
                modifier = Modifier.size(44.dp),
                tooltip = mixLabel,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Radio,
                    contentDescription = mixLabel,
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp),
                )
            }
        } else {
            PButton(
                onClick = { playYTItem(item, onNavigate, playerViewModel, onItemClick) },
                contentPadding = actionPadding,
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(Res.string.play),
                    style = MaterialTheme.typography.labelLargeEmphasized,
                )
            }
            if (saveSong != null) {
                val saveLabel = stringResource(Res.string.btn_save)
                PButtonIcon(
                    onClick = onShowSave,
                    modifier = Modifier.size(44.dp),
                    tooltip = saveLabel,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.PlaylistAdd,
                        contentDescription = saveLabel,
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
        if (hasMenu) {
            val moreLabel = stringResource(Res.string.more_options)
            PButtonIcon(
                onClick = onShowMenu,
                modifier = Modifier.size(44.dp),
                tooltip = moreLabel,
            ) {
                Icon(
                    imageVector = Icons.Default.MoreVert,
                    contentDescription = moreLabel,
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}

@Composable
private fun TopResultSideList(
    items: List<YTItem>,
    playerViewModel: PlayerViewModel,
    onNavigate: ((ScreenConfig) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        items.forEach { sideItem ->
            SectionListItem(
                item = sideItem,
                onNavigate = onNavigate,
                playerViewModel = playerViewModel,
            )
        }
    }
}
