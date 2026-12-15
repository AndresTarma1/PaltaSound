package example.nucleus.ui.screens.playlist

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import example.nucleus.generated.resources.Res
import example.nucleus.generated.resources.playlist_related_title
import example.nucleus.generated.resources.playlist_suggestions_title
import example.nucleus.navigation.ScreenConfig
import example.nucleus.ui.components.SectionHeaderRow
import example.nucleus.ui.components.layout.AppScreenContentHorizontal
import example.nucleus.ui.components.layout.HorizontalScrollableRow
import example.nucleus.ui.screens.PlaylistActions
import example.nucleus.ui.screens.PlaylistScreenState
import example.nucleus.ui.screens.shared.SectionGridItem
import example.nucleus.utils.LocalPlayerViewModel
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

    val playerViewModel = LocalPlayerViewModel.current

    Column(
        modifier = modifier.fillMaxWidth().padding(top = 18.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(28.dp),
    ) {
        if (state.suggestions.isNotEmpty()) {
            Column {
                SectionHeaderRow(
                    title = state.suggestionsTitle?.takeIf { it.isNotBlank() }
                        ?: stringResource(Res.string.playlist_suggestions_title),
                    modifier = Modifier.padding(bottom = 4.dp),
                )
                state.suggestions.forEach { song ->
                    key(song.id) {
                        SongListItem(
                            song = song,
                            onPlay = { playerViewModel.playSingle(song) },
                            onGoToArtist = { artistId -> actions.onNavigate(ScreenConfig.Artist(artistId)) },
                            onGoToAlbum = { browseId -> actions.onNavigate(ScreenConfig.collection(browseId)) },
                            onAddToPlaylist = { actions.onAddSuggestion(song) },
                            isAddingToPlaylist = song.id in state.addingSuggestionIds,
                        )
                    }
                }
            }
        }

        if (state.relatedPlaylists.isNotEmpty()) {
            Column {
                SectionHeaderRow(
                    title = state.relatedTitle?.takeIf { it.isNotBlank() }
                        ?: stringResource(Res.string.playlist_related_title),
                    modifier = Modifier.padding(bottom = 4.dp),
                )
                val scrollState = rememberLazyListState()
                HorizontalScrollableRow(
                    state = scrollState,
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(
                        start = AppScreenContentHorizontal,
                        end = AppScreenContentHorizontal,
                        top = 4.dp,
                        bottom = 4.dp,
                    ),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(
                        items = state.relatedPlaylists,
                        key = { playlist -> playlist.id },
                    ) { playlist ->
                        SectionGridItem(
                            item = playlist,
                            onNavigate = actions.onNavigate,
                            playerViewModel = playerViewModel,
                        )
                    }
                }
            }
        }
    }
}
