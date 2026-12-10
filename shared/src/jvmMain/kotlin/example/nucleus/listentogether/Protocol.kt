@file:OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)

package example.nucleus.listentogether

import kotlinx.serialization.Serializable
import kotlinx.serialization.protobuf.ProtoNumber

/**
 * Protocolo de red de Escuchar Juntos — adaptado del `listentogether.proto` de Metrolist
 * (github.com/MetrolistGroup/metroproto). Los números de campo DEBEN coincidir con el proto
 * para mantener compatibilidad binaria con el servidor de retransmisión meowery
 * (y con los clientes de Metrolist).
 *
 * Serializado con kotlinx-serialization-protobuf en lugar de clases generadas por protoc,
 * por lo que las anotaciones `@ProtoNumber` a continuación son la fuente de verdad
 * para la compatibilidad en red.
 */

/** Etiquetas de tipo de mensaje transportadas en el [Envelope]. */
object MessageTypes {
    // Cliente -> Servidor
    const val CREATE_ROOM = "create_room"
    const val JOIN_ROOM = "join_room"
    const val LEAVE_ROOM = "leave_room"
    const val APPROVE_JOIN = "approve_join"
    const val REJECT_JOIN = "reject_join"
    const val PLAYBACK_ACTION = "playback_action"
    const val BUFFER_READY = "buffer_ready"
    const val KICK_USER = "kick_user"
    const val TRANSFER_HOST = "transfer_host"
    const val PING = "ping"
    const val REQUEST_SYNC = "request_sync"
    const val RECONNECT = "reconnect"
    const val SUGGEST_TRACK = "suggest_track"
    const val APPROVE_SUGGESTION = "approve_suggestion"
    const val REJECT_SUGGESTION = "reject_suggestion"
    const val CLIENT_CAPABILITIES = "client_capabilities"

    // Servidor -> Cliente
    const val ROOM_CREATED = "room_created"
    const val JOIN_REQUEST = "join_request"
    const val JOIN_APPROVED = "join_approved"
    const val JOIN_REJECTED = "join_rejected"
    const val USER_JOINED = "user_joined"
    const val USER_LEFT = "user_left"
    const val SYNC_PLAYBACK = "sync_playback"
    const val BUFFER_WAIT = "buffer_wait"
    const val BUFFER_COMPLETE = "buffer_complete"
    const val ERROR = "error"
    const val PONG = "pong"
    const val HOST_CHANGED = "host_changed"
    const val KICKED = "kicked"
    const val SYNC_STATE = "sync_state"
    const val RECONNECTED = "reconnected"
    const val USER_RECONNECTED = "user_reconnected"
    const val USER_DISCONNECTED = "user_disconnected"
    const val SUGGESTION_RECEIVED = "suggestion_received"
    const val SUGGESTION_APPROVED = "suggestion_approved"
    const val SUGGESTION_REJECTED = "suggestion_rejected"
    const val SERVER_CAPABILITIES = "server_capabilities"
    const val ACK = "ack"
    const val SERVER_RESTARTING = "server_restarting"
    const val SUGGESTION_SUBMITTED = "suggestion_submitted"
}

/**
 * Features de protocolo opcionales (paridad con Metrolist/metroproto): el cliente las
 * anuncia en ClientCapabilities y el servidor solo envía mensajes de una feature
 * a quien la anuncia. Solo se listan las que este cliente realmente implementa.
 */
object ProtocolFeatures {
    const val REQUEST_ID = "request_id"
    const val ORIGIN_TAG = "origin_tag"
    const val DRIFT_REPORT = "drift_report"
    const val DESYNC_CANARY = "desync_canary"
    const val SERVER_RESTARTING = "server_restarting"
    const val SUGGESTION_ACK = "suggestion_ack"
    const val REPLACE_QUEUE = "replace_queue"
    const val HOST_SEQUENCE = "host_sequence"
    const val TRACK_REVISION = "track_revision"

