@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package example.nucleus.ui.screens

import example.nucleus.ui.components.common.PButtonItemAction
import androidx.compose.material.icons.filled.Block
import example.nucleus.listentogether.SuggestionReceivedPayload
import example.nucleus.viewmodels.PlayerViewModel
import androidx.compose.foundation.background
import example.nucleus.ui.components.common.PButtonPill
import example.nucleus.ui.components.common.PButtonIcon

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PersonRemove
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarOutline
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import example.nucleus.listentogether.ConnectionState
import example.nucleus.listentogether.ListenTogetherEvent
import example.nucleus.listentogether.ListenTogetherManager
import example.nucleus.listentogether.RoomRole
import example.nucleus.generated.resources.Res
import example.nucleus.generated.resources.*
import example.nucleus.ui.helpers.desktopClickableCursor
import example.nucleus.ui.components.glass.GlassDropdownMenu
import example.nucleus.ui.themes.AppShapes
import example.nucleus.ui.themes.ctaLabel
import example.nucleus.ui.themes.screenTitle
import example.nucleus.ui.utils.circleAwareShape
import example.nucleus.utils.LocalSnackbarHostState
import example.nucleus.utils.LocalSnackbarScope
import example.nucleus.utils.LocalUserPreferences
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

/** Elemento de miembro estable para uso de clave en LazyColumn. */
private data class MemberItem(
    val userId: String,
    val username: String,
    val isHost: Boolean,
    val isMe: Boolean,
)

/**
 * Escuchar Juntos en el espacio del panel lateral de la cola: sin sesion
 * muestra nombre + crear/unirse; en sesion, codigo, solicitudes y miembros.
 * El panel lo monta NavigationDesktop cuando se pulsa el boton del TitleBar;
 * la X lo cierra y el boton de cola del MiniPlayer vuelve a la cola.
 */
