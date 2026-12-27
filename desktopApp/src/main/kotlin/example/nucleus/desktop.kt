package example.nucleus
import example.nucleus.ui.components.common.PButtonIcon
import androidx.compose.runtime.collectAsState

import example.nucleus.ui.components.common.PButtonIcon

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import example.nucleus.ui.components.images.MusicPlayerImage
import example.nucleus.ui.components.images.PlaceholderType
import example.nucleus.ui.components.menu.AppMenu
import example.nucleus.ui.components.menu.AppMenuGroup
import example.nucleus.ui.components.menu.AppMenuTokens
import example.nucleus.ui.components.glass.LocalContentHaze
import example.nucleus.ui.components.glass.LocalLiquidGlass
import example.nucleus.ui.components.glass.rememberLiquidGlassControlStyle
import example.nucleus.viewmodels.PlayerViewModel
import example.nucleus.innertube.models.AccountInfo
import dev.nucleusframework.tray.Tray
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.glass.hazeGlass
import example.nucleus.data.repository.AppMode
import example.nucleus.generated.resources.Res
import example.nucleus.generated.resources.*
import org.jetbrains.compose.resources.stringResource
import dev.nucleusframework.window.TitleBarScope

@Composable
private fun TitleBarNavButton(
    icon: ImageVector,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    PButtonIcon(
        onClick = onClick,
        imageVector = icon,
        contentDescription = contentDescription,
        enabled = enabled,
        hazeState = LocalContentHaze.current,
        contentTint = MaterialTheme.colorScheme.onSurface,
        size = 30.dp,
        iconSize = 18.dp,
    )
}

