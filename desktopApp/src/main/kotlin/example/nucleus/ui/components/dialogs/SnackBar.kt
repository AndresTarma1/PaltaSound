package example.nucleus.ui.components.dialogs
import example.nucleus.ui.components.common.PButtonIcon
import org.jetbrains.compose.resources.stringResource
import example.nucleus.generated.resources.Res
import example.nucleus.generated.resources.close_label
import androidx.compose.material3.Snackbar
import androidx.compose.material.icons.filled.Close

import example.nucleus.ui.components.common.PButtonText

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import example.nucleus.models.MediaMetadata
import example.nucleus.ui.themes.AppShapes
import example.nucleus.ui.themes.LocalDimens

@Composable
fun BoxScope.SnackBar(
    currentSong: MediaMetadata?,
    snackbarHostState: androidx.compose.material3.SnackbarHostState,
    floatingMiniPlayer: Boolean = false,
){
    val dimens = LocalDimens.current
    val bottomPadding = when {
        currentSong == null -> 24.dp
        floatingMiniPlayer -> dimens.miniPlayerHeight + dimens.miniPlayerFloatingMargin * 2
        else -> 96.dp
    }
    SnackbarHost(
        hostState = snackbarHostState,
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .padding(bottom = bottomPadding)
            .padding(horizontal = 24.dp)
            .widthIn(max = 480.dp) // Evita que en pantallas gigantes se estire de lado a lado
    ) { snackbarData ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Filled.Info,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.inverseOnSurface,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Snackbar(
                snackbarData = snackbarData,
                modifier = Modifier.weight(1f),
                shape = AppShapes.xLarge,
            )
            PButtonIcon(
                onClick = { snackbarData.dismiss() },
                tooltip = stringResource(Res.string.close_label),
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = stringResource(Res.string.close_label),
                    tint = MaterialTheme.colorScheme.inverseOnSurface,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}
