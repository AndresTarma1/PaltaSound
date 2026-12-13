package example.nucleus.ui.components.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import example.nucleus.generated.resources.Res
import example.nucleus.generated.resources.*
import example.nucleus.ui.components.formatClock
import example.nucleus.ui.components.images.MusicPlayerImage
import example.nucleus.ui.components.images.PlaceholderType
import example.nucleus.utils.LocalDownloadViewModel
import example.nucleus.viewmodels.PlayerUiState
import example.nucleus.viewmodels.QueueSource
import example.nucleus.viewmodels.RepeatMode
import org.jetbrains.compose.resources.stringResource

/**
 * Panel opcional de información de la canción actual: metadatos, estado de
 * reproducción y diagnóstico de la resolución en vivo (cliente que resolvió
 * y resultado de cada intento). Se muestra junto a la cola cuando la
 * preferencia showSongInfoPanel está activa.
 */
@Composable
fun SongInfoPanel(
    state: PlayerUiState,
    modifier: Modifier = Modifier,
) {
    val song = state.currentSong
    val downloadViewModel = LocalDownloadViewModel.current
    val downloadedSongs by downloadViewModel.downloadedSongs.collectAsState()
    val yes = stringResource(Res.string.song_info_yes)
    val no = stringResource(Res.string.song_info_no)

    Column(
        modifier = modifier.verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(stringResource(Res.string.song_info_title), style = MaterialTheme.typography.titleMediumEmphasized)
        if (song == null) {
            Text(stringResource(Res.string.song_info_empty), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            return@Column
        }

        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            MusicPlayerImage(
                url = song.thumbnailUrl,
                contentDescription = song.title,
                modifier = Modifier.size(160.dp).clip(RoundedCornerShape(16.dp)),
                shape = RoundedCornerShape(16.dp),
                placeholderType = PlaceholderType.SONG,
                iconSize = 48.dp,
            )
        }
        Text(song.title, style = MaterialTheme.typography.titleMediumEmphasized, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        Text(
            song.artists.joinToString(", ") { it.name }.ifEmpty { "—" },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )

        HorizontalDivider()
        InfoRow(stringResource(Res.string.song_info_album), song.album?.title?.takeIf { it.isNotBlank() } ?: "—")
        InfoRow(stringResource(Res.string.song_info_duration), formatClock(song.duration * 1000L))
        InfoRow(
            stringResource(Res.string.song_info_type),
            stringResource(if (song.isVideoSong) Res.string.song_info_type_video else Res.string.song_info_type),
        )
        InfoRow(
            stringResource(Res.string.song_info_position),
            if (state.currentIndex >= 0 && state.queue.isNotEmpty()) "${state.currentIndex + 1} / ${state.queue.size}" else "—",
        )
        val sourceText = when (val s = state.queueSource) {
            is QueueSource.Album -> s.title
            is QueueSource.Playlist -> s.title
            is QueueSource.Single -> stringResource(Res.string.song_info_source_related)
            else -> "—"
        }
        InfoRow(stringResource(Res.string.song_info_source), sourceText)
        InfoRow(stringResource(Res.string.song_info_explicit), if (song.explicit) yes else no)
        InfoRow(stringResource(Res.string.song_info_liked), if (song.liked) yes else no)
        InfoRow(stringResource(Res.string.song_info_downloaded), if (downloadedSongs.any { it.id == song.id }) yes else no)
        InfoRow(stringResource(Res.string.song_info_video_id), song.id)

        HorizontalDivider()
        InfoRow(stringResource(Res.string.song_info_playback), state.playbackState.name)
        InfoRow(stringResource(Res.string.song_info_shuffle), if (state.isShuffled) yes else no)
        InfoRow(
            stringResource(Res.string.song_info_repeat),
            stringResource(when (state.repeatMode) {
                RepeatMode.OFF -> Res.string.song_info_repeat_off
                RepeatMode.ALL -> Res.string.song_info_repeat_all
                RepeatMode.ONE -> Res.string.song_info_repeat_one
            }),
        )

        HorizontalDivider()
        val data = state.lastPlaybackData
        if (data == null) {
            Text(stringResource(Res.string.song_info_no_live_data), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            val f = data.format
            InfoRow(stringResource(Res.string.song_info_client), data.clientName)
            InfoRow(stringResource(Res.string.song_info_format), "${f.itag} · ${f.mimeType}")
            val bitrate = f.averageBitrate ?: f.bitrate
            InfoRow(stringResource(Res.string.song_info_bitrate), if (bitrate > 0) "${bitrate / 1000} kbps" else "—")
            InfoRow(
                stringResource(Res.string.song_info_quality),
                f.audioQuality?.takeIf { it.isNotBlank() } ?: f.quality.takeIf { it.isNotBlank() } ?: "—",
            )
            InfoRow(stringResource(Res.string.song_info_size), f.contentLength?.let { "%.1f MB".format(it / 1_000_000.0) } ?: "—")
            val audioDetails = listOfNotNull(
                f.audioSampleRate?.let { "${it / 1000} kHz" },
                f.audioChannels?.let { "$it ch" },
            ).joinToString(" · ")
            InfoRow(stringResource(Res.string.song_info_audio), audioDetails.ifBlank { "—" })
            val remainingMin = if (state.lastResolvedAtEpochMs > 0) {
                (data.streamExpiresInSeconds - ((System.currentTimeMillis() - state.lastResolvedAtEpochMs) / 1000).toInt()) / 60
            } else -1
            InfoRow(
                stringResource(Res.string.song_info_expires),
                when {
                    state.lastResolvedAtEpochMs == 0L -> "—"
                    remainingMin <= 0 -> stringResource(Res.string.song_info_expired)
                    else -> stringResource(Res.string.song_info_expires_min, remainingMin)
                },
            )
            Text(stringResource(Res.string.song_info_attempts), style = MaterialTheme.typography.labelLarge)
            data.clientAttempts.forEach { attempt ->
                val ok = attempt.outcome.startsWith("resuelto")
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(
                        if (ok) Icons.Rounded.Check else Icons.Rounded.Close,
                        contentDescription = null,
                        tint = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(16.dp),
                    )
                    Column {
                        Text(attempt.clientName, style = MaterialTheme.typography.bodyMedium)
                        Text(attempt.outcome, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.End, modifier = Modifier.weight(1.4f))
    }
}
