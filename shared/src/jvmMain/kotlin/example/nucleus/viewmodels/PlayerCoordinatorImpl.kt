package example.nucleus.viewmodels

import example.nucleus.viewmodels.queues.YouTubePlaylistQueue
import example.nucleus.innertube.models.SongItem
import example.nucleus.innertube.models.WatchEndpoint

class PlayerCoordinatorImpl(
    private val playerViewModel: PlayerViewModel,
    private val downloadViewModel: DownloadViewModel,
) : PlayerCoordinator {

    override fun playFromEndpoint(endpoint: WatchEndpoint, shuffle: Boolean, fallback: () -> Unit) {
        playerViewModel.playEndpoint(endpoint, shuffle = shuffle)
    }

    override fun playAlbum(songs: List<SongItem>, startIndex: Int, browseId: String, title: String, shuffle: Boolean) {
        playerViewModel.playAlbum(songs, startIndex, browseId, title, shuffle)
    }

    override fun playAlbumWithSuggestions(songs: List<SongItem>, browseId: String, playlistId: String?, title: String, shuffle: Boolean) {
        playerViewModel.playAlbumWithSuggestions(songs, browseId, playlistId, title, shuffle)
    }

    override fun playPlaylist(songs: List<SongItem>, startIndex: Int, playlistId: String, title: String) {
        playerViewModel.playPlaylist(songs, startIndex, playlistId, title)
    }

    override fun playPlaylistWithQueue(queue: YouTubePlaylistQueue, shuffle: Boolean) {
        playerViewModel.playPlaylistWithQueue(queue, shuffle)
    }

    override fun downloadSongs(songs: List<SongItem>) {
        downloadViewModel.downloadAll(songs)
    }
}
