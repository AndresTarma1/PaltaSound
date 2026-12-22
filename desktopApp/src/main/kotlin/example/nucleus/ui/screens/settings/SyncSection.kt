package example.nucleus.ui.screens.settings

import androidx.compose.foundation.layout.size
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardOptions
import kotlinx.coroutines.launch
import example.nucleus.ui.components.common.PButtonItemAction
import example.nucleus.ui.components.common.PButtonPill
import example.nucleus.ui.themes.AppShapes
import example.nucleus.listentogether.ListenTogetherServers
import example.nucleus.utils.LocalUserPreferences
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.alorma.compose.settings.ui.SettingsGroup
import com.alorma.compose.settings.ui.expressive.SettingsMenuLink
import com.alorma.compose.settings.ui.expressive.SettingsSwitch
import example.nucleus.data.account.AccountManager
import example.nucleus.generated.resources.Res
import example.nucleus.generated.resources.*
import example.nucleus.ui.screens.shared.syncNowSubtitle
import example.nucleus.viewmodels.SyncSettingsViewModel
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SyncSettingsGroup(
    onShowYtmSyncWarning: () -> Unit
) {
    val colors = LocalSettingsColors.current
    val viewModel: SyncSettingsViewModel = koinInject()
    val offlineModeEnabled by viewModel.offlineModeEnabled.collectAsState()
    val ytmSyncEnabled by viewModel.ytmSyncEnabled.collectAsState()
    val syncState by viewModel.syncState.collectAsState()
    val isSyncing = syncState.overallStatus is example.nucleus.utils.SyncStatus.Syncing
    val syncError = syncState.overallStatus as? example.nucleus.utils.SyncStatus.Error
    // Sin sesion iniciada no hay nada que sincronizar (cuenta = cookie de YouTube Music).
    val isLoggedIn by remember { AccountManager.loginState }.collectAsState(false)

    SettingsGroup(
        title = {
            Text(
                stringResource(Res.string.settings_sec_connection),
                style = MaterialTheme.typography.titleMediumEmphasized,
            )
        },
        colors = colors,
    ) {
        SettingsSwitch(
            icon = { Icon(Icons.Rounded.WifiOff, null) },
            title = { Text(stringResource(Res.string.offline_mode)) },
            subtitle = { Text(stringResource(Res.string.offline_mode_subtitle)) },
            shapes = ListItemDefaults.segmentedShapes(index = 0, count = 1),
            colors = colors,
            state = offlineModeEnabled,
            onCheckedChange = { viewModel.setOfflineModeEnabled(it) }
        )
    }
    if (isLoggedIn) {
        SettingsGroup(
            title = {
                Text(
                    stringResource(Res.string.section_sync),
                    style = MaterialTheme.typography.titleMediumEmphasized,
                )
            },
            colors = colors,
        ) {
            SettingsSwitch(
                icon = { Icon(Icons.Rounded.CloudSync, null) },
                title = { Text(stringResource(Res.string.ytm_sync)) },
                subtitle = { Text(stringResource(Res.string.ytm_sync_subtitle)) },
                shapes = ListItemDefaults.segmentedShapes(index = 0, count = 2),
                colors = colors,
                state = ytmSyncEnabled,
                onCheckedChange = { checked ->
                    if (checked) onShowYtmSyncWarning()
                    else viewModel.setYtmSyncEnabled(false)
                }
            )
            SettingsMenuLink(
                icon = { Icon(Icons.Rounded.Sync, null) },
                shapes = ListItemDefaults.segmentedShapes(index = 1, count = 2),
                title = { Text(stringResource(Res.string.sync_now)) },
                subtitle = {
                    if (syncError != null) {
                        Text(syncError.message, color = MaterialTheme.colorScheme.error)
                    } else {
                        Text(syncNowSubtitle(isSyncing, syncState.currentOperation))
                    }
                },
                colors = colors,
                action = {
                    if (isSyncing) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    }
                },
                onClick = { if (!isSyncing) viewModel.syncNow() }
            )
        }
    }
}


