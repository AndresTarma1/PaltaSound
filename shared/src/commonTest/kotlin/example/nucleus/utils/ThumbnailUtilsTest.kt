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
}
