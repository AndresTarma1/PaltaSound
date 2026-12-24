package example.nucleus.utils

import kotlin.test.Test
import kotlin.test.assertEquals

class ThumbnailUtilsTest {
    @Test
    fun ytImgVideoThumbnailsAreNotResizedWithUnsupportedSuffix() {
        val url = "https://i.ytimg.com/vi/xp6706wVdCI/hqdefault.jpg"
        assertEquals(url, upscaleThumbnailUrl(url, 64))
        assertEquals(url, url.resize(128, 128))
    }

    @Test
    fun googleusercontentSizesAreStillReplaced() {
        assertEquals(
            "https://lh3.googleusercontent.com/abc=s64",
            upscaleThumbnailUrl("https://lh3.googleusercontent.com/abc=s800", 64),
        )
        assertEquals(
            "https://lh3.googleusercontent.com/abc=w64-h64",
            upscaleThumbnailUrl("https://lh3.googleusercontent.com/abc=w120-h120", 64),
        )
    }

    @Test
    fun resizeReplacesExistingSuffix() {
        assertEquals(
            "https://lh3.googleusercontent.com/abc=s544",
            "https://lh3.googleusercontent.com/abc=s800".resize(544, 544),
        )
    }

    @Test
    fun largeYoutubeCoversPreferMaxResolutionWithFallbacks() {
        val signed = "https://i.ytimg.com/vi/0VR3dfZf9Yg/hqdefault.jpg?sqp=abc&rs=def=w544-h544"
        assertEquals(
            "https://i.ytimg.com/vi/0VR3dfZf9Yg/maxresdefault.jpg",
            upscaleThumbnailUrl(signed, 640),
        )
        assertEquals(
            "https://i.ytimg.com/vi/0VR3dfZf9Yg/hqdefault.jpg",
            upscaleThumbnailUrl(signed, 128),
        )
        assertEquals(
            listOf(
                "https://i.ytimg.com/vi/0VR3dfZf9Yg/maxresdefault.jpg",
                "https://i.ytimg.com/vi/0VR3dfZf9Yg/hq720.jpg",
                "https://i.ytimg.com/vi/0VR3dfZf9Yg/sddefault.jpg",
                "https://i.ytimg.com/vi/0VR3dfZf9Yg/hqdefault.jpg",
            ),
            thumbnailUrlCandidates(signed, 640),
        )
        assertEquals(
            listOf("https://i.ytimg.com/vi/0VR3dfZf9Yg/hqdefault.jpg"),
            thumbnailUrlCandidates(signed, 128),
        )
    }

    @Test
    fun googleusercontentCandidatesKeepOriginalAsFallback() {
        val url = "https://yt3.googleusercontent.com/abc=w120-h120-l90-rj"
        assertEquals(
            listOf("https://yt3.googleusercontent.com/abc=w640-h640-l90-rj", url),
            thumbnailUrlCandidates(url, 640),
        )
    }
}
