package example.nucleus.innertube.pages

import example.nucleus.innertube.models.response.GetSearchSuggestionsResponse
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchSuggestionsParsingTest {
    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
    }

    private fun parse(raw: String) =
        SearchSuggestionPage.fromGetSearchSuggestionsResponse(
            json.decodeFromString<GetSearchSuggestionsResponse>(raw)
        )

    @Test
    fun parsesClassicSearchSuggestionsSections() {
        val response = parse(
            """
            {
              "contents": [
                {"searchSuggestionsSectionRenderer": {"contents": [
                  {"searchSuggestionRenderer": {"suggestion": {"runs": [
                    {"text": "daft", "bold": true}, {"text": " punk"}
                  ]}}},
                  {"searchSuggestionRenderer": {"suggestion": {"runs": [
                    {"text": "daft punk get lucky"}
                  ]}}}
                ]}},
                {"searchSuggestionsSectionRenderer": {"contents": [
                  {"searchSuggestionRenderer": {"suggestion": {"runs": [
                    {"text": "daft punk one more time"}
                  ]}}}
                ]}}
              ]
            }
            """.trimIndent()
        )

        assertEquals(
            listOf("daft punk", "daft punk get lucky", "daft punk one more time"),
            response.queries,
        )
    }

    @Test
    fun parsesSectionListMusicShelfSuggestionsLayout() {
        val response = parse(
            """
            {
              "contents": [
                {"sectionListRenderer": {"contents": [
                  {"musicShelfRenderer": {"contents": [
                    {"searchSuggestionRenderer": {"suggestion": {"runs": [
                      {"text": "la", "bold": true}, {"text": " quemona"}
                    ]}}},
                    {"searchSuggestionRenderer": {"suggestion": {"runs": [
                      {"text": "la", "bold": true}, {"text": " maria luister"}
                    ]}}}
                  ]}}
                ]}}
              ]
            }
            """.trimIndent()
        )

        assertEquals(listOf("la quemona", "la maria luister"), response.queries)
        assertTrue(response.recommendedItems.isEmpty())
    }

    @Test
    fun missingContentsParsesAsEmpty() {
        val response = parse("""{"trackingParams": "abc"}""")
        assertTrue(response.queries.isEmpty())
        assertTrue(response.recommendedItems.isEmpty())
    }
}
