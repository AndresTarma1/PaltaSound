package example.nucleus.ui.components.context

import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.window.rememberCursorPositionProvider
import example.nucleus.models.toMediaMetadata
import example.nucleus.ui.components.song.AddToPlaylistDialog
import example.nucleus.ui.components.dialogs.ArtistsModal
import example.nucleus.ui.helpers.rememberSongDownloadState
import example.nucleus.ui.helpers.rememberSongLikedState
import example.nucleus.ui.themes.rememberUiEffectsSpec
import example.nucleus.ui.themes.rememberUiSpatialSpec
import example.nucleus.utils.LocalDownloadViewModel
import example.nucleus.utils.LocalPlayerViewModel
import example.nucleus.utils.LocalPlaylistsViewModel
import example.nucleus.utils.LocalSnackbarHostState
import example.nucleus.utils.LocalSnackbarScope
import example.nucleus.innertube.models.SongItem
import example.nucleus.innertube.models.YTItem
import example.nucleus.innertube.models.WatchEndpoint
import kotlinx.coroutines.launch
import example.nucleus.generated.resources.Res
import example.nucleus.generated.resources.*
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString

/** Escala del menu cerrado, el mismo valor que usa `DropdownMenu` de M3. */
private const val MenuClosedScale = 0.8f

/** El menu se ancla en el cursor, asi que crece desde su esquina superior izquierda. */
private val MenuTransformOrigin = TransformOrigin(0f, 0f)

/**
 * Wrapper compartido: posiciona un context menu en la posición del cursor.
 * Evita repetir el boilerplate de Popup/PopupProperties en cada menú.
 *
 * Anima con los mismos objetivos que `DropdownMenuPopup` de M3: escala 0.8 → 1 y
 * alpha 0 → 1, con los specs del motionScheme.
 *
 * Dos detalles que hay que respetar para que se vea, y que son los que usa M3:
 * el `Popup` se mantiene montado mientras dura la transición de salida (con
 * `currentState || targetState`), y la animación va en un `graphicsLayer` sobre un
 * contenedor que siempre existe. Con `AnimatedVisibility` el contenido se
 * desmonta durante la salida, la escena del popup llega a medir 0 y no hay nada
 * que animar.
 */
@Composable
private fun ContextMenuPopup(
    expanded: Boolean,
    onDismiss: () -> Unit,
    content: @Composable () -> Unit,
) {
    val expandedState = remember { MutableTransitionState(false) }
    expandedState.targetState = expanded

    // Igual que DropdownMenuPopup: mantiene vivo el Popup durante el cierre.
    if (expandedState.currentState || expandedState.targetState) {
        Popup(
            onDismissRequest = onDismiss,
            popupPositionProvider = rememberCursorPositionProvider(),
            properties = PopupProperties(focusable = true),
        ) {
            val scaleSpec = rememberUiSpatialSpec<Float>(fast = true)
            val alphaSpec = rememberUiEffectsSpec<Float>(fast = true)

            val transition = rememberTransition(expandedState, "ContextMenu")
            val scale by transition.animateFloat(transitionSpec = { scaleSpec }) { isOpen ->
                if (isOpen) 1f else MenuClosedScale
            }
            val alpha by transition.animateFloat(transitionSpec = { alphaSpec }) { isOpen ->
                if (isOpen) 1f else 0f
            }

            Box(
                modifier = Modifier.graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    this.alpha = alpha
                    transformOrigin = MenuTransformOrigin
                },
            ) {
                content()
            }
        }
    }
}

/** Envuelve una acción opcional para que, además de ejecutarse, cierre el menú. */
private fun (() -> Unit)?.withDismiss(onDismiss: () -> Unit): (() -> Unit)? =
    this?.let { action -> { action(); onDismiss() } }

