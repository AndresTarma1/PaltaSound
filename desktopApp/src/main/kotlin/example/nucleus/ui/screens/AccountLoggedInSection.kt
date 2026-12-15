@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package example.nucleus.ui.screens

import example.nucleus.ui.components.common.PButtonIcon
import example.nucleus.ui.components.common.PButtonIconTonal
import example.nucleus.ui.components.common.PButtonPill

import example.nucleus.generated.resources.Res
import example.nucleus.generated.resources.*
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import example.nucleus.navigation.ScreenConfig
import com.metrolist.innertube.YouTube
import example.nucleus.ui.components.ExpressiveEmptyState
import example.nucleus.ui.components.glass.LocalContentHaze
import example.nucleus.ui.components.glass.LocalLiquidGlass
import example.nucleus.ui.components.glass.LocalRailHaze
import example.nucleus.ui.components.images.MusicPlayerImage
import example.nucleus.ui.components.images.PlaceholderType
import example.nucleus.ui.helpers.desktopClickableCursor
import example.nucleus.ui.helpers.CollectionKind
import example.nucleus.ui.helpers.RegisterCollectionPreview
import example.nucleus.ui.helpers.desktopInteractiveSurface
import example.nucleus.ui.helpers.playlistCoverElement
import example.nucleus.ui.utils.circleAwareShape
import example.nucleus.ui.screens.shared.CollectionHeroIconButton
import example.nucleus.ui.themes.AppShapes
import example.nucleus.ui.themes.ctaLabel
import example.nucleus.ui.themes.expressiveFadeTween
import example.nucleus.ui.themes.expressiveTween
import example.nucleus.ui.themes.mediaItemTitle
import example.nucleus.ui.themes.screenTitle
import example.nucleus.utils.LocalPlayerViewModel
import example.nucleus.utils.LocalAnimationsEnabled
import example.nucleus.viewmodels.AccountState
import example.nucleus.viewmodels.AccountManagerViewModel
import com.metrolist.innertube.models.PlaylistItem
import example.nucleus.data.account.BrowserCookieExtractor
import example.nucleus.data.account.BrowserLoginHelper
import example.nucleus.data.account.BrowserProfile
import example.nucleus.data.account.CookieExtractResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import example.nucleus.ui.components.layout.AppVerticalScrollPane
import example.nucleus.ui.components.layout.appScrollContentPadding

@Composable
fun LoggedInSection(
    state: AccountState.LoggedIn,
    onRefresh: () -> Unit,
    onNavigate: (ScreenConfig) -> Unit,
) {
    val scrollState = rememberScrollState()

    AppVerticalScrollPane(
        state = scrollState,
        contentPadding = appScrollContentPadding(
            top = 8.dp,
            bottom = 24.dp,
        ),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            AccountProfileHeader(accountInfo = state.accountInfo)

            Spacer(Modifier.height(8.dp))

            PlaylistsSection(
                playlists = state.playlists,
                isLoading = state.isLoadingPlaylists,
                onRefresh = onRefresh,
                onNavigate = onNavigate
            )
        }
    }
}


