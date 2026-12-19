package example.nucleus.player

import com.metrolist.innertubex.sabr.SabrChunk
import com.metrolist.innertubex.sabr.SabrProtocolException
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import io.github.aakira.napier.Napier
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.net.InetSocketAddress
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.max
import kotlin.math.min

/**
 * Estado en disco de un stream SABR (vídeo o audio) compartido entre el productor
 * en background y el proxy HTTP local que sirve rangos a mpv.
 *
 * Los bytes se escriben en un fichero temporal en su posición absoluta
 * ([SabrChunk.startRange]); se permiten huecos entre rangos. Las lecturas esperan
 * a que el rango pedido esté cacheado, así que mpv puede empezar a reproducir en
 * cuanto llega el segmento inicial, sin esperar a la descarga completa.
 */
class SabrVideoFetchState(
    val label: String,
    val mimeType: String,
    val mediaSize: Long?,
    val expectedDurationMs: Long,
    val allowRebase: Boolean = false,
    private val seekPrerollMs: Long = 0L,
    private val externalPositionMs: () -> Long = { 0L },
    private val streamFactory: (initialPlayerTimeMs: Long, playbackPositionMs: () -> Long) -> Flow<SabrChunk>,
    tempDirectory: File = File(System.getProperty("java.io.tmpdir")),
) {
    val cacheFile: File = File.createTempFile("paltasound-sabr-" + label + "-", ".media", tempDirectory)
    private val raf = RandomAccessFile(cacheFile, "rw")
    private val lock = Any()
    private val ranges = mutableListOf<LongRange>()
    private val segmentMarks = mutableListOf<SegmentMark>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    data class SegmentMark(
        val startByte: Long,
        val endByte: Long,
        val startMs: Long,
        val endMs: Long,
    )

    @Volatile
    var closed: Boolean = false
        private set

    @Volatile
    var failure: Throwable? = null
        private set

    @Volatile
    var completed: Boolean = false
        private set

    @Volatile
    private var producerGeneration = 0L

    private var producer: Job? = null
    private var producerInitialPlayerTimeMs = 0L

    @Volatile
    private var pendingSeekTargetMs: Long? = null

    /** Aviso para que el proxy cierre las respuestas de la generación anterior. */
    @Volatile
    var onProducerGenerationChanged: (() -> Unit)? = null

    @Volatile
    private var lastSeekTargetMs: Long? = null

    @Volatile
    private var initEndByte: Long? = null

    @Volatile
    private var playbackPositionMs: Long = runCatching { externalPositionMs() }.getOrDefault(0L).coerceAtLeast(0L)

    @Volatile
    private var receivedMedia: Boolean = false

    val activeRequests = AtomicInteger(0)
    val lastAccessMs = AtomicLong(System.currentTimeMillis())

    fun startProducer(initialPlayerTimeMs: Long) {
        synchronized(lock) {
            if (closed) return
            startProducerLocked(initialPlayerTimeMs.coerceAtLeast(0L))
        }
    }

    private fun startProducerLocked(initialPlayerTimeMs: Long) {
        producerGeneration++
        val generation = producerGeneration
        producerInitialPlayerTimeMs = initialPlayerTimeMs
        Napier.i(
            "[SabrVideo] productor " + label + " desde " + initialPlayerTimeMs +
                "ms gen=" + generation,
        )
        completed = false
        failure = null
        producer?.cancel()
        val generationCallback = onProducerGenerationChanged
        if (generationCallback != null) {
            Thread {
                runCatching { generationCallback() }
            }.apply { isDaemon = true }.start()
        }
        producer = scope.launch {
            try {
                streamFactory(initialPlayerTimeMs) { currentPlaybackPosition() }.collect { chunk ->
                    append(generation, chunk)
                }
                synchronized(lock) {
                    if (!closed && producerGeneration == generation) {
                        completed = true
                                            }
                }
            } catch (e: CancellationException) {
                synchronized(lock) {
                    if (!closed && producerGeneration == generation) {
                        failure = e
                        completed = true
                                            }
                }
                throw e
            } catch (t: Throwable) {
                synchronized(lock) {
                    if (!closed && producerGeneration == generation) {
                        failure = t
                        completed = true
                                            }
                }
                Napier.w("[SabrVideo] productor " + label + " falló: " + t.message)
            }
        }
    }

    fun currentPlaybackPosition(): Long {
        val external = runCatching { externalPositionMs() }.getOrDefault(0L).coerceAtLeast(0L)
        return max(playbackPositionMs, external)
    }

    fun updatePlaybackPosition(positionMs: Long) {
        val target = positionMs.coerceAtLeast(0L)
        synchronized(lock) {
            playbackPositionMs = target
                    }
    }

    /**
     * Asegura que haya un productor camino de [position] cuando el rango pedido no
     * está cacheado: si el productor actual quedó atrás, se reinicia cerca del
     * destino estimado. Solo debe llamarse al abrir un rango nuevo, no en cada
     * lectura secuencial.
     */
    fun restartAt(timeMs: Long, markLastSeek: Boolean = false) {
        synchronized(lock) {
            if (closed) return
            val target = timeMs.coerceAtLeast(0L)
            pendingSeekTargetMs = target
            if (markLastSeek) lastSeekTargetMs = target
            startProducerLocked(target)
        }
    }

    fun lastSeekTarget(): Long? = lastSeekTargetMs

    fun producerGenerationSnapshot(): Long = producerGeneration

    /**
     * Seek de UI sin reinventar el trabajo: marca el destino y solo reinicia el
     * productor si el segmento destino no está cacheado ni el productor va en
     * camino a él. Reiniciar siempre cancelaba la descarga en curso y el
     * segmento tardaba más en llegar.
     */
    fun seekToTarget(timeMs: Long, markLastSeek: Boolean = false) {
        synchronized(lock) {
            if (closed) return
            val target = timeMs.coerceAtLeast(0L)
            pendingSeekTargetMs = target
            if (markLastSeek) lastSeekTargetMs = target
            val covering = segmentMarks.firstOrNull { target >= it.startMs && target < it.endMs }
            if (covering != null) {
                pendingSeekTargetMs = null
                return
            }
            val frontierMs = segmentMarks.maxOfOrNull { it.endMs } ?: target
            val headingThere = producer?.isActive == true &&
                producerInitialPlayerTimeMs <= target &&
                target - frontierMs <= SEEK_RESTART_THRESHOLD_MS
            if (!headingThere) startProducerLocked(target)
        }
    }

    fun consumeLastSeekTarget(): Long? = synchronized(lock) {
        val target = lastSeekTargetMs
        lastSeekTargetMs = null
        target
    }

    fun segmentCoveringTime(timeMs: Long): SegmentMark? = synchronized(lock) {
        segmentMarks.firstOrNull { timeMs >= it.startMs && timeMs < it.endMs }
    }

    fun initSegmentEndByte(): Long? = initEndByte

    /** Fin del tramo contiguo de segmentos cacheados que cubre [fromMs]. */
    fun bufferedEndTimeMs(fromMs: Long): Long = synchronized(lock) {
        var end = fromMs.coerceAtLeast(0L)
        var progressed = true
        while (progressed) {
            progressed = false
            for (mark in segmentMarks) {
                if (mark.startMs <= end && mark.endMs > end) {
                    end = mark.endMs
                    progressed = true
                }
            }
        }
        end
    }

    fun ensureProducerForByte(position: Long, allowFarRestart: Boolean = true) {
        if (position < 0L) return
        synchronized(lock) {
            if (closed || cachedEndAtLocked(position) != null) return
            if (failure is SabrProtocolException) return
            val pendingTarget = pendingSeekTargetMs
            val active = producer?.isActive == true
            // El seek de UI ya puso al productor camino del tiempo exacto: no
            // dejar que la estimación por byte de mpv lo desvíe hasta que el
            // segmento que cubre ese tiempo haya llegado (ahí se limpia).
            if (active && pendingTarget != null && producerInitialPlayerTimeMs == pendingTarget) {
                return
            }
            val targetMs = estimateTimeForByteLocked(position)
            // Las lecturas de sondeo/índice del demuxer a bytes tempranos no deben
            // reiniciar hacia atrás a un productor que ya va camino del destino:
            // solo se reinicia hacia atrás si el destino estimado está cerca de
            // la posición actual o del seek pendiente.
            val nearCurrent = pendingTarget?.let {
                kotlin.math.abs(targetMs - it) <= SEEK_RESTART_THRESHOLD_MS
            } == true || targetMs >= currentPlaybackPosition() - SEEK_RESTART_THRESHOLD_MS
            if (!active) {
                if (pendingTarget != null || nearCurrent ||
                    targetMs - producerInitialPlayerTimeMs >= SEEK_RESTART_THRESHOLD_MS
                ) {
                    startProducerLocked(pendingTarget ?: targetMs)
                }
                return
            }
            val behindProducer =
                targetMs < producerInitialPlayerTimeMs - SEEK_BACK_TOLERANCE_MS
            val aheadFar = allowFarRestart &&
                targetMs - producerInitialPlayerTimeMs >= SEEK_RESTART_THRESHOLD_MS
            val shouldRestart = (behindProducer && nearCurrent) ||
                aheadFar ||
                (completed && nearCurrent)
            if (shouldRestart) {
                Napier.i(
                    "[SabrVideo] " + label + " seek byte=" + position +
                        " destino~" + targetMs + "ms (productor en " +
                        producerInitialPlayerTimeMs + "ms)",
                )
                startProducerLocked(targetMs)
            }
        }
    }

    private fun estimateTimeForByteLocked(position: Long): Long {
        val globalEstimate = when {
            position <= 0L -> 0L
            mediaSize != null && mediaSize > 0L && expectedDurationMs > 0L ->
                position * expectedDurationMs / mediaSize
            else -> currentPlaybackPosition()
        }
        val estimated = estimateFromSegmentsLocked(position) ?: globalEstimate
        return (estimated - seekPrerollMs).coerceAtLeast(0L)
    }

    /**
     * Estima el tiempo de un byte con el mapa real de segmentos recibidos: dentro
     * de un segmento se interpola con su bitrate; fuera de lo cacheado se extrapola
     * desde el segmento vecino. La proporción global del fichero se desvía mucho
     * en vídeo VBR (saltos de decenas de segundos).
     */
    private fun estimateFromSegmentsLocked(position: Long): Long? {
        if (segmentMarks.isEmpty()) return null

        fun bytesPerMs(mark: SegmentMark): Double =
            (mark.endByte - mark.startByte).toDouble() /
                max(1L, mark.endMs - mark.startMs).toDouble()

        fun timeAt(mark: SegmentMark, byte: Long): Long =
            mark.startMs + ((byte - mark.startByte).toDouble() / bytesPerMs(mark)).toLong()

        val containing = segmentMarks.firstOrNull { position >= it.startByte && position < it.endByte }
        if (containing != null) return timeAt(containing, position).coerceAtLeast(0L)
        val before = segmentMarks.lastOrNull { it.endByte <= position }
        val after = segmentMarks.firstOrNull { it.startByte > position }
        return when {
            before != null && after != null -> {
                val fromBefore = timeAt(before, position)
                val fromAfter = timeAt(after, position)
                if (position - before.endByte <= after.startByte - position) fromBefore else fromAfter
            }
            before != null -> timeAt(before, position)
            after != null -> timeAt(after, position)
            else -> null
        }?.coerceAtLeast(0L)
    }

    fun cachedEndAt(position: Long): Long? = synchronized(lock) { cachedEndAtLocked(position) }

    private fun cachedEndAtLocked(position: Long): Long? =
        ranges.firstOrNull { position in it }?.let { it.last + 1L }

    fun hasFirstMedia(): Boolean = synchronized(lock) {
        receivedMedia && cachedEndAtLocked(0L) != null
    }

    fun cachedBytes(): Long = synchronized(lock) {
        ranges.sumOf { it.last - it.first + 1L }
    }

    suspend fun awaitFirstMedia(timeoutMs: Long): Boolean =
        withTimeoutOrNull(timeoutMs) {
            while (!hasFirstMedia()) {
                if (closed || failure != null) return@withTimeoutOrNull false
                delay(FIRST_MEDIA_POLL_MS)
            }
            true
        } ?: false

    fun readSlice(start: Long, length: Int): ByteArray {
        require(length >= 0)
        val buffer = ByteArray(length)
        if (length == 0) return buffer
        synchronized(lock) {
            if (closed) throw IOException("SABR stream cerrado")
            raf.seek(start)
            raf.readFully(buffer, 0, length)
        }
        return buffer
    }

    fun touch() {
        lastAccessMs.set(System.currentTimeMillis())
    }

    fun close() {
        synchronized(lock) {
            if (closed) return
            closed = true
            completed = true
                    }
        producer?.cancel()
        scope.cancel()
        synchronized(lock) {
            runCatching { raf.close() }
            if (!runCatching { cacheFile.delete() }.getOrDefault(false)) {
                cacheFile.deleteOnExit()
            }
        }
    }

    private fun append(generation: Long, chunk: SabrChunk) {
        if (chunk.data.isEmpty()) return
        val endExclusive = chunk.endRangeExclusive
        synchronized(lock) {
            if (closed || producerGeneration != generation) return
            if (mediaSize != null && endExclusive > mediaSize) {
                throw IOException("SABR " + label + " supera el tamaño declarado")
            }
            validateOverlapLocked(chunk)
            raf.seek(chunk.startRange)
            raf.write(chunk.data)
            ranges.addMergedRange(chunk.startRange, endExclusive)
            if (chunk.isInitialization) initEndByte = endExclusive
            if (!chunk.isInitialization) {
                receivedMedia = true
                val startMs = chunk.startMs
                val durationMs = chunk.durationMs
                if (startMs != null && durationMs != null && startMs >= 0L && durationMs > 0L) {
                    segmentMarks.removeAll { it.startByte == chunk.startRange }
                    segmentMarks.add(
                        SegmentMark(
                            startByte = chunk.startRange,
                            endByte = endExclusive,
                            startMs = startMs,
                            endMs = startMs + durationMs,
                        ),
                    )
                    segmentMarks.sortBy { it.startByte }
                    val pending = pendingSeekTargetMs
                    if (pending != null && startMs <= pending && pending < startMs + durationMs) {
                        Napier.i("[SabrVideo] " + label + " segmento destino " + pending + "ms listo")
                        pendingSeekTargetMs = null
                    }
                }
            }
            if (mediaSize != null && (cachedEndAtLocked(0L) ?: 0L) >= mediaSize) {
                completed = true
            }
                    }
    }

    private fun validateOverlapLocked(chunk: SabrChunk) {
        val start = chunk.startRange
        val endExclusive = chunk.endRangeExclusive
        val buffer = ByteArray(64 * 1024)
        for (range in ranges) {
            val overlapStart = max(start, range.first)
            val overlapEnd = min(endExclusive, range.last + 1L)
            if (overlapStart >= overlapEnd) continue
            var compared = overlapStart
            while (compared < overlapEnd) {
                val count = min(minOf(buffer.size.toLong(), overlapEnd - compared), Long.MAX_VALUE).toInt()
                raf.seek(compared)
                raf.readFully(buffer, 0, count)
                val chunkOffset = (compared - start).toInt()
                for (i in 0 until count) {
                    if (buffer[i] != chunk.data[chunkOffset + i]) {
                        throw IOException("SABR " + label + ": byte distinto al ya cacheado en " + (compared + i))
                    }
                }
                compared += count
            }
        }
    }

    companion object {
        const val SEEK_RESTART_THRESHOLD_MS = 15_000L
        const val SEEK_BACK_TOLERANCE_MS = 1_000L
        private const val FIRST_MEDIA_POLL_MS = 100L
    }
}