@Composable
fun ListenTogetherPanel(onClose: () -> Unit, modifier: Modifier = Modifier) {
    val manager: ListenTogetherManager = koinInject()
    val snackbar = LocalSnackbarHostState.current
    val scope = LocalSnackbarScope.current

    val connectionState by manager.connectionState.collectAsState()
    val roomState by manager.roomState.collectAsState()
    val role by manager.role.collectAsState()
    val myUserId by manager.userId.collectAsState()
    val pendingRequests by manager.pendingJoinRequests.collectAsState()
    val pendingSuggestions by manager.pendingSuggestions.collectAsState()

    val prefs = LocalUserPreferences.current
    val savedName by prefs.listenTogetherUsername.collectAsState("")
    val ltEnabled by prefs.listenTogetherEnabled.collectAsState(true)
    val ltServerUrl by prefs.listenTogetherServerUrl.collectAsState("")
    @Suppress("DEPRECATION")
    val clipboardManager = LocalClipboardManager.current
    var username by remember { mutableStateOf("") }
    var joinCode by remember { mutableStateOf("") }
    LaunchedEffect(savedName) { if (username.isBlank() && savedName.isNotBlank()) username = savedName }
    val defaultHost = stringResource(Res.string.lt_default_host)
    val defaultGuest = stringResource(Res.string.lt_default_guest)
    val fmtRequestRejected = stringResource(Res.string.lt_request_rejected)
    val fmtKicked = stringResource(Res.string.lt_kicked)
    val fmtError = stringResource(Res.string.lt_error_generic)
    val fmtConnectionError = stringResource(Res.string.lt_connection_error)
    val fmtSuggestionSent = stringResource(Res.string.lt_suggestion_sent)
    val fmtSuggestionApproved = stringResource(Res.string.lt_suggestion_approved_msg)
    val fmtSuggestionRejected = stringResource(Res.string.lt_suggestion_rejected_msg)

    LaunchedEffect(Unit) {
        manager.events.collect { event ->
            when (event) {
                is ListenTogetherEvent.JoinRejected -> snackbar.showSnackbar(fmtRequestRejected.format(event.reason))
                is ListenTogetherEvent.Kicked -> snackbar.showSnackbar(fmtKicked.format(event.reason))
                is ListenTogetherEvent.Error -> snackbar.showSnackbar(fmtError.format(event.message))
                is ListenTogetherEvent.ConnectionError -> snackbar.showSnackbar(fmtConnectionError.format(event.error))
                is ListenTogetherEvent.SuggestionSubmitted -> snackbar.showSnackbar(fmtSuggestionSent)
                is ListenTogetherEvent.SuggestionApproved -> snackbar.showSnackbar(fmtSuggestionApproved)
                is ListenTogetherEvent.SuggestionRejected -> snackbar.showSnackbar(fmtSuggestionRejected)
                else -> Unit
            }
        }
    }

    Column(
        modifier = modifier
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Surface(
                        modifier = Modifier.size(52.dp),
                        shape = circleAwareShape(),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        tonalElevation = 1.dp,
                    ) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Filled.Groups,
                                contentDescription = null,
                                modifier = Modifier.size(28.dp),
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            stringResource(Res.string.lt_title),
                            style = MaterialTheme.typography.screenTitle,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            stringResource(Res.string.lt_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    PButtonIcon(onClick = onClose) {
                        Icon(Icons.Filled.Close, contentDescription = stringResource(Res.string.lt_close))
                    }
                }

                ConnectionBadge(connectionState)

                if (roomState != null && role == RoomRole.GUEST) {
                    GuestSuggestSection(manager = manager)
                }

                val room = roomState
                if (!ltEnabled) {
                    Text(
                        stringResource(Res.string.lt_panel_disabled),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else if (room == null) {
                    LobbyContent(
                        username = username,
                        onUsernameChange = { username = it },
                        joinCode = joinCode,
                        onJoinCodeChange = { joinCode = it.uppercase() },
                        busy = connectionState == ConnectionState.CONNECTING,
                        onCreate = {
                            manager.setServerUrl(ltServerUrl)
                            val name = username.ifBlank { defaultHost }
                            scope.launch { prefs.setListenTogetherUsername(name.trim()) }
                            manager.createRoom(name)
                        },
                        onJoin = {
                            manager.setServerUrl(ltServerUrl)
                            val name = username.ifBlank { defaultGuest }
                            scope.launch { prefs.setListenTogetherUsername(name.trim()) }
                            manager.joinRoom(joinCode.trim(), name)
                        },
                    )
                } else {
                    val codeCopiedMsg = stringResource(Res.string.lt_code_copied, room.roomCode)
                    RoomContent(
                        roomCode = room.roomCode,
                        isHost = role == RoomRole.HOST,
                        members = room.users.map {
                            MemberItem(it.userId, it.username, it.isHost, it.userId == myUserId)
                        },
                        pending = pendingRequests.map { it.userId to it.username },
                        onApprove = { manager.approveJoin(it) },
                        onReject = { manager.rejectJoin(it) },
                        onTransferHost = { manager.transferHost(it) },
                        onKick = { manager.kickUser(it) },
                        onCopyCode = {
                            clipboardManager.setText(AnnotatedString(room.roomCode))
                            scope.launch { snackbar.showSnackbar(codeCopiedMsg) }
                        },
                        onLeave = { manager.leaveRoom() },
                        pendingSuggestions = pendingSuggestions,
                        onApproveSuggestion = { manager.approveSuggestion(it) },
                        onRejectSuggestion = { manager.rejectSuggestion(it) },
                        onBlockMember = { userId, name -> manager.blockUser(userId, name) },
                    )
                }
    }
}

@Composable
private fun ConnectionBadge(state: ConnectionState) {
    val (label, color) = when (state) {
        ConnectionState.CONNECTED -> stringResource(Res.string.lt_connected) to MaterialTheme.colorScheme.primary
        ConnectionState.CONNECTING -> stringResource(Res.string.lt_connecting) to MaterialTheme.colorScheme.tertiary
        ConnectionState.RECONNECTING -> stringResource(Res.string.lt_reconnecting) to MaterialTheme.colorScheme.tertiary
        ConnectionState.ERROR -> stringResource(Res.string.lt_error) to MaterialTheme.colorScheme.error
        ConnectionState.DISCONNECTED -> stringResource(Res.string.lt_disconnected) to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        shape = AppShapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Surface(
                modifier = Modifier.size(10.dp),
                shape = circleAwareShape(),
                color = color,
            ) {}
            Text(
                label,
                style = MaterialTheme.typography.labelLargeEmphasized,
                color = color,
            )
        }
    }
}

@Composable
private fun LobbyContent(
    username: String,
    onUsernameChange: (String) -> Unit,
    joinCode: String,
    onJoinCodeChange: (String) -> Unit,
    busy: Boolean,
    onCreate: () -> Unit,
    onJoin: () -> Unit,
) {
    OutlinedTextField(
        value = username,
        onValueChange = onUsernameChange,
        label = { Text(stringResource(Res.string.lt_username_label)) },
        singleLine = true,
        shape = AppShapes.large,
        modifier = Modifier.fillMaxWidth(),
    )

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        shape = AppShapes.xLarge,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                stringResource(Res.string.lt_create_title),
                style = MaterialTheme.typography.titleLargeEmphasized,

            )
            Text(
                stringResource(Res.string.lt_create_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            PButtonPill(
                onClick = onCreate,
                text = stringResource(Res.string.lt_create_btn),
                enabled = !busy,
                loading = busy,
                selected = true,
                contentTint = MaterialTheme.colorScheme.primary,
                fallbackContainer = MaterialTheme.colorScheme.secondaryContainer,
                fallbackContent = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
            )
        }
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        shape = AppShapes.xLarge,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                stringResource(Res.string.lt_join_title),
                style = MaterialTheme.typography.titleLargeEmphasized,
            )
            OutlinedTextField(
                value = joinCode,
                onValueChange = onJoinCodeChange,
                label = { Text(stringResource(Res.string.lt_join_code_label)) },
                singleLine = true,
                shape = AppShapes.large,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Characters,
                    imeAction = ImeAction.Done,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
            PButtonPill(
                onClick = onJoin,
                text = stringResource(Res.string.lt_join_btn),
                enabled = !busy && joinCode.isNotBlank(),
                fallbackContainer = MaterialTheme.colorScheme.secondaryContainer,
                fallbackContent = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
            )
        }
    }
}