@Composable
private fun AccountProfileHeader(accountInfo: com.metrolist.innertube.models.AccountInfo) {
    val cookiePath = ""
    val cookieSize = 0L

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        shape = AppShapes.xLarge,
    ) {
        Column {
            Row(
                modifier = Modifier.padding(20.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!accountInfo.thumbnailUrl.isNullOrBlank()) {
                    MusicPlayerImage(
                        url = accountInfo.thumbnailUrl,
                        contentDescription = accountInfo.name,
                        modifier = Modifier.size(64.dp),
                        shape = circleAwareShape(),
                        placeholderType = PlaceholderType.ARTIST,
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(circleAwareShape())
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            accountInfo.name.firstOrNull()?.uppercaseChar()?.toString() ?: "?",
                            style = MaterialTheme.typography.headlineMediumEmphasized,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        accountInfo.name,
                        style = MaterialTheme.typography.titleMediumEmphasized,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!accountInfo.email.isNullOrBlank()) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            accountInfo.email.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (!accountInfo.channelHandle.isNullOrBlank()) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            accountInfo.channelHandle.orEmpty(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1
                        )
                    }
                }

                AssistChip(
                    onClick = {},
                    label = {
                        Text(
                            stringResource(Res.string.connected),
                            style = MaterialTheme.typography.labelMediumEmphasized,
                        )
                    },
                    leadingIcon = {
                        Icon(
                            Icons.Default.CheckCircle,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    },
                    shape = AppShapes.extraLarge,
                    colors = AssistChipDefaults.assistChipColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                    ),
                    border = null
                )
            }

            if (cookieSize > 0L) {
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.FolderOpen,
                        contentDescription = null,
                        modifier = Modifier.size(13.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                    )
                    Text(
                        stringResource(Res.string.cookie_info, cookieSize, cookiePath),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}



@Composable
private fun PlaylistsSection(
    playlists: List<PlaylistItem>,
    isLoading: Boolean,
    onRefresh: () -> Unit,
    onNavigate: (ScreenConfig) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                stringResource(Res.string.your_playlists),
                style = MaterialTheme.typography.titleLargeEmphasized,
            )
            CollectionHeroIconButton(
                onClick = onRefresh,
                enabled = !isLoading,
                active = false,
                isLoading = isLoading,
                icon = Icons.Default.Refresh,
            )
        }

        when {
            isLoading && playlists.isEmpty() -> {
                Column(
                    modifier = Modifier.padding(horizontal = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    repeat(6) { PlaylistSkeletonItem() }
                }
            }
            playlists.isEmpty() -> {
                ExpressiveEmptyState(
                    icon = Icons.AutoMirrored.Filled.QueueMusic,
                    title = stringResource(Res.string.no_playlists_found),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 240.dp),
                )
            }
            else -> {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    playlists.forEach { playlist ->
                        PlaylistAccountItem(
                            playlist = playlist,
                            onClick = { onNavigate(ScreenConfig.Playlist(playlist.id)) }
                        )
                    }
                }
            }
        }
    }
}


@Composable
private fun PlaylistAccountItem(
    playlist: PlaylistItem,
    onClick: () -> Unit
) {
    RegisterCollectionPreview(
        kind = CollectionKind.PLAYLIST,
        id = playlist.id,
        title = playlist.title,
        thumbnail = playlist.thumbnail,
        authorName = playlist.author?.name,
    )
    val interaction = remember { MutableInteractionSource() }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .desktopInteractiveSurface(
                shape = AppShapes.large,
                interactionSource = interaction,
            )
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .padding(10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        MusicPlayerImage(
            url = playlist.thumbnail,
            contentDescription = playlist.title,
            modifier = Modifier
                .playlistCoverElement(playlist.id)
                .size(52.dp),
            shape = AppShapes.medium,
            placeholderType = PlaceholderType.PLAYLIST,
        )

        Column(modifier = Modifier.weight(1f)) {
            Text(
                playlist.title,
                style = MaterialTheme.typography.mediaItemTitle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!playlist.author?.name.isNullOrBlank() || playlist.songCountText != null) {
                Spacer(Modifier.height(2.dp))
                Text(
                    buildString {
                        playlist.author?.name?.let { append(it) }
                        if (playlist.author?.name != null && playlist.songCountText != null) append(" • ")
                        playlist.songCountText?.let { append(it) }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Icon(
            Icons.Default.ChevronRight,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
        )
    }
}



@Composable
private fun PlaylistSkeletonItem() {
    val animationsEnabled = LocalAnimationsEnabled.current
    val infiniteTransition = rememberInfiniteTransition(label = "shimmer")
    val animAlpha = if (animationsEnabled) {
        infiniteTransition.animateFloat(
            initialValue = 0.3f,
            targetValue = 0.7f,
            animationSpec = infiniteRepeatable(
                animation = tween(900, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "shimmerAlpha"
        )
    } else {
        null
    }
    val alpha = animAlpha?.value ?: 0.5f
    val shimmerColor = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha * 0.15f)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(AppShapes.medium)
                .background(shimmerColor)
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.6f)
                    .height(14.dp)
                    .clip(AppShapes.small)
                    .background(shimmerColor)
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.35f)
                    .height(10.dp)
                    .clip(AppShapes.extraSmall)
                    .background(shimmerColor)
            )
        }
    }
}
