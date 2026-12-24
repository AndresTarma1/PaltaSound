package example.nucleus.viewmodels

import example.nucleus.innertube.models.WatchEndpoint
import example.nucleus.models.MediaMetadata
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame

class PlayerAutoplayQueueTest {
    private fun song(id: String) = MediaMetadata(id, id, emptyList(), 180)

    @Test
    fun disablingAutoplayRemovesOnlySuggestions() {
        val items = listOf(song("base-a"), song("base-b"), song("suggested"))
        val session = QueueSession(
            source = QueueSource.Custom,
            items = items,
            order = listOf(1, 0, 2),
            currentIndex = 0,
            suggestionStart = 2,
            endpoint = WatchEndpoint(videoId = "base-b"),
            continuation = "next-page",
        )
        val state = PlayerUiState(
            currentSong = items[1],
            queue = session.queueItems(),
            currentIndex = 0,
            queueSession = session,
        )

        val result = PlayerAutoplayQueue.withoutSuggestions(state)

        assertEquals(listOf("base-b", "base-a"), result.queue.map { it.id })
        assertEquals(listOf("base-a", "base-b"), result.queueSession.items.map { it.id })
        assertEquals(0, result.currentIndex)
        assertEquals("base-b", result.currentSong?.id)
        assertNull(result.queueSession.suggestionStart)
        assertEquals(session.endpoint, result.queueSession.endpoint)
        assertEquals("next-page", result.queueSession.continuation)
    }

    @Test
    fun playingSuggestionIsPromotedInsteadOfStoppingPlayback() {
        val items = listOf(song("base"), song("suggested-a"), song("suggested-b"))
        val session = QueueSession(
            source = QueueSource.Single("base"),
            items = items,
            order = listOf(0, 1, 2),
            currentIndex = 2,
            suggestionStart = 1,
        )
        val state = PlayerUiState(
            currentSong = items[2],
            queue = session.queueItems(),
            currentIndex = 2,
            queueSession = session,
        )

        val result = PlayerAutoplayQueue.withoutSuggestions(state)

        assertEquals(listOf("base", "suggested-b"), result.queue.map { it.id })
        assertEquals(1, result.currentIndex)
        assertEquals("suggested-b", result.currentSong?.id)
        assertNull(result.queueSession.suggestionStart)
    }

    @Test
    fun queueWithoutSuggestionsIsUntouched() {
        val state = PlayerUiState(queueSession = QueueSession())
        assertSame(state, PlayerAutoplayQueue.withoutSuggestions(state))
    }
}
