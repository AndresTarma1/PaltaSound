package example.nucleus.innertube.models

import kotlinx.serialization.Serializable

@Serializable
data class Badges(
    val musicInlineBadgeRenderer: MusicInlineBadgeRenderer? = null,
    val liveBadgeRenderer: LiveBadgeRenderer? = null,
) {
    @Serializable
    data class MusicInlineBadgeRenderer(
        val icon: Icon,
    )

    @Serializable
    data class LiveBadgeRenderer(
        val label: Runs? = null,
    )
}

/** YouTube Music marca los directos con un [Badges.LiveBadgeRenderer] en lugar de con musicVideoType. */
val List<Badges>?.hasLiveBadge: Boolean
    get() = this?.any { it.liveBadgeRenderer != null } == true
