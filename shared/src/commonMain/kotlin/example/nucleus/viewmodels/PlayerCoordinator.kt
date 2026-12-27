package example.nucleus.viewmodels

import example.nucleus.viewmodels.queues.YouTubePlaylistQueue
import example.nucleus.innertube.models.SongItem
import example.nucleus.innertube.models.WatchEndpoint

interface PlayerCoordinator {
    fun playFromEndpoint(endpoint: WatchEndpoint, shuffle: Boolean, fallback: () -> Unit)
    fun playAlbum(songs: List<SongItem>, startIndex: Int, browseId: String, title: String, shuffle: Boolean = false)
    fun playAlbumWithSuggestions(songs: List<SongItem>, browseId: String, playlistId: String?, title: String, shuffle: Boolean = false)
    fun playPlaylist(songs: List<SongItem>, startIndex: Int, playlistId: String, title: String)
    fun playPlaylistWithQueue(queue: YouTubePlaylistQueue, shuffle: Boolean)
    fun downloadSongs(songs: List<SongItem>)
}
