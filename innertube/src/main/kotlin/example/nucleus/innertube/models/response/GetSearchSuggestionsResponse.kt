package example.nucleus.innertube.models.response

import example.nucleus.innertube.models.SearchSuggestionsSectionRenderer
import kotlinx.serialization.Serializable

/**
 * Respuesta de `music/get_search_suggestions`.
 *
 * YouTube devuelve dos formas distintas de manera intermitente:
 *  - clásica: `contents[i].searchSuggestionsSectionRenderer` (una sección con
 *    sugerencias y otra con items recomendados).
 *  - alternativa: `contents[0].sectionListRenderer.contents[0].musicShelfRenderer.contents`
 *    con los mismos `searchSuggestionRenderer` pero sin bloque de recomendados.
 *
 * Ambas deben aceptarse; si solo se modela la clásica, la deserialización falla
 * con la alternativa y la app se queda sin sugerencias.
 */
@Serializable
data class GetSearchSuggestionsResponse(
    val contents: List<Content>? = null,
) {
    @Serializable
    data class Content(
        val searchSuggestionsSectionRenderer: SearchSuggestionsSectionRenderer? = null,
        val sectionListRenderer: SectionListRenderer? = null,
    ) {
        @Serializable
        data class SectionListRenderer(
            val contents: List<SectionListContent>? = null,
        ) {
            @Serializable
            data class SectionListContent(
                val musicShelfRenderer: MusicShelf? = null,
            ) {
                @Serializable
                data class MusicShelf(
                    val contents: List<SearchSuggestionsSectionRenderer.Content>? = null,
                )
            }
        }
    }
}
