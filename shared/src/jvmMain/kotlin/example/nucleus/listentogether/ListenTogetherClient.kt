package example.nucleus.listentogether

import io.github.aakira.napier.Napier
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.websocket.DefaultClientWebSocketSession
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.client.plugins.websocket.webSocket
import io.ktor.client.request.header
import io.ktor.websocket.Frame
import io.ktor.websocket.close
import io.ktor.websocket.readBytes
import io.ktor.websocket.readReason
import io.ktor.websocket.readText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class ConnectionState { DISCONNECTED, CONNECTING, CONNECTED, RECONNECTING, ERROR }

enum class RoomRole { HOST, GUEST, NONE }

/** Eventos emitidos por el cliente para que el manager/la UI reaccionen. */
sealed class ListenTogetherEvent {
    data class Connected(val userId: String) : ListenTogetherEvent()
    data object Disconnected : ListenTogetherEvent()
    data class ConnectionError(val error: String) : ListenTogetherEvent()
    data class Reconnecting(val attempt: Int, val maxAttempts: Int) : ListenTogetherEvent()
    data class Reconnected(val roomCode: String, val state: RoomState, val isHost: Boolean) : ListenTogetherEvent()

    data class RoomCreated(val roomCode: String, val userId: String) : ListenTogetherEvent()
    data class JoinRequestReceived(val userId: String, val username: String) : ListenTogetherEvent()
    data class JoinApproved(val roomCode: String, val userId: String, val state: RoomState) : ListenTogetherEvent()
    data class JoinRejected(val reason: String) : ListenTogetherEvent()
    data class UserJoined(val userId: String, val username: String) : ListenTogetherEvent()
    data class UserLeft(val userId: String, val username: String) : ListenTogetherEvent()

    data class PlaybackSync(val action: PlaybackActionPayload) : ListenTogetherEvent()
    data class BufferWait(val trackId: String, val waitingFor: List<String>) : ListenTogetherEvent()
    data class BufferComplete(val trackId: String) : ListenTogetherEvent()
    data class SyncStateReceived(val state: SyncStatePayload) : ListenTogetherEvent()

    data class HostChanged(val newHostId: String, val newHostName: String) : ListenTogetherEvent()
    data class Kicked(val reason: String) : ListenTogetherEvent()
    data class Error(val code: String, val message: String) : ListenTogetherEvent()
    data class UserReconnected(val username: String) : ListenTogetherEvent()
    data class UserDisconnected(val username: String) : ListenTogetherEvent()
    data class ServerCapabilitiesReceived(val caps: ServerCapabilitiesPayload) : ListenTogetherEvent()
    data class ServerRestartingReceived(val etaMs: Long, val reason: String) : ListenTogetherEvent()
    data class SuggestionReceived(val suggestion: SuggestionReceivedPayload) : ListenTogetherEvent()
    data class SuggestionApproved(val suggestionId: String, val track: TrackInfo?) : ListenTogetherEvent()
    data class SuggestionRejected(val suggestionId: String, val reason: String) : ListenTogetherEvent()
    data class SuggestionSubmitted(val suggestionId: String, val track: TrackInfo?) : ListenTogetherEvent()
    data class PongReceived(val pong: PongPayload) : ListenTogetherEvent()
}

/** Foto de reproducción que el manager aporta para el ping (deriva + canary de Metrolist). */
data class PingSnapshot(
    val trackId: String,
    val positionMs: Long,
    val capturedAtServerTime: Long,
    val stateHash: UInt,
)

/**
 * DNS con respaldo DoH: si el DNS del sistema no resuelve el servidor LT
 * (UnknownHostException transitorio), se pregunta a Google/Cloudflare.
 */
private object FallbackDns : okhttp3.Dns {
    private val http = java.net.http.HttpClient.newHttpClient()

    override fun lookup(hostname: String): List<java.net.InetAddress> {
        try {
            return okhttp3.Dns.SYSTEM.lookup(hostname)
        } catch (e: Exception) {
            val ips = queryDoh(hostname)
            if (ips.isNotEmpty()) return ips.map { java.net.InetAddress.getByName(it) }
            throw e
        }
    }

