package example.nucleus.utils

import example.nucleus.db.entities.PlaylistEntity
import kotlin.test.Test
import kotlin.test.assertEquals

class PlaylistSyncTest {
    private fun playlist(
        id: String,
        browseId: String? = id,
        isLocal: Boolean = false,
        isAutoSync: Boolean = true,
    ) = PlaylistEntity(id = id, name = id, browseId = browseId, isLocal = isLocal, isAutoSync = isAutoSync)

    @Test
    fun removedRemoteOnlyTargetsConfirmedMissingSyncedPlaylists() {
        val local = listOf(
            playlist("PL_GONE"),
            playlist("PL_PRESENT"),
            playlist("LOCAL_1", browseId = "PL_LOCAL_GONE", isLocal = true),
            playlist("PL_NO_AUTOSYNC", isAutoSync = false),
            playlist("LM", browseId = "LM"),
            playlist("SE", browseId = "SE"),
            playlist("RDCLAK5uy_mix", browseId = "RDCLAK5uy_mix"),
            playlist("MPSP123", browseId = "MPSP123"),
        )
        val removed = local.removedRemotePlaylists(setOf("PL_PRESENT")).map { it.id }
        assertEquals(listOf("PL_GONE"), removed)
    }
}
