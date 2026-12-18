package example.nucleus.player

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class VideoResolutionCoordinatorTest {
    private fun playback(suffix: String = "") = ResolvedVideoPlayback(
        videoUrl = "https://example.test/video$suffix",
        audioUrl = "https://example.test/audio$suffix",
        muxed = false,
        clientName = "TEST",
    )

    private fun newScope() = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Test
    fun cachesSuccessfulResolutionUntilTtlExpires() = runBlocking {
        val scope = newScope()
        try {
            var now = 1_000L
            var calls = 0
            val coordinator = VideoResolutionCoordinator(
                resolver = { _, _ ->
                    calls++
                    Result.success(playback(calls.toString()))
                },
                clockMs = { now },
                ttlMs = 100L,
            )

            val first = coordinator.resolve(scope, "song-a", 720, "account")
            assertEquals(VideoResolutionCoordinator.Source.NETWORK, first.source)
            assertTrue(first.result.isSuccess)

            val second = coordinator.resolve(scope, "song-a", 720, "account")
            assertEquals(VideoResolutionCoordinator.Source.CACHE, second.source)
            assertEquals(first.result.getOrThrow().videoUrl, second.result.getOrThrow().videoUrl)
            assertEquals(1, calls)

            now += 101L
            val third = coordinator.resolve(scope, "song-a", 720, "account")
            assertEquals(VideoResolutionCoordinator.Source.NETWORK, third.source)
            assertEquals(2, calls)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun isolatesCacheByQualityAndAccount() = runBlocking {
        val scope = newScope()
        try {
            var calls = 0
            val coordinator = VideoResolutionCoordinator(
                resolver = { videoId, height ->
                    calls++
                    Result.success(playback(videoId + "-" + height + "-" + calls))
                },
                clockMs = { 0L },
            )

            coordinator.resolve(scope, "song-q", 1080, "account-a")
            coordinator.resolve(scope, "song-q", 1080, "account-b")
            coordinator.resolve(scope, "song-q", 720, "account-a")
            assertEquals(3, calls)

            val cached = coordinator.resolve(scope, "song-q", 1080, "account-a")
            assertEquals(VideoResolutionCoordinator.Source.CACHE, cached.source)
            assertEquals(3, calls)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun sharesInFlightResolutionBetweenWaiters() = runBlocking {
        val scope = newScope()
        try {
            val started = CompletableDeferred<Unit>()
            val gate = CompletableDeferred<Result<ResolvedVideoPlayback>>()
            var calls = 0
            val coordinator = VideoResolutionCoordinator(
                resolver = { _, _ ->
                    calls++
                    started.complete(Unit)
                    gate.await()
                },
                clockMs = { 0L },
            )

            val first = scope.async { coordinator.resolve(scope, "song-b", 1080) }
            started.await()
            val second = scope.async { coordinator.resolve(scope, "song-b", 1080) }
            delay(150)
            gate.complete(Result.success(playback()))
            val firstOutcome = first.await()
            val secondOutcome = second.await()

            assertEquals(1, calls)
            assertEquals(
                setOf(
                    VideoResolutionCoordinator.Source.NETWORK,
                    VideoResolutionCoordinator.Source.SHARED,
                ),
                setOf(firstOutcome.source, secondOutcome.source),
            )
            assertTrue(firstOutcome.result.isSuccess)
            assertTrue(secondOutcome.result.isSuccess)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun cancelsWorkWhenLastWaiterCancels() = runBlocking {
        val scope = newScope()
        try {
            val started = CompletableDeferred<Unit>()
            val cancelled = CompletableDeferred<Unit>()
            val gate = CompletableDeferred<Result<ResolvedVideoPlayback>>()
            val coordinator = VideoResolutionCoordinator(
                resolver = { _, _ ->
                    started.complete(Unit)
                    try {
                        gate.await()
                    } catch (e: CancellationException) {
                        cancelled.complete(Unit)
                        throw e
                    }
                },
                clockMs = { 0L },
            )

            val worker = scope.launch { coordinator.resolve(scope, "song-c", 1080) }
            started.await()
            worker.cancelAndJoin()
            withTimeout(2_000) { cancelled.await() }
            assertEquals(0, coordinator.cachedCount())
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun cancellingPrefetchWaiterDoesNotCancelForegroundOpen() = runBlocking {
        val scope = newScope()
        try {
            val started = CompletableDeferred<Unit>()
            val gate = CompletableDeferred<Result<ResolvedVideoPlayback>>()
            var calls = 0
            val coordinator = VideoResolutionCoordinator(
                resolver = { _, _ ->
                    calls++
                    started.complete(Unit)
                    gate.await()
                },
                clockMs = { 0L },
            )

            val open = scope.async { coordinator.resolve(scope, "song-d", 1080) }
            started.await()
            val prefetch = scope.async { coordinator.resolve(scope, "song-d", 1080) }
            delay(150)
            prefetch.cancelAndJoin()
            gate.complete(Result.success(playback()))

            val outcome = withTimeout(2_000) { open.await() }
            assertTrue(outcome.result.isSuccess)
            assertEquals(1, calls)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun doesNotCacheFailures() = runBlocking {
        val scope = newScope()
        try {
            var calls = 0
            val coordinator = VideoResolutionCoordinator(
                resolver = { _, _ ->
                    calls++
                    if (calls == 1) Result.failure(IllegalStateException("boom"))
                    else Result.success(playback())
                },
                clockMs = { 0L },
            )

            val failed = coordinator.resolve(scope, "song-e", 1080, "account")
            assertTrue(failed.result.isFailure)
            assertEquals(0, coordinator.cachedCount())

            val ok = coordinator.resolve(scope, "song-e", 1080, "account")
            assertEquals(VideoResolutionCoordinator.Source.NETWORK, ok.source)
            assertTrue(ok.result.isSuccess)
            assertEquals(2, calls)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun invalidateEvictsEntryAndClearsInFlight() = runBlocking {
        val scope = newScope()
        try {
            var calls = 0
            val started = CompletableDeferred<Unit>()
            val gate = CompletableDeferred<Result<ResolvedVideoPlayback>>()
            val coordinator = VideoResolutionCoordinator(
                resolver = { _, _ ->
                    calls++
                    if (calls == 1) Result.success(playback())
                    else {
                        if (calls == 2) {
                            started.complete(Unit)
                            gate.await()
                        } else Result.success(playback())
                    }
                },
                clockMs = { 0L },
            )

            coordinator.resolve(scope, "song-f", 1080, "account")
            assertEquals(1, coordinator.cachedCount())
            coordinator.invalidate("song-f")
            assertEquals(0, coordinator.cachedCount())

            val inFlight = scope.async { coordinator.resolve(scope, "song-f", 1080, "account") }
            started.await()
            coordinator.invalidate("song-f")
            gate.complete(Result.failure(IllegalStateException("stale")))
            val outcome = runCatching { withTimeout(2_000) { inFlight.await() } }
            // La invalidación cancela el vuelo: no debe quedar una entrada envenenada.
            assertEquals(0, coordinator.cachedCount())
            assertFalse(outcome.isSuccess && outcome.getOrNull()?.result?.isSuccess == true)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun clearCancelsInFlightAndEvictsAllEntries() = runBlocking {
        val scope = newScope()
        try {
            val started = CompletableDeferred<Unit>()
            val cancelled = CompletableDeferred<Unit>()
            val gate = CompletableDeferred<Result<ResolvedVideoPlayback>>()
            val coordinator = VideoResolutionCoordinator(
                resolver = { _, _ ->
                    started.complete(Unit)
                    try {
                        gate.await()
                    } catch (e: CancellationException) {
                        cancelled.complete(Unit)
                        throw e
                    }
                },
                clockMs = { 0L },
            )

            val worker = scope.launch { coordinator.resolve(scope, "song-g", 1080) }
            started.await()
            coordinator.clear()
            withTimeout(2_000) { cancelled.await() }
            worker.cancelAndJoin()
            assertEquals(0, coordinator.cachedCount())
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun evictsLeastRecentlyUsedEntries() = runBlocking {
        val scope = newScope()
        try {
            var calls = 0
            val coordinator = VideoResolutionCoordinator(
                resolver = { videoId, _ ->
                    calls++
                    Result.success(playback(videoId + calls))
                },
                clockMs = { 0L },
                maxEntries = 2,
            )

            coordinator.resolve(scope, "song-1", 1080)
            coordinator.resolve(scope, "song-2", 1080)
            coordinator.resolve(scope, "song-1", 1080) // refresca song-1
            coordinator.resolve(scope, "song-3", 1080) // desaloja song-2
            assertEquals(2, coordinator.cachedCount())

            val cachedSong1 = coordinator.resolve(scope, "song-1", 1080)
            assertEquals(VideoResolutionCoordinator.Source.CACHE, cachedSong1.source)
            val evictedSong2 = coordinator.resolve(scope, "song-2", 1080)
            assertEquals(VideoResolutionCoordinator.Source.NETWORK, evictedSong2.source)
        } finally {
            scope.cancel()
        }
    }
}