    private fun queryDoh(hostname: String): List<String> {
        val endpoints = listOf(
            "https://dns.google/resolve?name=$hostname&type=A",
            "https://cloudflare-dns.com/dns-query?name=$hostname&type=A",
        )
        for (url in endpoints) {
            try {
                val req = java.net.http.HttpRequest.newBuilder(java.net.URI.create(url))
                    .header("Accept", "application/dns-json")
                    .GET()
                    .build()
                val resp = http.send(req, java.net.http.HttpResponse.BodyHandlers.ofString())
                val matches = Regex("\"data\"\\s*:\\s*\"([0-9.]+)\"")
                    .findAll(resp.body())
                    .map { it.groupValues[1] }
                    .toList()
                if (matches.isNotEmpty()) return matches
            } catch (_: Exception) {
            }
        }
        return emptyList()
    }
}

private sealed class PendingAction {
    data class CreateRoom(val username: String) : PendingAction()
    data class JoinRoom(val roomCode: String, val username: String) : PendingAction()
}

/**
 * Cliente WebSocket para el protocolo Listen Together — un puerto ktor/CIO del
 * `ListenTogetherClient` de Metrolist. Maneja la conexión, el ciclo de vida de la sala y el
 * despacho de mensajes; el puente de reproducción está en [ListenTogetherManager].
 */
