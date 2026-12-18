package example.nucleus.player

import example.youtube.model.YouTubeDashStream
import example.youtube.model.YouTubeVideo
import example.youtube.model.YouTubeVideoDetails
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class YouTubeVideoSourceResolverTest {
    private fun video(durationSeconds: Long = 210L) = YouTubeVideo(
        id = "dQw4w9WgXcQ",
        title = "Test video",
        url = "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
        channelName = "Channel",
        channelUrl = null,
        durationSeconds = durationSeconds,
        thumbnailUrl = null,
        viewCount = null,
        uploadedText = null,
    )

    private fun stream(
        url: String,
        mimeType: String,
        codecs: String? = null,
        bandwidth: Int = 1_000_000,
        height: Int? = null,
        isOriginalAudio: Boolean = true,
    ) = YouTubeDashStream(
        url = url,
        mimeType = mimeType,
        codecs = codecs,
        bandwidth = bandwidth,
        width = height?.let { it * 16 / 9 },
        height = height,
        initStart = 0L,
        initEnd = 999L,
        indexStart = 1000L,
        indexEnd = 1999L,
        isOriginalAudio = isOriginalAudio,
    )

    @Test
    fun selectsBestAvcMp4UpTo1080p() {
        val details = YouTubeVideoDetails(
            video = video(),
            videoStreams = listOf(
                stream("1080avc", "video/mp4", "avc1.640028", height = 1080, bandwidth = 4_000_000),
                stream("720avc", "video/mp4", "avc1.4d401f", height = 720, bandwidth = 2_000_000),
                stream("1440avc", "video/mp4", "avc1.640032", height = 1440, bandwidth = 8_000_000),
                stream("1080vp9", "video/mp4", "vp09.00.40.08", height = 1080, bandwidth = 5_000_000),
                stream("1080webm", "video/webm", "vp9", height = 1080, bandwidth = 3_000_000),
            ),
        )
        assertEquals("1080avc", YouTubeVideoSourceResolver.selectVideoStream(details)?.url)
    }

    @Test
    fun respectsRequestedMaxHeight() {
        val details = YouTubeVideoDetails(
            video = video(),
            videoStreams = listOf(
                stream("1080avc", "video/mp4", "avc1.640028", height = 1080, bandwidth = 4_000_000),
                stream("720avc", "video/mp4", "avc1.4d401f", height = 720, bandwidth = 2_000_000),
                stream("480avc", "video/mp4", "avc1.4d401e", height = 480, bandwidth = 1_000_000),
            ),
        )
        assertEquals("1080avc", YouTubeVideoSourceResolver.selectVideoStream(details)?.url)
        assertEquals("720avc", YouTubeVideoSourceResolver.selectVideoStream(details, 720)?.url)
        assertEquals("480avc", YouTubeVideoSourceResolver.selectVideoStream(details, 480)?.url)
    }

    @Test
    fun fallsBackToBestMp4WhenNoAvcExists() {
        val details = YouTubeVideoDetails(
            video = video(),
            videoStreams = listOf(
                stream("480vp9", "video/mp4", "vp09", height = 480, bandwidth = 500_000),
                stream("1080vp9", "video/mp4", "vp09", height = 1080, bandwidth = 1_500_000),
                stream("2160av1webm", "video/webm", "av01", height = 2160, bandwidth = 9_000_000),
            ),
        )
        assertEquals("1080vp9", YouTubeVideoSourceResolver.selectVideoStream(details)?.url)
    }

    @Test
    fun selectsHighestBandwidthOriginalMp4Audio() {
        val details = YouTubeVideoDetails(
            video = video(),
            audioStreams = listOf(
                stream("opus", "audio/webm", "opus", bandwidth = 160_000),
                stream("aac-orig-low", "audio/mp4", "mp4a.40.2", bandwidth = 64_000, isOriginalAudio = true),
                stream("aac-orig-high", "audio/mp4", "mp4a.40.2", bandwidth = 128_000, isOriginalAudio = true),
                stream("aac-dub", "audio/mp4", "mp4a.40.2", bandwidth = 256_000, isOriginalAudio = false),
            ),
        )
        assertEquals("aac-orig-high", YouTubeVideoSourceResolver.selectAudioStream(details)?.url)
    }

    @Test
    fun returnsNullWhenNoCompatibleStreamsExist() {
        val empty = YouTubeVideoDetails(video = video())
        assertNull(YouTubeVideoSourceResolver.selectVideoStream(empty))
        assertNull(YouTubeVideoSourceResolver.selectAudioStream(empty))
        assertNull(YouTubeVideoSourceResolver.buildDashPlayback(empty))
    }
}
