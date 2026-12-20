package example.nucleus.discord

import example.nucleus.platform.Platform
import io.github.aakira.napier.Napier
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.Closeable
import java.io.EOFException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.SocketChannel
import java.nio.file.Files
import java.nio.file.Paths
import java.util.UUID
import kotlin.concurrent.Volatile
import kotlin.coroutines.coroutineContext

private const val TAG = "DiscordIpc"
private const val MAX_PIPE_ID = 9

/** Actividad IPC (formato YTMDesktop): type 2 = Listening, status_display_type 1 = State. */
@Serializable
data class IpcTimestamps(val start: Long? = null, val end: Long? = null)

@Serializable
data class IpcAssets(
    val large_image: String? = null,
    val large_text: String? = null,
    val large_url: String? = null,
    val small_image: String? = null,
    val small_text: String? = null,
    val small_url: String? = null,
)

@Serializable
data class IpcButton(val label: String, val url: String)

@Serializable
data class IpcActivity(
    val type: Int = 2,
    val status_display_type: Int = 1,
    val state: String? = null,
    val state_url: String? = null,
    val details: String? = null,
    val details_url: String? = null,
    val timestamps: IpcTimestamps? = null,
    val assets: IpcAssets? = null,
    val instance: Boolean = false,
    val buttons: List<IpcButton> = emptyList(),
)

@Serializable
private data class SetActivityArgs(val pid: Long, val activity: IpcActivity? = null)

@Serializable
private data class SetActivityCmd(val cmd: String = "SET_ACTIVITY", val args: SetActivityArgs, val nonce: String)

private const val OP_HANDSHAKE = 0
private const val OP_FRAME = 1
private const val OP_CLOSE = 2
private const val OP_PING = 3
private const val OP_PONG = 4

// encodeDefaults: CRÍTICO. Sin él, kotlinx omite los campos con valor por defecto
// — y `cmd: String = "SET_ACTIVITY"` es un default, así que el frame salía SIN
// comando y Discord respondía "Invalid command: undefined" (4002). El handshake
// no fallaba porque se escribe a mano, no por aquí.
private val ipcJson = Json {
    encodeDefaults = true
    explicitNulls = false
    ignoreUnknownKeys = true
}

/**
 * Cliente mínimo del IPC de Discord (pipes `discord-ipc-N`), sin nativos ni
 * dependencias: en Windows named pipes vía RandomAccessFile, en Linux/macOS
 * unix sockets del JDK. Misma técnica que YTMDesktop (GPL, ver referencia).
 */
