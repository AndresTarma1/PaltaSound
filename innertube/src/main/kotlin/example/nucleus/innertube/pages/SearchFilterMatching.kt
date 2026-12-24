package example.nucleus.innertube.pages

import example.nucleus.innertube.YouTube
import example.nucleus.innertube.models.AlbumItem
import example.nucleus.innertube.models.ArtistItem
import example.nucleus.innertube.models.EpisodeItem
import example.nucleus.innertube.models.PlaylistItem
import example.nucleus.innertube.models.PodcastItem
import example.nucleus.innertube.models.SongItem
import example.nucleus.innertube.models.YTItem

/**
 * Comprueba que un resultado pertenece al tipo pedido en el filtro de busqueda.
 * YouTube puede devolver elementos de otro tipo (por ejemplo, un album o un
 * podcast al filtrar por playlists), asi que el cliente descarta lo que no encaja.
 */
fun YTItem.matchesSearchFilter(filter: YouTube.SearchFilter?): Boolean = when (filter) {
    null -> true
    YouTube.SearchFilter.FILTER_SONG,
    YouTube.SearchFilter.FILTER_VIDEO,
    -> this is SongItem && !isEpisode

    YouTube.SearchFilter.FILTER_ALBUM -> this is AlbumItem

    YouTube.SearchFilter.FILTER_ARTIST -> this is ArtistItem && !isProfile

    YouTube.SearchFilter.FILTER_FEATURED_PLAYLIST,
    YouTube.SearchFilter.FILTER_COMMUNITY_PLAYLIST,
    -> this is PlaylistItem && !isPodcast

    YouTube.SearchFilter.FILTER_PODCAST ->
        this is PodcastItem || (this is PlaylistItem && isPodcast)

    YouTube.SearchFilter.FILTER_EPISODE ->
        this is EpisodeItem || (this is SongItem && isEpisode)

    YouTube.SearchFilter.FILTER_PROFILE -> this is ArtistItem && isProfile

    else -> true
}
