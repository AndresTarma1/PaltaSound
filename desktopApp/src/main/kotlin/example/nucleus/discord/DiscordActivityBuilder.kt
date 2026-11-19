package example.nucleus.discord

import example.nucleus.models.MediaMetadata

/**
 * Construye la actividad IPC "Listening to" (formato YTMDesktop):
 * type 2 + status_display_type 1, con URLs directas de YouTube Music.
 *
 * La carátula viaja como URL directa (Discord la proxea como `mp:`); si
 * supera el límite de campo se omite. Sin botones ni assets de app propia:
 * el nombre visible lo pone el [DiscordDefaults.IPC_APP_ID].
 */
object DiscordActivityBuilder {
    private const val MAX_TEXT = 128
    private const val MAX_BUTTON_LABEL = 32
    private const val MAX_IMAGE_URL = 256

    fun build(
        song: MediaMetadata,
        artistName: String,
        albumName: String?,
        songTitle: String,
        startTimestamp: Long,
        endTimestamp: Long?,
        btn1Label: String = DiscordDefaults.BUTTON1_LABEL,
        btn2Label: String = "PaltaSound",
    ): IpcActivity {
        val artistId = song.artists.firstOrNull()?.id.orEmpty()
        val albumId = song.album?.id.orEmpty()
        val watchUrl = "${DiscordDefaults.YOUTUBE_WATCH_URL}${song.id}"
        val largeImage = song.thumbnailUrl?.takeIf { it.isNotBlank() && it.length <= MAX_IMAGE_URL }

        return IpcActivity(
            type = 2,
            status_display_type = 1,
            state = artistName.truncate(MAX_TEXT),
            state_url = artistId.takeIf { it.isNotEmpty() }?.let { "https://music.youtube.com/channel/$it" },
            details = songTitle.truncate(MAX_TEXT),
            details_url = watchUrl,
            timestamps = IpcTimestamps(
                start = startTimestamp.takeIf { it > 0 },
                end = endTimestamp?.takeIf { it > 0 },
            ),
            assets = if (largeImage != null || !albumName.isNullOrBlank()) {
                IpcAssets(
                    large_image = largeImage,
                    large_text = albumName?.truncate(MAX_TEXT),
                    large_url = albumId.takeIf { it.isNotEmpty() }
                        ?.let { "https://music.youtube.com/browse/$it" },
                )
            } else {
                null
            },
            instance = false,
            buttons = listOf(
                IpcButton(btn1Label.truncate(MAX_BUTTON_LABEL), watchUrl),
                IpcButton(btn2Label.truncate(MAX_BUTTON_LABEL), DiscordDefaults.BUTTON2_URL),
            ),
        )
    }

    private fun String.truncate(n: Int): String = if (length <= n) this else substring(0, n)
}
