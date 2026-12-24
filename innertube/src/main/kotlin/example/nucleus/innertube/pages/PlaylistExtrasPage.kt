package example.nucleus.innertube.pages

import example.nucleus.innertube.models.PlaylistItem
import example.nucleus.innertube.models.SongItem

/**
 * Secciones extra de la página de una playlist que YouTube entrega por
 * continuaciones después de las canciones: sugerencias para añadir a la
 * playlist y playlists relacionadas.
 */
data class PlaylistExtrasPage(
    val suggestionsTitle: String? = null,
    val suggestions: List<SongItem> = emptyList(),
    val relatedTitle: String? = null,
    val relatedPlaylists: List<PlaylistItem> = emptyList(),
)
