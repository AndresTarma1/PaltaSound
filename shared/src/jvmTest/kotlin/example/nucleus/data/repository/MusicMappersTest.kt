package example.nucleus.data.repository

import example.nucleus.db.SavedSong
import example.nucleus.db.Song
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MusicMappersTest {
    private fun song(isVideo: Long) = Song(
        id = "vid-1",
        title = "Song",
        duration = 180L,
        thumbnailUrl = "thumb",
        albumId = "album-1",
        albumName = "Album",
        explicit = 0L,
        year = null,
        date = null,
        dateModified = null,
        liked = 0L,
        likedDate = null,
        totalPlayTime = 0L,
        inLibrary = null,
        dateDownload = null,
        isLocal = 0L,
        libraryAddToken = null,
        libraryRemoveToken = null,
        lyricsOffset = 0L,
        romanizeLyrics = 1L,
        isAgeRestricted = 0L,
        isDownloaded = 0L,
        isUploaded = 0L,
        isVideo = isVideo,
    )

    private fun saved(isVideo: Long) = SavedSong(
        id = "vid-1",
        title = "Song",
        artists = "[]",
        albumName = "Album",
        albumId = "album-1",
        duration = 180L,
        thumbnail = "thumb",
        explicit = 0L,
        savedAt = 123L,
        isVideo = isVideo,
    )

    @Test
    fun dbSongToSongItemKeepsVideoFlag() {
        val video = dbSongToSongItem(song(1L))
        assertTrue(video.isVideoSong)
        assertEquals("MUSIC_VIDEO_TYPE_OMV", video.musicVideoType)

        val audio = dbSongToSongItem(song(0L))
        assertFalse(audio.isVideoSong)
        assertNull(audio.musicVideoType)
    }

    @Test
    fun savedSongToSongItemKeepsVideoFlag() {
        val video = savedSongToSongItem(saved(1L))
        assertTrue(video.isVideoSong)
        assertEquals("MUSIC_VIDEO_TYPE_OMV", video.musicVideoType)

        val audio = savedSongToSongItem(saved(0L))
        assertFalse(audio.isVideoSong)
        assertNull(audio.musicVideoType)
    }
}
