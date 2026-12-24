package example.nucleus.ui.components.player

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.unit.dp
import example.nucleus.generated.resources.Res
import example.nucleus.generated.resources.now_playing_video_fullscreen
import example.nucleus.ui.components.common.PButtonIcon
import example.nucleus.ui.components.glass.LocalContentHaze
import org.jetbrains.compose.resources.stringResource

/** Fullscreen is the only top action, and only for video songs. */
@Composable
internal fun NowPlayingTopActions(
    onOpenVideoFullscreen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    PButtonIcon(
        hazeState = LocalContentHaze.current,
        onClick = onOpenVideoFullscreen,
        modifier = modifier.size(40.dp).pointerHoverIcon(PointerIcon.Hand),
    ) {
        Icon(
            Icons.Rounded.Fullscreen,
            contentDescription = stringResource(Res.string.now_playing_video_fullscreen),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
