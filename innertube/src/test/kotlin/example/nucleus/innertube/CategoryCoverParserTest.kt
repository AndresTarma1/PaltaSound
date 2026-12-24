package example.nucleus.innertube

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CategoryCoverParserTest {
    @Test
    fun `picks largest thumbnail from first carousel item`() {
        val json = """
            {"contents":[{"musicTwoRowItemRenderer":{"thumbnailRenderer":{"musicThumbnailRenderer":{
            "thumbnail":{"thumbnails":[
              {"url":"https://yt3.googleusercontent.com/abc=w226-h226","width":226,"height":226},
              {"url":"https://yt3.googleusercontent.com/abc=w544-h544","width":544,"height":544}
            ]}}}}}]}
        """.trimIndent()
        assertEquals(
            "https://yt3.googleusercontent.com/abc=w544-h544",
            extractFirstCategoryCoverUrl(json),
        )
    }

    @Test
    fun `returns null when there is no thumbnail renderer`() {
        assertNull(extractFirstCategoryCoverUrl("""{"header":{"musicHeaderRenderer":{}}}"""))
    }
}