@Composable
private fun RoomContent(
    roomCode: String,
    isHost: Boolean,
    members: List<MemberItem>,
    pending: List<Pair<String, String>>,
    onApprove: (String) -> Unit,
    onReject: (String) -> Unit,
    onTransferHost: (String) -> Unit,
    onKick: (String) -> Unit,
    onCopyCode: () -> Unit,
    onLeave: () -> Unit,
    pendingSuggestions: List<SuggestionReceivedPayload> = emptyList(),
    onApproveSuggestion: (String) -> Unit = {},
    onRejectSuggestion: (String) -> Unit = {},
    onBlockMember: (String, String) -> Unit = { _, _ -> },
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        shape = AppShapes.xLarge,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Surface(
                shape = AppShapes.extraLarge,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.55f),
            ) {
                Text(
                    if (isHost) stringResource(Res.string.lt_host_badge) else stringResource(Res.string.lt_guest_badge),
                    style = MaterialTheme.typography.labelLargeEmphasized,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    roomCode,
                    style = MaterialTheme.typography.headlineMediumEmphasized,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.width(4.dp))
                PButtonItemAction(
                    onClick = onCopyCode,
                    imageVector = Icons.Filled.ContentCopy,
                    contentDescription = stringResource(Res.string.lt_copy_code),
                    size = 40.dp,
                    iconSize = 18.dp,
                    fallbackContainer = MaterialTheme.colorScheme.secondaryContainer,
                    fallbackContent = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
        }
    }

    if (pending.isNotEmpty()) {
        Text(
            stringResource(Res.string.lt_pending_title),
            style = MaterialTheme.typography.titleMediumEmphasized,
        )
        pending.forEach { (userId, name) ->
            Surface(
                shape = AppShapes.large,
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                tonalElevation = 0.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(name, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLargeEmphasized)
                    PButtonItemAction(
                        onClick = { onApprove(userId) },
                        imageVector = Icons.Filled.Check,
                        contentDescription = stringResource(Res.string.lt_approve),
                        contentTint = MaterialTheme.colorScheme.primary,
                        size = 40.dp,
                        iconSize = 20.dp,
                        fallbackContainer = MaterialTheme.colorScheme.primaryContainer,
                        fallbackContent = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    PButtonItemAction(
                        onClick = { onReject(userId) },
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(Res.string.lt_reject),
                        contentTint = MaterialTheme.colorScheme.error,
                        size = 40.dp,
                        iconSize = 20.dp,
                    )
                }
            }
        }
    }

    if (pendingSuggestions.isNotEmpty()) {
        Text(
            stringResource(Res.string.lt_suggestions_pending),
            style = MaterialTheme.typography.titleMediumEmphasized,
        )
        pendingSuggestions.forEach { suggestion ->
            val track = suggestion.trackInfo
            Surface(
                shape = AppShapes.large,
                color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f),
                tonalElevation = 0.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            track?.title ?: suggestion.suggestionId,
                            style = MaterialTheme.typography.bodyLargeEmphasized,
                            maxLines = 1,
                        )
                        Text(
                            listOfNotNull(suggestion.fromUsername.takeIf { it.isNotBlank() }, track?.artist?.takeIf { it.isNotBlank() }).joinToString(" \u2022 "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                    PButtonItemAction(
                        onClick = { onApproveSuggestion(suggestion.suggestionId) },
                        imageVector = Icons.Filled.Check,
                        contentDescription = stringResource(Res.string.lt_approve_suggestion),
                        contentTint = MaterialTheme.colorScheme.primary,
                        size = 40.dp,
                        iconSize = 20.dp,
                        fallbackContainer = MaterialTheme.colorScheme.primaryContainer,
                        fallbackContent = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    PButtonItemAction(
                        onClick = { onRejectSuggestion(suggestion.suggestionId) },
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(Res.string.lt_reject_suggestion),
                        contentTint = MaterialTheme.colorScheme.error,
                        size = 40.dp,
                        iconSize = 20.dp,
                    )
                }
            }
        }
    }

    Text(
        stringResource(Res.string.lt_members_title, members.size),
        style = MaterialTheme.typography.titleMediumEmphasized,
    )
    LazyColumn(
        modifier = Modifier
            .fillMaxWidth()
            .height((members.size.coerceAtMost(6) * 56).dp.coerceAtLeast(56.dp)),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        userScrollEnabled = members.size > 6,
    ) {
        items(members, key = { it.userId }) { member ->
            Surface(
                shape = AppShapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 0.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (member.isHost) {
                        Icon(
                            Icons.Filled.Star,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(10.dp))
                    }
                    Text(
                        if (member.isMe) {
                            stringResource(Res.string.lt_you_suffix, member.username)
                        } else {
                            member.username
                        },
                        style = MaterialTheme.typography.bodyLargeEmphasized,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    if (isHost && !member.isMe) {
                        var showMenu by remember { mutableStateOf(false) }
                        Box {
                            PButtonItemAction(
                                onClick = { showMenu = true },
                                imageVector = Icons.Filled.MoreVert,
                                contentDescription = stringResource(Res.string.lt_member_options),
                                size = 40.dp,
                                iconSize = 20.dp,
                            )
                            GlassDropdownMenu(
                                expanded = showMenu,
                                onDismissRequest = { showMenu = false },
                                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                tonalElevation = 0.dp,
                                shadowElevation = 8.dp,
                                shape = AppShapes.large,
                            ) {
                                if (!member.isHost) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(Res.string.lt_make_host)) },
                                        onClick = {
                                            showMenu = false
                                            onTransferHost(member.userId)
                                        },
                                        leadingIcon = { Icon(Icons.Filled.StarOutline, null) },
                                    )
                                }
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            stringResource(Res.string.lt_block_user),
                                            color = MaterialTheme.colorScheme.error,
                                        )
                                    },
                                    onClick = {
                                        showMenu = false
                                        onBlockMember(member.userId, member.username)
                                    },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Filled.Block,
                                            null,
                                            tint = MaterialTheme.colorScheme.error,
                                        )
                                    },
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            stringResource(Res.string.lt_kick),
                                            color = MaterialTheme.colorScheme.error,
                                        )
                                    },
                                    onClick = {
                                        showMenu = false
                                        onKick(member.userId)
                                    },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Filled.PersonRemove,
                                            null,
                                            tint = MaterialTheme.colorScheme.error,
                                        )
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    Spacer(Modifier.height(4.dp))
    PButtonPill(
        onClick = onLeave,
        text = stringResource(Res.string.lt_leave_btn),
        leadingIcon = Icons.AutoMirrored.Filled.Logout,
        contentTint = MaterialTheme.colorScheme.error,
        fallbackContainer = MaterialTheme.colorScheme.errorContainer,
        fallbackContent = MaterialTheme.colorScheme.onErrorContainer,
        modifier = Modifier.fillMaxWidth(),
    )
}



/** Invitado: sugiere la siguiente pista de su cola local al anfitrión (paridad Metrolist). */
@Composable
private fun GuestSuggestSection(manager: ListenTogetherManager) {
    val playerViewModel: PlayerViewModel = koinInject()
    val playerState by playerViewModel.uiState.collectAsState()
    var sentIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    val upcoming = playerState.queue.drop(playerState.currentIndex + 1).take(5)
    if (upcoming.isEmpty()) return
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        shape = AppShapes.xLarge,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                stringResource(Res.string.lt_suggest_title),
                style = MaterialTheme.typography.titleMediumEmphasized,
            )
            upcoming.forEach { song ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(song.title, style = MaterialTheme.typography.bodyMediumEmphasized, maxLines = 1)
                        Text(
                            song.artists.joinToString(", ") { it.name },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                    PButtonPill(
                        onClick = {
                            manager.suggestTrack(song)
                            sentIds = sentIds + song.id
                        },
                        text = stringResource(
                            if (song.id in sentIds) Res.string.lt_suggested else Res.string.lt_suggest_btn,
                        ),
                        enabled = song.id !in sentIds,
                        fallbackContainer = MaterialTheme.colorScheme.secondaryContainer,
                        fallbackContent = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
            }
        }
    }
}
