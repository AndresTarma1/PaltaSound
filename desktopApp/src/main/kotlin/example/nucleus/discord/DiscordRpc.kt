package example.nucleus.discord

import example.nucleus.data.repository.UserPreferencesRepository
import io.github.aakira.napier.Napier
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private const val TAG = "DiscordIpc"

/**
 * Presencia vía IPC local contra el cliente de Discord, identificado como una
 * app ya existente ([DiscordDefaults.IPC_APP_ID], "YouTube Music" de
 * YTMDesktop): sin OAuth, sin login, sin tokens y sin Client ID propio.
 *
 * El manager arranca/para el transporte según el interruptor de ajustes y
 * publica la última actividad al (re)conectar.
 */
class DiscordRpc(prefs: UserPreferencesRepository) : DiscordPresencePublisher {
    private val prefs = prefs

    enum class Status { Disconnected, Connected }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val ipc = DiscordIpc(DiscordDefaults.IPC_APP_ID)
    private var watchJob: Job? = null

    private sealed interface Command {
        data class Set(val activity: IpcActivity) : Command
        data class Clear(val ack: CompletableDeferred<Unit>? = null) : Command
    }

    private val commands = Channel<Command>(Channel.UNLIMITED)

    // Un solo consumidor: setActivity/clear se ejecutan en el orden en que se
    // pidieron. Lanzar cada envío por separado permitía que un clear de pausa
    // pisara el setActivity de la canción siguiente (o al revés).
    private val commandJob = scope.launch {
        for (command in commands) {
            try {
                when (command) {
                    is Command.Set -> ipc.setActivity(command.activity)
                    is Command.Clear -> ipc.clearActivity()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // DiscordIpc ya registra el fallo y reconecta; no matar el consumidor.
            } finally {
                if (command is Command.Clear) command.ack?.complete(Unit)
            }
        }
    }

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
                    val ack = CompletableDeferred<Unit>()
                    if (commands.trySend(Command.Clear(ack)).isSuccess) {
                        withTimeoutOrNull(2_000) { ack.await() }
                    }
                    ipc.stop()
                }
            }
        }
    }

    override fun setActivity(activity: IpcActivity) {
        commands.trySend(Command.Set(activity))
    }

    override fun clear() {
        commands.trySend(Command.Clear())
    }

    fun shutdownBlocking() {
        runCatching { ipc.stop() }
        runCatching { commands.close() }
        runCatching { scope.cancel() }
    }

    private fun <T> Flow<T>.toStateFlow(initial: T): StateFlow<T> {
        val state = MutableStateFlow(initial)
        scope.launch { collect { state.value = it } }
        return state
    }
}
