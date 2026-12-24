package example.nucleus.ui.screens

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import example.nucleus.data.account.AccountManager
import example.nucleus.navigation.ScreenConfig
import example.nucleus.ui.components.PlaylistScreenSkeleton
import example.nucleus.ui.helpers.CollectionKind
import example.nucleus.ui.helpers.CollectionPreview
import example.nucleus.ui.helpers.CollectionPreviewStore
import example.nucleus.ui.screens.library.DeletePlaylistDialog
import example.nucleus.ui.screens.playlist.PlaylistLayout
import example.nucleus.ui.screens.shared.CollectionLoadingLayout
import example.nucleus.utils.LocalSnackbarHostState
import example.nucleus.utils.LocalSnackbarScope
import example.nucleus.viewmodels.PlaylistState
import example.nucleus.viewmodels.PlaylistManagerViewModel
import example.nucleus.viewmodels.PlaylistSortMode
import example.nucleus.innertube.models.PlaylistItem
import example.nucleus.innertube.models.SongItem
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import example.nucleus.generated.resources.Res
import example.nucleus.ui.components.ExpressiveEmptyState
import example.nucleus.generated.resources.*
import org.jetbrains.compose.resources.stringResource

data class PlaylistScreenState(
    val songs: List<SongItem> = emptyList(),
    val hasMore: Boolean = false,
    val isSaved: Boolean = false,
    val isSaving: Boolean = false,
    val isLoadingForPlay: Boolean = false,
    /** Texto del badge de sincronización (null = no mostrar). */
    val syncBadge: String? = null,
    /** Estado del toggle de auto-sync (null = no mostrar). */
    val autoSyncEnabled: Boolean? = null,
    val showAutoSync: Boolean = false,
    /** Puede renombrar (solo propias). */
    val canRename: Boolean = false,
    /** Mostrar el engranaje de Configurar (hay algo que ajustar). */
    val showSettings: Boolean = false,
    /** Canciones sugeridas para añadir a esta playlist. */
    val suggestions: List<SongItem> = emptyList(),
    val suggestionsTitle: String? = null,
    /** Playlists relacionadas que devuelve YouTube al final de la página. */
    val relatedPlaylists: List<PlaylistItem> = emptyList(),
    val relatedTitle: String? = null,
    val addingSuggestionIds: Set<String> = emptySet(),
    val sortMode: PlaylistSortMode = PlaylistSortMode.MANUAL,
)


data class PlaylistActions(
    val onBack: () -> Unit,
    val onNavigate: (ScreenConfig) -> Unit,
    val onToggleSave: () -> Unit,
    val onPlay: () -> Unit,
    val onShuffle: () -> Unit,
    val onLoadMore: () -> Unit,
    val onDownloadPlaylist: () -> Unit,
    val onPlaySong: (Int) -> Unit,
    val onRemoveSongFromPlaylist: ((String) -> Unit)? = null,
    val onRemovePlaylist: (() -> Unit)? = null,
    val onEditCover: (() -> Unit)? = null,
    val isLocalPlaylist: Boolean = false,
    val onToggleAutoSync: ((Boolean) -> Unit)? = null,
    val onRenamePlaylist: ((String) -> Unit)? = null,
    val onAddSuggestion: (SongItem) -> Unit = {},
    val onSortChange: ((PlaylistSortMode) -> Unit)? = null,
    /** Arrastre manual: claves estables "id#ocurrencia" (origen, destino). */
    val onMoveSong: ((String, String) -> Unit)? = null,
    val onReorderFinished: (() -> Unit)? = null,
)

@Composable
private fun syncAgoText(syncedAt: Long): String {
    val diffMin = ((System.currentTimeMillis() - syncedAt) / 60000).coerceAtLeast(0)
    return when {
        diffMin < 1 -> stringResource(Res.string.sync_badge_just_now)
        diffMin < 60 -> stringResource(Res.string.sync_badge_minutes, diffMin.toInt())
        diffMin < 1440 -> stringResource(Res.string.sync_badge_hours, (diffMin / 60).toInt())
        else -> stringResource(Res.string.sync_badge_days, (diffMin / 1440).toInt())
    }
}

