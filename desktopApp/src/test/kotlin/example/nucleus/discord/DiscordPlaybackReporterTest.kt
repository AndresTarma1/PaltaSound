package example.nucleus.discord

import example.nucleus.models.MediaMetadata
import example.nucleus.player.PlaybackState
import example.nucleus.viewmodels.PlayerUiState
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DiscordPlaybackReporterTest {
    private fun song(id: String, title: String, durationSec: Int = 180) = MediaMetadata(
        id = id,
        title = title,
        artists = listOf(MediaMetadata.Artist(id = "artist-$id", name = "Artist")),
        duration = durationSec,
    )

    private fun snapshot(
        enabled: Boolean = true,
        song: MediaMetadata? = song("a", "Song A"),
        playing: Boolean = true,
        positionMs: Long = 0L,
        durationMs: Long = 180_000L,
        nowMs: Long = 1_000L,
    ) = DiscordPresenceSnapshot(enabled, song, playing, positionMs, durationMs, nowMs)

    @Test
    fun pauseClearsOnceAndResumePublishesAgain() {
        val tracker = DiscordPlaybackPresenceTracker()
        val song = song("a", "Song A")
        assertIs<DiscordPresenceAction.Publish>(tracker.onSnapshot(snapshot(song = song)))

        assertEquals(DiscordPresenceAction.Clear, tracker.onSnapshot(snapshot(song = song, playing = false)))
        assertEquals(DiscordPresenceAction.None, tracker.onSnapshot(snapshot(song = song, playing = false)))
        assertEquals(DiscordPresenceAction.None, tracker.onSnapshot(snapshot(enabled = false, song = song)))

        val resumed = tracker.onSnapshot(snapshot(song = song))
        assertIs<DiscordPresenceAction.Publish>(resumed)
    }

    @Test
    fun songChangePublishesNextSongWithoutWaitingForPause() {
        val tracker = DiscordPlaybackPresenceTracker()
        val a = song("a", "Song A")
        val b = song("b", "Song B")
        assertIs<DiscordPresenceAction.Publish>(tracker.onSnapshot(snapshot(song = a)))

        val next = tracker.onSnapshot(snapshot(song = b, nowMs = 181_000L))
        val publish = assertIs<DiscordPresenceAction.Publish>(next)
        assertEquals("b", publish.song.id)
        assertEquals(0L, publish.positionMs)
        assertEquals(180_000L, publish.durationMs)
    }

    @Test
    fun naturalProgressTicksDoNotRepublish() {
        val tracker = DiscordPlaybackPresenceTracker()
        val s = song("a", "Song A")
        assertIs<DiscordPresenceAction.Publish>(tracker.onSnapshot(snapshot(song = s, nowMs = 0L)))

        val tick = tracker.onSnapshot(
            snapshot(song = s, positionMs = 4_000L, nowMs = 4_000L),
        )
        assertEquals(DiscordPresenceAction.None, tick)
    }

    @Test
    fun seekRepublishesWithNewPosition() {
        val tracker = DiscordPlaybackPresenceTracker()
        val s = song("a", "Song A")
        assertIs<DiscordPresenceAction.Publish>(tracker.onSnapshot(snapshot(song = s, nowMs = 1_000L)))

        val seek = tracker.onSnapshot(
            snapshot(song = s, positionMs = 90_000L, nowMs = 11_000L),
        )
        val publish = assertIs<DiscordPresenceAction.Publish>(seek)
        assertEquals(90_000L, publish.positionMs)
    }

    @Test
    fun metadataEnrichmentOfSameSongRepublishes() {
        val tracker = DiscordPlaybackPresenceTracker()
        val original = song("a", "Song A")
        assertIs<DiscordPresenceAction.Publish>(tracker.onSnapshot(snapshot(song = original, nowMs = 0L)))

        val enriched = original.copy(thumbnailUrl = "https://example.com/cover.jpg")
        val publish = assertIs<DiscordPresenceAction.Publish>(
            tracker.onSnapshot(snapshot(song = enriched, nowMs = 1_000L)),
        )
        assertEquals(enriched.thumbnailUrl, publish.song.thumbnailUrl)
    }

    @Test
    fun durationLoadedFromProgressRepublishesTimestamps() {
        val tracker = DiscordPlaybackPresenceTracker()
        val s = song("a", "Song A", durationSec = 0)
        val first = assertIs<DiscordPresenceAction.Publish>(
            tracker.onSnapshot(snapshot(song = s, durationMs = 0L, nowMs = 0L)),
        )
        assertEquals(0L, first.durationMs)

        val loaded = assertIs<DiscordPresenceAction.Publish>(
            tracker.onSnapshot(snapshot(song = s, durationMs = 180_000L, nowMs = 500L)),
        )
        assertEquals(180_000L, loaded.durationMs)
    }

    @Test
    fun reporterFollowsCurrentSongAndHandlesPauseResume() = runBlocking {
        val publisher = RecordingPublisher()
        val reporter = DiscordPlaybackReporter(
            publisher = publisher,
            labelsProvider = { DiscordPresenceLabels("Unknown", "Listen", "Open") },
        )
        val enabled = MutableStateFlow(true)
        val a = song("a", "Song A")
        val b = song("b", "Song B")
        val state = MutableStateFlow(
            PlayerUiState(
                currentSong = a,
                queue = listOf(a),
                currentIndex = 0,
                playbackState = PlaybackState.PLAYING,
            ),
        )
        val progress = MutableStateFlow(PlayerProgress(positionMs = 0L, durationMs = 180_000L))
        reporter.start(enabled, state, progress)
        try {
            assertEquals("set:Song A:Start=true:End=true", publisher.next())

            // La cola/índice pueden quedar desfasados un tick; currentSong manda.
            state.value = state.value.copy(
                currentSong = b,
                queue = listOf(a),
                currentIndex = 0,
            )
            assertEquals("set:Song B:Start=true:End=true", publisher.next())

            state.value = state.value.copy(playbackState = PlaybackState.PAUSED)
            assertEquals("clear", publisher.next())

            state.value = state.value.copy(playbackState = PlaybackState.PLAYING)
            assertEquals("set:Song B:Start=true:End=true", publisher.next())
        } finally {
            reporter.stop()
        }
    }

    @Test
    fun reporterClearsOnDisabledAndSongEnd() = runBlocking {
        val publisher = RecordingPublisher()
        val reporter = DiscordPlaybackReporter(
            publisher = publisher,
            labelsProvider = { DiscordPresenceLabels("Unknown", "Listen", "Open") },
        )
        val enabled = MutableStateFlow(true)
        val a = song("a", "Song A")
        val state = MutableStateFlow(
            PlayerUiState(
                currentSong = a,
                queue = listOf(a),
                currentIndex = 0,
                playbackState = PlaybackState.PLAYING,
            ),
        )
        val progress = MutableStateFlow(PlayerProgress(positionMs = 0L, durationMs = 180_000L))
        reporter.start(enabled, state, progress)
        try {
            assertEquals("set:Song A:Start=true:End=true", publisher.next())

            state.value = state.value.copy(playbackState = PlaybackState.ENDED)
            assertEquals("clear", publisher.next())

            state.value = state.value.copy(playbackState = PlaybackState.PLAYING)
            assertEquals("set:Song A:Start=true:End=true", publisher.next())

            enabled.value = false
            assertEquals("clear", publisher.next())
        } finally {
            reporter.stop()
        }
    }

    private class RecordingPublisher : DiscordPresencePublisher {
        private val events = Channel<String>(Channel.UNLIMITED)

        override fun setActivity(activity: IpcActivity) {
            events.trySend(
                "set:${activity.details}:Start=${activity.timestamps?.start != null}:End=${activity.timestamps?.end != null}",
            )
        }

        override fun clear() {
            events.trySend("clear")
        }

        suspend fun next(): String = withTimeout(2_000) { events.receive() }
    }
}
