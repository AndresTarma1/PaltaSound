package example.nucleus.player

import example.nucleus.innertube.models.response.PlayerResponse

/**
 * Resultado de un intento de resolución con un cliente: nombre y desenlace
 * en texto corto ("resuelto", "sin respuesta: …", "omitido: …").
 */
data class ClientAttempt(
    val clientName: String,
    val outcome: String,
)

data class PlaybackData(
    val audioConfig: PlayerResponse.PlayerConfig.AudioConfig?,
    val videoDetails: PlayerResponse.VideoDetails?,
    val playbackTracking: PlayerResponse.PlaybackTracking?,
    val format: PlayerResponse.StreamingData.Format,
    val streamUrl: String,
    val streamExpiresInSeconds: Int,
    val clientName: String = "unknown",
    val clientAttempts: List<ClientAttempt> = emptyList(),
    val isLive: Boolean = false,
)

/**
 * Vídeo resuelto por la misma cadena de clientes/ PoToken/cookies que la
 * reproducción de audio. Puede venir con pistas separadas (adaptive: vídeo +
 * audio) o como un único stream muxido.
 */
data class ResolvedVideoPlayback(
    val videoUrl: String,
    val audioUrl: String?,
    val muxed: Boolean,
    val clientName: String,
    val title: String? = null,
)
