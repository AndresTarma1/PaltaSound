package example.nucleus.ui.screens.playlist

import example.nucleus.ui.components.common.PButtonItemAction

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.glass.hazeGlass
import example.nucleus.ui.components.glass.LocalContentHaze
import example.nucleus.ui.components.glass.LocalLiquidGlass
import example.nucleus.ui.components.glass.LocalRailHaze
import example.nucleus.ui.components.glass.rememberLiquidGlassStyle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Explicit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.AddBox
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import example.nucleus.ui.components.MediaListRow
import example.nucleus.ui.components.mediaListThumbnailSize
import example.nucleus.ui.components.mediaPlaceholderShape
import example.nucleus.ui.components.player.LikeToggle
import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import example.nucleus.ui.components.BoxForContainerContextMenuItem
import example.nucleus.ui.components.dialogs.ConfirmDestructiveActionDialog
import example.nucleus.ui.components.song.DownloadIndicator
import example.nucleus.ui.components.song.AddToPlaylistDialog
import example.nucleus.ui.components.images.MusicPlayerImage
import example.nucleus.ui.components.images.PlaceholderType
import example.nucleus.ui.components.context.SongContextMenuPopup
import example.nucleus.download.DownloadState
import example.nucleus.generated.resources.Res
import example.nucleus.generated.resources.*
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import example.nucleus.utils.LocalDownloadViewModel
import example.nucleus.utils.LocalPlayerViewModel
import example.nucleus.ui.helpers.desktopInteractiveSurface
import example.nucleus.ui.helpers.rememberSongDownloadState
import example.nucleus.ui.helpers.rememberSongLikedState
import example.nucleus.ui.screens.shared.formatDuration
import example.nucleus.ui.themes.AppShapes
import example.nucleus.data.repository.UiDensity
import example.nucleus.ui.themes.LocalMiniPlayerInset
import example.nucleus.ui.themes.LocalUiDensity
import example.nucleus.ui.themes.mediaItemTitle
import example.nucleus.utils.LocalSnackbarHostState
import example.nucleus.utils.LocalSnackbarScope
import example.nucleus.innertube.models.SongItem
import example.nucleus.utils.LocalPlaylistsViewModel
import kotlinx.coroutines.launch
import org.jetbrains.jewel.foundation.modifier.onHover

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun MultiSongSelectionBar(
    selectedSongs: List<SongItem>,
    allSongIds: List<String> = emptyList(),
    isLocalPlaylist: Boolean,
    onClearSelection: () -> Unit,
    onSelectAll: (() -> Unit)? = null,
    onRemoveFromPlaylist: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val downloadViewModel = LocalDownloadViewModel.current
    val playlistsViewModel = LocalPlaylistsViewModel.current
    var showPlaylistDialog by remember { mutableStateOf(false) }
    var showRemoveConfirm by remember { mutableStateOf(false) }
    val snackbar = LocalSnackbarHostState.current
    val scope = LocalSnackbarScope.current
    val allSelected = allSongIds.isNotEmpty() && selectedSongs.size == allSongIds.size

    if (selectedSongs.isEmpty()) return
    val playerInset = LocalMiniPlayerInset.current
    val bottomPad = 16.dp + playerInset
    val barGlass = LocalLiquidGlass.current
    val barHaze = LocalRailHaze.current ?: LocalContentHaze.current
    val useBarGlass = barGlass && barHaze != null
    val barShape = AppShapes.xLarge
    val barStyle = if (useBarGlass) {
        rememberLiquidGlassStyle(
            shape = barShape,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        )
    } else null

    if (showRemoveConfirm) {
        ConfirmDestructiveActionDialog(
            title = stringResource(Res.string.confirm_delete_songs_title),
            message = stringResource(Res.string.confirm_delete_songs_message, selectedSongs.size),
            confirmText = stringResource(Res.string.confirm_delete_songs_btn),
            onConfirm = {
                selectedSongs.forEach { onRemoveFromPlaylist?.invoke(it.id) }
                scope.launch {
                    snackbar.showSnackbar(getString(Res.string.songs_removed_from_playlist, selectedSongs.size))
                }
                onClearSelection()
            },
            onDismiss = { showRemoveConfirm = false }
        )
    }

    Surface(
        tonalElevation = 0.dp,
        shadowElevation = if (useBarGlass) 0.dp else 6.dp,
        shape = AppShapes.xLarge,
        color = if (useBarGlass) Color.Transparent else MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier
            .padding(
                start = 16.dp,
                end = 16.dp,
                top = 16.dp,
                bottom = bottomPad,
            )
            .then(
                if (useBarGlass) {
                    Modifier.hazeGlass(
                        input = HazeInput.Sources(barHaze),
                        style = barStyle!!,
                    )
                } else Modifier,
            ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                stringResource(Res.string.selected_count, selectedSongs.size),
                style = MaterialTheme.typography.labelLargeEmphasized,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 10.dp)
            )
            if (onSelectAll != null && allSongIds.isNotEmpty()) {
                if (allSelected) {
                    PButtonItemAction(
                        onClick = onClearSelection,
                        imageVector = Icons.Default.Clear,
                        contentDescription = stringResource(Res.string.cd_deselect_all),
                        size = 40.dp,
                        iconSize = 24.dp,
                        fallbackContainer = MaterialTheme.colorScheme.secondaryContainer,
                        fallbackContent = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                } else {
                    PButtonItemAction(
                        onClick = onSelectAll,
                        imageVector = Icons.Default.AddBox,
                        contentDescription = stringResource(Res.string.cd_select_all),
                        size = 40.dp,
                        iconSize = 24.dp,
                        fallbackContainer = MaterialTheme.colorScheme.secondaryContainer,
                        fallbackContent = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
            }
            PButtonItemAction(
                onClick = { showPlaylistDialog = true },
                imageVector = Icons.AutoMirrored.Filled.PlaylistAdd,
                contentDescription = stringResource(Res.string.cd_add_to_playlist),
                size = 40.dp,
                iconSize = 24.dp,
                fallbackContainer = MaterialTheme.colorScheme.secondaryContainer,
                fallbackContent = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            PButtonItemAction(
                onClick = { downloadViewModel.downloadAll(selectedSongs) },
                imageVector = Icons.Default.Download,
                contentDescription = stringResource(Res.string.cd_download),
                size = 40.dp,
                iconSize = 24.dp,
                fallbackContainer = MaterialTheme.colorScheme.secondaryContainer,
                fallbackContent = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            if (isLocalPlaylist && onRemoveFromPlaylist != null) {
                PButtonItemAction(
                    onClick = { showRemoveConfirm = true },
                    imageVector = Icons.Default.Delete,
                    contentDescription = stringResource(Res.string.cd_remove_from_playlist),
                    size = 40.dp,
                    iconSize = 24.dp,
                    contentTint = MaterialTheme.colorScheme.error,
                    fallbackContainer = MaterialTheme.colorScheme.errorContainer,
                    fallbackContent = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
            PButtonItemAction(
                onClick = onClearSelection,
                imageVector = Icons.Default.Close,
                contentDescription = stringResource(Res.string.btn_cancel),
                size = 40.dp,
                iconSize = 24.dp,
                fallbackContainer = MaterialTheme.colorScheme.secondaryContainer,
                fallbackContent = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }
    }

    if (showPlaylistDialog) {
        AddToPlaylistDialog(
            songs = selectedSongs,
            playlistsViewModel = playlistsViewModel,
            onDismiss = {
                showPlaylistDialog = false
                onClearSelection()
            }
        )
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun SongListItem(
    albumIndex: Int? = null,
    song: SongItem,
    onPlay: () -> Unit,
    onGoToArtist: ((String) -> Unit)? = null,
    onGoToAlbum: ((String) -> Unit)? = null,
    isSelected: Boolean = false,
    selectionMode: Boolean = false,
    onSelectionChange: ((Boolean) -> Unit)? = null,
    isLocalPlaylist: Boolean = false,
    onRemoveFromPlaylist: ((String) -> Unit)? = null,
    /** Si no es null, sustituye el botón `...` por un botón para añadir la canción. */
    onAddToPlaylist: (() -> Unit)? = null,
    isAddingToPlaylist: Boolean = false,
    dragHandleModifier: Modifier? = null,
    onFocusChange: ((Boolean) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val downloadViewModel = LocalDownloadViewModel.current
    val downloadState by rememberSongDownloadState(song.id, downloadViewModel)
    val showDownloadIndicator = downloadState != null && downloadState !is DownloadState.Cancelled
    val playerViewModel = LocalPlayerViewModel.current
    val liked = rememberSongLikedState(song.id, playerViewModel)
    val focusManager = LocalFocusManager.current
    val compact = LocalUiDensity.current == UiDensity.COMPACT
    val thumbSize = mediaListThumbnailSize()
    val albumIndexWidth = if (compact) 32.dp else 36.dp
    val thumbDecodePx = maxOf(
        128,
        (with(LocalDensity.current) { thumbSize.toPx() } * 1.15f).toInt(),
    )
    var showContextMenu by remember { mutableStateOf(false) }

    MediaListRow(
        title = song.title,
        subtitle = song.artists.joinToString(", ") { it.name }.ifEmpty { stringResource(Res.string.unknown_artist) },
        modifier = modifier,
        isSelected = isSelected,
        onClick = {
            if (selectionMode && onSelectionChange != null) onSelectionChange(!isSelected)
            else onPlay()
        },
        onMenuAction = { showContextMenu = true },
        onFocusChange = onFocusChange,
        badgeContent = {
            if (showDownloadIndicator) {
                DownloadIndicator(
                    state = downloadState,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
            }
            if (song.explicit) {
                Icon(
                    Icons.Default.Explicit,
                    null,
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                )
                Spacer(Modifier.width(6.dp))
            }
        },
        leadingContent = { isHovered ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (dragHandleModifier != null) {
                    Box(
                        modifier = dragHandleModifier.size(28.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Rounded.DragIndicator,
                            null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                }
                Box(
                    modifier = Modifier
                        .width(thumbSize)
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable {
                            focusManager.clearFocus()
                            onPlay()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    if (albumIndex != null) {
                        Box(
                            modifier = Modifier.width(albumIndexWidth),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (isHovered) {
                                Icon(
                                    Icons.Default.PlayArrow,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            } else {
                                Text(
                                    text = albumIndex.toString(),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    } else {
                        val thumbShape = mediaPlaceholderShape(PlaceholderType.SONG)
                        Box(modifier = Modifier.size(thumbSize)) {
                            MusicPlayerImage(
                                url = song.thumbnail,
                                contentDescription = song.title,
                                modifier = Modifier.matchParentSize(),
                                contentScale = ContentScale.Crop,
                                isLowRes = true,
                                coilSizeOverride = thumbDecodePx,
                                shape = thumbShape,
                                placeholderType = PlaceholderType.SONG,
                                iconSize = 24.dp,
                            )
                            Box(
                                modifier = Modifier
                                    .matchParentSize()
                                    .background(
                                        Color.Black.copy(alpha = if (isHovered) 0.4f else 0f),
                                        shape = thumbShape,
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PlayArrow,
                                    contentDescription = stringResource(Res.string.play),
                                    tint = Color.White.copy(alpha = if (isHovered) 1f else 0f),
                                    modifier = Modifier.size(28.dp),
                                )
                            }
                        }
                    }
                }
            }
        },
        trailingContent = { openMenu, isHovered ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End,
            ) {
                // La carátula conserva el foco al reproducir. Reservar el mismo
                // ancho evita que el texto se recoloque al cambiar hover/foco.
                Box(modifier = Modifier.width(if (selectionMode) 0.dp else 76.dp)) {
                    if (isHovered && !selectionMode) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            LikeToggle(
                                liked = liked,
                                onToggle = { playerViewModel.toggleLikeForSong(song) },
                            )
                            if (onAddToPlaylist != null) {
                                if (isAddingToPlaylist) {
                                    Box(
                                        modifier = Modifier.size(36.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp,
                                        )
                                    }
                                } else {
                                    PButtonItemAction(
                                        onClick = onAddToPlaylist,
                                        imageVector = Icons.Default.Add,
                                        contentDescription = stringResource(Res.string.playlist_add_suggestion),
                                        size = 36.dp,
                                        iconSize = 20.dp,
                                    )
                                }
                            } else {
                                PButtonItemAction(
                                    onClick = openMenu,
                                    imageVector = Icons.Default.MoreVert,
                                    contentDescription = stringResource(Res.string.options),
                                    size = 36.dp,
                                    iconSize = 20.dp,
                                )
                            }
                        }
                    }
                }
                Box(modifier = Modifier.width(48.dp), contentAlignment = Alignment.Center) {
                    if (selectionMode || isHovered) {
                        Checkbox(
                            checked = isSelected,
                            onCheckedChange = { onSelectionChange?.invoke(it) },
                        )
                    } else {
                        Text(
                            text = song.duration?.takeIf { it > 0 }?.let { formatDuration(it) }.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.width(44.dp),
                        )
                    }
                }
            }
        },
        menuContent = {
            SongContextMenuPopup(
                expanded = showContextMenu,
                onDismiss = { showContextMenu = false },
                song = song,
                onRemoveFromPlaylist = if (isLocalPlaylist) { { onRemoveFromPlaylist?.invoke(song.id) } } else null,
                onGoToArtist = onGoToArtist,
                onGoToAlbum = onGoToAlbum,
            )
        },
    )
}
