package example.nucleus.discord

import example.nucleus.models.MediaMetadata
import kotlin.math.abs

/** Umbral de deriva (s) sobre la cuenta regresiva esperada: por encima = seek. */
internal const val DISCORD_SEEK_TOLERANCE_SEC = 5L

internal data class DiscordPresenceSnapshot(
    val enabled: Boolean,
    val song: MediaMetadata?,
    val playing: Boolean,
    val positionMs: Long,
    val durationMs: Long,
    val nowMs: Long,
)

internal sealed interface DiscordPresenceAction {
    data object None : DiscordPresenceAction
    data object Clear : DiscordPresenceAction
    data class Publish(
        val song: MediaMetadata,
        val positionMs: Long,
        val durationMs: Long,
        val nowMs: Long,
    ) : DiscordPresenceAction
}

/**
 * Decide qué hacer con la presencia a partir de cada snapshot del reproductor.
 *
 * Mantiene el último estado *publicado* (no solo el id de la canción): así un
 * cambio de pista en cola/índice desactualizado, un cambio de metadatos de la
 * misma canción o un seek se reflejan en Discord en lugar de dejar la actividad
 * anterior pegada.
 */
internal class DiscordPlaybackPresenceTracker {
    private data class PresenceKey(
        val songId: String,
        val title: String,
        val artists: String,
        val album: String?,
        val thumbnailUrl: String?,
        val durationSec: Int,
        val effectiveDurationSec: Long,
    )

    private var lastKey: PresenceKey? = null
    private var lastRemainingSec = 0L
    private var lastPublishedAtMs = 0L
    private var hasPresence = false

    fun onSnapshot(snapshot: DiscordPresenceSnapshot): DiscordPresenceAction {
        val song = snapshot.song
        if (!snapshot.enabled || song == null || !snapshot.playing) {
            if (!hasPresence) return DiscordPresenceAction.None
            hasPresence = false
            lastKey = null
            lastRemainingSec = 0L
            lastPublishedAtMs = 0L
            return DiscordPresenceAction.Clear
        }

        val durationMs = snapshot.durationMs.coerceAtLeast(0L)
        val positionMs = snapshot.positionMs.coerceAtLeast(0L).let {
            if (durationMs > 0L) it.coerceAtMost(durationMs) else it
        }
        val key = PresenceKey(
            songId = song.id,
            title = song.title,
            artists = song.artists.joinToString(",") { it.name },
            album = song.album?.title,
            thumbnailUrl = song.thumbnailUrl,
            durationSec = song.duration,
            effectiveDurationSec = durationMs / 1000L,
        )
        val remainingSec = if (durationMs > 0L) {
            ((durationMs - positionMs).coerceAtLeast(0L)) / 1000L
        } else {
            0L
        }
        val songChanged = lastKey != key
        val seeked = !songChanged && lastPublishedAtMs > 0L &&
            abs((lastRemainingSec - (snapshot.nowMs - lastPublishedAtMs) / 1000L) - remainingSec) >
            DISCORD_SEEK_TOLERANCE_SEC

        if (!songChanged && !seeked) return DiscordPresenceAction.None

        lastKey = key
        lastRemainingSec = remainingSec
        lastPublishedAtMs = snapshot.nowMs
        hasPresence = true
        return DiscordPresenceAction.Publish(
            song = song,
            positionMs = positionMs,
            durationMs = durationMs,
            nowMs = snapshot.nowMs,
        )
    }
}
