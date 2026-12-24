package example.nucleus.viewmodels

import example.nucleus.innertube.models.AlbumItem
import example.nucleus.innertube.models.ArtistItem
import example.nucleus.innertube.models.PlaylistItem
import example.nucleus.innertube.models.PodcastItem
import example.nucleus.innertube.models.SongItem
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Búsqueda: cuánto esperar tras la última tecla antes de filtrar+ordenar. */
const val LIBRARY_SEARCH_DEBOUNCE_MILLIS = 200L

/** Remoto: tiempo tras el que `ensureYtmLibraryLoaded` vuelve a pedir la biblioteca. */
const val LIBRARY_REFRESH_TTL_MILLIS = 5 * 60 * 1000L

/**
 * Entrada del pipeline de presentación: listas ya fusionadas (local primero,
 * sin duplicar por id) + lo que el usuario ve (búsqueda, orden, fechas).
 *
 * Es un data class para poder comparar por igualdad y saltar el recálculo
 * cuando nada relevante cambió.
 */
data class LibraryPresentationInput(
    val albums: List<AlbumItem>,
    val artists: List<ArtistItem>,
    val playlists: List<PlaylistItem>,
    val songs: List<SongItem>,
    val podcasts: List<PodcastItem>,
    val query: String,
    val sortOrder: LibrarySortOrder,
    val addedDates: Map<String, Long>,
)

data class LibraryPresentationResult(
    val albums: List<AlbumItem> = emptyList(),
    val artists: List<ArtistItem> = emptyList(),
    val playlists: List<PlaylistItem> = emptyList(),
    val songs: List<SongItem> = emptyList(),
    val podcasts: List<PodcastItem> = emptyList(),
)

/**
 * Filtra + ordena la biblioteca fuera del hilo principal y cachea el último
 * resultado por igualdad del input.
 *
 * Antes cada `combine` del ViewModel y cada pestaña volvían a fusionar,
 * filtrar y ordenar en el hilo de colección (Main): cada tecla re-ordenaba
 * las 5 categorías y las tabs lo repetían para las insignias. Ahora el trabajo
 * pesado pasa una sola vez por aquí, en [dispatcher], y la UI consume el
 * resultado con `produceState`/StateFlow sin recalcular.
 */
class LibraryPresentation(
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
) {
    private var lastInput: LibraryPresentationInput? = null
    private var lastResult: LibraryPresentationResult? = null

    fun cached(input: LibraryPresentationInput): LibraryPresentationResult? =
        lastResult.takeIf { lastInput == input }

    suspend fun prepare(input: LibraryPresentationInput): LibraryPresentationResult {
        cached(input)?.let { return it }
        val result = withContext(dispatcher) {
            LibraryPresentationResult(
                albums = input.albums.filteredSorted(
                    input.query, input.sortOrder,
                    { it.title }, { input.addedDates["alb_${it.id}"] },
                ),
                artists = input.artists.filteredSorted(
                    input.query, input.sortOrder,
                    { it.title }, { input.addedDates["art_${it.id}"] },
                ),
                playlists = input.playlists.filteredSorted(
                    input.query, input.sortOrder,
                    { it.title }, { input.addedDates["pl_${it.id}"] },
                ),
                songs = input.songs.filteredSorted(
                    input.query, input.sortOrder,
                    { it.title }, dateOf = null,
                ),
                podcasts = input.podcasts.filteredSorted(
                    input.query, input.sortOrder,
                    { it.title }, { input.addedDates["pod_${it.id}"] },
                ),
            )
        }
        lastInput = input
        lastResult = result
        return result
    }

    private fun <T> List<T>.filteredSorted(
        query: String,
        order: LibrarySortOrder,
        titleOf: (T) -> String,
        dateOf: ((T) -> Long?)?,
    ): List<T> {
        val filtered = if (query.isBlank()) this
        else filter { titleOf(it).contains(query, ignoreCase = true) }
        // Sin fechas (canciones: el item no trae savedAt) se conserva el
        // orden de la base de datos, igual que antes.
        if (dateOf == null) {
            return when (order) {
                LibrarySortOrder.NAME_ASC -> filtered.sortedBy(titleOf)
                LibrarySortOrder.NAME_DESC -> filtered.sortedByDescending(titleOf)
                LibrarySortOrder.DATE_ADDED -> filtered
                LibrarySortOrder.DATE_ADDED_DESC -> filtered.asReversed()
            }
        }
        return when (order) {
            LibrarySortOrder.NAME_ASC -> filtered.sortedBy(titleOf)
            LibrarySortOrder.NAME_DESC -> filtered.sortedByDescending(titleOf)
            LibrarySortOrder.DATE_ADDED, LibrarySortOrder.DATE_ADDED_DESC -> {
                val newestFirst = order == LibrarySortOrder.DATE_ADDED_DESC
                // Sin fecha (remoto de YTM) siempre al final, en ambas
                // direcciones, con orden estable entre ellos.
                filtered.sortedWith { a, b ->
                    val da = dateOf(a)
                    val db = dateOf(b)
                    when {
                        da == null && db == null -> 0
                        da == null -> 1
                        db == null -> -1
                        newestFirst -> db.compareTo(da)
                        else -> da.compareTo(db)
                    }
                }
            }
        }
    }
}