@Composable
fun SongContextMenuPopup(
    expanded: Boolean,
    onDismiss: () -> Unit,
    song: SongItem,
    showQueueActions: Boolean = true,
    onRemoveFromLibrary: (() -> Unit)? = null,
    onRemoveFromPlaylist: (() -> Unit)? = null,
    onGoToArtist: ((String) -> Unit)? = null,
    onGoToAlbum: ((String) -> Unit)? = null,
) {
    val playerViewModel = LocalPlayerViewModel.current
    val downloadViewModel = LocalDownloadViewModel.current
    val playlistsViewModel = LocalPlaylistsViewModel.current
    val liked = rememberSongLikedState(song.id, playerViewModel)
    val downloadState by rememberSongDownloadState(song.id, downloadViewModel)
    val snackbar = LocalSnackbarHostState.current
    val scope = LocalSnackbarScope.current

    // getString es suspend: la resolución del string debe pasar por scope.launch.
    val showSnackbar: (StringResource, List<Any>) -> Unit = { resource, args ->
        scope.launch {
            snackbar.showSnackbar(getString(resource, *args.toTypedArray()))
        }
    }

    var showPlaylistDialog by remember { mutableStateOf(false) }
    var showArtistsSheet by remember { mutableStateOf(false) }

    ContextMenuPopup(expanded = expanded, onDismiss = onDismiss) {
        SongContextMenuContent(
            song = song,
            liked = liked,
            downloadState = downloadState,
            showQueueActions = showQueueActions,
            showRemoveFromLibrary = onRemoveFromLibrary != null,
            showRemoveFromPlaylist = onRemoveFromPlaylist != null,
            onGoToArtist = onGoToArtist,
            onGoToAlbum = onGoToAlbum,
            onAction = { action ->
                when (action) {
                    is SongMenuAction.ShowArtists -> {
                        onDismiss()
                        showArtistsSheet = true
                    }
                    SongMenuAction.StartRadio -> {
                        val endpoint = song.endpoint ?: WatchEndpoint(videoId = song.id)
                        playerViewModel.playEndpoint(endpoint, previewSong = song.toMediaMetadata())
                        onDismiss()
                    }
                    SongMenuAction.ToggleLike -> {
                        playerViewModel.toggleLikeForSong(song)
                        onDismiss()
                    }
                    SongMenuAction.Download -> {
                        downloadViewModel.downloadSong(song)
                        showSnackbar(Res.string.snackbar_added_to_downloads, listOf(song.title))
                        onDismiss()
                    }
                    SongMenuAction.CancelDownload -> {
                        downloadViewModel.cancelDownload(song.id)
                        showSnackbar(Res.string.snackbar_download_cancelled, emptyList())
                        onDismiss()
                    }
                    SongMenuAction.RemoveDownload -> {
                        downloadViewModel.removeDownload(song.id)
                        showSnackbar(Res.string.snackbar_download_removed, emptyList())
                        onDismiss()
                    }
                    SongMenuAction.PlayNext -> {
                        playerViewModel.playNextResolved(song)
                        showSnackbar(Res.string.snackbar_play_next, listOf(song.title))
                        onDismiss()
                    }
                    SongMenuAction.AddToQueue -> {
                        playerViewModel.addToQueueResolved(song)
                        showSnackbar(Res.string.snackbar_added_to_queue, listOf(song.title))
                        onDismiss()
                    }
                    SongMenuAction.AddToPlaylist -> {
                        showPlaylistDialog = true
                        onDismiss()
                    }
                    SongMenuAction.RemoveFromLibrary -> {
                        onRemoveFromLibrary?.invoke()
                        onDismiss()
                    }
                    SongMenuAction.RemoveFromPlaylist -> {
                        onRemoveFromPlaylist?.invoke()
                        showSnackbar(Res.string.snackbar_removed_from_playlist, listOf(song.title))
                        onDismiss()
                    }
                }
            }
        )
    }

    if (showPlaylistDialog) {
        AddToPlaylistDialog(
            song = song,
            playlistsViewModel = playlistsViewModel,
            onDismiss = { showPlaylistDialog = false }
        )
    }

    // Varios artistas: el mismo BottomSheet de artista para elegir.
    if (showArtistsSheet && onGoToArtist != null) {
        ArtistsModal(
            artists = song.artists,
            onClickArtist = { onGoToArtist(it) },
            onDismiss = { showArtistsSheet = false }
        )
    }
}

@Composable
fun CollectionContextMenuPopup(
    expanded: Boolean,
    onDismiss: () -> Unit,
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
    queueTarget: YTItem? = null,
) {
    val queueCallbacks = rememberCollectionQueueCallbacks(queueTarget, title)
    val autoRadio = rememberCollectionRadioCallback(queueTarget)
    ContextMenuPopup(expanded = expanded, onDismiss = onDismiss) {
        CollectionContextMenuContent(
            title = title,
            isPlaylist = isPlaylist,
            isArtist = isArtist,
            onOpen = { onOpen(); onDismiss() },
            onPlay = onPlay.withDismiss(onDismiss),
            onShuffle = onShuffle.withDismiss(onDismiss),
            onRadio = (onRadio ?: autoRadio).withDismiss(onDismiss),
            onToggleSave = onToggleSave.withDismiss(onDismiss),
            isSaved = isSaved,
            onShare = onShare.withDismiss(onDismiss),
            onDownload = onDownload.withDismiss(onDismiss),
            onGoToArtist = onGoToArtist.withDismiss(onDismiss),
            onRemoveFromLibrary = onRemoveFromLibrary.withDismiss(onDismiss),
            onExport = onExport?.withDismiss(onDismiss),
            onPlayNext = queueCallbacks?.onPlayNext?.withDismiss(onDismiss),
            onAddToQueue = queueCallbacks?.onAddToQueue?.withDismiss(onDismiss),
        )
    }
}

/** Menú de artista (click derecho / botón ···): abrir, reproducir, radio, guardar y compartir. */
@Composable
fun ArtistContextMenuPopup(
    expanded: Boolean,
    onDismiss: () -> Unit,
    title: String,
    isSaved: Boolean,
    onOpen: () -> Unit,
    onPlay: (() -> Unit)? = null,
    onShuffle: (() -> Unit)? = null,
    onRadio: (() -> Unit)? = null,
    onToggleSave: (() -> Unit)? = null,
    onShare: (() -> Unit)? = null,
    onRemoveFromLibrary: (() -> Unit)? = null,
    queueTarget: YTItem? = null,
) {
    val queueCallbacks = rememberCollectionQueueCallbacks(queueTarget, title)
    val autoRadio = rememberCollectionRadioCallback(queueTarget)
    ContextMenuPopup(expanded = expanded, onDismiss = onDismiss) {
        ArtistContextMenuContent(
            title = title,
            isSaved = isSaved,
            onOpen = { onOpen(); onDismiss() },
            onPlay = onPlay.withDismiss(onDismiss),
            onShuffle = onShuffle.withDismiss(onDismiss),
            onRadio = (onRadio ?: autoRadio).withDismiss(onDismiss),
            onToggleSave = onToggleSave.withDismiss(onDismiss),
            onShare = onShare.withDismiss(onDismiss),
            onRemoveFromLibrary = onRemoveFromLibrary.withDismiss(onDismiss),
            onPlayNext = queueCallbacks?.onPlayNext?.withDismiss(onDismiss),
            onAddToQueue = queueCallbacks?.onAddToQueue?.withDismiss(onDismiss),
        )
    }
}