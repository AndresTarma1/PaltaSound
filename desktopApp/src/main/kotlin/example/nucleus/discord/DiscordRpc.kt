package example.nucleus.discord

import example.nucleus.data.repository.UserPreferencesRepository
import io.github.aakira.napier.Napier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

private const val TAG = "DiscordIpc"

/**
 * Presencia vía IPC local contra el cliente de Discord, identificado como una
 * app ya existente ([DiscordDefaults.IPC_APP_ID], "YouTube Music" de
 * YTMDesktop): sin OAuth, sin login, sin tokens y sin Client ID propio.
 *
 * El manager arranca/para el transporte según el interruptor de ajustes y
 * publica la última actividad al (re)conectar.
 */
class DiscordRpc(prefs: UserPreferencesRepository) {
    private val prefs = prefs

    enum class Status { Disconnected, Connected }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val ipc = DiscordIpc(DiscordDefaults.IPC_APP_ID)
    private var watchJob: Job? = null

    val status: StateFlow<Status> = ipc.connected.map { if (it) Status.Connected else Status.Disconnected }
        .toStateFlow(Status.Disconnected)

    /** Último rechazo de Discord a un SET_ACTIVITY (ver DiscordIpc.handleServerFrame). */
    val lastReplyError: StateFlow<String?> = ipc.lastReplyError

    /** Arranca la observación del interruptor; el transporte vive solo si está activo. */
    fun start() {
        if (watchJob != null) return
        watchJob = scope.launch {
            prefs.discordRpcEnabled.distinctUntilChanged().collect { enabled ->
                if (enabled) {
                    Napier.i("enabled, starting IPC transport", tag = TAG)
                    ipc.start()
                } else {
                    Napier.i("disabled, clearing and stopping IPC transport", tag = TAG)
                    // Secuencial: el frame de limpieza sale por el pipe abierto
                    // ANTES de cerrarlo; si ya no hay conexión no hay nada que limpiar.
                    ipc.clearActivity()
                    ipc.stop()
                }
            }
        }
    }

    fun setActivity(activity: IpcActivity) {
        scope.launch { ipc.setActivity(activity) }
    }

    fun clear() {
        scope.launch { ipc.clearActivity() }
    }

    fun shutdownBlocking() {
        runCatching { ipc.stop() }
        runCatching { scope.cancel() }
    }

    private fun <T> Flow<T>.toStateFlow(initial: T): StateFlow<T> {
        val state = MutableStateFlow(initial)
        scope.launch { collect { state.value = it } }
        return state
    }
}
