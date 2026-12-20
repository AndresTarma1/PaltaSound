@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package example.nucleus.ui.components.player

import example.nucleus.ui.components.common.PButton
import example.nucleus.ui.components.common.PButtonText
import example.nucleus.ui.components.common.PButtonItemAction

import dev.chrisbanes.haze.hazeSource
import example.nucleus.ui.components.glass.GlassAlertDialog
import example.nucleus.ui.components.glass.LocalContentHaze
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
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
 * pantalla: solo el título enfatizado y las acciones de la cola.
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

    val queueLocked by preferencesRepo.queueLocked.collectAsState(initial = true )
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

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(Res.string.queue_title),
            style = MaterialTheme.typography.titleLargeEmphasized,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )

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