    val supported = listOf(
        REQUEST_ID, ORIGIN_TAG, DRIFT_REPORT, DESYNC_CANARY, SERVER_RESTARTING,
        SUGGESTION_ACK, REPLACE_QUEUE, HOST_SEQUENCE, TRACK_REVISION,
    )
}

/** Verbos de acción de reproducción transportados en [PlaybackActionPayload.action]. */
object PlaybackActions {
    const val PLAY = "play"
    const val PAUSE = "pause"
    const val SEEK = "seek"
    const val SKIP_NEXT = "skip_next"
    const val SKIP_PREV = "skip_prev"
    const val CHANGE_TRACK = "change_track"
    const val QUEUE_ADD = "queue_add"
    const val QUEUE_REMOVE = "queue_remove"
    const val QUEUE_CLEAR = "queue_clear"
    const val SYNC_QUEUE = "sync_queue"
    const val SET_VOLUME = "set_volume"
}

/** Frame de nivel superior: cada mensaje binario de WebSocket es un [Envelope] codificado. */
@Serializable
data class Envelope(
    @ProtoNumber(1) val type: String = "",
    @ProtoNumber(2) val payload: ByteArray = ByteArray(0),
    @ProtoNumber(3) val compressed: Boolean = false,
    @ProtoNumber(4) val requestId: ULong = 0uL,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is Envelope) return false
        return type == other.type && compressed == other.compressed && requestId == other.requestId && payload.contentEquals(other.payload)
    }

    override fun hashCode(): Int = (((type.hashCode() * 31 + payload.contentHashCode()) * 31 + compressed.hashCode()) * 31 + requestId.hashCode())
}

@Serializable
data class TrackInfo(
    @ProtoNumber(1) val id: String = "",
    @ProtoNumber(2) val title: String = "",
    @ProtoNumber(3) val artist: String = "",
    @ProtoNumber(4) val album: String = "",
    @ProtoNumber(5) val duration: Long = 0L, // milisegundos
    @ProtoNumber(6) val thumbnail: String = "",
    @ProtoNumber(7) val suggestedBy: String = "",
)

@Serializable
data class UserInfo(
    @ProtoNumber(1) val userId: String = "",
    @ProtoNumber(2) val username: String = "",
    @ProtoNumber(3) val isHost: Boolean = false,
    @ProtoNumber(4) val isConnected: Boolean = true,
)

@Serializable
data class RoomState(
    @ProtoNumber(1) val roomCode: String = "",
    @ProtoNumber(2) val hostId: String = "",
    @ProtoNumber(3) val users: List<UserInfo> = emptyList(),
    @ProtoNumber(4) val currentTrack: TrackInfo? = null,
    @ProtoNumber(5) val isPlaying: Boolean = false,
    @ProtoNumber(6) val position: Long = 0L,
    @ProtoNumber(7) val lastUpdate: Long = 0L,
    @ProtoNumber(8) val volume: Float = 1f,
    @ProtoNumber(9) val queue: List<TrackInfo> = emptyList(),
    @ProtoNumber(10) val revision: ULong = 0uL,
    @ProtoNumber(11) val queueTitle: String = "",
)

// ---- Payloads Cliente -> Servidor ----

@Serializable
data class CreateRoomPayload(
    @ProtoNumber(1) val username: String = "",
)

@Serializable
data class JoinRoomPayload(
    @ProtoNumber(1) val roomCode: String = "",
    @ProtoNumber(2) val username: String = "",
)

@Serializable
data class ApproveJoinPayload(
    @ProtoNumber(1) val userId: String = "",
)

@Serializable
data class RejectJoinPayload(
    @ProtoNumber(1) val userId: String = "",
    @ProtoNumber(2) val reason: String = "",
)

