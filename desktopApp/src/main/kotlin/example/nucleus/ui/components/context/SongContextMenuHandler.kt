package example.nucleus.ui.components.context

import example.nucleus.ui.components.menu.AppMenuTokens
import example.nucleus.ui.components.common.PButtonToggle

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.automirrored.rounded.ArrowForwardIos
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.glass.hazeGlass
import example.nucleus.download.DownloadState
import example.nucleus.innertube.models.SongItem
import example.nucleus.generated.resources.Res
import example.nucleus.generated.resources.*
import example.nucleus.ui.components.glass.LocalContentHaze
import example.nucleus.ui.components.glass.LocalGlassHaze
import example.nucleus.ui.components.glass.LocalLiquidGlass
import example.nucleus.ui.components.glass.rememberLiquidGlassStyle
import example.nucleus.ui.themes.AppShapes
import org.jetbrains.compose.resources.stringResource

/**
 * Un id de artista solo sirve para navegar si es un browseId real de YouTube.
 * Los ids sinteticos `local:<hash>` (canciones de Listen Together o búsquedas
 * sin link) solo existen para que el nombre persista en la BD.
 */
internal fun String?.isBrowsableArtistId(): Boolean =
    !this.isNullOrBlank() && !this.startsWith("local:")

sealed interface SongMenuAction {    data object StartRadio : SongMenuAction
    data object ToggleLike : SongMenuAction
    data object Download : SongMenuAction
    data object CancelDownload : SongMenuAction
    data object RemoveDownload : SongMenuAction
    data object PlayNext : SongMenuAction
    data object AddToQueue : SongMenuAction
    data object AddToPlaylist : SongMenuAction
    data object RemoveFromLibrary : SongMenuAction
    data object RemoveFromPlaylist : SongMenuAction
    /** Varios artistas: abrir el BottomSheet para elegir. */
    data object ShowArtists : SongMenuAction
}

@Composable
private fun MenuLeadingIcon(
    icon: ImageVector,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    Icon(
        imageVector = icon,
        contentDescription = null,
        tint = tint,
//        modifier = Modifier.size(MenuDefaults.LeadingIconSize),
    )
}

private data class DownloadMenuSpec(
    val label: String,
    val icon: ImageVector,
    val tint: Color,
    val action: SongMenuAction,
)

