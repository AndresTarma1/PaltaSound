@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package example.nucleus.ui.components.player

import example.nucleus.ui.components.common.PButtonText
import example.nucleus.ui.components.common.PButtonItemAction

import dev.chrisbanes.haze.hazeSource
import example.nucleus.ui.components.glass.GlassAlertDialog
import example.nucleus.ui.components.glass.LocalContentHaze
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import example.nucleus.generated.resources.Res
import example.nucleus.generated.resources.*
import example.nucleus.models.MediaMetadata
import example.nucleus.player.PlaybackState
import example.nucleus.ui.components.artwork.rememberArtworkColors
import example.nucleus.ui.components.formatQueueDuration
import example.nucleus.ui.components.glass.GlassDropdownMenu
import example.nucleus.ui.components.images.MusicPlayerImage
import example.nucleus.ui.components.images.PlaceholderType
import example.nucleus.ui.components.skeletons.AnimatedEqualizer
import example.nucleus.ui.components.song.AddToPlaylistDialog
import example.nucleus.ui.themes.AppShapes
import example.nucleus.ui.themes.expressiveColorDuration
import example.nucleus.ui.themes.expressiveFadeTween
import example.nucleus.utils.*
import example.nucleus.viewmodels.PlayerUiState
import example.nucleus.viewmodels.QueueSource
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

