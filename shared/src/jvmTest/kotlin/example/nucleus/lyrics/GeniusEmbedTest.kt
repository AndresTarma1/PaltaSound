package example.nucleus.lyrics

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class GeniusEmbedTest {
    private val script = """if (document.getElementById('rg_embed_link_1063')) {
  document.write('<link rel="stylesheet" media="screen" href="https://assets.genius.com/embedded_song.css" />')
  document.write(JSON.parse('\"\\n  <div class=\\\"rg_embed music\\\" id=\\\"rg_embed_1063\\\">\\n    <div class=\\\"rg_embed_header\\\">\\n  <a class=\\\"rg_embed_logo\\\" href=\\\"https://genius.com/Queen-bohemian-rhapsody-lyrics\\\">Powered by Genius<\/a>\\n<\/div>\\n\\n    <div class=\\\"rg_embed_body\\\">\\n  <p><a href=\\\"https://genius.com/19351006/Queen-bohemian-rhapsody/Intro\\\" data-id=\\\"19351006\\\">[Intro]<\/a><br>\\nIs this the real life?<br>\\n<a href=\\\"https://genius.com/1/x\\\">Is this just fantasy?<br>\\nDon\'t stop me now &amp; I&#39;m having   a <i>good<\/i> time<\/a><br>\\n<br>\\n[Outro]<br>\\nAny way the wind blows<\/p>\\n\\n\\n<\/div>\\n\\n    <div class=\\\"rg_embed_footer\\\">\\n  <a href=\\\"https://genius.com/Queen-bohemian-rhapsody-lyrics\\\">\\n    <div class=\\\"song_title\\\">Bohemian Rhapsody<\/div>\\n    Queen\\n<\/a><\/div>\\n\\n  <\/div>\\n<iframe src=\\\"//genius.com/songs/1063/embed_analytics\\\"><\/iframe>\"'))
  document.write('<script src="https://assets.genius.com/embedded_song.js" async="async"></script>')
}
"""

    @Test
    fun readsTheSheetWithoutHeaderOrFooter() {
        val lyrics = assertNotNull(Genius.extractLyrics(script))
        assertEquals(
            "[Intro]\nIs this the real life?\nIs this just fantasy?\n" +
                "Don't stop me now & I'm having a good time\n\n[Outro]\nAny way the wind blows",
            lyrics,
        )
    }

    @Test
    fun scriptWithoutSheetHasNoLyrics() {
        assertNull(Genius.extractLyrics("document.write('<p>nothing</p>')"))
        assertNull(Genius.extractLyrics("document.write(JSON.parse('\\\"<div class=\\\\\\\"rg_embed_body\\\\\\\">Real"))
    }
}
