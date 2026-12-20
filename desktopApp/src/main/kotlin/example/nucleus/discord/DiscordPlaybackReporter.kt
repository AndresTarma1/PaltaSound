package example.nucleus.discord

import example.nucleus.generated.resources.Res
import example.nucleus.generated.resources.discord_listen_on_yt
import example.nucleus.generated.resources.discord_open_paltasound
import example.nucleus.generated.resources.unknown_artist
import example.nucleus.models.MediaMetadata
import example.nucleus.player.PlaybackState
import example.nucleus.viewmodels.PlayerUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString

internal data class DiscordPresenceLabels(
    val unknownArtist: String,
    val listenLabel: String,
    val paltaLabel: String,
)

/**
 * Traduce el estado del reproductor a actividad IPC y la publica.
 *
 * **Envío dirigido por eventos, no periódico**: Discord dibuja la cuenta
 * regresiva a partir de los timestamps absolutos que ya le enviamos, así que
 * la reproducción natural NO necesita reenvíos. Solo se escribe un frame
 * cuando:
 *  - cambia la canción (o sus metadatos/duración),
 *  - se pausa/limpia la cola (se retira la presence),
 *  - se detecta un seek: la cuenta regresiva real se desvía más de
 *    [DISCORD_SEEK_TOLERANCE_SEC] de la extrapolación del último envío.
 *
 * El tick de progreso (1/s) se observa igual, pero solo para vigilar seeks.
 * Si el IPC se reconecta, [DiscordIpc] reenvía el último frame por su cuenta.
 */
class DiscordPlaybackReporter internal constructor(
    private val publisher: DiscordPresencePublisher,
    private val labelsProvider: (suspend () -> DiscordPresenceLabels)? = null,
) {
    constructor(rpc: DiscordRpc) : this(rpc, null)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var collectJob: Job? = null
    private val tracker = DiscordPlaybackPresenceTracker()
    private var cachedLabels: DiscordPresenceLabels? = null

    /** Textos localizados; se resuelven una vez (fuera de composición). */
    private suspend fun labels(): DiscordPresenceLabels {
        cachedLabels?.let { return it }
        val resolved = labelsProvider?.invoke() ?: loadLabelsFromResources()
        return resolved.also { cachedLabels = it }
    }

    private suspend fun loadLabelsFromResources(): DiscordPresenceLabels =
        DiscordPresenceLabels(
            unknownArtist = getString(Res.string.unknown_artist),
            listenLabel = getString(Res.string.discord_listen_on_yt),
            paltaLabel = getString(Res.string.discord_open_paltasound),
        )

    /** Comienza a observar el reproductor. Idempotente. */
    fun start(
        enabled: Flow<Boolean>,
        uiState: Flow<PlayerUiState>,
        progress: Flow<PlayerProgress>,
    ) {
        if (collectJob != null) return
        collectJob = scope.launch {
            combine(enabled, uiState, progress) { e, state, prog ->
                val song = state.currentSong ?: state.queue.getOrNull(state.currentIndex)
                val progressDurationMs = prog.durationMs.coerceAtLeast(0L)
                val durationMs = if (progressDurationMs > 0L) {
                    progressDurationMs
                } else {
                    song?.duration?.takeIf { it > 0 }?.let { it * 1000L } ?: 0L
                }
                val positionMs = if (progressDurationMs > 0L) {
                    prog.positionMs.coerceAtLeast(0L)
                } else {
                    0L
                }
                DiscordPresenceSnapshot(
                    enabled = e,
                    song = song,
                    playing = state.playbackState == PlaybackState.PLAYING,
                    positionMs = positionMs,
                    durationMs = durationMs,
                    nowMs = System.currentTimeMillis(),
                )
            }.collect { snap ->
                when (val action = tracker.onSnapshot(snap)) {
                    DiscordPresenceAction.None -> Unit
                    DiscordPresenceAction.Clear -> publisher.clear()
                    is DiscordPresenceAction.Publish -> publish(action)
                }
            }
        }
    }

    fun stop() {
        collectJob?.cancel()
        collectJob = null
    }

    private suspend fun publish(action: DiscordPresenceAction.Publish) {
        val labels = labels()
        val song = action.song
        val timestamps = discordPlaybackTimestamps(
            now = action.nowMs,
            positionMs = action.positionMs,
            durationMs = action.durationMs,
            speed = 1f,
            playing = true,
        )
        val artistName = song.artists.joinToString(", ") { it.name }.ifEmpty { labels.unknownArtist }
        val activity = DiscordActivityBuilder.build(
            song = song,
            artistName = artistName,
            albumName = song.album?.title,
            songTitle = song.title,
            startTimestamp = timestamps.start,
            endTimestamp = timestamps.end,
            btn1Label = labels.listenLabel,
            btn2Label = labels.paltaLabel,
        )
        publisher.setActivity(activity)
    }
}

/** Vista del flujo de progreso separado del PlayerViewModel (ver PlayerModels). */
data class PlayerProgress(val positionMs: Long, val durationMs: Long)