@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ListenTogetherSettingsGroup() {
    val colors = LocalSettingsColors.current
    val prefs = LocalUserPreferences.current
    val scope = rememberCoroutineScope()
    val enabled by prefs.listenTogetherEnabled.collectAsState(true)
    val autoAccept by prefs.listenTogetherAutoAcceptSuggestions.collectAsState(false)
    val autoAcceptParticipants by prefs.listenTogetherAutoAcceptParticipants.collectAsState(false)
    val serverUrl by prefs.listenTogetherServerUrl.collectAsState("")
    val blocked by prefs.listenTogetherBlockedUsers.collectAsState(emptyList())
    var customUrl by remember(serverUrl) { mutableStateOf(serverUrl) }

    SettingsGroup(
        title = {
            Text(
                stringResource(Res.string.lt_settings_title),
                style = MaterialTheme.typography.titleMediumEmphasized,
            )
        },
        colors = colors,
    ) {
        SettingsSwitch(
            icon = { Icon(Icons.Rounded.Groups, null) },
            title = { Text(stringResource(Res.string.lt_enabled)) },
            subtitle = { Text(stringResource(Res.string.lt_enabled_subtitle)) },
            shapes = ListItemDefaults.segmentedShapes(index = 0, count = 3),
            colors = colors,
            state = enabled,
            onCheckedChange = { scope.launch { prefs.setListenTogetherEnabled(it) } }
        )
        SettingsSwitch(
            icon = { Icon(Icons.Rounded.Check, null) },
            title = { Text(stringResource(Res.string.lt_auto_accept)) },
            subtitle = { Text(stringResource(Res.string.lt_auto_accept_subtitle)) },
            shapes = ListItemDefaults.segmentedShapes(index = 1, count = 3),
            colors = colors,
            state = autoAccept,
            onCheckedChange = { scope.launch { prefs.setListenTogetherAutoAcceptSuggestions(it) } }
        )
        SettingsSwitch(
            icon = { Icon(Icons.Rounded.Person, null) },
            title = { Text(stringResource(Res.string.lt_auto_accept_participants)) },
            subtitle = { Text(stringResource(Res.string.lt_auto_accept_participants_subtitle)) },
            shapes = ListItemDefaults.segmentedShapes(index = 2, count = 3),
            colors = colors,
            state = autoAcceptParticipants,
            onCheckedChange = { scope.launch { prefs.setListenTogetherAutoAcceptParticipants(it) } }
        )
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                stringResource(Res.string.lt_server_label),
                style = MaterialTheme.typography.labelLargeEmphasized,
            )
            OutlinedTextField(
                value = customUrl,
                onValueChange = { customUrl = it },
                label = { Text(stringResource(Res.string.lt_server_custom_placeholder)) },
                placeholder = { Text(ListenTogetherServers.defaultServerUrl) },
                singleLine = true,
                shape = AppShapes.large,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PButtonPill(
                    onClick = {
                        customUrl = ""
                        scope.launch { prefs.setListenTogetherServerUrl("") }
                    },
                    text = stringResource(Res.string.lt_server_use_preset),
                    selected = serverUrl.isBlank(),
                    fallbackContainer = MaterialTheme.colorScheme.secondaryContainer,
                    fallbackContent = MaterialTheme.colorScheme.onSecondaryContainer,
                )
                PButtonPill(
                    onClick = { scope.launch { prefs.setListenTogetherServerUrl(customUrl) } },
                    text = stringResource(Res.string.lt_server_save),
                    enabled = customUrl.trim() != serverUrl,
                    selected = true,
                    contentTint = MaterialTheme.colorScheme.primary,
                    fallbackContainer = MaterialTheme.colorScheme.secondaryContainer,
                    fallbackContent = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
        }
    }

    SettingsGroup(
        title = {
            Text(
                stringResource(Res.string.lt_blocked_title),
                style = MaterialTheme.typography.titleMediumEmphasized,
            )
        },
        colors = colors,
    ) {
        if (blocked.isEmpty()) {
            Text(
                stringResource(Res.string.lt_blocked_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            )
        } else {
            blocked.forEach { (userId, username) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(username.ifBlank { userId }, style = MaterialTheme.typography.bodyLargeEmphasized)
                        Text(
                            userId,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    PButtonItemAction(
                        onClick = {
                            scope.launch {
                                prefs.setListenTogetherBlockedUsers(
                                    blocked.filterNot { it.first == userId },
                                )
                            }
                        },
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(Res.string.lt_unblock),
                        contentTint = MaterialTheme.colorScheme.error,
                        size = 40.dp,
                        iconSize = 20.dp,
                    )
                }
            }
        }
    }
}
