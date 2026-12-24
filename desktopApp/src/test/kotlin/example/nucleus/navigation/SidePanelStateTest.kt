package example.nucleus.navigation

import example.nucleus.data.repository.SidePanelKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SidePanelStateTest {
    @Test
    fun `right button reopens the last shown panel and persists it`() {
        val persisted = mutableListOf<Pair<SidePanelKind, Boolean>>()
        val state = SidePanelState(onPersist = { last, open -> persisted += last to open })

        state.toggleLast()
        assertEquals(SidePanelKind.QUEUE, state.current)
        assertTrue(state.isOpen)
        assertEquals(SidePanelKind.QUEUE to true, persisted.last())

        state.toggle(SidePanelKind.LYRICS)
        assertEquals(SidePanelKind.LYRICS, state.current)
        assertEquals(SidePanelKind.LYRICS to true, persisted.last())

        state.toggleLast()
        assertFalse(state.isOpen)
        assertEquals(SidePanelKind.LYRICS to false, persisted.last())

        state.toggleLast()
        assertEquals(SidePanelKind.LYRICS, state.current)
        assertTrue(state.isOpen)
        assertEquals(SidePanelKind.LYRICS to true, persisted.last())
    }

    @Test
    fun `changing tabs closes queue or lyrics but keeps listen together`() {
        val state = SidePanelState(
            initialLast = SidePanelKind.LISTEN_TOGETHER,
            initiallyOpen = true,
        )
        assertTrue(state.isOpen)
        state.hideIfNotListenTogether()
        assertTrue(state.isOpen)

        state.toggle(SidePanelKind.QUEUE)
        state.hideIfNotListenTogether()
        assertFalse(state.isOpen)
        assertEquals(SidePanelKind.QUEUE, state.last)
    }
}
