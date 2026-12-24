package example.nucleus.utils

import example.nucleus.innertube.models.PlaylistItem

/**
 * Las playlists privadas guardadas localmente solo se muestran cuando hay sesión
 * iniciada; el resto (locales, públicas y no listadas) sigue visible siempre.
 */
fun List<PlaylistItem>.visibleInLibrary(loggedIn: Boolean, privateIds: Set<String>): List<PlaylistItem> =
    if (loggedIn) this else filterNot { it.id in privateIds }

/**
 * Oculta las playlists remotas que son espejo de una playlist local ya mostrada.
 * La copia local es la que se presenta al usuario; el remoto espejo solo se
 * mantiene para sincronizar y no debe aparecer como una segunda playlist.
 */
fun List<PlaylistItem>.withoutMirrorRemotes(mirrorRemoteIds: Set<String>): List<PlaylistItem> =
    if (mirrorRemoteIds.isEmpty()) this else filterNot { it.id in mirrorRemoteIds }
