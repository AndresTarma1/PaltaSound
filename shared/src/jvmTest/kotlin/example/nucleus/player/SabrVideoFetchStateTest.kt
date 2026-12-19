@file:OptIn(com.metrolist.innertubex.sabr.ExperimentalSabrApi::class)

package example.nucleus.player

import com.metrolist.innertubex.sabr.SabrChunk
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.net.HttpURLConnection
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeUnit
import java.net.URI
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SabrVideoFetchStateTest {
    private fun chunk(
        start: Long,
        data: String,
        init: Boolean = false,
        startMs: Long? = null,
        durationMs: Long? = null,
    ) = SabrChunk(
        data = data.toByteArray(Charsets.UTF_8),
        startRange = start,
        isInitialization = init,
        sequenceNumber = if (init) null else 1,
        startMs = startMs,
        durationMs = durationMs,
    )

    private fun newState(
        factory: (Long, () -> Long) -> Flow<SabrChunk>,
        mediaSize: Long? = 10L,
        expectedDurationMs: Long = 1_000L,
        allowRebase: Boolean = false,
    ) = SabrVideoFetchState(
        label = "test",
        mimeType = "video/mp4",
        mediaSize = mediaSize,
        expectedDurationMs = expectedDurationMs,
        allowRebase = allowRebase,
        streamFactory = factory,
        tempDirectory = Files.createTempDirectory("sabr-video-test").toFile(),
    )

    private fun httpRange(
        url: String,
        range: String,
        maxBytes: Int,
    ): Triple<Int, ByteArray, String?> {
        val connection = URI.create(url).toURL().openConnection() as HttpURLConnection
        connection.connectTimeout = 5_000
        connection.readTimeout = 10_000
        connection.setRequestProperty("Range", range)
        val code = connection.responseCode
        val body = connection.inputStream.readNBytes(maxBytes)
        val contentRange = connection.getHeaderField("Content-Range")
        connection.disconnect()
        return Triple(code, body, contentRange)
    }

    private suspend fun awaitCondition(timeoutMs: Long = 3_000L, condition: () -> Boolean) {
        withTimeout(timeoutMs) {
            while (!condition()) delay(20L)
        }
    }

    @Test
    fun appendsChunksIntoSortedRangesAndReadsThem() = runBlocking {
        val state = newState({ _, _ ->
            flowOf(
                chunk(5L, "world", startMs = 500L, durationMs = 500L),
                chunk(0L, "hello", init = true),
            )
        })
        try {
            state.startProducer(0L)
            awaitCondition { state.cachedBytes() == 10L }
            assertEquals("helloworld", state.readSlice(0L, 10).decodeToString())
            assertEquals(10L, state.cachedEndAt(3L))
            assertTrue(state.hasFirstMedia())
        } finally {
            state.close()
        }
    }

    @Test
    fun overlappingDifferentBytesFailTheStream() = runBlocking {
        val state = newState({ _, _ ->
            flowOf(
                chunk(0L, "abc", init = true),
                chunk(0L, "xbc", startMs = 0L, durationMs = 100L),
            )
        }, mediaSize = 3L)
        try {
            state.startProducer(0L)
            awaitCondition { state.failure != null }
            assertTrue(state.failure?.message?.contains("distinto") == true)
        } finally {
            state.close()
        }
    }

    @Test
    fun proxyServesRangeBeforeProducerCompletes() = runBlocking {
        val state = newState({ _, _ ->
            flow {
                emit(chunk(0L, "hello", init = true))
                emit(chunk(5L, "world", startMs = 500L, durationMs = 500L))
                delay(60_000L)
            }
        })
        var url: String? = null
        try {
            state.startProducer(0L)
            awaitCondition { state.cachedBytes() == 10L }
            url = SabrVideoProxyServer.register(state)
            val connection = URI.create(url).toURL().openConnection() as HttpURLConnection
            connection.requestMethod = "GET"
            connection.setRequestProperty("Range", "bytes=2-4")
            val body = connection.inputStream.readBytes().decodeToString()
            assertEquals(206, connection.responseCode)
            assertEquals("llo", body)
            assertTrue(connection.getHeaderField("Content-Range")?.contains("2-4/10") == true)
            connection.disconnect()
        } finally {
            SabrVideoProxyServer.unregister(url)
            state.close()
        }
    }

    @Test
    fun ensureProducerRestartsBehindCurrentProducer() = runBlocking {
        val initials = mutableListOf<Long>()
        val state = newState({ initialMs, _ ->
            initials += initialMs
            if (initialMs >= 60_000L) {
                flowOf(
                    chunk(0L, "in", init = true),
                    chunk(1_000L, "ab", startMs = initialMs, durationMs = 1_000L),
                )
            } else {
                flowOf(
                    chunk(0L, "in", init = true),
                    chunk(2L, "ab", startMs = initialMs, durationMs = 1_000L),
                )
            }
        }, mediaSize = 2_000L, expectedDurationMs = 120_000L)
        try {
            state.startProducer(60_000L)
            awaitCondition { state.cachedBytes() == 4L }
            state.ensureProducerForByte(2L, allowFarRestart = false)
            awaitCondition { initials.size >= 2 && state.cachedEndAt(2L) != null }
            assertEquals(60_000L, initials[0])
            assertEquals(0L, initials[1])
        } finally {
            state.close()
        }
    }

    @Test
    fun ensureProducerEstimatesBeyondFrontierFromLastSegment() = runBlocking {
        val initials = mutableListOf<Long>()
        val state = newState({ initialMs, _ ->
            initials += initialMs
            if (initialMs == 0L) {
                flowOf(
                    chunk(0L, "in", init = true),
                    chunk(2L, "a".repeat(100), startMs = 0L, durationMs = 10_000L),
                    chunk(102L, "b".repeat(100), startMs = 10_000L, durationMs = 10_000L),
                )
            } else {
                flowOf(chunk(0L, "in", init = true))
            }
        }, mediaSize = 10_000_002L, expectedDurationMs = 100_000L)
        try {
            state.startProducer(0L)
            awaitCondition { state.cachedBytes() == 202L }
            // A 0,01 bytes/ms locales, el byte 702 cae en ~70 s, no en la
            // proporción global (~7 s): esa era la desviación del seek.
            state.ensureProducerForByte(702L)
            awaitCondition { initials.size >= 2 }
            assertEquals(70_000L, initials[1])
        } finally {
            state.close()
        }
    }

    @Test
    fun bufferedEndTimeFollowsContiguousSegments() = runBlocking {
        val state = newState({ _, _ ->
            flowOf(
                chunk(0L, "in", init = true),
                chunk(2L, "ab", startMs = 0L, durationMs = 1_000L),
                chunk(4L, "cd", startMs = 1_000L, durationMs = 1_000L),
                chunk(100L, "ef", startMs = 5_000L, durationMs = 1_000L),
            )
        }, mediaSize = 102L)
        try {
            state.startProducer(0L)
            awaitCondition { state.cachedBytes() == 8L }
            assertEquals(2_000L, state.bufferedEndTimeMs(0L))
            assertEquals(6_000L, state.bufferedEndTimeMs(5_000L))
            assertEquals(3_000L, state.bufferedEndTimeMs(3_000L))
        } finally {
            state.close()
        }
    }

    @Test
    fun pendingUiSeekIsNotDivertedByByteEstimate() = runBlocking {
        val initials = mutableListOf<Long>()
        val state = newState({ initialMs, _ ->
            initials += initialMs
            when (initialMs) {
                60_000L -> flowOf(
                    chunk(0L, "in", init = true),
                    chunk(100_000L, "ab", startMs = 60_000L, durationMs = 10_000L),
                )
                67_000L -> flow {
                    delay(500L)
                    emit(chunk(0L, "in", init = true))
                    emit(chunk(100_000L, "ab", startMs = 67_000L, durationMs = 10_000L))
                }
                else -> flowOf(
                    chunk(0L, "in", init = true),
                    chunk(2L, "ab", startMs = 0L, durationMs = 10_000L),
                )
            }
        }, mediaSize = 200_000L, expectedDurationMs = 200_000L)
        try {
            state.startProducer(60_000L)
            awaitCondition { state.cachedBytes() == 4L }
            state.restartAt(67_000L)
            awaitCondition { initials.size >= 2 }
            // El productor va en camino al destino exacto: la estimación por
            // byte no debe desviarlo mientras el segmento no llega.
            state.ensureProducerForByte(5_000L, allowFarRestart = false)
            assertEquals(listOf(60_000L, 67_000L), initials.toList())
            awaitCondition { state.bufferedEndTimeMs(67_000L) > 67_000L }
            // Ya llegó el segmento del destino: la guarda se libera.
            awaitCondition {
                state.ensureProducerForByte(5_000L, allowFarRestart = false)
                initials.size >= 3
            }
            assertEquals(0L, initials[2])
        } finally {
            state.close()
        }
    }

    @Test
    fun proxyServesUiSeeksWithOvershotByteRanges() = runBlocking {
        val segmentCount = 20
        val segmentDurationMs = 10_000L
        val sizes = List(segmentCount) { if (it < 10) 100 else 1_000 }
        val starts = mutableListOf<Long>()
        var offset = 4L
        for (size in sizes) {
            starts += offset
            offset += size
        }
        val totalBytes = offset
        val state = newState({ initialMs, _ ->
            flow {
                emit(chunk(0L, "INIT", init = true))
                var index = (initialMs / segmentDurationMs).toInt().coerceIn(0, segmentCount - 1)
                while (index < segmentCount) {
                    val marker = ('A' + index).toString().repeat(sizes[index])
                    emit(
                        chunk(
                            starts[index],
                            marker,
                            startMs = index * segmentDurationMs,
                            durationMs = segmentDurationMs,
                        ),
                    )
                    delay(30L)
                    index++
                }
            }
        }, mediaSize = totalBytes, expectedDurationMs = 200_000L, allowRebase = true)
        val url = SabrVideoProxyServer.register(state)
        try {
            state.startProducer(0L)
            val (code0, body0, _) = httpRange(url, "bytes=0-103", 104)
            assertEquals(206, code0)
            assertEquals("INIT" + "A".repeat(100), body0.decodeToString())

            state.restartAt(67_000L, markLastSeek = true)
            val (code1, body1, range1) = httpRange(url, "bytes=10000-", 100)
            assertEquals(206, code1)
            assertTrue(body1.all { it == 'G'.code.toByte() })
            assertTrue(range1?.contains("/20400") == true)

            state.restartAt(0L, markLastSeek = true)
            val (code2, body2, _) = httpRange(url, "bytes=0-3", 4)
            assertEquals(206, code2)
            assertEquals("INIT", body2.decodeToString())
            val (code3, body3, _) = httpRange(url, "bytes=4-103", 100)
            assertEquals(206, code3)
            assertTrue(body3.all { it == 'A'.code.toByte() })

            state.restartAt(180_000L, markLastSeek = true)
            val (code4, body4, _) = httpRange(url, "bytes=" + starts[19] + "-", 100)
            assertEquals(206, code4)
            assertTrue(body4.all { it == 'S'.code.toByte() })

            state.restartAt(67_000L, markLastSeek = true)
            val (code5, body5, _) = httpRange(url, "bytes=10000-", 100)
            assertEquals(206, code5)
            assertTrue(body5.all { it == 'G'.code.toByte() })
        } finally {
            SabrVideoProxyServer.unregister(url)
            state.close()
        }
    }

    @Test
    fun seekToTargetDoesNotRestartWhenSegmentAlreadyCached() = runBlocking {
        val initials = mutableListOf<Long>()
        val state = newState({ initialMs, _ ->
            initials += initialMs
            if (initialMs == 0L) {
                flowOf(
                    chunk(0L, "in", init = true),
                    chunk(2L, "ab", startMs = 0L, durationMs = 10_000L),
                    chunk(102L, "cd", startMs = 10_000L, durationMs = 10_000L),
                )
            } else {
                flowOf(
                    chunk(0L, "in", init = true),
                    chunk(100_000L, "ab", startMs = initialMs, durationMs = 10_000L),
                )
            }
        }, mediaSize = 200_000L, expectedDurationMs = 200_000L)
        try {
            state.startProducer(0L)
            awaitCondition { state.cachedBytes() == 6L }
            state.seekToTarget(5_000L, markLastSeek = true)
            assertEquals(listOf(0L), initials.toList())
            assertEquals(5_000L, state.lastSeekTarget())
            state.seekToTarget(67_000L, markLastSeek = true)
            awaitCondition { initials.size >= 2 }
            assertEquals(67_000L, initials[1])
        } finally {
            state.close()
        }
    }

    @Test
    fun proxyAbortsStaleResponseWhenProducerRestarts() = runBlocking {
        val segmentCount = 20
        val sizes = List(segmentCount) { 100 }
        val starts = mutableListOf<Long>()
        var offset = 4L
        for (size in sizes) {
            starts += offset
            offset += size
        }
        val state = newState({ initialMs, _ ->
            flow {
                emit(chunk(0L, "INIT", init = true))
                var index = (initialMs / 10_000L).toInt().coerceIn(0, segmentCount - 1)
                while (index < segmentCount) {
                    val marker = ('A' + index).toString().repeat(sizes[index])
                    emit(
                        chunk(
                            starts[index],
                            marker,
                            startMs = index * 10_000L,
                            durationMs = 10_000L,
                        ),
                    )
                    delay(200L)
                    index++
                }
            }
        }, mediaSize = offset, expectedDurationMs = 200_000L, allowRebase = true)
        val url = SabrVideoProxyServer.register(state)
        try {
            state.startProducer(0L)
            val reading = CompletableFuture.supplyAsync {
                val connection = URI.create(url).toURL().openConnection() as HttpURLConnection
                connection.connectTimeout = 5_000
                connection.readTimeout = 15_000
                connection.setRequestProperty("Range", "bytes=0-")
                val bytes = connection.inputStream.readBytes()
                connection.disconnect()
                bytes
            }
            delay(400L)
            state.restartAt(67_000L, markLastSeek = true)
            val aborted = try {
                val received = reading.get(5L, TimeUnit.SECONDS)
                received.size < offset.toInt()
            } catch (e: ExecutionException) {
                true
            }
            assertTrue(aborted)
        } finally {
            SabrVideoProxyServer.unregister(url)
            state.close()
        }
    }

    @Test
    fun ensureDoesNotRestartBehindForProbeBytes() = runBlocking {
        val initials = mutableListOf<Long>()
        val state = newState({ initialMs, _ ->
            initials += initialMs
            flowOf(
                chunk(0L, "in", init = true),
                chunk(100_000L, "ab", startMs = initialMs, durationMs = 10_000L),
            )
        }, mediaSize = 200_000L, expectedDurationMs = 200_000L)
        try {
            state.startProducer(96_746L)
            awaitCondition { state.cachedBytes() == 4L }
            state.updatePlaybackPosition(106_746L)
            state.ensureProducerForByte(5_000L, allowFarRestart = false)
            state.ensureProducerForByte(5_000L, allowFarRestart = true)
            assertEquals(listOf(96_746L), initials.toList())
        } finally {
            state.close()
        }
    }

    @Test
    fun closeDeletesCacheFile() = runBlocking {
        val state = newState({ _, _ ->
            flow {
                emit(chunk(0L, "hello", init = true))
                awaitCancellation()
            }
        })
        state.startProducer(0L)
        awaitCondition { state.cachedBytes() == 5L }
        val file = state.cacheFile
        assertTrue(file.exists())
        state.close()
        assertTrue(state.closed)
        assertFalse(file.exists())
    }
}