/** Un solo item dentro de un grupo, con la forma correcta según su posición. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun GroupMenuItem(
    text: String,
    icon: ImageVector,
    itemIndex: Int,
    groupItemCount: Int,
    tint: Color = MaterialTheme.colorScheme.primary,
    trailingIcon: @Composable (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    DropdownMenuItem(
        text = { Text(text) },
        leadingIcon = { MenuLeadingIcon(icon, tint) },
        trailingContent = trailingIcon ?: {},
        shape = groupItemShapeOf(itemIndex, groupItemCount),
        onClick = onClick,
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SongContextMenuContent(
    song: SongItem,
    liked: Boolean,
    downloadState: DownloadState?,
    showQueueActions: Boolean = true,
    showRemoveFromLibrary: Boolean = false,
    showRemoveFromPlaylist: Boolean = false,
    onGoToArtist: ((String) -> Unit)? = null,
    onGoToAlbum: ((String) -> Unit)? = null,
    onAction: (SongMenuAction) -> Unit,
) {
    val downloadSpec = when (downloadState) {
        is DownloadState.Completed -> DownloadMenuSpec(
            label = stringResource(Res.string.context_remove_download),
            icon = Icons.Default.DeleteOutline,
            tint = MaterialTheme.colorScheme.error,
            action = SongMenuAction.RemoveDownload,
        )
        is DownloadState.Downloading, is DownloadState.Queued -> DownloadMenuSpec(
            label = stringResource(Res.string.context_cancel_download),
            icon = Icons.Default.Cancel,
            tint = MaterialTheme.colorScheme.error,
            action = SongMenuAction.CancelDownload,
        )
        else -> DownloadMenuSpec(
            label = stringResource(Res.string.context_download),
            icon = Icons.Default.Download,
            tint = MaterialTheme.colorScheme.primary,
            action = SongMenuAction.Download,
        )
    }

    // Cuántos GRUPOS tiene el menu. Grupo 0 = acciones rápidas (ButtonGroup),
    // luego abrir (artista/álbum) si hay destino, cola si `showQueueActions`,
    // y el de playlist al final.
    val navArtists = if (onGoToArtist != null) song.artists.filter { it.id.isBrowsableArtistId() } else emptyList()
    val navAlbum = if (onGoToAlbum != null) song.album?.takeIf { !it.id.isNullOrBlank() } else null
    val navGroupCount = (if (navAlbum != null) 1 else 0) + navArtists.size
    val groupCount = 1 + // rápidas siempre
            (if (navGroupCount > 0) 1 else 0) +
            (if (showQueueActions) 1 else 0) +
            1 // playlist siempre
    var groupIndex = 0
    // Cuántos items tiene el último grupo, en base a los flags condicionales.
    val trailingGroupCount = 1 + // Add to playlist siempre
            (if (showRemoveFromLibrary) 1 else 0) +
            (if (showRemoveFromPlaylist) 1 else 0)

    val radioLabel = stringResource(Res.string.context_start_radio)
    val likeLabel = stringResource(if (liked) Res.string.context_unlike else Res.string.context_like)

    Column(modifier = Modifier.width(260.dp)) {
        // Grupo 1: Radio / Like / Download en botones conectados (segmentado).
        StableDropdownMenuGroup(groupIndex = groupIndex++, groupCount = groupCount) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
            ) {
                PButtonToggle(
                    checked = false,
                    onCheckedChange = { onAction(SongMenuAction.StartRadio) },
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.Default.Radio,
                        contentDescription = radioLabel,
                    )
                }
                PButtonToggle(
                    checked = liked,
                    onCheckedChange = { onAction(SongMenuAction.ToggleLike) },
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = if (liked) Icons.Outlined.Favorite else Icons.Outlined.FavoriteBorder,
                        contentDescription = likeLabel,
                    )
                }
                PButtonToggle(
                    checked = downloadState is DownloadState.Completed,
                    onCheckedChange = {
                        if (downloadState is DownloadState.Completed) {
                            onAction(SongMenuAction.RemoveDownload)
                        } else if (downloadState is DownloadState.Downloading || downloadState is DownloadState.Queued) {
                            onAction(SongMenuAction.CancelDownload)
                        } else {
                            onAction(SongMenuAction.Download)
                        }
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = downloadSpec.icon,
                        contentDescription = downloadSpec.label,
                    )
                }
            }
        }

        val multiArtist = navArtists.size > 1
        // Filas del grupo Abrir: álbum + (1 artista directo | padre que abre el sheet).
        val navRowCount = (if (navAlbum != null) 1 else 0) + if (multiArtist) 1 else navArtists.size

        if (navRowCount > 0) {
            Spacer(Modifier.height(MenuDefaults.GroupSpacing))

            // Grupo Abrir: álbum + artista(s). Un artista va directo; con
            // varios se abre el BottomSheet para elegir.
            StableDropdownMenuGroup(groupIndex = groupIndex++, groupCount = groupCount) {
                var navIndex = 0
                navAlbum?.let { album ->
                    GroupMenuItem(
                        text = stringResource(Res.string.context_go_to_album),
                        icon = Icons.Default.Album,
                        itemIndex = navIndex++,
                        groupItemCount = navRowCount,
                        onClick = { onGoToAlbum?.invoke(album.id) },
                    )
                }
                if (!multiArtist) {
                    navArtists.firstOrNull()?.id?.takeIf { it.isBrowsableArtistId() }?.let { artistId ->
                        GroupMenuItem(
                            text = stringResource(Res.string.context_go_to_artist),
                            icon = Icons.Default.Person,
                            itemIndex = navIndex++,
                            groupItemCount = navRowCount,
                            onClick = { onGoToArtist?.invoke(artistId) },
                        )
                    }
                } else {
                    GroupMenuItem(
                        text = stringResource(Res.string.context_go_to_artist),
                        icon = Icons.Default.Person,
                        itemIndex = navIndex++,
                        groupItemCount = navRowCount,
                        trailingIcon = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowForwardIos,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp),
                            )
                        },
                        onClick = { onAction(SongMenuAction.ShowArtists) },
                    )
                }
            }
        }

        if (showQueueActions) {
            Spacer(Modifier.height(MenuDefaults.GroupSpacing))

            // Grupo cola: Play next / Add to queue
            StableDropdownMenuGroup(groupIndex = groupIndex++, groupCount = groupCount) {
                GroupMenuItem(
                    text = stringResource(Res.string.context_play_next),
                    icon = Icons.AutoMirrored.Filled.PlaylistAdd,
                    itemIndex = 0,
                    groupItemCount = 2,
                    onClick = { onAction(SongMenuAction.PlayNext) },
                )
                GroupMenuItem(
                    text = stringResource(Res.string.context_add_queue),
                    icon = Icons.AutoMirrored.Filled.QueueMusic,
                    itemIndex = 1,
                    groupItemCount = 2,
                    onClick = { onAction(SongMenuAction.AddToQueue) },
                )
            }
        }

        Spacer(Modifier.height(MenuDefaults.GroupSpacing))

        // Grupo 3: Add to playlist / Remove from library / Remove from playlist
        StableDropdownMenuGroup(groupIndex = groupCount - 1, groupCount = groupCount) {
            GroupMenuItem(
                text = stringResource(Res.string.context_add_playlist),
                icon = Icons.Default.AddCircleOutline,
                itemIndex = 0,
                groupItemCount = trailingGroupCount,
                onClick = { onAction(SongMenuAction.AddToPlaylist) },
            )

            if (showRemoveFromLibrary) {
                GroupMenuItem(
                    text = stringResource(Res.string.context_remove_library),
                    icon = Icons.Default.Delete,
                    itemIndex = 1,
                    groupItemCount = trailingGroupCount,
                    tint = MaterialTheme.colorScheme.error,
                    onClick = { onAction(SongMenuAction.RemoveFromLibrary) },
                )
            }

            if (showRemoveFromPlaylist) {
                GroupMenuItem(
                    text = stringResource(Res.string.context_remove_playlist),
                    icon = Icons.Default.RemoveCircleOutline,
                    itemIndex = if (showRemoveFromLibrary) 2 else 1,
                    groupItemCount = trailingGroupCount,
                    tint = MaterialTheme.colorScheme.error,
                    onClick = { onAction(SongMenuAction.RemoveFromPlaylist) },
                )
            }
        }
    }
}

/**
 * Acciones de reproduccion del artista como botones segmentados (solo icono),
 * con el mismo patron que las acciones rapidas del menu de canciones:
 * PButtonToggle conectados en una fila dentro de su grupo de menu.
 */
