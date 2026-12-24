package example.nucleus.innertube.pages

import example.nucleus.innertube.models.YTItem

data class LibraryContinuationPage(
    val items: List<YTItem>,
    val continuation: String?,
)