private fun MutableList<LongRange>.addMergedRange(start: Long, endExclusive: Long) {
    if (endExclusive <= start) return
    add(start until endExclusive)
    sortBy { it.first }
    val merged = mutableListOf<LongRange>()
    for (range in this) {
        val previous = merged.lastOrNull()
        if (previous != null && range.first <= previous.last + 1L) {
            merged[merged.lastIndex] = previous.first..maxOf(previous.last, range.last)
        } else {
            merged.add(range)
        }
    }
    clear()
    addAll(merged)
}

/** Sesión SABR de vídeo completa: dos streams en disco más sus URLs de proxy. */
class SabrStreamSession(
    val videoState: SabrVideoFetchState,
    val audioState: SabrVideoFetchState,
    val durationMs: Long,
) {
    @Volatile
    private var registeredVideoUrl: String? = null

    @Volatile
    private var registeredAudioUrl: String? = null

    @Volatile
    private var closed: Boolean = false

    @Synchronized
    fun register(): Pair<String, String> {
        check(!closed) { "Sesión SABR cerrada" }
        val videoUrl = registeredVideoUrl ?: SabrVideoProxyServer.register(videoState).also { registeredVideoUrl = it }
        val audioUrl = registeredAudioUrl ?: SabrVideoProxyServer.register(audioState).also { registeredAudioUrl = it }
        return videoUrl to audioUrl
    }

    suspend fun awaitReady(timeoutMs: Long): Boolean =
        withTimeoutOrNull(timeoutMs) {
            while (!(videoState.hasFirstMedia() && audioState.hasFirstMedia())) {
                if (videoState.closed || audioState.closed ||
                    videoState.failure != null || audioState.failure != null
                ) {
                    return@withTimeoutOrNull false
                }
                delay(100L)
            }
            true
        } ?: false

    fun updatePlaybackPosition(positionMs: Long) {
        videoState.updatePlaybackPosition(positionMs)
        audioState.updatePlaybackPosition(positionMs)
    }

    fun seekTo(positionMs: Long) {
        val target = positionMs.coerceAtLeast(0L)
        videoState.seekToTarget(target, markLastSeek = true)
        audioState.seekToTarget((target - 10_000L).coerceAtLeast(0L))
        updatePlaybackPosition(target)
    }

    fun bufferedEndTimeMs(positionMs: Long): Long =
        minOf(videoState.bufferedEndTimeMs(positionMs), audioState.bufferedEndTimeMs(positionMs))

    fun cachedBytes(): Long = videoState.cachedBytes() + audioState.cachedBytes()

    fun totalBytes(): Long =
        (videoState.mediaSize ?: 0L) + (audioState.mediaSize ?: 0L)

    @Synchronized
    fun close() {
        if (closed) return
        closed = true
        registeredVideoUrl?.let(SabrVideoProxyServer::unregister)
        registeredAudioUrl?.let(SabrVideoProxyServer::unregister)
        registeredVideoUrl = null
        registeredAudioUrl = null
        videoState.close()
        audioState.close()
    }
}

