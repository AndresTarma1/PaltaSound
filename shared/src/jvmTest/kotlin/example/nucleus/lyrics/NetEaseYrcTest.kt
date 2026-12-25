package example.nucleus.lyrics

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class NetEaseYrcTest {
    @Test
    fun yrcBecomesEnrichedLrcWithWordTimings() {
        val yrc = "{\"t\":0,\"c\":[{\"tx\":\"writer\"}]}\n" +
            "[27360,1290](27360,240,0)I've (27600,90,0)been (27690,360,0)tryna (28050,600,0)call\n"
        val lrc = assertNotNull(NetEase.parseYrc(yrc))
        val lines = SyncedLyrics.parse(lrc)
        assertEquals(1, lines.size)
        val line = lines.single()
        assertEquals("I've been tryna call", line.text)
        assertEquals(27_360L, line.timeMs)
        assertEquals(4, line.words.size)
        assertEquals(27_360L, line.words.first().startMs)
        assertEquals(28_650L, line.words.last().endMs)
        assertTrue(line.hasUsableWordTimings())
    }

    @Test
    fun yrcSkipsCreditLinesAndUnstampedParentheses() {
        val lrc = assertNotNull(
            NetEase.parseYrc(
                "{\"t\":0,\"c\":[{\"tx\":\"credit\"}]}\n" +
                    "[1000,2000](1000,900,0)Hello (world) (1900,800,0)again\n",
            ),
        )
        val parsed = SyncedLyrics.parse(lrc)
        val main = parsed.first { !it.isBackground }
        assertEquals("Hello again", main.text)
        assertTrue(parsed.any { it.isBackground && it.text == "world" })
    }
}
