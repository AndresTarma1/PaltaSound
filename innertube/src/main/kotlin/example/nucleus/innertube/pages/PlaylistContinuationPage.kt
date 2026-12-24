package example.nucleus.innertube.pages

import example.nucleus.innertube.models.SongItem

data class PlaylistContinuationPage(
    val songs: List<SongItem>,
    val continuation: String?,
)