/**
 * Proxy HTTP en loopback para los streams SABR de vídeo. Sirve rangos del fichero
 * en crecimiento: espera a que el productor tenga la zona pedida y, si el rango es
 * nuevo y lejano, le pide reanudar cerca del destino. mpv lo consume como una URL
 * HTTP normal con soporte de Range.
 */
object SabrVideoProxyServer {
    private const val FIRST_BYTE_TIMEOUT_MS = 60_000L
    private const val POLL_MS = 100L
    private const val READ_BUFFER_BYTES = 1024 * 1024

    private val sessions = ConcurrentHashMap<String, SabrVideoFetchState>()
    private val activeExchanges = ConcurrentHashMap<String, MutableSet<HttpExchange>>()

    @Volatile
    private var server: HttpServer? = null

    @Volatile
    private var port: Int = 0

    fun register(state: SabrVideoFetchState): String {
        val id = UUID.randomUUID().toString().replace("-", "")
        sessions[id] = state
        activeExchanges[id] = ConcurrentHashMap.newKeySet()
        state.onProducerGenerationChanged = {
            activeExchanges[id]?.forEach { exchange -> runCatching { exchange.close() } }
        }
        ensureStarted()
        return "http://127.0.0.1:" + port + "/sabr-video/" + id
    }

    fun unregister(urlOrId: String?) {
        if (urlOrId.isNullOrBlank()) return
        val id = urlOrId.substringAfterLast("/").substringBefore("?")
        activeExchanges.remove(id)
        sessions.remove(id)?.close()
    }

