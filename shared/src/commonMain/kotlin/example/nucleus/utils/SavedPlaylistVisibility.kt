package example.nucleus.utils

import example.nucleus.innertube.models.PlaylistItem

/**
 * Las playlists privadas guardadas localmente solo se muestran cuando hay sesión
 * iniciada; el resto (locales, públicas y no listadas) sigue visible siempre.
 */
fun List<PlaylistItem>.visibleInLibrary(loggedIn: Boolean, privateIds: Set<String>): List<PlaylistItem> =
    if (loggedIn) this else filterNot { it.id in privateIds }
