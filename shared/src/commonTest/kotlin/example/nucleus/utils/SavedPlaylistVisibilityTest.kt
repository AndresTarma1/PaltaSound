package example.nucleus.utils

import example.nucleus.innertube.models.PlaylistItem
import kotlin.test.Test
import kotlin.test.assertEquals

class SavedPlaylistVisibilityTest {
    private fun playlist(id: String) = PlaylistItem(
        id = id,
        title = id,
        author = null,
        songCountText = null,
        thumbnail = null,
        playEndpoint = null,
        shuffleEndpoint = null,
        radioEndpoint = null,
    )

    @Test
    fun `logged out hides private saved playlists but keeps public and local`() {
        val lists = listOf(playlist("PL_public"), playlist("PL_private"), playlist("LOCAL_1"))
        val visible = lists.visibleInLibrary(loggedIn = false, privateIds = setOf("PL_private"))
        assertEquals(listOf("PL_public", "LOCAL_1"), visible.map { it.id })
    }

    @Test
    fun `logged in shows every saved playlist`() {
        val lists = listOf(playlist("PL_public"), playlist("PL_private"))
        val visible = lists.visibleInLibrary(loggedIn = true, privateIds = setOf("PL_private"))
        assertEquals(listOf("PL_public", "PL_private"), visible.map { it.id })
    }

    @Test
    fun `mirror remotes are hidden while local mirror and ordinary remote stay`() {
        val lists = listOf(playlist("LOCAL_1"), playlist("PL_mirror"), playlist("PL_other"))
        val visible = lists.withoutMirrorRemotes(setOf("PL_mirror"))
        assertEquals(listOf("LOCAL_1", "PL_other"), visible.map { it.id })
    }
}