class ListenTogetherClient(
    private val serverUrlProvider: () -> String = { ListenTogetherServers.defaultServerUrl },
) {
    companion object {
        private const val TAG = "[LT-Client]"
        private const val MAX_RECONNECT_ATTEMPTS = 5
        private const val PING_INTERVAL_MS = 25_000L
    }

    private val codec = MessageCodec()
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    private val httpClient = HttpClient(OkHttp) {
        install(WebSockets) { pingIntervalMillis = 20_000 }
        engine {
            preconfigured = okhttp3.OkHttpClient.Builder().dns(FallbackDns).build()
        }
    }

    private var connectionJob: Job? = null
    private var pingJob: Job? = null
    private var outgoingChannel: Channel<ByteArray>? = null
    private var session: DefaultClientWebSocketSession? = null

    private var pendingAction: PendingAction? = null
    private var reconnectAttempts = 0
    private var explicitlyDisconnected = false

    // Información de sesión persistida en memoria (suficiente para recuperarse de un fallo de red dentro de una ejecución).
    private var sessionToken: String? = null
    private var storedRoomCode: String? = null
    private var storedUsername: String? = null

    private val _connectionState = MutableStateFlow(ConnectionState.DISCONNECTED)
    val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private val _roomState = MutableStateFlow<RoomState?>(null)
    val roomState: StateFlow<RoomState?> = _roomState.asStateFlow()

    private val _role = MutableStateFlow(RoomRole.NONE)
    val role: StateFlow<RoomRole> = _role.asStateFlow()

    private val _userId = MutableStateFlow<String?>(null)
    val userId: StateFlow<String?> = _userId.asStateFlow()

    private val _pendingJoinRequests = MutableStateFlow<List<JoinRequestPayload>>(emptyList())
    val pendingJoinRequests: StateFlow<List<JoinRequestPayload>> = _pendingJoinRequests.asStateFlow()

    private val _serverCapabilities = MutableStateFlow<ServerCapabilitiesPayload?>(null)
    val serverCapabilities: StateFlow<ServerCapabilitiesPayload?> = _serverCapabilities.asStateFlow()

    private val _pendingSuggestions = MutableStateFlow<List<SuggestionReceivedPayload>>(emptyList())
    val pendingSuggestions: StateFlow<List<SuggestionReceivedPayload>> = _pendingSuggestions.asStateFlow()

    private val _events = MutableSharedFlow<ListenTogetherEvent>(extraBufferCapacity = 64)
    val events: SharedFlow<ListenTogetherEvent> = _events.asSharedFlow()

    val isInRoom: Boolean get() = _roomState.value != null
    val isHost: Boolean get() = _role.value == RoomRole.HOST

    /** URL personalizada (Ajustes); null/vacía = preestablecida. La fija la UI. */
    @Volatile var customServerUrl: String? = null

    /** Aporta la foto para el ping con deriva/canary; la conecta el manager. */
    @Volatile var pingSnapshotProvider: (() -> PingSnapshot?)? = null

    private var requestSeq = 0L
    private var pingSeq = 0L
    private var lastRevision: ULong = 0uL
    @Volatile private var reconnectDelayOverrideMs: Long = 0L

    // ---- Conexión ----

    fun connect() {
        if (_connectionState.value == ConnectionState.CONNECTED || _connectionState.value == ConnectionState.CONNECTING) {
            return
        }
        explicitlyDisconnected = false
        _connectionState.value = ConnectionState.CONNECTING
        val url = customServerUrl?.takeIf { it.isNotBlank() } ?: serverUrlProvider()
        Napier.i("$TAG Connecting to $url")

        connectionJob = scope.launch {
            try {
                httpClient.webSocket(
                    urlString = url,
                    request = { header("User-Agent", "MusicPlayer") },
                ) {
                    Napier.i("$TAG WebSocket OPEN")
                    session = this
                    val out = Channel<ByteArray>(Channel.UNLIMITED)
                    outgoingChannel = out
                    _connectionState.value = ConnectionState.CONNECTED
                    reconnectAttempts = 0
                    startPing()
                    onConnected()

                    val writer = launch {
                        for (bytes in out) {
                            try {
                                send(Frame.Binary(true, bytes))
                            } catch (e: Exception) {
                                Napier.e("$TAG Failed to send frame", e)
                            }
                        }
                    }
                    try {
                        for (frame in incoming) {
                            when (frame) {
                                is Frame.Binary -> handleMessage(frame.readBytes())
                                is Frame.Text -> Napier.w("$TAG Unexpected TEXT frame: ${frame.readText()}")
                                is Frame.Close -> Napier.i("$TAG Close frame: ${frame.readReason()}")
                                else -> Napier.d("$TAG Frame: ${frame.frameType}")
                            }
                        }
                    } finally {
                        writer.cancel()
                    }
                }
                Napier.i("$TAG WebSocket session ended")
            } catch (e: Exception) {
                Napier.e("$TAG Connection failure: ${e.message}", e)
                scope.launch { _events.emit(ListenTogetherEvent.ConnectionError(e.message ?: "unknown")) }
            } finally {
                handleDisconnect()
            }
        }
    }

    private fun onConnected() {
        // Handshake de capacidades (primer mensaje, como Metrolist): el servidor
        // responde con SERVER_CAPABILITIES y solo nos manda features anunciadas.
        send(
            MessageTypes.CLIENT_CAPABILITIES,
            ClientCapabilitiesPayload(
                supportsProtobuf = true,
                supportsCompression = true,
                clientVersion = "PaltaSound/1.0",
                features = ProtocolFeatures.supported,
            ),
        )
        scope.launch { _events.emit(ListenTogetherEvent.Connected(_userId.value ?: "")) }
        val token = sessionToken
        val room = storedRoomCode
        if (token != null && room != null) {
            Napier.i("$TAG Attempting session reconnect to $room")
            send(MessageTypes.RECONNECT, ReconnectPayload(token))
        } else {
            executePendingAction()
        }
    }

    private fun executePendingAction() {
        val action = pendingAction ?: return
        pendingAction = null
        when (action) {
            is PendingAction.CreateRoom -> send(MessageTypes.CREATE_ROOM, CreateRoomPayload(action.username))
            is PendingAction.JoinRoom ->
                send(MessageTypes.JOIN_ROOM, JoinRoomPayload(action.roomCode.uppercase(), action.username))
        }
    }

    private fun handleDisconnect() {
        stopPing()
        outgoingChannel?.close()
        outgoingChannel = null
        session = null
        if (explicitlyDisconnected) {
            _connectionState.value = ConnectionState.DISCONNECTED
            return
        }
        // Reconexión automática si aún tenemos una sesión que recuperar.
        if ((sessionToken != null || pendingAction != null) && reconnectAttempts < MAX_RECONNECT_ATTEMPTS) {
            reconnectAttempts++
            _connectionState.value = ConnectionState.RECONNECTING
            scope.launch {
                _events.emit(ListenTogetherEvent.Reconnecting(reconnectAttempts, MAX_RECONNECT_ATTEMPTS))
                val waitMs = reconnectDelayOverrideMs.takeIf { it > 0L } ?: (1000L * reconnectAttempts)
                reconnectDelayOverrideMs = 0L
                delay(waitMs)
                if (!explicitlyDisconnected) connect()
            }
        } else {
            _connectionState.value = ConnectionState.DISCONNECTED
            scope.launch { _events.emit(ListenTogetherEvent.Disconnected) }
        }
    }

    fun disconnect() {
        explicitlyDisconnected = true
        stopPing()
        scope.launch { runCatching { session?.close() } }
        connectionJob?.cancel()
        outgoingChannel?.close()
        outgoingChannel = null
        session = null
        sessionToken = null
        storedRoomCode = null
        storedUsername = null
        pendingAction = null
        _roomState.value = null
        _role.value = RoomRole.NONE
        _pendingJoinRequests.value = emptyList()
        _pendingSuggestions.value = emptyList()
        _connectionState.value = ConnectionState.DISCONNECTED
    }

    private fun startPing() {
        stopPing()
        pingJob = scope.launch {
            while (isActive) {
                delay(PING_INTERVAL_MS)
                val snap = pingSnapshotProvider?.invoke()
                send(
                    MessageTypes.PING,
                    PingPayload(
                        clientTime = System.currentTimeMillis(),
                        sequence = (++pingSeq).toULong(),
                        hasPosition = snap != null,
                        trackId = snap?.trackId ?: "",
                        position = snap?.positionMs ?: 0L,
                        positionCapturedAtServerTime = snap?.capturedAtServerTime ?: 0L,
                        hasStateHash = snap != null,
                        stateHash = snap?.stateHash ?: 0u,
                    ),
                )
            }
        }
    }

    private fun stopPing() {
        pingJob?.cancel()
        pingJob = null
    }

    // ---- Envío ----

    @Synchronized
    private fun nextRequestId(): ULong {
        requestSeq++
        return requestSeq.toULong()
    }

    /** Filtro de revisiones de sala (paridad Metrolist): descarta broadcasts viejos. */
    @Synchronized
    private fun acceptRevision(revision: ULong): Boolean {
        if (revision == 0uL) return true
        if (revision < lastRevision) return false
        if (revision > lastRevision) lastRevision = revision
        return true
    }

    private inline fun <reified T> send(type: String, payload: T?) {
        try {
            val bytes = codec.encode(type, payload, nextRequestId())
            val result = outgoingChannel?.trySend(bytes)
            if (result?.isSuccess == true) Napier.d("$TAG Sent $type (${bytes.size}B)")
            else Napier.w("$TAG Could not enqueue $type (not connected?)")
        } catch (e: Exception) {
            Napier.e("$TAG Error encoding $type", e)
        }
    }

    // ---- API pública de salas ----

    fun createRoom(username: String) {
        sessionToken = null
        storedRoomCode = null
        storedUsername = username
        if (_connectionState.value == ConnectionState.CONNECTED) {
            send(MessageTypes.CREATE_ROOM, CreateRoomPayload(username))
        } else {
            pendingAction = PendingAction.CreateRoom(username)
            connect()
        }
    }

    fun joinRoom(roomCode: String, username: String) {
        sessionToken = null
        storedUsername = username
        if (_connectionState.value == ConnectionState.CONNECTED) {
            send(MessageTypes.JOIN_ROOM, JoinRoomPayload(roomCode.uppercase(), username))
        } else {
            pendingAction = PendingAction.JoinRoom(roomCode, username)
            connect()
        }
    }

    fun leaveRoom() {
        send<Unit>(MessageTypes.LEAVE_ROOM, null)
        disconnect()
    }

    fun approveJoin(userId: String) {
        send(MessageTypes.APPROVE_JOIN, ApproveJoinPayload(userId))
        _pendingJoinRequests.value = _pendingJoinRequests.value.filterNot { it.userId == userId }
    }

    fun rejectJoin(userId: String, reason: String? = null) {
        send(MessageTypes.REJECT_JOIN, RejectJoinPayload(userId, reason ?: ""))
        _pendingJoinRequests.value = _pendingJoinRequests.value.filterNot { it.userId == userId }
    }

    fun kickUser(userId: String, reason: String? = null) {
        send(MessageTypes.KICK_USER, KickUserPayload(userId, reason ?: ""))
    }

    fun transferHost(newHostId: String) {
        send(MessageTypes.TRANSFER_HOST, TransferHostPayload(newHostId))
    }

    fun requestSync() {
        send<Unit>(MessageTypes.REQUEST_SYNC, null)
    }

    fun sendBufferReady(trackId: String, revision: ULong = 0uL) {
        send(MessageTypes.BUFFER_READY, BufferReadyPayload(trackId, revision))
    }

    fun suggestTrack(track: TrackInfo) {
        send(MessageTypes.SUGGEST_TRACK, SuggestTrackPayload(track))
    }

    fun approveSuggestion(suggestionId: String) {
        send(MessageTypes.APPROVE_SUGGESTION, ApproveSuggestionPayload(suggestionId))
        _pendingSuggestions.value = _pendingSuggestions.value.filterNot { it.suggestionId == suggestionId }
    }

    fun rejectSuggestion(suggestionId: String, reason: String? = null) {
        send(MessageTypes.REJECT_SUGGESTION, RejectSuggestionPayload(suggestionId, reason ?: ""))
        _pendingSuggestions.value = _pendingSuggestions.value.filterNot { it.suggestionId == suggestionId }
    }

    fun sendPlaybackAction(
        action: String,
        trackId: String? = null,
        position: Long? = null,
        trackInfo: TrackInfo? = null,
        queue: List<TrackInfo>? = null,
        queueTitle: String? = null,
        insertNext: Boolean? = null,
        volume: Float? = null,
        hostSequence: ULong = 0uL,
        replaceQueue: Boolean = false,
    ) {
        send(
            MessageTypes.PLAYBACK_ACTION,
            PlaybackActionPayload(
                action = action,
                trackId = trackId ?: "",
                position = position ?: 0L,
                trackInfo = trackInfo,
                insertNext = insertNext ?: false,
                queue = queue ?: emptyList(),
                queueTitle = queueTitle ?: "",
                volume = volume ?: 1f,
                replaceQueue = replaceQueue,
                hostSequence = hostSequence,
            ),
        )
    }

    // ---- Recepción ----

    private fun handleMessage(data: ByteArray) {
        try {
            val (type, payloadBytes) = codec.decode(data)
            Napier.d("$TAG Received message type=$type (${payloadBytes.size}B)")
            when (type) {
                MessageTypes.PONG -> {
                    val p = codec.decodePayload(type, payloadBytes) as? PongPayload
                    if (p != null) emit(ListenTogetherEvent.PongReceived(p))
                }
                MessageTypes.ROOM_CREATED -> {
                    val p = codec.decodePayload(type, payloadBytes) as? RoomCreatedPayload ?: return
                    sessionToken = p.sessionToken
                    storedRoomCode = p.roomCode
                    _userId.value = p.userId
                    _role.value = RoomRole.HOST
                    _roomState.value = RoomState(
                        roomCode = p.roomCode,
                        hostId = p.userId,
                        users = listOf(UserInfo(p.userId, storedUsername ?: "Host", isHost = true)),
                        isPlaying = false,
                        position = 0L,
                        lastUpdate = System.currentTimeMillis(),
                    )
                    emit(ListenTogetherEvent.RoomCreated(p.roomCode, p.userId))
                }
                MessageTypes.JOIN_REQUEST -> {
                    val p = codec.decodePayload(type, payloadBytes) as? JoinRequestPayload ?: return
                    _pendingJoinRequests.value = _pendingJoinRequests.value + p
                    emit(ListenTogetherEvent.JoinRequestReceived(p.userId, p.username))
                }
                MessageTypes.JOIN_APPROVED -> {
                    val p = codec.decodePayload(type, payloadBytes) as? JoinApprovedPayload ?: return
                    sessionToken = p.sessionToken
                    storedRoomCode = p.roomCode
                    _userId.value = p.userId
                    _role.value = RoomRole.GUEST
                    _roomState.value = p.state
                    emit(ListenTogetherEvent.JoinApproved(p.roomCode, p.userId, p.state))
                }
                MessageTypes.JOIN_REJECTED -> {
                    val p = codec.decodePayload(type, payloadBytes) as? JoinRejectedPayload ?: return
                    emit(ListenTogetherEvent.JoinRejected(p.reason))
                }
                MessageTypes.USER_JOINED -> {
                    val p = codec.decodePayload(type, payloadBytes) as? UserJoinedPayload ?: return
                    _roomState.value = _roomState.value?.let { rs ->
                        if (rs.users.any { it.userId == p.userId }) rs
                        else rs.copy(users = rs.users + UserInfo(p.userId, p.username, isHost = false))
                    }
                    emit(ListenTogetherEvent.UserJoined(p.userId, p.username))
                }
                MessageTypes.USER_LEFT -> {
                    val p = codec.decodePayload(type, payloadBytes) as? UserLeftPayload ?: return
                    _roomState.value = _roomState.value?.let { rs ->
                        rs.copy(users = rs.users.filterNot { it.userId == p.userId })
                    }
                    emit(ListenTogetherEvent.UserLeft(p.userId, p.username))
                }
                MessageTypes.SYNC_PLAYBACK -> {
                    val p = codec.decodePayload(type, payloadBytes) as? PlaybackActionPayload ?: return
                    if (!acceptRevision(p.revision)) {
                        Napier.d("$TAG Stale playback revision ${p.revision} (last $lastRevision)")
                        return
                    }
                    // Mantener el estado local de la sala al día para que el manager pueda
                    // reconciliar al invitado si se desvía de la pista del host.
                    _roomState.value = _roomState.value?.let { rs ->
                        when (p.action) {
                            PlaybackActions.PLAY -> rs.copy(
                                isPlaying = true,
                                position = p.position,
                                lastUpdate = System.currentTimeMillis(),
                            )
                            PlaybackActions.PAUSE -> rs.copy(
                                isPlaying = false,
                                position = p.position,
                                lastUpdate = System.currentTimeMillis(),
                            )
                            PlaybackActions.SEEK -> rs.copy(
                                position = p.position,
                                lastUpdate = System.currentTimeMillis(),
                            )
                            PlaybackActions.CHANGE_TRACK -> rs.copy(
                                currentTrack = p.trackInfo,
                                isPlaying = false,
                                position = 0,
                                revision = p.revision,
                                queue = p.queue,
                                lastUpdate = System.currentTimeMillis(),
                            )
                            PlaybackActions.SYNC_QUEUE -> rs.copy(queue = p.queue)
                            else -> rs
                        }
                    }
                    emit(ListenTogetherEvent.PlaybackSync(p))
                }
                MessageTypes.BUFFER_WAIT -> {
                    val p = codec.decodePayload(type, payloadBytes) as? BufferWaitPayload ?: return
                    emit(ListenTogetherEvent.BufferWait(p.trackId, p.waitingFor))
                }
                MessageTypes.BUFFER_COMPLETE -> {
                    val p = codec.decodePayload(type, payloadBytes) as? BufferCompletePayload ?: return
                    emit(ListenTogetherEvent.BufferComplete(p.trackId))
                }
                MessageTypes.SYNC_STATE -> {
                    val p = codec.decodePayload(type, payloadBytes) as? SyncStatePayload ?: return
                    if (!acceptRevision(p.revision)) return
                    _roomState.value = _roomState.value?.copy(
                        currentTrack = p.currentTrack,
                        isPlaying = p.isPlaying,
                        position = p.position,
                        lastUpdate = p.lastUpdate,
                        queue = p.queue,
                        volume = p.volume,
                        revision = p.revision,
                        queueTitle = p.queueTitle,
                    )
                    emit(ListenTogetherEvent.SyncStateReceived(p))
                }
                MessageTypes.HOST_CHANGED -> {
                    val p = codec.decodePayload(type, payloadBytes) as? HostChangedPayload ?: return
                    _role.value = if (p.newHostId == _userId.value) RoomRole.HOST else RoomRole.GUEST
                    val currentState = _roomState.value
                    _roomState.value = currentState?.copy(
                        hostId = p.newHostId,
                        users = currentState.users.map { it.copy(isHost = it.userId == p.newHostId) },
                    )
                    emit(ListenTogetherEvent.HostChanged(p.newHostId, p.newHostName))
                }
                MessageTypes.KICKED -> {
                    val p = codec.decodePayload(type, payloadBytes) as? KickedPayload ?: return
                    emit(ListenTogetherEvent.Kicked(p.reason))
                    disconnect()
                }
                MessageTypes.ERROR -> {
                    val p = codec.decodePayload(type, payloadBytes) as? ErrorPayload ?: return
                    emit(ListenTogetherEvent.Error(p.code, p.message))
                }
                MessageTypes.RECONNECTED -> {
                    val p = codec.decodePayload(type, payloadBytes) as? ReconnectedPayload ?: return
                    storedRoomCode = p.roomCode
                    _userId.value = p.userId
                    _role.value = if (p.isHost) RoomRole.HOST else RoomRole.GUEST
                    _roomState.value = p.state
                    emit(ListenTogetherEvent.Reconnected(p.roomCode, p.state, p.isHost))
                }
                MessageTypes.USER_RECONNECTED -> {
                    val p = codec.decodePayload(type, payloadBytes) as? UserReconnectedPayload ?: return
                    emit(ListenTogetherEvent.UserReconnected(p.username))
                }
                MessageTypes.USER_DISCONNECTED -> {
                    val p = codec.decodePayload(type, payloadBytes) as? UserDisconnectedPayload ?: return
                    emit(ListenTogetherEvent.UserDisconnected(p.username))
                }
                MessageTypes.SERVER_CAPABILITIES -> {
                    val p = codec.decodePayload(type, payloadBytes) as? ServerCapabilitiesPayload ?: return
                    _serverCapabilities.value = p
                    Napier.i("$TAG Server caps: version=${p.serverVersion} canHost=${p.canHost} features=${p.features}")
                    emit(ListenTogetherEvent.ServerCapabilitiesReceived(p))
                }
                MessageTypes.SERVER_RESTARTING -> {
                    val p = codec.decodePayload(type, payloadBytes) as? ServerRestartingPayload ?: return
                    reconnectDelayOverrideMs = (p.etaMs.coerceIn(0L, 60_000L) + (0..1000).random())
                    Napier.w("$TAG Server restarting (eta=${p.etaMs}ms): ${p.reason}")
                    emit(ListenTogetherEvent.ServerRestartingReceived(p.etaMs, p.reason))
                }
                MessageTypes.ACK -> Napier.d("$TAG ACK received")
                MessageTypes.SUGGESTION_RECEIVED -> {
                    val p = codec.decodePayload(type, payloadBytes) as? SuggestionReceivedPayload ?: return
                    _pendingSuggestions.value = _pendingSuggestions.value + p
                    emit(ListenTogetherEvent.SuggestionReceived(p))
                }
                MessageTypes.SUGGESTION_APPROVED -> {
                    val p = codec.decodePayload(type, payloadBytes) as? SuggestionApprovedPayload ?: return
                    _pendingSuggestions.value = _pendingSuggestions.value.filterNot { it.suggestionId == p.suggestionId }
                    emit(ListenTogetherEvent.SuggestionApproved(p.suggestionId, p.trackInfo))
                }
                MessageTypes.SUGGESTION_REJECTED -> {
                    val p = codec.decodePayload(type, payloadBytes) as? SuggestionRejectedPayload ?: return
                    _pendingSuggestions.value = _pendingSuggestions.value.filterNot { it.suggestionId == p.suggestionId }
                    emit(ListenTogetherEvent.SuggestionRejected(p.suggestionId, p.reason))
                }
                MessageTypes.SUGGESTION_SUBMITTED -> {
                    val p = codec.decodePayload(type, payloadBytes) as? SuggestionSubmittedPayload ?: return
                    emit(ListenTogetherEvent.SuggestionSubmitted(p.suggestionId, p.trackInfo))
                }
                else -> Napier.w("$TAG Unknown message type: $type")
            }
        } catch (e: Exception) {
            Napier.e("$TAG Error parsing message", e)
        }
    }

    private fun emit(event: ListenTogetherEvent) {
        scope.launch { _events.emit(event) }
    }
}