@Serializable
data class PlaybackActionPayload(
    @ProtoNumber(1) val action: String = "",
    @ProtoNumber(2) val trackId: String = "",
    @ProtoNumber(3) val position: Long = 0L,
    @ProtoNumber(4) val trackInfo: TrackInfo? = null,
    @ProtoNumber(5) val insertNext: Boolean = false,
    @ProtoNumber(6) val queue: List<TrackInfo> = emptyList(),
    @ProtoNumber(7) val queueTitle: String = "",
    @ProtoNumber(8) val volume: Float = 1f,
    @ProtoNumber(9) val serverTime: Long = 0L,
    @ProtoNumber(10) val revision: ULong = 0uL,
    @ProtoNumber(11) val capturedAtServerTime: Long = 0L,
    @ProtoNumber(12) val replaceQueue: Boolean = false,
    @ProtoNumber(13) val originUserId: String = "",
    @ProtoNumber(14) val hostSequence: ULong = 0uL,
)

@Serializable
data class BufferReadyPayload(
    @ProtoNumber(1) val trackId: String = "",
    @ProtoNumber(2) val trackRevision: ULong = 0uL,
)

@Serializable
data class KickUserPayload(
    @ProtoNumber(1) val userId: String = "",
    @ProtoNumber(2) val reason: String = "",
)

@Serializable
data class TransferHostPayload(
    @ProtoNumber(1) val newHostId: String = "",
)

@Serializable
data class ReconnectPayload(
    @ProtoNumber(1) val sessionToken: String = "",
)

// ---- Payloads Servidor -> Cliente ----

@Serializable
data class RoomCreatedPayload(
    @ProtoNumber(1) val roomCode: String = "",
    @ProtoNumber(2) val userId: String = "",
    @ProtoNumber(3) val sessionToken: String = "",
)

@Serializable
data class JoinRequestPayload(
    @ProtoNumber(1) val userId: String = "",
    @ProtoNumber(2) val username: String = "",
)

@Serializable
data class JoinApprovedPayload(
    @ProtoNumber(1) val roomCode: String = "",
    @ProtoNumber(2) val userId: String = "",
    @ProtoNumber(3) val sessionToken: String = "",
    @ProtoNumber(4) val state: RoomState = RoomState(),
)

@Serializable
data class JoinRejectedPayload(
    @ProtoNumber(1) val reason: String = "",
)

@Serializable
data class UserJoinedPayload(
    @ProtoNumber(1) val userId: String = "",
    @ProtoNumber(2) val username: String = "",
)

@Serializable
data class UserLeftPayload(
    @ProtoNumber(1) val userId: String = "",
    @ProtoNumber(2) val username: String = "",
)

@Serializable
data class BufferWaitPayload(
    @ProtoNumber(1) val trackId: String = "",
    @ProtoNumber(2) val waitingFor: List<String> = emptyList(),
)

@Serializable
data class BufferCompletePayload(
    @ProtoNumber(1) val trackId: String = "",
)

@Serializable
data class ErrorPayload(
    @ProtoNumber(1) val code: String = "",
    @ProtoNumber(2) val message: String = "",
)

@Serializable
data class HostChangedPayload(
    @ProtoNumber(1) val newHostId: String = "",
    @ProtoNumber(2) val newHostName: String = "",
)

@Serializable
data class KickedPayload(
    @ProtoNumber(1) val reason: String = "",
)

@Serializable
data class SyncStatePayload(
    @ProtoNumber(1) val currentTrack: TrackInfo? = null,
    @ProtoNumber(2) val isPlaying: Boolean = false,
    @ProtoNumber(3) val position: Long = 0L,
    @ProtoNumber(4) val lastUpdate: Long = 0L,
    @ProtoNumber(5) val queue: List<TrackInfo> = emptyList(),
    @ProtoNumber(6) val volume: Float = 1f,
    @ProtoNumber(7) val revision: ULong = 0uL,
    @ProtoNumber(8) val queueTitle: String = "",
)