    private fun ensureStarted() {
        if (server != null) return
        synchronized(this) {
            if (server != null) return
            val s = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
            s.createContext("/sabr-video", ::handle)
            s.executor = Executors.newCachedThreadPool { r ->
                Thread(r, "sabr-video-proxy").apply { isDaemon = true }
            }
            s.start()
            port = s.address.port
            server = s
        }
    }

    private fun handle(exchange: HttpExchange) {
        var servedState: SabrVideoFetchState? = null
        try {
            val id = exchange.requestURI.path.removePrefix("/sabr-video/").substringBefore("/")
            val state = sessions[id]
            if (state == null) {
                exchange.sendResponseHeaders(404, -1)
                return
            }
            servedState = state
            activeExchanges[id]?.add(exchange)
            state.activeRequests.incrementAndGet()
            state.touch()
            val length = state.mediaSize
            if (exchange.requestMethod.equals("HEAD", ignoreCase = true)) {
                sendHeaders(exchange, state, 0L, length, 200, length ?: 0L)
                return
            }
            val range = parseRange(exchange.requestHeaders.getFirst("Range"))
            val start = range?.first ?: 0L
            if (length != null && start >= length) {
                exchange.responseHeaders.set("Content-Range", "bytes */" + length)
                exchange.sendResponseHeaders(416, -1)
                return
            }
            val target = if (length == null) {
                range?.second
            } else {
                minOf(range?.second ?: length, length)
            }
            runBlocking {
                serve(exchange, state, start, target, length, range != null)
            }
        } catch (e: Exception) {
            Napier.w("[SabrVideo] proxy error: " + e.message)
            runCatching { exchange.close() }
        } finally {
            val servedId = exchange.requestURI.path.removePrefix("/sabr-video/").substringBefore("/")
            activeExchanges[servedId]?.remove(exchange)
            servedState?.activeRequests?.decrementAndGet()
            runCatching { exchange.close() }
        }
    }

