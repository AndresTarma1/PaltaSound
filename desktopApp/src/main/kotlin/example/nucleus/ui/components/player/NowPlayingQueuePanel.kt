@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package example.nucleus.ui.components.player

import example.nucleus.ui.components.common.PButtonGlass
import example.nucleus.ui.components.common.PButtonToggle

import dev.chrisbanes.haze.hazeSource
import example.nucleus.ui.components.glass.LocalContentHaze
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import example.nucleus.generated.resources.Res
import example.nucleus.generated.resources.*
import example.nucleus.player.PlaybackState
import example.nucleus.utils.*
import example.nucleus.viewmodels.PlayerUiState
import example.nucleus.viewmodels.SongVideoViewModel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

/** Panel de cola de reproducción para la pantalla Now Playing. */
@Composable
fun NowPlayingQueuePanel(
    state: PlayerUiState,
    modifier: Modifier = Modifier,
) {
    val playerViewModel = LocalPlayerViewModel.current
    val preferencesRepo = LocalUserPreferences.current
    val autoplayEnabled by preferencesRepo.autoplayEnabled.collectAsState(initial = true)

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
                LocalContentHaze.current?.let { Modifier.hazeSource(it) } ?: Modifier,
            ),
    ) {
        NowPlayingQueueHeader(
            autoplayEnabled = autoplayEnabled,
            onToggleAutoplay = playerViewModel::setAutoplayEnabled,
        )

        Spacer(Modifier.height(8.dp))

        QueueList(
            state = state,
            isPlaying = isPlaying,
            onReorder = { orderedKeys -> playerViewModel.reorderQueueByKeys(orderedKeys) },
            onPlayAt = { index -> playerViewModel.playAtIndex(index) },
            onRemoveAt = { index -> playerViewModel.removeFromQueue(index) },
            modifier = Modifier.weight(1f),
            listStartPadding = 4.dp,
        )
    }
}

@Composable
private fun NowPlayingQueueHeader(
    autoplayEnabled: Boolean,
    onToggleAutoplay: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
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

        PButtonToggle(
            checked = autoplayEnabled,
            onCheckedChange = onToggleAutoplay,
            modifier = Modifier.size(40.dp),
            glass = PButtonGlass.Off,
            contentPadding = PaddingValues(4.dp),
            colors = ToggleButtonDefaults.colors(
                containerColor = Color.Transparent,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                disabledContainerColor = Color.Transparent,
                checkedContainerColor = Color.Transparent,
                checkedContentColor = MaterialTheme.colorScheme.primary,
            ),
        ) {
            Icon(
                imageVector = AutoMotionIcon,
                contentDescription = stringResource(Res.string.automix),
                modifier = Modifier.size(24.dp),
            )
        }
    }
}