@Composable
private fun ArtistPlaybackSegmentedRow(
    onPlay: (() -> Unit)?,
    onRadio: (() -> Unit)?,
    onShuffle: (() -> Unit)?,
) {
    data class Segment(val icon: ImageVector, val label: String, val action: () -> Unit)
    val segments = listOfNotNull(
        onPlay?.let { Segment(Icons.Default.PlayArrow, stringResource(Res.string.context_play), it) },
        onRadio?.let { Segment(Icons.Default.Radio, stringResource(Res.string.radio_text), it) },
        onShuffle?.let { Segment(Icons.Default.Shuffle, stringResource(Res.string.context_shuffle), it) },
    )
    if (segments.isEmpty()) return
    Row(
        modifier = Modifier.fillMaxWidth().padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    ) {
        segments.forEach { segment ->
            PButtonToggle(
                checked = false,
                onCheckedChange = { segment.action() },
                modifier = Modifier.weight(1f),
            ) {
                Icon(
                    imageVector = segment.icon,
                    contentDescription = segment.label,
                )
            }
        }
    }
}
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun CollectionContextMenuContent(
    title: String,
    isPlaylist: Boolean,
    isArtist: Boolean = false,
    onOpen: () -> Unit,
    onPlay: (() -> Unit)? = null,
    onShuffle: (() -> Unit)? = null,
    onRadio: (() -> Unit)? = null,
    onToggleSave: (() -> Unit)? = null,
    isSaved: Boolean = false,
    onShare: (() -> Unit)? = null,
    onDownload: (() -> Unit)? = null,
    onGoToArtist: (() -> Unit)? = null,
    onRemoveFromLibrary: (() -> Unit)? = null,
    onExport: (() -> Unit)? = null,
    onPlayNext: (() -> Unit)? = null,
    onAddToQueue: (() -> Unit)? = null,
) {
    // Acciones rápidas de reproducción en botones segmentados para TODAS las
    // colecciones (Playlist / Álbum / Artista), igual que el menú de canción.
    val showSegmented = onPlay != null || onRadio != null || onShuffle != null
    val hasQueueGroup = onPlayNext != null || onAddToQueue != null
    val queueCount = (if (onPlayNext != null) 1 else 0) + (if (onAddToQueue != null) 1 else 0)
    val hasActions = onToggleSave != null || onShare != null || onDownload != null || onGoToArtist != null
    val actionsCount = listOfNotNull(onToggleSave, onShare, onDownload, onGoToArtist).size
    val groupCount = (if (showSegmented) 1 else 0) + 1 +
        (if (hasQueueGroup) 1 else 0) +
        (if (hasActions) 1 else 0) +
        (if (onExport != null) 1 else 0) +
        (if (onRemoveFromLibrary != null) 1 else 0)
    val mainCount = if (showSegmented) {
        1
    } else {
        1 +
            (if (onPlay != null) 1 else 0) +
            (if (onShuffle != null) 1 else 0) +
            (if (onRadio != null) 1 else 0)
    }

    Column(modifier = Modifier.width(260.dp)) {
        val titleGlass = LocalLiquidGlass.current
        val titleHaze = LocalContentHaze.current ?: LocalGlassHaze.current
        val useTitleGlass = titleGlass && titleHaze != null
        val titleShape = AppShapes.large as? androidx.compose.foundation.shape.RoundedCornerShape
            ?: androidx.compose.foundation.shape.RoundedCornerShape(16.dp)
        val titleStyle = if (useTitleGlass) {
            rememberLiquidGlassStyle(
                shape = titleShape,
                containerColor = AppMenuTokens.containerColor,
            )
        } else null

        val titleText: @Composable () -> Unit = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMediumEmphasized,
                maxLines = 1,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            )
        }
        if (useTitleGlass) {
            val glassHaze = titleHaze
            val glassStyle = titleStyle
            if (glassHaze != null && glassStyle != null) {
                androidx.compose.foundation.layout.Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 4.dp)
                        .hazeGlass(
                            input = HazeInput.Sources(glassHaze),
                            style = glassStyle,
                        ),
                    contentAlignment = androidx.compose.ui.Alignment.CenterStart,
                    content = { titleText() },
                )
            } else titleText()
        } else {
            Surface(
                shape = AppShapes.large,
                color = AppMenuTokens.containerColor,
                tonalElevation = 0.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                content = titleText,
            )
        }

        var groupIndex = 0
        if (showSegmented) {
            StableDropdownMenuGroup(groupIndex = groupIndex++, groupCount = groupCount) {
                ArtistPlaybackSegmentedRow(onPlay = onPlay, onRadio = onRadio, onShuffle = onShuffle)
            }
        }
        Spacer(Modifier.height(MenuDefaults.GroupSpacing))
        var mi = 0
        StableDropdownMenuGroup(groupIndex = groupIndex++, groupCount = groupCount) {
            GroupMenuItem(
                text = stringResource(
                    if (isArtist) Res.string.context_open_artist
                    else if (isPlaylist) Res.string.context_open_playlist
                    else Res.string.context_open_album
                ),
                icon = Icons.AutoMirrored.Filled.OpenInNew,
                itemIndex = mi++,
                groupItemCount = mainCount,
                onClick = onOpen,
            )
            if (!showSegmented) onPlay?.let { action ->
                GroupMenuItem(
                    text = stringResource(Res.string.context_play),
                    icon = Icons.Default.PlayArrow,
                    itemIndex = mi++,
                    groupItemCount = mainCount,
                    onClick = action,
                )
            }
            if (!showSegmented) onShuffle?.let { action ->
                GroupMenuItem(
                    text = stringResource(Res.string.context_shuffle),
                    icon = Icons.Default.Shuffle,
                    itemIndex = mi++,
                    groupItemCount = mainCount,
                    onClick = action,
                )
            }
            if (!showSegmented) onRadio?.let { action ->
                GroupMenuItem(
                    text = stringResource(Res.string.radio_text),
                    icon = Icons.Default.Radio,
                    itemIndex = mi++,
                    groupItemCount = mainCount,
                    onClick = action,
                )
            }
        }
        if (hasQueueGroup) {
            Spacer(Modifier.height(MenuDefaults.GroupSpacing))
            var qi = 0
            StableDropdownMenuGroup(groupIndex = groupIndex++, groupCount = groupCount) {
                onPlayNext?.let { action ->
                    GroupMenuItem(
                        text = stringResource(Res.string.context_play_next),
                        icon = Icons.AutoMirrored.Filled.PlaylistAdd,
                        itemIndex = qi++,
                        groupItemCount = queueCount,
                        onClick = action,
                    )
                }
                onAddToQueue?.let { action ->
                    GroupMenuItem(
                        text = stringResource(Res.string.context_add_queue),
                        icon = Icons.AutoMirrored.Filled.QueueMusic,
                        itemIndex = qi++,
                        groupItemCount = queueCount,
                        onClick = action,
                    )
                }
            }
        }
        if (hasActions) {
            Spacer(Modifier.height(MenuDefaults.GroupSpacing))
            var ai = 0
            StableDropdownMenuGroup(groupIndex = groupIndex++, groupCount = groupCount) {
                onToggleSave?.let { action ->
                    GroupMenuItem(
                        text = stringResource(if (isSaved) Res.string.subscribed else Res.string.subscribe_text),
                        icon = if (isSaved) Icons.Outlined.Favorite else Icons.Outlined.FavoriteBorder,
                        itemIndex = ai++,
                        groupItemCount = actionsCount,
                        onClick = action,
                    )
                }
                onShare?.let { action ->
                    GroupMenuItem(
                        text = stringResource(Res.string.context_share),
                        icon = Icons.Default.Share,
                        itemIndex = ai++,
                        groupItemCount = actionsCount,
                        onClick = action,
                    )
                }
                onDownload?.let { action ->
                    GroupMenuItem(
                        text = stringResource(Res.string.context_download),
                        icon = Icons.Default.Download,
                        itemIndex = ai++,
                        groupItemCount = actionsCount,
                        onClick = action,
                    )
                }
                onGoToArtist?.let { action ->
                    GroupMenuItem(
                        text = stringResource(Res.string.context_go_to_artist),
                        icon = Icons.Default.Person,
                        itemIndex = ai++,
                        groupItemCount = actionsCount,
                        onClick = action,
                    )
                }
            }
        }

        onExport?.let { action ->
            Spacer(Modifier.height(MenuDefaults.GroupSpacing))
            StableDropdownMenuGroup(groupIndex = groupIndex++, groupCount = groupCount) {
                GroupMenuItem(
                    text = stringResource(Res.string.export_playlist),
                    icon = Icons.Default.Save,
                    itemIndex = 0,
                    groupItemCount = 1,
                    onClick = action,
                )
            }
        }

        onRemoveFromLibrary?.let { action ->
            Spacer(Modifier.height(MenuDefaults.GroupSpacing))
            StableDropdownMenuGroup(groupIndex = groupIndex, groupCount = groupCount) {
                GroupMenuItem(
                    text = stringResource(Res.string.context_remove_library),
                    icon = Icons.Default.Delete,
                    itemIndex = 0,
                    groupItemCount = 1,
                    tint = MaterialTheme.colorScheme.error,
                    onClick = action,
                )
            }
        }
    }
}

/** Menú de contexto de artista estilo Metrolist: abrir, reproducir, radio, guardar y compartir. */
@Composable
fun ArtistContextMenuContent(
    title: String,
    isSaved: Boolean,
    onOpen: () -> Unit,
    onPlay: (() -> Unit)? = null,
    onShuffle: (() -> Unit)? = null,
    onRadio: (() -> Unit)? = null,
    onToggleSave: (() -> Unit)? = null,
    onShare: (() -> Unit)? = null,
    onRemoveFromLibrary: (() -> Unit)? = null,
    onPlayNext: (() -> Unit)? = null,
    onAddToQueue: (() -> Unit)? = null,
) {
    CollectionContextMenuContent(
        title = title,
        isPlaylist = false,
        isArtist = true,
        onOpen = onOpen,
        onPlay = onPlay,
        onShuffle = onShuffle,
        onRadio = onRadio,
        onToggleSave = onToggleSave,
        isSaved = isSaved,
        onShare = onShare,
        onRemoveFromLibrary = onRemoveFromLibrary,
        onPlayNext = onPlayNext,
        onAddToQueue = onAddToQueue,
    )
}