@Composable
fun PlaybackQueuePanel(
    state: PlayerUiState,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = Color.Transparent,
    showCloseButton: Boolean = true,
) {
    val playerViewModel = LocalPlayerViewModel.current
    val downloadViewModel = LocalDownloadViewModel.current
    val playlistsViewModel = LocalPlaylistsViewModel.current
    val preferencesRepo = LocalUserPreferences.current
    val coroutineScope = rememberCoroutineScope()
    val snackbar = LocalSnackbarHostState.current
    val scope = LocalSnackbarScope.current

    val queueLocked by preferencesRepo.queueLocked.collectAsState(initial = false)
    val queueSongs = remember(state.queue) { state.queue.map { it.toSongItem() } }

    var showSaveQueueDialog by remember { mutableStateOf(false) }
    var showAddQueueDialog by remember { mutableStateOf(false) }

    val defaultQueueName = stringResource(Res.string.queue_title)
    var queuePlaylistName by remember(state.queueSource, state.queue, defaultQueueName) {
        mutableStateOf(
            when (val source = state.queueSource) {
                is QueueSource.Album -> source.title
                is QueueSource.Playlist -> source.title
                else -> defaultQueueName
            }
        )
    }

    // Hero "sonando ahora" + tinte ambiental de la carátula (dirección expresiva A+B).
    val currentSong = state.queue.getOrNull(state.currentIndex)
    val isPlaying = state.playbackState == PlaybackState.PLAYING
    val palette = rememberArtworkColors(currentSong?.thumbnailUrl)
    val animatedTint by animateColorAsState(
        targetValue = palette.vibrant,
        animationSpec = tween(durationMillis = expressiveColorDuration),
        label = "queueTint",
    )

    Surface(
        modifier = modifier.then(
            // Fuente para los menús flotantes (p. ej. el dropdown del title
            // bar cuando la cola está abierta): los popups no tienen ancestro
            // con este estado y seleccionan todas las fuentes, incluida esta.
            // El cristal propio del panel usa el fondo ambiental, sin conflicto.
            LocalContentHaze.current?.let { Modifier.hazeSource(it) } ?: Modifier,
        ),
        color = containerColor,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 0.dp,
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // Tinte ambiental: degradado sutil del color vibrante de la carátula actual.
            // Funciona sobre contenedor transparente (acoplado) y sólido (overlay).
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                animatedTint.copy(alpha = 0.14f),
                                Color.Transparent,
                            )
                        )
                    )
            )
            Column(modifier = Modifier.fillMaxSize()) {
                QueueHeader(
                    state = state,
                    showCloseButton = showCloseButton,
                    onDismiss = onDismiss,
                    onAddToPlaylist = { showAddQueueDialog = true },
                    onDownloadAll = {
                        downloadViewModel.downloadAll(queueSongs)
                        scope.launch {
                            snackbar.showSnackbar(getString(Res.string.queue_download_added, queueSongs.size))
                        }
                    },
                    onSaveAsPlaylist = { showSaveQueueDialog = true },
                    onToggleLock = {
                        coroutineScope.launch { preferencesRepo.setQueueLocked(!queueLocked) }
                    },
                    queueLocked = queueLocked,
                    currentSong = currentSong,
                    isPlaying = isPlaying,
                    animatedTint = animatedTint,
                )

                QueueList(
                    state = state,
                    queueLocked = queueLocked,
                    isPlaying = isPlaying,
                    onMove = { from, to -> playerViewModel.moveQueueItem(from, to) },
                    onPlayAt = { index -> playerViewModel.playAtIndex(index) },
                    onRemoveAt = { index -> playerViewModel.removeFromQueue(index) },
                    modifier = Modifier.weight(1f),
                    listStartPadding = 12.dp,
                )
            }
        }
    }

    if (showAddQueueDialog) {
        AddToPlaylistDialog(
            songs = queueSongs,
            playlistsViewModel = playlistsViewModel,
            onDismiss = { showAddQueueDialog = false }
        )
    }

    if (showSaveQueueDialog) {
        GlassAlertDialog(
            onDismissRequest = { showSaveQueueDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            tonalElevation = 0.dp,
            title = { Text(stringResource(Res.string.save_queue_title)) },
            text = {
                OutlinedTextField(
                    value = queuePlaylistName,
                    onValueChange = { queuePlaylistName = it },
                    label = { Text(stringResource(Res.string.playlist_name_label)) },
                    singleLine = true,
                    shape = AppShapes.medium,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                PButtonText(
                    enabled = queuePlaylistName.isNotBlank(),
                    onClick = {
                        playlistsViewModel.createLocalPlaylist(queuePlaylistName.trim(), queueSongs)
                        scope.launch { snackbar.showSnackbar(getString(Res.string.queue_saved_as, queuePlaylistName.trim())) }
                        showSaveQueueDialog = false
                    }
                ) { Text(stringResource(Res.string.btn_save)) }
            },
            dismissButton = {
                PButtonText(
                    onClick = { showSaveQueueDialog = false }
                ) { Text(stringResource(Res.string.cancel)) }
            }
        )
    }
}

/**
 * Encabezado del panel acoplado: overline + hero "sonando ahora" + sección.
 *
 * La jerarquía sigue M3 Expressive: el hero usa la escala tipográfica
 * enfatizada y una carátula grande con la forma "increased" de la escala de
 * la app; la sección "A continuación" lleva su insignia con el total de la
 * cola, en `primaryContainer`, para que el color diga la jerarquía.
 */
@Composable
private fun QueueHeader(
    state: PlayerUiState,
    showCloseButton: Boolean,
    onDismiss: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onDownloadAll: () -> Unit,
    onSaveAsPlaylist: () -> Unit,
    onToggleLock: () -> Unit,
    queueLocked: Boolean,
    currentSong: MediaMetadata?,
    isPlaying: Boolean,
    animatedTint: Color,
) {
    var showMenu by remember { mutableStateOf(false) }

    val totalDurationSeconds = remember(state.queue) { state.queue.sumOf { it.duration.toLong() } }
    val formattedDuration = remember(totalDurationSeconds) { formatQueueDuration(totalDurationSeconds) }
    val heroShape = AppShapes.largeIncreased

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 12.dp, top = 16.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = stringResource(Res.string.queue_title),
                style = MaterialTheme.typography.titleMediumEmphasized,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Box {
                PButtonItemAction(
                    onClick = { showMenu = true },
                    imageVector = Icons.Default.MoreVert,
                    contentDescription = stringResource(Res.string.options),
                    size = 40.dp,
                    iconSize = 20.dp,
                )
                QueueActionsMenu(
                    expanded = showMenu,
                    onDismiss = { showMenu = false },
                    queueLocked = queueLocked,
                    queueEmpty = state.queue.isEmpty(),
                    onToggleLock = onToggleLock,
                    onSaveAsPlaylist = onSaveAsPlaylist,
                    onAddToPlaylist = onAddToPlaylist,
                    onDownloadAll = onDownloadAll,
                )
            }
            if (showCloseButton) {
                PButtonItemAction(
                    onClick = onDismiss,
                    imageVector = Icons.Default.Close,
                    contentDescription = stringResource(Res.string.close_queue),
                    size = 40.dp,
                    iconSize = 20.dp,
                )
            }
        }

        // Tarjeta "sonando ahora": tinte de la caratula actual sobre una
        // superficie elevada con borde, para que el tema en curso se lea
        // como la pieza protagonista del panel.
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = AppShapes.extraLarge,
            color = animatedTint.copy(alpha = 0.14f),
            border = BorderStroke(1.dp, animatedTint.copy(alpha = 0.35f)),
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(heroShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                    contentAlignment = Alignment.Center,
                ) {
                    MusicPlayerImage(
                        url = currentSong?.thumbnailUrl,
                        contentDescription = currentSong?.title,
                        modifier = Modifier.fillMaxSize(),
                        shape = heroShape,
                        placeholderType = PlaceholderType.SONG,
                        iconSize = 28.dp,
                        contentScale = ContentScale.Crop,
                    )
                    if (currentSong != null) {
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .background(Color.Black.copy(alpha = 0.35f), shape = heroShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            AnimatedEqualizer(
                                isPlaying = isPlaying,
                                modifier = Modifier.size(26.dp),
                            )
                        }
                    }
                }
                AnimatedContent(
                    targetState = currentSong?.id,
                    transitionSpec = {
                        fadeIn(expressiveFadeTween()) togetherWith fadeOut(expressiveFadeTween())
                    },
                    label = "queueHero",
                    modifier = Modifier.weight(1f),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = stringResource(Res.string.now_playing),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                        )
                        Text(
                            text = currentSong?.title ?: stringResource(Res.string.queue_empty),
                            style = MaterialTheme.typography.titleMediumEmphasized,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = currentSong?.artists?.joinToString(", ") { it.name }.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        QueueSectionHeader(
            title = stringResource(Res.string.queue_up_next),
            count = state.queue.size,
            durationText = formattedDuration,
        )
    }
}
@Composable
internal fun QueueActionsMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    queueLocked: Boolean,
    queueEmpty: Boolean,
    onToggleLock: () -> Unit,
    onSaveAsPlaylist: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onDownloadAll: () -> Unit,
) {
    GlassDropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        shape = AppShapes.large,
        tonalElevation = 2.dp,
        shadowElevation = 8.dp,
    ) {
        DropdownMenuItem(
            onClick = { onDismiss(); onToggleLock() },
            text = {
                Text(
                    stringResource(if (queueLocked) Res.string.unlock_queue else Res.string.lock_queue),
                    style = MaterialTheme.typography.labelLarge
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = if (queueLocked) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
            },
        )
        DropdownMenuItem(
            onClick = { onDismiss(); onSaveAsPlaylist() },
            enabled = !queueEmpty,
            text = { Text(stringResource(Res.string.save_as_playlist), style = MaterialTheme.typography.labelLarge) },
            leadingIcon = { Icon(Icons.Default.Save, null, modifier = Modifier.size(18.dp)) },
        )
        DropdownMenuItem(
            onClick = { onDismiss(); onAddToPlaylist() },
            enabled = !queueEmpty,
            text = { Text(stringResource(Res.string.add_to_playlist), style = MaterialTheme.typography.labelLarge) },
            leadingIcon = { Icon(Icons.AutoMirrored.Filled.PlaylistAdd, null, modifier = Modifier.size(18.dp)) },
        )
        DropdownMenuItem(
            onClick = { onDismiss(); onDownloadAll() },
            enabled = !queueEmpty,
            text = { Text(stringResource(Res.string.download_queue), style = MaterialTheme.typography.labelLarge) },
            leadingIcon = { Icon(Icons.Default.Download, null, modifier = Modifier.size(18.dp)) },
        )
    }
}
