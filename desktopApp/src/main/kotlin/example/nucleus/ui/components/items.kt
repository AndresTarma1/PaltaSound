package example.nucleus.ui.components

import example.nucleus.ui.components.common.PButtonIcon
import example.nucleus.ui.components.common.PButtonItemAction

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Alignment.Horizontal
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import example.nucleus.ui.components.layout.HorizontalScrollableRow
import example.nucleus.navigation.ScreenConfig
import example.nucleus.ui.components.context.SongContextMenuPopup
import example.nucleus.ui.components.context.ArtistContextMenuPopup
import example.nucleus.ui.components.context.CollectionContextMenuPopup
import example.nucleus.ui.components.context.isBrowsableArtistId
import example.nucleus.ui.components.glass.LocalContentHaze
import example.nucleus.ui.components.glass.LocalLiquidGlass
import example.nucleus.ui.components.glass.LocalRailHaze
import example.nucleus.ui.components.images.MusicPlayerImage
import example.nucleus.ui.components.images.PlaceholderType
import example.nucleus.ui.helpers.animateDesktopPressScale
import example.nucleus.ui.helpers.contextMenuArea
import example.nucleus.ui.helpers.desktopInteractiveSurface
import example.nucleus.ui.themes.AppShapes
import example.nucleus.ui.themes.LocalDimens
import example.nucleus.ui.themes.expressiveFadeTween
import example.nucleus.ui.themes.mediaItemTitle
import example.nucleus.ui.utils.circleAwareShape
import example.nucleus.ui.utils.isCircleLikeShape
import example.nucleus.utils.thumbnailAspectRatio
import example.nucleus.utils.LocalDownloadViewModel
import example.nucleus.utils.LocalPlaylistsViewModel
import example.nucleus.utils.LocalSnackbarHostState
import example.nucleus.utils.LocalSnackbarScope
import kotlinx.coroutines.launch
import example.nucleus.innertube.models.AlbumItem
import example.nucleus.innertube.models.ArtistItem
import example.nucleus.innertube.models.EpisodeItem
import example.nucleus.innertube.models.PlaylistItem
import example.nucleus.innertube.models.PodcastItem
import example.nucleus.innertube.models.SongItem
import example.nucleus.innertube.models.YTItem
import example.nucleus.generated.resources.Res
import example.nucleus.generated.resources.*
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.jewel.foundation.modifier.onHover

enum class ItemContentSource {
    LOCAL,
    YOUTUBE,
}

data class CornerQuickPlayConfig(
    val size: Dp,
    val iconSize: Dp,
    val onClick: () -> Unit,
)

internal fun String?.resizeThumbnailUrl(size: Int): String? {
    if (this.isNullOrEmpty()) return this
    val whReplaced = Regex("w\\d+-h\\d+").replace(this, "w$size-h$size")
    if (whReplaced != this) return whReplaced
    // Formato =s1200 (típico en portadas de playlist del usuario): hay que SUSTITUIR el
    // sufijo, no añadir otro encima (=s1200=w160... devuelve 400 y la imagen no carga).
    val sReplaced = Regex("=s\\d+").replace(this, "=s$size")
    if (sReplaced != this) return sReplaced
    return if (startsWith("https://lh3.googleusercontent.com") ||
        startsWith("https://yt3.ggpht.com") ||
        startsWith("https://yt3.googleusercontent.com")
    ) "$this=w$size-h$size-l90-rj" else this
}


@Composable
fun <T> HorizontalGridLikeRow(
    items: List<T>,
    rows: Int,
    modifier: Modifier = Modifier,
    state: LazyListState = rememberLazyListState(),
    contentPadding: PaddingValues = PaddingValues(0.dp),
    columnWidth: Dp,
    rowSpacing: Dp = 8.dp,
    columnSpacing: Dp = 12.dp,
    itemKey: ((T) -> Any)? = null,
    leftFadeBehindRail: Boolean = false,
    itemContent: @Composable (T) -> Unit,
) {
    val safeRows = rows.coerceAtLeast(1)
    val columns = remember(items, safeRows) { items.chunked(safeRows) }

    HorizontalScrollableRow(
        state = state,
        modifier = modifier,
        contentPadding = contentPadding,
        horizontalArrangement = Arrangement.spacedBy(columnSpacing),
        leftFadeBehindRail = leftFadeBehindRail,
    ) {
        items(
            count = columns.size,
            key = { index ->
                val firstItem = columns[index].firstOrNull()
                if (firstItem != null && itemKey != null) itemKey(firstItem) else "col_$index"
            }
        ) { colIndex ->
            val columnItems = columns[colIndex]
            Column(modifier = Modifier.width(columnWidth)) {
                columnItems.forEachIndexed { rowIndex, item ->
                    itemContent(item)
                    if (rowIndex != columnItems.lastIndex) {
                        Spacer(modifier = Modifier.height(rowSpacing))
                    }
                }
            }
        }
    }
}
