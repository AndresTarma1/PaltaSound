@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package example.nucleus.ui.components.player

import example.nucleus.ui.components.common.PButtonGlass
import example.nucleus.ui.components.common.PButtonToggle

import dev.chrisbanes.haze.hazeSource
import example.nucleus.ui.components.glass.LocalContentHaze
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import example.nucleus.generated.resources.Res
import example.nucleus.generated.resources.*
import example.nucleus.player.PlaybackState
import example.nucleus.ui.themes.LocalIsSolidBackground
import example.nucleus.utils.*
import example.nucleus.viewmodels.PlayerUiState
import org.jetbrains.compose.resources.stringResource

@Composable
fun PlaybackQueuePanel(
    state: PlayerUiState,
    modifier: Modifier = Modifier,
    containerColor: Color = Color.Transparent,
) {
    val playerViewModel = LocalPlayerViewModel.current
    val preferencesRepo = LocalUserPreferences.current
    val autoplayEnabled by preferencesRepo.autoplayEnabled.collectAsState(initial = true)
    val isPlaying = state.playbackState == PlaybackState.PLAYING

    // Fondo propio del panel: el mismo de las pantallas (el token
    // background en solido; transparente para dejar ver la capa global
    // en degradado/blur, igual que el resto de pantallas).
    val panelColor = when {
        containerColor != Color.Transparent -> containerColor
        LocalIsSolidBackground.current -> MaterialTheme.colorScheme.background
        else -> Color.Transparent
    }
    Surface(
        modifier = modifier.then(
            // Fuente para los menús flotantes (p. ej. el dropdown del title
            // bar cuando la cola está abierta): los popups no tienen ancestro
            // con este estado y seleccionan todas las fuentes, incluida esta.
            LocalContentHaze.current?.let { Modifier.hazeSource(it) } ?: Modifier,
        ),
        color = panelColor,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 0.dp,
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize()) {
                QueueHeader(
                    autoplayEnabled = autoplayEnabled,
                    onToggleAutoplay = playerViewModel::setAutoplayEnabled,
                )

                QueueList(
                    state = state,
                    isPlaying = isPlaying,
                    onReorder = { orderedKeys -> playerViewModel.reorderQueueByKeys(orderedKeys) },
                    onPlayAt = { index -> playerViewModel.playAtIndex(index) },
                    onRemoveAt = { index -> playerViewModel.removeFromQueue(index) },
                    modifier = Modifier.weight(1f),
                    listStartPadding = 12.dp,
                )
            }
        }
    }
}

@Composable
private fun QueueHeader(
    autoplayEnabled: Boolean,
    onToggleAutoplay: (Boolean) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 12.dp, top = 16.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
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
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        Text(
            text = stringResource(Res.string.queue_up_next),
            style = MaterialTheme.typography.titleSmallEmphasized.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