class DiscordIpc(private val appId: String) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var loopJob: Job? = null
    private val writeMutex = Mutex()

    private val _connected = MutableStateFlow(false)
    val connected: StateFlow<Boolean> = _connected.asStateFlow()

    /** Último ERROR que Discord devolvió a un SET_ACTIVITY (null = todo aceptado). */
    private val _lastReplyError = MutableStateFlow<String?>(null)
    val lastReplyError: StateFlow<String?> = _lastReplyError.asStateFlow()

    @Volatile private var pipe: IpcPipe? = null
    @Volatile private var lastFrame: String? = null
    @Volatile private var lastSentFrame: String? = null

    fun start() {
        if (loopJob != null) return
        loopJob = scope.launch { runLoop() }
    }

    fun stop() {
        val toClose = pipe
        pipe = null
        loopJob?.cancel()
        loopJob = null
        _connected.value = false
        lastSentFrame = null
        // El cierre nunca es síncrono en el hilo llamante: en Windows,
        // raf.close() con la lectura pendiente del runLoop bloquea el hilo
        // hasta que la lectura termina (al salir, cleanUpAndExit corría en
        // el hilo de UI y el event loop de Tao quedaba congelado en close0).
        // Se cierra en IO; en la salida, el halt(0) posterior reclama el
        // handle igualmente.
        if (toClose != null) {
            scope.launch { runCatching { toClose.close() } }
        }
    }

    /** Publica o actualiza la actividad (coalesce + dedup; reintenta al reconectar). */
    suspend fun setActivity(activity: IpcActivity) {
        lastFrame = ipcJson.encodeToString(
            SetActivityCmd.serializer(),
            SetActivityCmd(
                args = SetActivityArgs(pid = ProcessHandle.current().pid(), activity = activity),
                nonce = UUID.randomUUID().toString(),
            ),
        )
        Napier.d("SEND SET_ACTIVITY: ${lastFrame?.take(600)}", tag = TAG)
        flush()
    }

    /** Retira la presencia. */
    suspend fun clearActivity() {
        lastFrame = ipcJson.encodeToString(
            SetActivityCmd.serializer(),
            SetActivityCmd(
                args = SetActivityArgs(pid = ProcessHandle.current().pid(), activity = null),
                nonce = UUID.randomUUID().toString(),
            ),
        )
        Napier.d("SEND SET_ACTIVITY (clear)", tag = TAG)
        flush()
    }

    private suspend fun flush() = writeMutex.withLock {
        val active = pipe ?: return
        val frame = lastFrame ?: return
        if (frame == lastSentFrame) return
        try {
            active.write(encodeFrame(OP_FRAME, frame))
            lastSentFrame = frame
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Napier.d("IPC write failed, will reconnect: ${e.message}", tag = TAG)
            closePipe()
        }
    }

    private suspend fun runLoop() {
        var attempt = 0
        while (coroutineContext.isActive) {
            var hadConnection = false
            for (id in 0..MAX_PIPE_ID) {
                val candidate = try {
                    openPipe(id)
                } catch (_: Exception) {
                    null
                } ?: continue
                try {
                    candidate.write(encodeFrame(OP_HANDSHAKE, """{"v":1,"client_id":"$appId"}"""))
                    if (!awaitReady(candidate)) {
                        candidate.closeQuietly()
                        continue
                    }
                    pipe = candidate
                    _connected.value = true
                    attempt = 0
                    Napier.i("IPC connected (pipe $id)", tag = TAG)
                    flush()
                    readLoop(candidate)
                    hadConnection = true
                    break
                } catch (e: CancellationException) {
                    candidate.closeQuietly()
                    throw e
                } catch (e: Exception) {
                    Napier.d("IPC pipe $id failed: ${e.message}", tag = TAG)
                    candidate.closeQuietly()
                } finally {
                    if (pipe === candidate) pipe = null
                    _connected.value = false
                    lastSentFrame = null
                }
            }
            if (hadConnection) {
                attempt = 0
                delay(5_000)
            } else {
                delay(minOf(5_000L * (1L shl attempt.coerceAtMost(3)), 60_000L))
                attempt++
            }
        }
    }

    /** Espera el READY tras el handshake; PING intermedios se responden PONG. */
    private suspend fun awaitReady(pipe: IpcPipe): Boolean = withTimeoutOrNull(5_000) {
        while (true) {
            val (op, payload) = readFrame(pipe)
            if (op == OP_PING) {
                pipe.write(encodeFrame(OP_PONG, payload))
                continue
            }
            if (op == OP_FRAME) {
                handleServerFrame(payload)
                return@withTimeoutOrNull true
            }
            if (op == OP_CLOSE) return@withTimeoutOrNull false
        }
        @Suppress("UNREACHABLE_CODE")
        false
    } == true

    private suspend fun readLoop(pipe: IpcPipe) {
        while (coroutineContext.isActive) {
            val (op, payload) = try {
                readFrame(pipe)
            } catch (e: CancellationException) {
                throw e
            } catch (_: java.net.SocketTimeoutException) {
                continue
            }
            if (op == OP_PING) {
                runCatching { pipe.write(encodeFrame(OP_PONG, payload)) }
            } else if (op == OP_CLOSE) {
                return
            } else if (op == OP_FRAME) {
                handleServerFrame(payload)
            }
        }
    }

    /**
     * Discord responde a cada SET_ACTIVITY: `evt: null` = aceptado,
     * `evt: "ERROR"` + `data: {code, message}` = rechazado. Hasta ahora
     * ignorábamos estas respuestas a ciegas; el motivo del rechazo (app
     * desconocida, payload inválido…) es el diagnóstico clave.
     */
    private fun handleServerFrame(payload: String) {
        val root = runCatching { ipcJson.parseToJsonElement(payload).jsonObject }.getOrNull() ?: return
        val evt = root["evt"]?.jsonPrimitive?.contentOrNull
        if (evt == "ERROR") {
            val data = root["data"]?.jsonObject
            val code = data?.get("code")?.jsonPrimitive?.intOrNull
            val message = data?.get("message")?.jsonPrimitive?.contentOrNull ?: "unknown error"
            val reason = "Discord ERROR $code: $message"
            Napier.w("SET_ACTIVITY rejected — $reason | raw: ${payload.take(400)}", tag = TAG)
            _lastReplyError.value = reason
        } else if (root["cmd"]?.jsonPrimitive?.contentOrNull == "SET_ACTIVITY" && evt == null) {
            if (_lastReplyError.value != null) {
                Napier.i("SET_ACTIVITY accepted", tag = TAG)
            }
            _lastReplyError.value = null
        }
    }

    private fun closePipe() {
        runCatching { pipe?.close() }
        pipe = null
        _connected.value = false
        lastSentFrame = null
    }

    private fun encodeFrame(op: Int, json: String): ByteArray {
        val body = json.encodeToByteArray()
        return ByteBuffer.allocate(8 + body.size).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(op).putInt(body.size).put(body).array()
    }

    private fun readFrame(pipe: IpcPipe): Pair<Int, String> {
        val header = ByteBuffer.wrap(pipe.readFully(8)).order(ByteOrder.LITTLE_ENDIAN)
        val op = header.int
        val length = header.int
        require(length in 0..(1024 * 1024)) { "bad IPC frame length: $length" }
        val body = pipe.readFully(length).decodeToString()
        return op to body
    }

    private fun openPipe(id: Int): IpcPipe? {
        if (Platform.isWindows) {
            return runCatching { WindowsPipe("\\\\.\\pipe\\discord-ipc-$id") }.getOrNull()
        }
        val candidates = unixSocketCandidates(id)
        for (path in candidates) {
            val channel = runCatching {
                SocketChannel.open(java.net.UnixDomainSocketAddress.of(Paths.get(path)))
            }.getOrNull() ?: continue
            channel.configureBlocking(true)
            runCatching { channel.socket().soTimeout = 5_000 }
            return UnixPipe(channel)
        }
        return null
    }

    private fun unixSocketCandidates(id: Int): List<String> {
        val runtime = System.getenv("XDG_RUNTIME_DIR")
            ?: System.getenv("TMPDIR") ?: System.getenv("TMP") ?: System.getenv("TEMP") ?: "/tmp"
        val prefix = runtime.trimEnd('/')
        val paths = mutableListOf<String>()
        if (Files.isDirectory(Paths.get("$prefix/snap.discord"))) {
            paths += "$prefix/snap.discord/discord-ipc-$id"
        }
        if (Files.isDirectory(Paths.get("$prefix/app/com.discordapp.Discord"))) {
            paths += "$prefix/app/com.discordapp.Discord/discord-ipc-$id"
        }
        paths += "$prefix/discord-ipc-$id"
        // macOS y runtimes sin XDG caen a /tmp.
        if (prefix != "/tmp") paths += "/tmp/discord-ipc-$id"
        return paths.distinct()
    }

    private interface IpcPipe : Closeable {
        fun write(bytes: ByteArray)
        fun readFully(n: Int): ByteArray
        fun closeQuietly() = runCatching { close() }
    }

    private class WindowsPipe(path: String) : IpcPipe {
        private val raf = RandomAccessFile(path, "rw")
        override fun write(bytes: ByteArray) = raf.write(bytes)
        override fun readFully(n: Int): ByteArray {
            val buf = ByteArray(n)
            var off = 0
            while (off < n) {
                val r = raf.read(buf, off, n - off)
                if (r < 0) throw EOFException("pipe closed")
                off += r
            }
            return buf
        }
        override fun close() = raf.close()
    }

    private class UnixPipe(private val channel: SocketChannel) : IpcPipe {
        override fun write(bytes: ByteArray) {
            var buf = ByteBuffer.wrap(bytes)
            while (buf.hasRemaining()) channel.write(buf)
        }
        override fun readFully(n: Int): ByteArray {
            val buf = ByteBuffer.allocate(n)
            while (buf.hasRemaining()) {
                if (channel.read(buf) < 0) throw EOFException("socket closed")
            }
            return buf.array()
        }
        override fun close() = channel.close()
    }
}
