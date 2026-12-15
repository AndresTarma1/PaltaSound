package example.nucleus.ui.screens.playlist

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.metrolist.innertube.models.PlaylistItem
import com.metrolist.innertube.models.SongItem
import example.nucleus.generated.resources.Res
import example.nucleus.generated.resources.playlist_add_suggestion
import example.nucleus.generated.resources.playlist_related_title
import example.nucleus.generated.resources.playlist_suggestions_title
import example.nucleus.ui.components.images.MusicPlayerImage
import example.nucleus.ui.components.images.PlaceholderType
import example.nucleus.ui.components.layout.HorizontalScrollableRow
import example.nucleus.ui.screens.PlaylistActions
import example.nucleus.ui.screens.PlaylistScreenState
import example.nucleus.ui.themes.AppShapes
import org.jetbrains.compose.resources.stringResource

/**
 * Secciones que YouTube muestra al final de una playlist propia:
 * canciones sugeridas con botón para añadirlas y playlists relacionadas.
 */
@Composable
internal fun PlaylistExtrasSection(
    state: PlaylistScreenState,
    actions: PlaylistActions,
    modifier: Modifier = Modifier,
) {
    if (state.suggestions.isEmpty() && state.relatedPlaylists.isEmpty()) return

    Column(
        modifier = modifier.fillMaxWidth().padding(top = 18.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(28.dp),
    ) {
        if (state.suggestions.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ExtrasHeader(
                    title = state.suggestionsTitle?.takeIf { it.isNotBlank() }
                        ?: stringResource(Res.string.playlist_suggestions_title),
                    icon = Icons.Default.MusicNote,
                )
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    state.suggestions.forEach { song ->
                        SuggestedSongRow(
                            song = song,
                            adding = song.id in state.addingSuggestionIds,
                            onAdd = { actions.onAddSuggestion(song) },
                        )
                    }
                }
            }
        }

        if (state.relatedPlaylists.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ExtrasHeader(
                    title = state.relatedTitle?.takeIf { it.isNotBlank() }
                        ?: stringResource(Res.string.playlist_related_title),
                    icon = Icons.Default.LibraryMusic,
                )
                HorizontalScrollableRow(
                    state = rememberLazyListState(),
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    items(items = state.relatedPlaylists, key = { it.id }) { playlist ->
                        RelatedPlaylistCard(
                            item = playlist,
                            onClick = {
                                actions.onNavigate(example.nucleus.navigation.ScreenConfig.Playlist(playlist.id))
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ExtrasHeader(title: String, icon: ImageVector) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleLargeEmphasized,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SuggestedSongRow(
    song: SongItem,
    adding: Boolean,
    onAdd: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(AppShapes.large)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MusicPlayerImage(
            url = song.thumbnail,
            contentDescription = song.title,
            modifier = Modifier.size(48.dp),
            shape = AppShapes.medium,
            placeholderType = PlaceholderType.SONG,
            contentScale = ContentScale.Crop,
            iconSize = 20.dp,
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = song.title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val artists = song.artists.joinToString(", ") { it.name }
            if (artists.isNotBlank()) {
                Spacer(Modifier.size(2.dp))
                Text(
                    text = artists,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        FilledTonalIconButton(
            onClick = onAdd,
            enabled = !adding,
            modifier = Modifier.size(40.dp),
        ) {
            if (adding) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            } else {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = stringResource(Res.string.playlist_add_suggestion),
                )
            }
        }
    }
}

@Composable
private fun RelatedPlaylistCard(
    item: PlaylistItem,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .width(176.dp)
            .clip(AppShapes.large)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(onClick = onClick),
    ) {
        MusicPlayerImage(
            url = item.thumbnail,
            contentDescription = item.title,
            modifier = Modifier.fillMaxWidth().aspectRatio(1f),
            shape = AppShapes.large,
            placeholderType = PlaceholderType.PLAYLIST,
            contentScale = ContentScale.Crop,
            iconSize = 36.dp,
        )
        Spacer(Modifier.size(8.dp))
        Text(
            text = item.title,
            style = MaterialTheme.typography.titleSmallEmphasized,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        item.author?.name?.takeIf { it.isNotBlank() }?.let { author ->
            Spacer(Modifier.size(2.dp))
            Text(
                text = author,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}