@Composable
private fun TitleBarSidebarButton(
    mirrored: Boolean,
    open: Boolean,
    contentDescription: String,
    onClick: () -> Unit,
) {
    val tint = if (open) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
    PButtonIcon(
        onClick = onClick,
        modifier = Modifier.size(30.dp),
        selected = open,
        colors = IconButtonDefaults.iconButtonColors(contentColor = tint),
        hazeState = LocalContentHaze.current,
        glassContentColor = tint,
        tooltip = contentDescription,
    ) {
        Icon(
            imageVector = when {
                mirrored && open -> SidebarRightCloseIcon
                mirrored -> SidebarRightOpenIcon
                open -> SidebarLeftCloseIcon
                else -> SidebarLeftOpenIcon
            },
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(18.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun TitleBarScope.DesktopTitleBar(
    currentSong: String?,
    isPlaying: Boolean,
    centerContent: example.nucleus.data.repository.TitleBarCenterContent = example.nucleus.data.repository.TitleBarCenterContent.NOW_PLAYING,
    onOpenSearch: () -> Unit = {},
    onOpenListenTogether: () -> Unit = {},
    onOpenAccount: () -> Unit,
    onOpenSettings: () -> Unit,
    isLoggedIn: Boolean,
    titleBarMenuExpanded: Boolean,
    onTitleBarMenuExpandedChange: (Boolean) -> Unit,
    accountInfo: AccountInfo?,
    appMode: AppMode,
    onModeChange: (AppMode) -> Unit,
    ytmSyncEnabled: Boolean,
    isSyncing: Boolean,
    isOfflineMode: Boolean,
    canGoBack: Boolean,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onToggleOfflineMode: (Boolean) -> Unit,
    onToggleSync: (Boolean) -> Unit,
    onSyncNow: () -> Unit,
    isRailVisible: Boolean = true,
    onToggleRail: () -> Unit = {},
    isSidePanelOpen: Boolean = false,
    onToggleSidePanel: () -> Unit = {},
    // En Now Playing la barra superior queda desacoplada del shell: solo el
    // titulo de la cancion; los controles de ventana los dibuja Nucleus.
    minimal: Boolean = false,
    showAppName: Boolean = true,
) {
    if (!minimal) {
    Row(
        modifier = Modifier.align(Alignment.Start).padding(start = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        TitleBarSidebarButton(
            mirrored = false,
            open = isRailVisible,
            contentDescription = stringResource(Res.string.toggle_rail),
            onClick = onToggleRail,
        )
        TitleBarNavButton(
            icon = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = stringResource(Res.string.back),
            enabled = canGoBack,
            onClick = onBack,
        )
        TitleBarNavButton(
            icon = Icons.Filled.Refresh,
            contentDescription = stringResource(Res.string.refresh),
            enabled = true,
            onClick = onRefresh,
        )
        if (showAppName) {
            Spacer(Modifier.width(6.dp))
            Text(
                text = stringResource(Res.string.app_name),
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
    }

    // Cuenta + menú. Sin sesión el menú sigue disponible (volver a Música si
    // hiciera falta); el bloque de sincronización se oculta.
    // El menu vive fuera de la Row para que abrirse no desplace al boton de cuenta.
    if (!minimal) {
    Box(
        modifier = Modifier.align(Alignment.End).padding(end = 4.dp),
        contentAlignment = Alignment.CenterEnd,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
        PButtonIcon(
            modifier = Modifier.size(30.dp),
            onClick = { onTitleBarMenuExpandedChange(true) },
            hazeState = LocalContentHaze.current,
            colors = IconButtonDefaults.iconButtonColors(
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            ),
        ) {
            if (isSyncing) {
                LoadingIndicator(Modifier.size(14.dp))
            } else if (accountInfo?.thumbnailUrl != null) {
                MusicPlayerImage(
                    url = accountInfo.thumbnailUrl,
                    contentDescription = accountInfo.name,
                    modifier = Modifier.size(24.dp),
                    shape = CircleShape,
                    placeholderType = PlaceholderType.ARTIST,
                )
            } else if (isLoggedIn) {
                Icon(
                    if (ytmSyncEnabled) Icons.Rounded.CloudSync else Icons.Rounded.CloudOff,
                    contentDescription = stringResource(Res.string.ytm_sync),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Icon(
                    Icons.Filled.Person,
                    contentDescription = stringResource(Res.string.nav_account),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (appMode == AppMode.MUSIC) {
            TitleBarSidebarButton(
                mirrored = true,
                open = isSidePanelOpen,
                contentDescription = stringResource(Res.string.toggle_side_panel),
                onClick = onToggleSidePanel,
            )
        }
        }
        AppMenu(
            expanded = titleBarMenuExpanded,
            onDismissRequest = { onTitleBarMenuExpandedChange(false) },
        ) {
            val showSyncActions = isLoggedIn && appMode == AppMode.MUSIC
            val groupCount = if (showSyncActions) 3 else 2
            Column(verticalArrangement = Arrangement.spacedBy(AppMenuTokens.groupSpacing)) {
                AppMenuGroup(groupIndex = 0, groupCount = groupCount) {
                    // La cabecera vive dentro del grupo: AppMenu no pinta fondo
                    // propio (lo hacen los AppMenuGroup), así que fuera de ellos
                    // quedaba transparente sobre el contenido de la app.
                    if (accountInfo != null) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            MusicPlayerImage(
                                url = accountInfo.thumbnailUrl,
                                contentDescription = accountInfo.name,
                                modifier = Modifier.size(36.dp),
                                shape = CircleShape,
                                placeholderType = PlaceholderType.ARTIST,
                            )
                            Column {
                                Text(
                                    text = accountInfo.name,
                                    style = MaterialTheme.typography.titleLargeEmphasized,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                )
                                accountInfo.email?.let {
                                    Text(
                                        it,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                    DropdownMenuItem(
                        text = { Text(stringResource(Res.string.nav_account)) },
                        leadingIcon = { Icon(Icons.Filled.Person, contentDescription = null) },
                        onClick = {
                            onTitleBarMenuExpandedChange(false)
                            onOpenAccount()
                        },
                    )
                    if (appMode == AppMode.MUSIC) {
                        DropdownMenuItem(
                            text = { Text(stringResource(Res.string.nav_listen_together)) },
                            leadingIcon = { Icon(Icons.Filled.Groups, contentDescription = null) },
                            onClick = {
                                onTitleBarMenuExpandedChange(false)
                                onOpenListenTogether()
                            },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(stringResource(Res.string.nav_settings)) },
                        leadingIcon = { Icon(Icons.Rounded.Settings, contentDescription = null) },
                        onClick = {
                            onTitleBarMenuExpandedChange(false)
                            onOpenSettings()
                        },
                    )
                }

                if (showSyncActions) {
                    AppMenuGroup(groupIndex = 1, groupCount = groupCount) {
                        DropdownMenuItem(
                            text = { Text(stringResource(Res.string.ytm_sync)) },
                            trailingIcon = { Switch(checked = ytmSyncEnabled, onCheckedChange = null) },
                            onClick = { onToggleSync(!ytmSyncEnabled) },
                        )
                        DropdownMenuItem(
                            text = {
                                Text(stringResource(if (isSyncing) Res.string.sync_now_syncing else Res.string.sync_now))
                            },
                            leadingIcon = {
                                if (isSyncing) LoadingIndicator(modifier = Modifier.size(18.dp))
                                else Icon(Icons.Rounded.Sync, contentDescription = null)
                            },
                            enabled = !isSyncing,
                            onClick = { onSyncNow(); onTitleBarMenuExpandedChange(false) },
                        )
                    }
                }

                AppMenuGroup(
                    groupIndex = groupCount - 1,
                    groupCount = groupCount,
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(Res.string.offline_mode)) },
                        trailingIcon = { Switch(checked = isOfflineMode, onCheckedChange = null) },
                        onClick = { onToggleOfflineMode(!isOfflineMode) },
                    )
                }
            }
        }
    }

    }

    val effectiveCenter = if (minimal) {
        example.nucleus.data.repository.TitleBarCenterContent.NOW_PLAYING
    } else {
        centerContent
    }
    AnimatedContent(
        targetState = effectiveCenter,
        modifier = Modifier.align(Alignment.CenterHorizontally),
        label = "titleBarCenter",
    ) { center ->
        when (center) {
            example.nucleus.data.repository.TitleBarCenterContent.NOW_PLAYING -> {
                if (currentSong != null) {
                    Text(
                        text = currentSong,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .widthIn(max = 450.dp)
                            .basicMarquee(
                                velocity = if (isPlaying) 25.dp else 0.dp,
                            ),
                    )
                }
            }

            example.nucleus.data.repository.TitleBarCenterContent.SEARCH -> {
                Surface(
                    onClick = onOpenSearch,
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    tonalElevation = 0.dp,
                    modifier = Modifier.widthIn(max = 420.dp).height(30.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            Icons.Rounded.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            stringResource(Res.string.title_bar_search_placeholder),
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        ) {
                            Text(
                                "Ctrl+S",
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TrayCustom(
    playerViewModel: PlayerViewModel,
    onToggleVisibility: () -> Unit,
    onShow: () -> Unit,
    handleExit: () -> Unit
) {

    val tooltipText = stringResource(Res.string.app_name)
    val pauseLabel = stringResource(Res.string.tray_pause)
    val playLabel = stringResource(Res.string.tray_play)
    val nextLabel = stringResource(Res.string.tray_next)
    val previousLabel = stringResource(Res.string.tray_previous)
    val openLabel = stringResource(Res.string.tray_open)
    val exitLabel = stringResource(Res.string.tray_exit)

    Tray(
        icon = Res.drawable.PaltaSound,
        tooltip = tooltipText,
        primaryAction = { onToggleVisibility() },
    ) {
        Item(
            label = "$pauseLabel/$playLabel",
            onClick = { playerViewModel.togglePlayPause() }
        )
        Item(
            label = nextLabel,
            onClick = { playerViewModel.next() }
        )
        Item(
            label = previousLabel,
            onClick = { playerViewModel.previous() }
        )
        Divider()
        Item(
            label = openLabel,
            onClick = { onShow() }
        )
        Divider()
        Item(
            label = exitLabel,
            onClick = {
                dispose()
                handleExit()
            }
        )
    }
}