@Serializable
data class ReconnectedPayload(
    @ProtoNumber(1) val roomCode: String = "",
    @ProtoNumber(2) val userId: String = "",
    @ProtoNumber(3) val state: RoomState = RoomState(),
    @ProtoNumber(4) val isHost: Boolean = false,
)

@Serializable
data class UserReconnectedPayload(
    @ProtoNumber(1) val userId: String = "",
    @ProtoNumber(2) val username: String = "",
)

@Serializable
data class UserDisconnectedPayload(
    @ProtoNumber(1) val userId: String = "",
    @ProtoNumber(2) val username: String = "",
)


@Serializable
data class PingPayload(
    @ProtoNumber(1) val clientTime: Long = 0L,
    @ProtoNumber(2) val sequence: ULong = 0uL,
    @ProtoNumber(3) val hasPosition: Boolean = false,
    @ProtoNumber(4) val trackId: String = "",
    @ProtoNumber(5) val position: Long = 0L,
    @ProtoNumber(6) val positionCapturedAtServerTime: Long = 0L,
    @ProtoNumber(7) val hasStateHash: Boolean = false,
    @ProtoNumber(8) val stateHash: UInt = 0u,
)

@Serializable
data class PongPayload(
    @ProtoNumber(1) val clientTime: Long = 0L,
    @ProtoNumber(2) val serverReceiveTime: Long = 0L,
    @ProtoNumber(3) val serverSendTime: Long = 0L,
    @ProtoNumber(4) val sequence: ULong = 0uL,
    @ProtoNumber(5) val driftValid: Boolean = false,
    @ProtoNumber(6) val driftMs: Long = 0L,
    @ProtoNumber(7) val stateMismatch: Boolean = false,
)

@Serializable
data class ClientCapabilitiesPayload(
    @ProtoNumber(1) val supportsProtobuf: Boolean = true,
    @ProtoNumber(2) val supportsCompression: Boolean = false,
    @ProtoNumber(3) val clientVersion: String = "",
    @ProtoNumber(4) val features: List<String> = emptyList(),
)

@Serializable
data class ServerCapabilitiesPayload(
    @ProtoNumber(1) val supportsProtobuf: Boolean = false,
    @ProtoNumber(2) val supportsCompression: Boolean = false,
    @ProtoNumber(3) val serverVersion: String = "",
    @ProtoNumber(4) val features: List<String> = emptyList(),
    @ProtoNumber(5) val canHost: Boolean = false,
)

@Serializable
data class ServerRestartingPayload(
    @ProtoNumber(1) val etaMs: Long = 0L,
    @ProtoNumber(2) val reason: String = "",
)

@Serializable
data class SuggestTrackPayload(
    @ProtoNumber(1) val trackInfo: TrackInfo? = null,
)

@Serializable
data class ApproveSuggestionPayload(
    @ProtoNumber(1) val suggestionId: String = "",
)

@Serializable
data class RejectSuggestionPayload(
    @ProtoNumber(1) val suggestionId: String = "",
    @ProtoNumber(2) val reason: String = "",
)

@Serializable
data class SuggestionReceivedPayload(
    @ProtoNumber(1) val suggestionId: String = "",
    @ProtoNumber(2) val fromUserId: String = "",
    @ProtoNumber(3) val fromUsername: String = "",
    @ProtoNumber(4) val trackInfo: TrackInfo? = null,
)

@Serializable
data class SuggestionApprovedPayload(
    @ProtoNumber(1) val suggestionId: String = "",
    @ProtoNumber(2) val trackInfo: TrackInfo? = null,
)

@Serializable
data class SuggestionRejectedPayload(
    @ProtoNumber(1) val suggestionId: String = "",
    @ProtoNumber(2) val reason: String = "",
)

@Serializable
data class SuggestionSubmittedPayload(
    @ProtoNumber(1) val suggestionId: String = "",
    @ProtoNumber(2) val trackInfo: TrackInfo? = null,
)
