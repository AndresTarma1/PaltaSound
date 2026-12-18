@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package example.nucleus.ui.components.player

import example.nucleus.ui.components.common.PButton
import example.nucleus.ui.components.common.PButtonText
import example.nucleus.ui.components.common.PButtonItemAction

import dev.chrisbanes.haze.hazeSource
import example.nucleus.ui.components.glass.GlassAlertDialog
import example.nucleus.ui.components.glass.LocalContentHaze
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import example.nucleus.generated.resources.Res
import example.nucleus.generated.resources.*
import example.nucleus.player.PlaybackState
import example.nucleus.ui.components.formatQueueDuration
import example.nucleus.ui.components.song.AddToPlaylistDialog
import example.nucleus.ui.themes.AppShapes
import example.nucleus.utils.*
import example.nucleus.viewmodels.PlayerUiState
import example.nucleus.viewmodels.QueueSource
import example.nucleus.viewmodels.SongVideoViewModel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

/**
 * Panel de cola de reproducción exclusivo y espacioso para la pantalla Now Playing.
 *
 * Comparte [QueueList] con el panel acoplado, así que las filas tienen el mismo
 * lenguaje M3 Expressive (morphing de esquinas, tipografía que crece, tinte de
 * `primaryContainer` en el tema actual). El encabezado sí es propio de esta
 * pantalla: título enfatizado + insignia de metadatos y un chip con el origen
 * de la cola, con color de rol secundario para apoyar la jerarquía.
 */
@Composable
fun NowPlayingQueuePanel(
    state: PlayerUiState,
    modifier: Modifier = Modifier,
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

    val videoViewModel: SongVideoViewModel = koinInject()
    val videoEmbedded by remember(videoViewModel) { videoViewModel.embedded }
        .collectAsState(initial = false)
    val videoPlayback by remember(videoViewModel) {
        videoViewModel.state
            .map { it.songId to it.isPlaying }
            .distinctUntilChanged()
    }.collectAsState(initial = null)
    val embeddedForSong = videoEmbedded && videoPlayback?.first == state.currentSong?.id
    val isPlaying = if (embeddedForSong) {
        videoPlayback?.second == true
    } else {
        state.playbackState == PlaybackState.PLAYING
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 4.dp)
            .then(
                // Igual que PlaybackQueuePanel: fuente para menús flotantes.
                LocalContentHaze.current?.let { Modifier.hazeSource(it) } ?: Modifier,
            ),
    ) {
        NowPlayingQueueHeader(
            state = state,
            queueLocked = queueLocked,
            onToggleLock = {
                coroutineScope.launch { preferencesRepo.setQueueLocked(!queueLocked) }
            },
            onSaveAsPlaylist = { showSaveQueueDialog = true },
            onAddToPlaylist = { showAddQueueDialog = true },
            onDownloadAll = {
                downloadViewModel.downloadAll(queueSongs)
                scope.launch {
                    snackbar.showSnackbar(getString(Res.string.queue_download_added, queueSongs.size))
                }
            },
        )

        Spacer(Modifier.height(8.dp))

        QueueList(
            state = state,
            queueLocked = queueLocked,
            isPlaying = isPlaying,
            onMove = { from, to -> playerViewModel.moveQueueItem(from, to) },
            onPlayAt = { index -> playerViewModel.playAtIndex(index) },
            onRemoveAt = { index -> playerViewModel.removeFromQueue(index) },
            onPlayNextAt = { index ->
                state.queue.getOrNull(index)?.let { target ->
                    playerViewModel.playNextResolved(target.toSongItem())
                    scope.launch {
                        snackbar.showSnackbar(getString(Res.string.snackbar_play_next, target.title))
                    }
                }
            },
            modifier = Modifier.weight(1f),
            listStartPadding = 4.dp,
        )
    }

    if (showAddQueueDialog) {
        AddToPlaylistDialog(
            songs = queueSongs,
            playlistsViewModel = playlistsViewModel,
            onDismiss = { showAddQueueDialog = false },
        )
    }

    if (showSaveQueueDialog) {
        GlassAlertDialog(
            onDismissRequest = { showSaveQueueDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            tonalElevation = 0.dp,
            title = { Text(stringResource(Res.string.save_queue_title), style = MaterialTheme.typography.titleMediumEmphasized) },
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
                PButton(
                    enabled = queuePlaylistName.isNotBlank(),
                    onClick = {
                        playlistsViewModel.createLocalPlaylist(queuePlaylistName.trim(), queueSongs)
                        scope.launch { snackbar.showSnackbar(getString(Res.string.queue_saved_as, queuePlaylistName.trim())) }
                        showSaveQueueDialog = false
                    },
                ) { Text(stringResource(Res.string.btn_save)) }
            },
            dismissButton = {
                PButtonText(
                    onClick = { showSaveQueueDialog = false },
                ) { Text(stringResource(Res.string.cancel)) }
            },
        )
    }
}

@Composable
private fun NowPlayingQueueHeader(
    state: PlayerUiState,
    queueLocked: Boolean,
    onToggleLock: () -> Unit,
    onSaveAsPlaylist: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onDownloadAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showMenu by remember { mutableStateOf(false) }

    val totalDurationSeconds = remember(state.queue) { state.queue.sumOf { it.duration.toLong() } }
    val formattedDuration = remember(totalDurationSeconds) { formatQueueDuration(totalDurationSeconds) }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(Res.string.queue_title),
                    style = MaterialTheme.typography.titleLargeEmphasized,
                    color = MaterialTheme.colorScheme.onSurface,
                )

                QueueMetaBadge(
                    count = state.queue.size,
                    durationText = formattedDuration,
                )
            }

            // Chip del origen de la cola: icono + etiqueta en un contenedor
            // translúcido que no compite con el fondo ambiental de la pantalla,
            // con el icono en color secundario (jerarquía M3 Expressive).
            state.queueSource?.let { source ->
                val (originIcon, originLabel) = when (source) {
                    is QueueSource.Album -> Icons.Filled.Album to source.title
                    is QueueSource.Playlist -> Icons.AutoMirrored.Filled.QueueMusic to source.title
                    is QueueSource.Single -> Icons.Filled.Radio to stringResource(Res.string.song_radio)
                    QueueSource.Custom -> Icons.Filled.LibraryMusic to stringResource(Res.string.custom_queue)
                }
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)),
                ) {
                    Row(
                        modifier = Modifier.padding(start = 10.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = originIcon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = originLabel,
                            style = MaterialTheme.typography.labelMediumEmphasized,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            PButtonItemAction(
                onClick = onToggleLock,
                imageVector = if (queueLocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                contentDescription = null,
                selected = queueLocked,
                size = 36.dp,
                iconSize = 18.dp,
            )

            Box {
                PButtonItemAction(
                    onClick = { showMenu = true },
                    imageVector = Icons.Default.MoreVert,
                    contentDescription = stringResource(Res.string.options),
                    size = 36.dp,
                    iconSize = 18.dp,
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
        }
    }
}