    private suspend fun serve(
        exchange: HttpExchange,
        state: SabrVideoFetchState,
        start: Long,
        target: Long?,
        length: Long?,
        isRangeRequest: Boolean,
    ) {
        if (target != null && target <= start) {
            exchange.sendResponseHeaders(416, -1)
            return
        }
        Napier.d("[SabrVideo] " + state.label + " range start=" + start + " target=" + target)
        val startGeneration = state.producerGenerationSnapshot()
        var sourceStart = start
        var effectiveLength = length
        var effectiveTarget = target
        val openToEnd = target == null || (length != null && target >= length)
        val lastSeek = if (state.allowRebase) state.lastSeekTarget() else null
        if (lastSeek != null && openToEnd && start >= (state.initSegmentEndByte() ?: 0L)) {
            val covering = withTimeoutOrNull(FIRST_BYTE_TIMEOUT_MS) {
                var mark = state.segmentCoveringTime(lastSeek)
                while (mark == null) {
                    if (state.closed || state.failure != null ||
                        state.producerGenerationSnapshot() != startGeneration
                    ) {
                        break
                    }
                    delay(POLL_MS)
                    mark = state.segmentCoveringTime(lastSeek)
                }
                mark
            }
            if (covering != null) {
                state.consumeLastSeekTarget()
                if (covering.startByte != start && length != null) {
                    sourceStart = covering.startByte
                    effectiveLength = start + (length - covering.startByte)
                    effectiveTarget = effectiveLength
                    Napier.i(
                        "[SabrVideo] " + state.label + " rebase seek=" + lastSeek +
                            " byte=" + start + " -> segmento en " + covering.startByte,
                    )
                }
            }
        }
        // Esperar a que el rango pedido esté cacheado antes de comprometer headers.
        // ensureProducerForByte en este punto cubre el seek a una zona aún no bajada.
        val firstEnd = withTimeoutOrNull(FIRST_BYTE_TIMEOUT_MS) {
            var end = state.cachedEndAt(sourceStart)
            while (end == null) {
                if (state.closed || state.failure != null || state.completed ||
                    state.producerGenerationSnapshot() != startGeneration
                ) {
                    break
                }
                state.ensureProducerForByte(sourceStart)
                delay(POLL_MS)
                end = state.cachedEndAt(sourceStart)
            }
            end
        }
        if (firstEnd == null) {
            exchange.sendResponseHeaders(502, -1)
            return
        }
        val code = if (isRangeRequest && effectiveLength != null) 206 else 200
        val declaredLength = if (effectiveLength != null && effectiveTarget != null) {
            (effectiveTarget - start).coerceAtLeast(0L)
        } else {
            null
        }
        sendHeaders(exchange, state, start, effectiveLength, code, declaredLength ?: 0L)
        try {
            exchange.responseBody.use { out ->
                var sourcePos = sourceStart
                var served = 0L
                var lastGapEnsurePos = -1L
                while (declaredLength == null || served < declaredLength) {
                    // Si el productor cambió (seek), esta respuesta es de la
                    // generación anterior: abortar para que el demuxer se
                    // desbloquee y pida el rango nuevo.
                    if (state.producerGenerationSnapshot() != startGeneration) break
                    val availableEnd = state.cachedEndAt(sourcePos)
                    if (availableEnd == null) {
                        if (state.closed || state.failure != null || state.completed) break
                        if (sourcePos != lastGapEnsurePos) {
                            state.ensureProducerForByte(sourcePos, allowFarRestart = false)
                            lastGapEnsurePos = sourcePos
                        }
                        delay(POLL_MS)
                        continue
                    }
                    val remaining = if (declaredLength != null) declaredLength - served else Long.MAX_VALUE
                    val toRead = minOf(
                        minOf(availableEnd - sourcePos, remaining),
                        READ_BUFFER_BYTES.toLong(),
                    ).toInt()
                    if (toRead <= 0) break
                    val bytes = state.readSlice(sourcePos, toRead)
                    out.write(bytes)
                    sourcePos += bytes.size
                    served += bytes.size
                    state.touch()
                }
                out.flush()
            }
        } catch (_: Exception) {
            // Cliente desconectado (seek o stop de mpv).
        }
    }

    private fun sendHeaders(
        exchange: HttpExchange,
        state: SabrVideoFetchState,
        start: Long,
        length: Long?,
        code: Int,
        responseLength: Long,
    ) {
        val h = exchange.responseHeaders
        h.set("Content-Type", state.mimeType.ifBlank { "video/mp4" })
        h.set("Accept-Ranges", "bytes")
        if (code == 206 && length != null && responseLength > 0L) {
            h.set("Content-Range", "bytes " + start + "-" + (start + responseLength - 1L) + "/" + length)
            exchange.sendResponseHeaders(206, responseLength)
        } else if (responseLength > 0L) {
            exchange.sendResponseHeaders(code, responseLength)
        } else {
            exchange.sendResponseHeaders(code, 0L)
        }
    }

    private fun parseRange(header: String?): Pair<Long, Long?>? {
        if (header.isNullOrBlank()) return null
        val spec = header.trim().removePrefix("bytes=").substringBefore(",").trim()
        val dash = spec.indexOf('-')
        if (dash < 0) return null
        val start = spec.substring(0, dash).toLongOrNull() ?: return null
        val endText = spec.substring(dash + 1).trim()
        val endExclusive = endText.toLongOrNull()?.let { it + 1L }
        return start to endExclusive
    }
}
