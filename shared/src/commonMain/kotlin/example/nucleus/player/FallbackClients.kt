package example.nucleus.player

import example.nucleus.innertube.models.YouTubeClient

object FallbackClients {
    // Fast-path preference only. A failed/unplayable VISIONOS response must not
    // prevent the candidates below from being tried.
    val mainClient: YouTubeClient = YouTubeClient.VISIONOS

    // Keep this list explicit and ordered. loginRequired clients are skipped when
    // signed out; web candidates are skipped if no matching PoToken could be minted.
    val streamFallbackClients: Array<YouTubeClient> = arrayOf(
        YouTubeClient.WEB_REMIX,
        YouTubeClient.TVHTML5,
        YouTubeClient.ANDROID_VR_1_43_32,
        YouTubeClient.ANDROID_VR_1_61_48,
        YouTubeClient.IOS,
        YouTubeClient.IPADOS,
        YouTubeClient.ANDROID_CREATOR,
        YouTubeClient.ANDROID_VR_NO_AUTH,
        YouTubeClient.MOBILE,
    )
}
