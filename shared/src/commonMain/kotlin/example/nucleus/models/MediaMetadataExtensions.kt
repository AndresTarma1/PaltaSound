package example.nucleus.models

import example.nucleus.utils.upscaleThumbnailUrl
import example.nucleus.innertube.models.SongItem

fun SongItem.toMediaMetadata(): MediaMetadata = MediaMetadata(
    id = id,
    title = title,
    artists = artists.map {
        MediaMetadata.Artist(
            id = it.id,
            name = it.name,
        )
    },
    duration = duration ?: -1,
    thumbnailUrl = upscaleThumbnailUrl(thumbnail, 544),
    album = album?.let {
        MediaMetadata.Album(
            id = it.id,
            title = it.name,
        )
    },
    explicit = explicit,
    setVideoId = setVideoId,
    musicVideoType = musicVideoType,
    isLive = isLive || musicVideoType?.contains("LIVE", ignoreCase = true) == true,
    libraryAddToken = libraryAddToken,
    libraryRemoveToken = libraryRemoveToken,
)

/** Solo canciones global (estilo Metrolist): oculta las video-songs de cualquier lista. */
fun List<MediaMetadata>.filterSongsOnly(enabled: Boolean): List<MediaMetadata> =
    if (enabled) filterNot(MediaMetadata::isVideoSong) else this