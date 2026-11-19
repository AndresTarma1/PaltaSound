package example.nucleus.discord

import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

internal data class DiscordPlaybackUpdate(
    val keepConnected: Boolean,
    val songId: String?,
    val activity: DiscordActivity?,
)

/**
 * Mantiene el gateway conectado solo mientras hay algo que publicar.
 * (En Metrolist la condición también incluía "ajustes visibles"; aquí la
 * actividad de reproducción es la única fuente.)
 */
internal suspend fun maintainDiscordPlaybackSession(
    updates: Flow<DiscordPlaybackUpdate>,
    connect: () -> Unit,
    disconnect: suspend () -> Unit,
    publish: (DiscordPlaybackUpdate) -> Unit,
) {
    var connected = false
    try {
        updates.collect { update ->
            if (update.keepConnected) {
                if (!connected) {
                    connect()
                    connected = true
                }
                publish(update)
            } else if (connected) {
                disconnect()
                connected = false
            }
        }
    } finally {
        if (connected) withContext(NonCancellable) { disconnect() }
    }
}