@Composable
fun PlaylistScreenRoute(
    onNavigate: (ScreenConfig) -> Unit,
    onBack: () -> Unit,
    viewModel: PlaylistManagerViewModel,
) {
    val uiState by viewModel.uiState.collectAsState()
    val requestedPlaylistId by viewModel.currentPlaylistId.collectAsState()
    val loadingPreview = requestedPlaylistId?.let {
        CollectionPreviewStore.get(CollectionKind.PLAYLIST, it)
    }

    val successState = uiState as? PlaylistState.Success

    LaunchedEffect(successState?.playlistPage?.playlist?.id) {
        if (successState?.playlistPage?.playlist?.id == "LOCAL_DOWNLOADS") {
            viewModel.refreshLocalDownloadsPlaylist()
        }
    }

    // Las listas de reproducción locales siempre son editables; una lista de YouTube guardada
    // (marcada con favorito) también se vuelve editable una vez que sus canciones se almacenan
    // localmente en caché. isSaved puede cambiar mientras esta pantalla está abierta (el botón
    // de favorito), por lo que debe estar en la clave del remember, a diferencia del id inmutable
    // de la lista. Los estantes generados automáticamente (Mixes/Radios, id comienza con "RD";
    // "SE" episodios guardados) nunca son realmente editables del lado de YouTube — no ofrecer
    // eliminación para esos, incluso si están marcados. "LM" (Música que me gusta) es la única
    // excepción: PlaylistViewModel.removeSongFromPlaylist mapea la eliminación de ahí a un
    // dislike real, por lo que sigue siendo editable.
    val currentPlaylistId = successState?.playlistPage?.playlist?.id
    val isNonEditableAutoPlaylist = currentPlaylistId != null &&
        (currentPlaylistId == "SE" || currentPlaylistId.startsWith("RD") || currentPlaylistId.startsWith("MPSP"))
    val canEditPlaylist = !isNonEditableAutoPlaylist &&
        (currentPlaylistId?.startsWith("LOCAL_") == true || successState?.isSaved == true)

    val songs by viewModel.songs.collectAsState()
    val sortMode by viewModel.sortMode.collectAsState()
    val hasMoreSongs by viewModel.hasMoreSongs.collectAsState()
    val lastSyncedAt by viewModel.lastSyncedAt.collectAsState()
    val isRefreshing by viewModel.isRefreshing.collectAsState()
    val isLoggedIn by AccountManager.loginState.collectAsState()
    val suggestions by viewModel.suggestions.collectAsState()
    val suggestionsTitle by viewModel.suggestionsTitle.collectAsState()
    val relatedPlaylists by viewModel.relatedPlaylists.collectAsState()
    val relatedTitle by viewModel.relatedTitle.collectAsState()
    val addingSuggestionIds by viewModel.addingSuggestionIds.collectAsState()

    // La pantalla de playlist solo muestra el toggle de auto-sync si está guardada y
    // vinculada a una playlist real de YouTube (LM y locales quedan fuera).
    var linkedBrowseId by remember(currentPlaylistId) { mutableStateOf<String?>(null) }
    LaunchedEffect(currentPlaylistId) {
        linkedBrowseId = currentPlaylistId?.let { viewModel.getBrowseId(it) }
    }

    // La portada solo se puede subir a playlists reales de YouTube con sesión iniciada
    // (edit_playlist devuelve 403 en cualquier otro caso: locales, ajenas o sin login).
    val canUploadCoverBase = successState?.isSaved == true && linkedBrowseId != null && isLoggedIn

    // Solo se puede modificar lo propio: locales siempre; guardadas solo si YouTube o la fila
    // sincronizada dicen que son editables. "Me gusta" y estanterías del sistema quedan fuera
    // (LM mantiene eliminar→unlike por separado).
    var rowEditable by remember(currentPlaylistId) { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(currentPlaylistId) {
        rowEditable = currentPlaylistId?.let { viewModel.isPlaylistEditable(it) }
    }
    val pageEditable = successState?.playlistPage?.playlist?.isEditable == true
    val canModifyPlaylist = !isNonEditableAutoPlaylist &&
        (currentPlaylistId?.startsWith("LOCAL_") == true ||
            (successState?.isSaved == true && (pageEditable || rowEditable == true)))
    val canUploadCover = canUploadCoverBase && canModifyPlaylist

    val actions = remember(viewModel, requestedPlaylistId, successState != null, canEditPlaylist, canUploadCover) {
        PlaylistActions(
            onBack = onBack,
            onNavigate = onNavigate,
            onToggleSave = { viewModel.toggleSave() },
            onLoadMore = { viewModel.loadMoreSongs() },
            onPlay = { viewModel.playAllSongs(shuffle = false) },
            onShuffle = { viewModel.playAllSongs(shuffle = true) },
            onDownloadPlaylist = { viewModel.downloadPlaylist() },
            onPlaySong = { index -> viewModel.playSongFromPlaylist(index) },
            onRemoveSongFromPlaylist = if (canModifyPlaylist || currentPlaylistId == "LM") {
                { songId -> viewModel.removeSongFromPlaylist(songId) }
            } else null,
            onRemovePlaylist = requestedPlaylistId
                ?.takeIf { it != "LOCAL_DOWNLOADS" }
                ?.let { id ->
                    {
                        viewModel.removeFromLibrary(id) { onBack() }
                    }
                },
            onEditCover = if (canModifyPlaylist && canUploadCover) {
                { viewModel.pickAndSetCustomThumbnail() }
            } else null,
            // También es cierto para una lista de YouTube guardada (marcada): sus canciones se
            // almacenan localmente en caché también, y la eliminación se envía a la lista real
            // (ver PlaylistViewModel.removeSongFromPlaylist).
            isLocalPlaylist = canEditPlaylist,
            onToggleAutoSync = { enabled ->
                currentPlaylistId?.let { viewModel.setAutoSync(it, enabled) }
            },
            onRenamePlaylist = if (canModifyPlaylist) { name ->
                viewModel.renamePlaylist(name)
            } else null,
            onAddSuggestion = { song -> viewModel.addSuggestedSong(song) },
            onSortChange = { viewModel.setSortMode(it) },
            onMoveSong = if (canModifyPlaylist && currentPlaylistId?.startsWith("LOCAL_") == true) {
                { fromKey, toKey -> viewModel.moveSongInPlaylist(fromKey, toKey) }
            } else null,
            onReorderFinished = if (canModifyPlaylist && currentPlaylistId?.startsWith("LOCAL_") == true) {
                { viewModel.persistReorder() }
            } else null,
        )
    }

    val coverResult by viewModel.coverResult.collectAsState()
    val snackbar = LocalSnackbarHostState.current
    val snackbarScope = LocalSnackbarScope.current
    LaunchedEffect(viewModel) {
        viewModel.messages.collect { message ->
            snackbarScope.launch { snackbar.showSnackbar(message) }
        }
    }
    LaunchedEffect(coverResult) {
        val ok = coverResult ?: return@LaunchedEffect
        viewModel.consumeCoverResult()
        snackbarScope.launch {
            snackbar.showSnackbar(
                getString(if (ok) Res.string.cover_updated else Res.string.cover_update_failed)
            )
        }
    }

    val showAutoSync = (successState?.isSaved == true) && linkedBrowseId != null
    val autoSyncEnabled by remember(currentPlaylistId) {
        if (currentPlaylistId != null) viewModel.observeAutoSync(currentPlaylistId)
        else kotlinx.coroutines.flow.flowOf<Boolean?>(null)
    }.collectAsState(initial = null)

    val syncedAt = lastSyncedAt
    val syncBadge = when {
        successState?.isSaved != true -> null
        isRefreshing -> stringResource(Res.string.sync_badge_updating)
        currentPlaylistId?.startsWith("LOCAL_") == true -> stringResource(Res.string.sync_badge_local)
        syncedAt == null -> null
        else -> syncAgoText(syncedAt)
    }


    // Las sugerencias solo se muestran si la playlist es editable por el usuario
    // (propias de la cuenta); las relacionadas se muestran cuando YouTube las trae.
    val showSuggestions = isLoggedIn && pageEditable && suggestions.isNotEmpty()
    val state = PlaylistScreenState(
        songs = songs,
        hasMore = hasMoreSongs,
        isSaved = successState?.isSaved ?: false,
        isSaving = successState?.isSaving ?: false,
        isLoadingForPlay = successState?.isLoadingForPlay ?: false,
        syncBadge = syncBadge,
        autoSyncEnabled = autoSyncEnabled,
        showAutoSync = showAutoSync,
        canRename = canModifyPlaylist,
        showSettings = (successState?.isSaved == true) &&
            (canModifyPlaylist || canUploadCover || (showAutoSync && autoSyncEnabled != null)),
        suggestions = if (showSuggestions) suggestions else emptyList(),
        suggestionsTitle = suggestionsTitle,
        relatedPlaylists = relatedPlaylists,
        relatedTitle = relatedTitle,
        addingSuggestionIds = addingSuggestionIds,
        sortMode = sortMode,
    )


    PlaylistScreen(
        uiState = uiState,
        state = state,
        actions = actions,
        loadingPreview = loadingPreview,
        onRetry = { requestedPlaylistId?.let { viewModel.loadPlaylist(it, force = true) } },
    )
}


@Composable
fun PlaylistScreen(
    uiState: PlaylistState,
    state: PlaylistScreenState,
    actions: PlaylistActions,
    loadingPreview: CollectionPreview? = null,
    onRetry: () -> Unit = {},
) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }
    var showRemovePlaylistDialog by remember { mutableStateOf(false) }
    if (showRemovePlaylistDialog) {
        DeletePlaylistDialog(
            onConfirm = {
                showRemovePlaylistDialog = false
                actions.onRemovePlaylist?.invoke()
            },
            onDismiss = { showRemovePlaylistDialog = false },
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .focusRequester(focusRequester)
            .focusable(),
    ) {
        when (uiState) {
            is PlaylistState.Loading -> if (loadingPreview != null) {
                CollectionLoadingLayout(preview = loadingPreview)
            } else {
                PlaylistScreenSkeleton()
            }
            is PlaylistState.Success -> PlaylistLayout(
                playlistPage = uiState.playlistPage,
                state = state,
                actions = actions
            )
            is PlaylistState.Error -> ExpressiveEmptyState(
                icon = Icons.Default.ErrorOutline,
                title = stringResource(Res.string.something_went_wrong),
                subtitle = uiState.message,
                actionLabel = stringResource(Res.string.retry),
                onAction = onRetry,
                secondaryActionLabel = actions.onRemovePlaylist?.let {
                    stringResource(Res.string.context_remove_library)
                },
                onSecondaryAction = actions.onRemovePlaylist?.let { { showRemovePlaylistDialog = true } },
            )
        }
    }
}
