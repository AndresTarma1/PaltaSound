package example.nucleus.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import example.nucleus.generated.resources.Res
import example.nucleus.generated.resources.item_album
import example.nucleus.generated.resources.item_artist
import example.nucleus.generated.resources.item_episode
import example.nucleus.generated.resources.item_playlist
import example.nucleus.generated.resources.item_podcast
import example.nucleus.generated.resources.item_song
import example.nucleus.innertube.models.AlbumItem
import example.nucleus.innertube.models.ArtistItem
import example.nucleus.innertube.models.EpisodeItem
import example.nucleus.innertube.models.PlaylistItem
import example.nucleus.innertube.models.PodcastItem
import example.nucleus.innertube.models.SongItem
import example.nucleus.innertube.models.YTItem
import example.nucleus.ui.components.images.PlaceholderType
import example.nucleus.ui.helpers.CollectionKind
import example.nucleus.ui.helpers.RegisterCollectionPreview
import example.nucleus.ui.helpers.albumCoverElement
import example.nucleus.ui.helpers.playlistCoverElement
import example.nucleus.ui.utils.circleAwareShape
import org.jetbrains.compose.resources.stringResource

/**
 * Mapeo único de presentación para [YTItem] en cards, filas y diálogos.
 *
 * Antes cada grid/fila/diálogo repetía su propio `when (item)` para subtítulo,
 * placeholder, forma y cover compartida, y las copias ya divergían entre sí.
 * Cualquier cambio visual de un tipo de item se hace aquí y llega a todos.
 */

@Composable
internal fun YTItem.mediaSubtitle(): String = when (this) {
    is AlbumItem -> artists?.firstOrNull()?.name ?: year?.toString() ?: stringResource(Res.string.item_album)
    is ArtistItem -> stringResource(Res.string.item_artist)
    is PlaylistItem -> author?.name ?: songCountText ?: stringResource(Res.string.item_playlist)
    is SongItem -> artists.firstOrNull()?.name ?: stringResource(Res.string.item_song)
    is PodcastItem -> author?.name ?: episodeCountText ?: stringResource(Res.string.item_podcast)
    is EpisodeItem -> podcast?.name ?: author?.name ?: stringResource(Res.string.item_episode)
}

/** Subtítulo con prefijo de tipo para filas de lista (ej. "Lista • Autor"). */
@Composable
internal fun YTItem.mediaListSubtitle(): String = when (this) {
    is SongItem -> {
        val artists = artists.joinToString { it.name }
        val album = album?.name?.let { " • $it" } ?: ""
        "$artists$album"
    }

    is AlbumItem -> {
        val artists = artists?.joinToString { it.name } ?: stringResource(Res.string.item_album)
        "${stringResource(Res.string.item_album)} • $artists"
    }

    is ArtistItem -> stringResource(Res.string.item_artist)

    is PlaylistItem -> {
        val author = author?.name?.let { " • $it" } ?: ""
        "${stringResource(Res.string.item_playlist)}$author"
    }

    is PodcastItem -> {
        val author = author?.name?.let { " • $it" } ?: ""
        val count = episodeCountText?.let { " • $it" } ?: ""
        "${stringResource(Res.string.item_podcast)}$author$count"
    }

    is EpisodeItem -> {
        val podcast = podcast?.name ?: author?.name ?: ""
        val date = publishDateText?.let { " • $it" } ?: ""
        "${stringResource(Res.string.item_episode)} • $podcast$date"
    }
}

internal fun YTItem.mediaPlaceholderType(): PlaceholderType = when (this) {
    is AlbumItem -> PlaceholderType.ALBUM
    is ArtistItem -> PlaceholderType.ARTIST
    is PlaylistItem -> PlaceholderType.PLAYLIST
    is PodcastItem -> PlaceholderType.PLAYLIST
    is SongItem -> PlaceholderType.SONG
    is EpisodeItem -> PlaceholderType.SONG
}

@Composable
internal fun YTItem.mediaShape(): Shape = mediaPlaceholderShape(mediaPlaceholderType())

/** Forma canónica de cover de un item (círculo para artistas, media para el resto). */
@Composable
internal fun mediaPlaceholderShape(placeholderType: PlaceholderType): Shape =
    if (placeholderType == PlaceholderType.ARTIST) circleAwareShape() else MaterialTheme.shapes.medium

/** Comparte la cover del card con la transición de colección cuando aplica. */
@Composable
internal fun YTItem.coverSharedModifier(): Modifier = when (this) {
    is PlaylistItem -> Modifier.playlistCoverElement(id)
    is AlbumItem -> Modifier.albumCoverElement(browseId)
    else -> Modifier
}

/** Registra la preview de cover para transiciones compartidas de albumes/playlists. */
@Composable
internal fun RegisterYTItemCollectionPreview(item: YTItem) {
    when (item) {
        is PlaylistItem -> RegisterCollectionPreview(
            kind = CollectionKind.PLAYLIST,
            id = item.id,
            title = item.title,
            thumbnail = item.thumbnail,
            authorName = item.author?.name,
        )

        is AlbumItem -> RegisterCollectionPreview(
            kind = CollectionKind.ALBUM,
            id = item.browseId,
            title = item.title,
            thumbnail = item.thumbnail,
            authorName = item.artists?.firstOrNull()?.name,
        )

        else -> Unit
    }
}
