@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package example.nucleus.ui.components.player

import example.nucleus.ui.components.common.PButtonText
import example.nucleus.ui.components.common.PButtonIcon

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.unit.dp
import example.nucleus.ui.components.glass.GlassDropdownMenu
import example.nucleus.ui.components.menu.AppMenu
import example.nucleus.ui.components.glass.LocalContentHaze
import example.nucleus.ui.components.glass.LocalLiquidGlass
import example.nucleus.ui.themes.AppShapes
import example.nucleus.utils.LocalPlayerViewModel
import example.nucleus.generated.resources.Res
import example.nucleus.generated.resources.*
import org.jetbrains.compose.resources.stringResource
import java.util.Locale
import kotlin.math.abs

internal fun formatSpeed(speed: Float): String = String.format(Locale.US, "%.1fx", speed)

/**
 * Acciones superiores estilo Apple Music / media player: iconos fantasma sin chip opaco.
 * El menú ⋮ contiene el acceso al equalizer.
 */
@Composable
fun NowPlayingTopActions(
    showMenu: Boolean,
    onMenuToggle: (Boolean) -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenVideoFullscreen: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val playerViewModel = LocalPlayerViewModel.current
    val speed by playerViewModel.playbackSpeed.collectAsState(1f)
    var showSpeedMenu by remember { mutableStateOf(false) }
    val speeds = listOf(0.5f, 1.0f, 1.5f, 2.0f)
    val isDefaultSpeed = abs(speed - 1f) < 0.01f

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        if (onOpenVideoFullscreen != null) {
            PButtonIcon(
                hazeState = LocalContentHaze.current,
                onClick = onOpenVideoFullscreen,
                modifier = Modifier
                    .size(40.dp)
                    .pointerHoverIcon(PointerIcon.Hand),
            ) {
                Icon(
                    Icons.Rounded.Fullscreen,
                    contentDescription = stringResource(Res.string.now_playing_video_fullscreen),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Box {
            PButtonText(
                onClick = { showSpeedMenu = true },
                modifier = Modifier
                    .height(40.dp)
                    .pointerHoverIcon(PointerIcon.Hand),
                colors = ButtonDefaults.textButtonColors(
                    contentColor = if (isDefaultSpeed) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                ),
                contentPadding = PaddingValues(horizontal = 10.dp),
            ) {
                Icon(
                    Icons.Rounded.Speed,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    formatSpeed(speed),
                    style = MaterialTheme.typography.labelLargeEmphasized,
                )
            }
            AppMenu(
                expanded = showSpeedMenu,
                onDismissRequest = { showSpeedMenu = false },
                grouped = false,
            ) {
                speeds.forEach { s ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                formatSpeed(s),
                                style = MaterialTheme.typography.labelLargeEmphasized,
                            )
                        },
                        onClick = {
                            playerViewModel.setPlaybackSpeed(s)
                            showSpeedMenu = false
                        },
                        trailingIcon = {
                            if (abs(s - speed) < 0.01f) {
                                Icon(
                                    Icons.Rounded.Check,
                                    null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        },
                    )
                }
            }
        }

        Box {
            val moreGlass = LocalLiquidGlass.current
            val moreHaze = LocalContentHaze.current
            PButtonIcon(
                hazeState = moreHaze,
                onClick = { onMenuToggle(true) },
                modifier = Modifier
                    .size(40.dp)
                    .pointerHoverIcon(PointerIcon.Hand),
            ) {
                Icon(
                    Icons.Filled.MoreVert,
                    contentDescription = stringResource(Res.string.more_options),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            AppMenu(
                expanded = showMenu,
                onDismissRequest = { onMenuToggle(false) },
                grouped = false,
            ) {
                DropdownMenuItem(
                    text = {
                        Text(
                            stringResource(Res.string.equalizer_menu),
                            style = MaterialTheme.typography.labelLargeEmphasized,
                        )
                    },
                    onClick = {
                        onMenuToggle(false)
                        onOpenEqualizer()
                    },
                    leadingIcon = { Icon(Icons.Rounded.GraphicEq, null) },
                )
            }
        }
    }
}
