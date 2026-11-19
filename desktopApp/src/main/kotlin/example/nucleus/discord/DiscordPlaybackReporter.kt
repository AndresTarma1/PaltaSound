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
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString

/** Umbral de deriva (s) sobre la cuenta regresiva esperada: por encima = seek. */
private const val SEEK_TOLERANCE_SEC = 5L

/**
 * Traduce el estado del reproductor a actividad IPC y la publica.
 *
 * **Envío dirigido por eventos, no periódico**: Discord dibuja la cuenta
 * regresiva a partir de los timestamps absolutos que ya le enviamos, así que
 * la reproducción natural NO necesita reenvíos. Solo se escribe un frame
 * cuando:
 *  - cambia la canción,
 *  - se pausa/limpia la cola (se retira la presence),
 *  - se detecta un seek: la cuenta regresiva real se desvía más de
 *    [SEEK_TOLERANCE_SEC] de la extrapolación del último envío.
 *
 * El tick de progreso (1/s) se observa igual, pero solo para vigilar seeks.
 * Si el IPC se reconecta, [DiscordIpc] reenvía el último frame por su cuenta.
 */
class DiscordPlaybackReporter(private val rpc: DiscordRpc) {
    private data class Labels(val unknownArtist: String, val listenLabel: String, val paltaLabel: String)
    private var cachedLabels: Labels? = null

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var collectJob: Job? = null

    /** Textos localizados; se resuelven una vez (fuera de composición). */
    private suspend fun labels(): Labels {
        cachedLabels?.let { return it }
        return Labels(
            unknownArtist = getString(Res.string.unknown_artist),
            listenLabel = getString(Res.string.discord_listen_on_yt),
            paltaLabel = getString(Res.string.discord_open_paltasound),
        ).also { cachedLabels = it }
    }

    /** Comienza a observar el reproductor. Idempotente. */
    fun start(
        enabled: Flow<Boolean>,
        uiState: Flow<PlayerUiState>,
        progress: Flow<PlayerProgress>,
    ) {
        if (collectJob != null) return
        collectJob = scope.launch {
            // Estado del último frame publicado. `null` = sin presence.
            var lastSongId: String? = null
            var lastRemainingSec = 0L
            var lastSentAtMs = 0L

            combine(enabled, uiState, progress) { e, state, prog ->
                val song = state.queue.getOrNull(state.currentIndex) ?: state.currentSong
                Snapshot(
                    enabled = e,
                    song = song,
                    playing = state.playbackState == PlaybackState.PLAYING,
                    remainingSec = if (prog.durationMs > 0) {
                        ((prog.durationMs - prog.positionMs).coerceAtLeast(0)) / 1000
                    } else {
                        0L
                    },
                )
            }.collect { snap ->
                val now = System.currentTimeMillis()

                // Sin canción, apagado o en pausa: retirar la presence una
                // única vez (los ticks siguientes no reescriben nada).
                if (!snap.enabled || snap.song == null || !snap.playing) {
                    if (lastSongId != null) {
                        rpc.clear()
                        lastSongId = null
                        lastSentAtMs = 0L
                    }
                    return@collect
                }

                val song = snap.song
                val songChanged = lastSongId != song.id

                // Seek = la cuenta regresiva real se desvía de la extrapolación
                // del último envío (la reproducción natural decays 1:1 con el
                // reloj; un salto de posición rompe esa correspondencia).
                val seeked = lastSongId == song.id && lastSentAtMs > 0 &&
                    kotlin.math.abs(
                        (lastRemainingSec - (now - lastSentAtMs) / 1000) - snap.remainingSec,
                    ) > SEEK_TOLERANCE_SEC

                if (songChanged || seeked) {
                    publish(song, snap.remainingSec)
                    lastSongId = song.id
                    lastRemainingSec = snap.remainingSec
                    lastSentAtMs = now
                }
            }
        }
    }

    fun stop() {
        collectJob?.cancel()
        collectJob = null
    }

    private data class Snapshot(
        val enabled: Boolean,
        val song: MediaMetadata?,
        val playing: Boolean,
        val remainingSec: Long,
    )

    private suspend fun publish(song: MediaMetadata, remainingSec: Long) {
        val labels = labels()
        val now = System.currentTimeMillis()
        val durationMs = song.duration.takeIf { it > 0 }?.let { it * 1000L } ?: 0L
        val positionMs = (durationMs - remainingSec * 1000).coerceAtLeast(0)
        val timestamps = discordPlaybackTimestamps(
            now = now,
            positionMs = positionMs,
            durationMs = durationMs,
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
        rpc.setActivity(activity)
    }
}

/** Vista del flujo de progreso separado del PlayerViewModel (ver PlayerModels). */
data class PlayerProgress(val positionMs: Long, val durationMs: Long)
