package example.nucleus.player

import com.metrolist.innertube.models.response.PlayerResponse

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
