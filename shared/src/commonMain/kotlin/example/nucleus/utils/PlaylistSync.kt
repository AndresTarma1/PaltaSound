package example.nucleus.utils

import example.nucleus.db.entities.PlaylistEntity

/**
 * Playlists vinculadas a la cuenta que pueden eliminarse tras una sincronización
 * remota completa. Nunca toca playlists locales, espejos locales, playlists con
 * auto-sync apagado ni estantes generados por YouTube.
 */
internal fun List<PlaylistEntity>.removedRemotePlaylists(
    remoteBrowseIds: Set<String>,
): List<PlaylistEntity> = filter { playlist ->
    val browseId = playlist.browseId
    !playlist.isLocal &&
        playlist.isAutoSync &&
        !browseId.isNullOrBlank() &&
        browseId !in remoteBrowseIds &&
        !isSystemShelfId(playlist.id) &&
        !isSystemShelfId(browseId)
}

private fun isSystemShelfId(id: String): Boolean =
    id == "LM" || id == "SE" || id.startsWith("RD") || id.startsWith("MPSP")
