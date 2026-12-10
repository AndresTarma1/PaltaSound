package example.nucleus.listentogether

import example.nucleus.data.repository.UserPreferencesRepository
import example.nucleus.models.MediaMetadata
import example.nucleus.player.PlaybackState
import example.nucleus.viewmodels.PlayerViewModel
import io.github.aakira.napier.Napier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Conecta [ListenTogetherClient] con el [PlayerViewModel] de MusicPlayer.
 *
 * ANFITRIÓN: observa el estado del reproductor (pista / pausa-reanudar / seek) y transmite acciones.
 * INVITADO: aplica las acciones de reproducción entrantes al reproductor local.
 *
 * Adaptado del `ListenTogetherManager` de Metrolist (que se conecta al `Player.Listener` de ExoPlayer);
 * aquí observamos los StateFlows de MusicPlayer en su lugar, ya que la reproducción con mpv es impulsada
 * por eventos/flows.
 */
class ListenTogetherManager(
    private val client: ListenTogetherClient,
    private val userPreferences: UserPreferencesRepository? = null,
) {
    companion object {
        private const val TAG = "[LT-Manager]"
        private const val POSITION_TOLERANCE_MS = 2_000L
    }

    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    private var player: PlayerViewModel? = null
    private var hostObserverJob: Job? = null

    private var lastSentTrackId: String? = null
    private var lastSentPlaying: Boolean? = null

    // Paridad Metrolist: secuencia monotona del host, barrera de buffer,
    // ultima posicion reportada en ping (para corregir deriva) y bloqueados.
    private var hostSequence = 0L
    @Volatile private var blockedUsers: List<Pair<String, String>> = emptyList()
    @Volatile private var pendingBarrierTrackId: String? = null
    @Volatile private var heldPlayPosition: Long? = null
    @Volatile private var lastPingPositionMs: Long = 0L
    @Volatile private var autoAcceptSuggestions: Boolean = false
    @Volatile private var autoAcceptParticipants: Boolean = false
    @Volatile private var publishedTrackId: String? = null

    @Volatile
    private var isApplyingRemote = false

    // Exponer el estado del cliente para la UI.
    val connectionState = client.connectionState
    val roomState = client.roomState
    val role = client.role
    val userId = client.userId
    val pendingJoinRequests = client.pendingJoinRequests
    val pendingSuggestions = client.pendingSuggestions
    val serverCapabilities = client.serverCapabilities
    val events = client.events

    val isInRoom: Boolean get() = client.isInRoom
    val isHost: Boolean get() = client.isHost

    /** Recopilar eventos del cliente una vez al inicio de la app. */
    fun initialize() {
        userPreferences?.let { prefs ->
            scope.launch { prefs.listenTogetherBlockedUsers.collect { blockedUsers = it } }
            scope.launch { prefs.listenTogetherAutoAcceptSuggestions.collect { autoAcceptSuggestions = it } }
            scope.launch { prefs.listenTogetherAutoAcceptParticipants.collect { autoAcceptParticipants = it } }
        }
        client.pingSnapshotProvider = { buildPingSnapshot() }
        scope.launch {
            client.events.collect { event -> runCatching { handleEvent(event) }.onFailure { Napier.e("$TAG handleEvent", it) } }
        }
        scope.launch {
            client.role.collect { refreshObservation() }
        }
    }

    /** Proporcionar (o limpiar) el reproductor. Se llama cuando PlayerViewModel está disponible. */
    fun setPlayer(playerViewModel: PlayerViewModel?) {
        player = playerViewModel
        refreshObservation()
    }

    // ---- Passthrough de la API de sala (usado por la UI) ----
    fun createRoom(username: String) = client.createRoom(username)
    fun joinRoom(code: String, username: String) = client.joinRoom(code, username)
    fun leaveRoom() = client.leaveRoom()
    fun approveJoin(userId: String) = client.approveJoin(userId)
    fun rejectJoin(userId: String) = client.rejectJoin(userId)
    fun kickUser(userId: String) = client.kickUser(userId)
    fun transferHost(userId: String) = client.transferHost(userId)
    fun requestSync() = client.requestSync()

    /** Servidor personalizado de Ajustes; vacio vuelve al preestablecido. */
    fun setServerUrl(url: String) {
        client.customServerUrl = url.takeIf { it.isNotBlank() }
    }
    fun suggestTrack(track: MediaMetadata) {
        val info = track.toTrackInfo()
        client.suggestTrack(
            info.copy(
                title = info.title.ifBlank { track.id },
                artist = info.artist.ifBlank { "Unknown" },
            ),
        )
    }

    fun approveSuggestion(suggestionId: String) {
        val track = client.pendingSuggestions.value
            .firstOrNull { it.suggestionId == suggestionId }?.trackInfo
        client.approveSuggestion(suggestionId)
        // El broadcast SUGGESTION_APPROVED tambien llega al host; la guarda por id
        // en onSuggestionApproved evita duplicar si el servidor no lo reenvia.
        if (track != null) onSuggestionApproved(track)
    }

    fun rejectSuggestion(suggestionId: String) = client.rejectSuggestion(suggestionId)

    fun blockUser(userId: String, username: String) {
        val prefs = userPreferences ?: return
        val entry = userId to username
        scope.launch {
            val current = blockedUsers.filterNot { it.first == userId } + entry
            prefs.setListenTogetherBlockedUsers(current)
        }
        client.kickUser(userId)
    }

    fun unblockUser(userId: String) {
        val prefs = userPreferences ?: return
        scope.launch { prefs.setListenTogetherBlockedUsers(blockedUsers.filterNot { it.first == userId }) }
    }

    fun isBlocked(userId: String, username: String): Boolean =
        blockedUsers.any { it.first == userId || it.second.equals(username, ignoreCase = true) }

    // ---- Observación del anfitrión ----

    private fun refreshObservation() {
        val pvm = player
        // Los invitados no pueden controlar la reproducción compartida; su pausa/reanudar se convierte en silenciar/activar sonido.
        pvm?.listenTogetherGuestMode = isInRoom && !isHost
        // Invitado: anadir a la cola / reproducir siguiente se convierte en sugerencia.
        if (!isInRoom || !isHost) publishedTrackId = null
        pvm?.guestQueueSuggestionHandler =
            if (isInRoom && !isHost) ({ meta -> suggestTrack(meta) }) else null
        if (pvm != null && isInRoom && isHost) startHostObservation(pvm) else stopHostObservation()
    }

    private fun startHostObservation(pvm: PlayerViewModel) {
        if (hostObserverJob?.isActive == true) return
        Napier.i("$TAG Start host observation")
        lastSentTrackId = pvm.uiState.value.currentSong?.id
        lastSentPlaying = pvm.uiState.value.playbackState == PlaybackState.PLAYING

        hostObserverJob = scope.launch {
            // Cambios de pista
            launch {
                pvm.uiState.map { it.currentSong?.id }.distinctUntilChanged().collect { trackId ->
                    if (!isHost || isApplyingRemote) return@collect
                    if (trackId != null && trackId != lastSentTrackId) {
                        val state = pvm.uiState.value
                        val song = state.currentSong ?: return@collect
                        lastSentTrackId = trackId
                        lastSentPlaying = false
                        clearBarrier()
                        Napier.i("$TAG Host track change -> ${song.title}")
                        sendHostAction(
                            action = PlaybackActions.CHANGE_TRACK,
                            trackId = trackId,
                            trackInfo = song.toTrackInfo(),
                            queue = state.queue.map { it.toTrackInfo() },
                            queueTitle = "Listen Together",
                        )
                    }
                }
            }
            // Reproducir / pausar
            launch {
                pvm.uiState.map { it.playbackState }.distinctUntilChanged().collect { pbState ->
                    if (!isHost || isApplyingRemote) return@collect
                    val position = pvm.progressState.value.positionMs
                    val trackId = pvm.uiState.value.currentSong?.id
                    when (pbState) {
                        PlaybackState.PLAYING -> if (lastSentPlaying != true) {
                            lastSentPlaying = true
                            sendPlayOrHold(trackId, position)
                        }
                        PlaybackState.PAUSED -> if (lastSentPlaying == true) {
                            lastSentPlaying = false
                            sendHostAction(PlaybackActions.PAUSE, trackId = trackId, position = position)
                        }
                        else -> Unit
                    }
                }
            }
            // Búsquedas de posición (seek)
            launch {
                pvm.seekEvents.collect { positionMs ->
                    if (!isHost || isApplyingRemote) return@collect
                    val trackId = pvm.uiState.value.currentSong?.id
                    sendHostAction(PlaybackActions.SEEK, trackId = trackId, position = positionMs)
                }
            }
            // Contenido de la cola (agregados/eliminados). Saltar dentro de la misma cola no cambia
            // la lista de ids, así que esto solo se activa en ediciones reales de la cola.
            launch {
                pvm.uiState.map { state -> state.queue.map { it.id } }.distinctUntilChanged().collect { ids ->
                    if (!isHost || isApplyingRemote || ids.isEmpty()) return@collect
                    sendHostAction(
                        action = PlaybackActions.SYNC_QUEUE,
                        queue = pvm.uiState.value.queue.map { it.toTrackInfo() },
                        queueTitle = "Listen Together",
                    )
                }
            }
            // Latido del anfitrión: reenvía PLAY con la posición cada pocos segundos mientras
            // reproduce. Es el ancla que permite a un invitado desviado volver a la pista del
            // host (junto con la reconciliación por trackId), aunque no haya ningún cambio de estado.
            launch {
                while (isHost && isActive) {
                    delay(4_000)
                    val state = pvm.uiState.value
                    val song = state.currentSong
                    if (state.playbackState == PlaybackState.PLAYING && song != null) {
                        sendPlayOrHold(song.id, pvm.progressState.value.positionMs)
                    }
                }
            }
        }
    }

    private fun stopHostObservation() {
        hostObserverJob?.cancel()
        hostObserverJob = null
    }

    // ---- Manejo de eventos ----

    private fun handleEvent(event: ListenTogetherEvent) {
        when (event) {
            is ListenTogetherEvent.RoomCreated -> refreshObservation()
            is ListenTogetherEvent.JoinApproved -> applyFullState(
                event.state.currentTrack, event.state.isPlaying, event.state.position, event.state.queue, event.state.revision,
            )
            is ListenTogetherEvent.Reconnected -> if (!event.isHost) {
                applyFullState(event.state.currentTrack, event.state.isPlaying, event.state.position, event.state.queue, event.state.revision)
            }
            is ListenTogetherEvent.HostChanged -> refreshObservation()
            is ListenTogetherEvent.SyncStateReceived -> if (!isHost) {
                applyFullState(event.state.currentTrack, event.state.isPlaying, event.state.position, event.state.queue, event.state.revision)
            }
            is ListenTogetherEvent.UserJoined -> if (isHost) {
                // Enviar la pista actual al nuevo usuario.
                val pvm = player ?: return
                val state = pvm.uiState.value
                val song = state.currentSong ?: return
                sendHostAction(
                    action = PlaybackActions.CHANGE_TRACK,
                    trackId = song.id,
                    trackInfo = song.toTrackInfo(),
                    queue = state.queue.map { it.toTrackInfo() },
                    queueTitle = "Listen Together",
                )
                if (state.playbackState == PlaybackState.PLAYING) {
                    sendHostAction(PlaybackActions.PLAY, trackId = song.id, position = pvm.progressState.value.positionMs)
                }
            }
            is ListenTogetherEvent.PlaybackSync -> if (!isHost) handlePlaybackSync(event.action)
            is ListenTogetherEvent.Kicked -> stopHostObservation()
            is ListenTogetherEvent.JoinRequestReceived -> {
                when {
                    isBlocked(event.userId, event.username) -> {
                        Napier.i("$TAG Auto-rejecting blocked user ${event.username}")
                        client.rejectJoin(event.userId, "blocked")
                    }
                    isHost && autoAcceptParticipants -> {
                        Napier.i("$TAG Auto-accepting participant ${event.username}")
                        client.approveJoin(event.userId)
                    }
                }
            }
            is ListenTogetherEvent.SuggestionReceived ->
                if (isHost && autoAcceptSuggestions) {
                    Napier.i("$TAG Auto-approving suggestion ${event.suggestion.suggestionId}")
                    approveSuggestion(event.suggestion.suggestionId)
                }
            is ListenTogetherEvent.BufferWait -> if (isHost) holdPlayFor(event.trackId)
            is ListenTogetherEvent.BufferComplete -> if (isHost) flushHeldPlay(event.trackId)
            is ListenTogetherEvent.SuggestionApproved -> onSuggestionApproved(event.track)
            is ListenTogetherEvent.PongReceived -> handlePong(event.pong)
            is ListenTogetherEvent.ServerCapabilitiesReceived ->
                Napier.i("$TAG Server caps: canHost=${event.caps.canHost} v=${event.caps.serverVersion} features=${event.caps.features}")
            is ListenTogetherEvent.ServerRestartingReceived ->
                Napier.w("$TAG Server restarting in ${event.etaMs}ms: ${event.reason}")
            else -> Unit
        }
    }

    private fun handlePlaybackSync(action: PlaybackActionPayload) {
        val pvm = player ?: return
        when (action.action) {
            PlaybackActions.CHANGE_TRACK -> action.trackInfo?.let { loadTrack(it, action.queue, action.position, autoplay = true, revision = action.revision) }
            PlaybackActions.PLAY -> applyPlay(action.trackId, action.position)
            PlaybackActions.PAUSE -> applyPause(action.trackId, action.position)
            PlaybackActions.SEEK -> applySeek(action.trackId, action.position)
            PlaybackActions.SKIP_NEXT -> withRemote { pvm.next() }
            PlaybackActions.SKIP_PREV -> withRemote { pvm.previous() }
            PlaybackActions.SYNC_QUEUE -> applyQueueSync(action.queue)
            else -> Unit
        }
    }

    private fun applyFullState(track: TrackInfo?, isPlaying: Boolean, position: Long, queue: List<TrackInfo>, revision: ULong = 0uL) {
        if (isHost) return
        track ?: return
        loadTrack(track, queue, position, autoplay = isPlaying, revision = revision)
    }

    /** Invitado: cargar la cola completa (para que skip/next funcione) posicionado en [currentTrack]. */
    private fun loadTrack(currentTrack: TrackInfo, queue: List<TrackInfo>, position: Long, autoplay: Boolean, revision: ULong = 0uL) {
        val pvm = player ?: return
        Napier.i("$TAG Guest load ${currentTrack.title} @ $position (queue=${queue.size})")
        val localState = pvm.uiState.value
        val localPastAll = localState.queue.take(localState.currentIndex.coerceIn(0, localState.queue.size))
        if (queue.isNotEmpty()) {
            val items = queue.map { it.toMediaMetadata() }
            val index = items.indexOfFirst { it.id == currentTrack.id }
            if (index >= 0) {
                // Conservar el historial local que la cola recibida no repita delante.
                val receivedBefore = items.take(index).map { it.id }.toSet()
                val past = localPastAll.filter { it.id != currentTrack.id && it.id !in receivedBefore }
                withRemote { pvm.playCustom(past + items, past.size + index) }
            } else {
                // La pista actual no está en la cola recibida (p. ej. host Metrolist manda
                // solo las próximas). Usar Custom con la pista al frente para no disparar Single fetch.
                Napier.w("$TAG Guest: current track not in received queue, playing custom single+queue")
                val past = localPastAll.filter { it.id != currentTrack.id && items.none { t -> t.id == it.id } }
                val single = past + listOf(currentTrack.toMediaMetadata()) + items
                withRemote { pvm.playCustom(single, past.size) }
            }
        } else {
            withRemote { pvm.playCustom(listOf(currentTrack.toMediaMetadata()), 0) }
        }
        // El stream se resuelve de forma asíncrona; hacer seek (y pausar opcionalmente) una vez que esté reproduciendo.
        scope.launch {
            delay(1200)
            if (position > POSITION_TOLERANCE_MS) withRemote { pvm.seekTo(position) }
            if (!autoplay && pvm.uiState.value.playbackState == PlaybackState.PLAYING) {
                withRemote { pvm.togglePlayPause() }
            }
            // Buffer-ready (paridad Metrolist): el host puede esperar a los invitados
            // antes de soltar el PLAY de esta pista.
            if (pvm.uiState.value.currentSong?.id == currentTrack.id) {
                client.sendBufferReady(currentTrack.id, revision)
            }
        }
    }

    /** Invitado: sincronizar cola completa con el host sin reiniciar la reproducción.
     *  Metrolist manda cola UPCOMING (sin la actual). Si current no esta en hostIds, anteponerla. */
    private fun applyQueueSync(queue: List<TrackInfo>) {
        if (isHost) return
        val pvm = player ?: return
        if (queue.isEmpty()) return
        val state = pvm.uiState.value
        val current = state.currentSong ?: return
        val hostIds = queue.map { it.id }
        if (state.queue.map { it.id } == hostIds) return

        val hostItems = queue.map { it.toMediaMetadata() }
        val currentPosInHost = hostIds.indexOf(current.id)
        val fullItems: List<MediaMetadata>
        val newIndex: Int
        if (currentPosInHost >= 0) {
            // El host manda la cola completa (incluye historial): manda ella.
            fullItems = hostItems
            newIndex = currentPosInHost
        } else {
            // El host manda solo las siguientes (Metrolist): conservar el historial
            // local y la pista actual delante de las siguientes del host.
            val localPast = state.queue
                .take(state.currentIndex.coerceIn(0, state.queue.size))
                .filter { past -> past.id != current.id && past.id !in hostIds }
            fullItems = localPast + current + hostItems
            newIndex = localPast.size
        }
        Napier.i("$TAG Guest queue sync: ${state.queue.size} -> ${fullItems.size} (index $newIndex)")
        withRemote { pvm.syncQueueFromHost(fullItems, newIndex) }
    }

    private fun applyPlay(trackId: String?, position: Long) {
        val pvm = player ?: return
        // Si el host dice "reproducir" pero localmente estamos en otra pista (p. ej. nos
        // adelantamos por un fallo/fin de pista), volver a la pista del host antes de nada.
        if (guestNeedsTrackReconcile(trackId, pvm.uiState.value.currentSong?.id)) {
            reconcileGuestToHostTrack(trackId ?: return, wantPlaying = true, positionMs = position)
            return
        }
        val cur = pvm.progressState.value.positionMs
        if (kotlin.math.abs(cur - position) > POSITION_TOLERANCE_MS) withRemote { pvm.seekTo(position) }
        if (pvm.uiState.value.playbackState != PlaybackState.PLAYING) withRemote { pvm.togglePlayPause() }
    }

    private fun applyPause(trackId: String?, position: Long) {
        val pvm = player ?: return
        if (guestNeedsTrackReconcile(trackId, pvm.uiState.value.currentSong?.id)) {
            reconcileGuestToHostTrack(trackId ?: return, wantPlaying = false, positionMs = position)
            return
        }
        if (pvm.uiState.value.playbackState == PlaybackState.PLAYING) withRemote { pvm.togglePlayPause() }
        val cur = pvm.progressState.value.positionMs
        if (kotlin.math.abs(cur - position) > POSITION_TOLERANCE_MS) withRemote { pvm.seekTo(position) }
    }

    private fun applySeek(trackId: String?, position: Long) {
        val pvm = player ?: return
        if (guestNeedsTrackReconcile(trackId, pvm.uiState.value.currentSong?.id)) {
            reconcileGuestToHostTrack(trackId ?: return, wantPlaying = pvm.uiState.value.playbackState == PlaybackState.PLAYING, positionMs = position)
            return
        }
        if (kotlin.math.abs(pvm.progressState.value.positionMs - position) > POSITION_TOLERANCE_MS) {
            withRemote { pvm.seekTo(position) }
        }
    }

    /**
     * Verdadero cuando el host adjuntó un [actionTrackId] y el reproductor local no está
     * en esa pista (o no tiene ninguna). Evita aplicar PLAY/PAUSE/SEEK a la canción equivocada.
     */
    private fun guestNeedsTrackReconcile(actionTrackId: String?, localMediaId: String?): Boolean {
        val expected = actionTrackId?.takeIf { it.isNotEmpty() } ?: return false
        return localMediaId == null || localMediaId != expected
    }

    /** Recarga la reproducción del invitado desde el [client.roomState] cuando coincide con la pista esperada. */
    private fun reconcileGuestToHostTrack(expectedTrackId: String, wantPlaying: Boolean, positionMs: Long) {
        val snapshot = client.roomState.value
        val serverTrack = snapshot?.currentTrack
        val queue = snapshot?.queue?.takeIf { it.isNotEmpty() }
        if (serverTrack?.id == expectedTrackId) {
            Napier.w("$TAG Guest: wrong local track — reloading ${serverTrack.title} from room state")
            applyFullState(serverTrack, wantPlaying, positionMs, queue.orEmpty(), snapshot?.revision ?: 0uL)
        } else {
            Napier.w("$TAG Guest: track mismatch, requesting sync")
            client.requestSync()
        }
    }

    // ---- Paridad Metrolist: secuencia, buffer, deriva/canary, sugerencias ----

    @Synchronized
    private fun nextHostSequence(): ULong {
        hostSequence++
        return hostSequence.toULong()
    }

    private fun sendHostAction(
        action: String,
        trackId: String? = null,
        position: Long? = null,
        trackInfo: TrackInfo? = null,
        queue: List<TrackInfo>? = null,
        queueTitle: String? = null,
        insertNext: Boolean? = null,
        volume: Float? = null,
    ) {
        // El servidor rechaza play/pause/seek sin pista publicada ("Cannot play
        // without a track"): publicar el CHANGE_TRACK primero si hace falta.
        if (action == PlaybackActions.PLAY || action == PlaybackActions.PAUSE || action == PlaybackActions.SEEK) {
            val pvm = player
            val cur = pvm?.uiState?.value?.currentSong
            if (cur != null && trackId == cur.id && publishedTrackId != cur.id) {
                val state = pvm.uiState.value
                publishedTrackId = cur.id
                client.sendPlaybackAction(
                    action = PlaybackActions.CHANGE_TRACK,
                    trackId = cur.id,
                    trackInfo = cur.toTrackInfo(),
                    queue = state.queue.map { it.toTrackInfo() },
                    queueTitle = "Listen Together",
                    hostSequence = nextHostSequence(),
                    replaceQueue = true,
                )
            }
        }
        if (action == PlaybackActions.CHANGE_TRACK && !trackId.isNullOrEmpty()) {
            publishedTrackId = trackId
        }
        client.sendPlaybackAction(
            action = action,
            trackId = trackId,
            position = position,
            trackInfo = trackInfo,
            queue = queue,
            queueTitle = queueTitle,
            insertNext = insertNext,
            volume = volume,
            hostSequence = nextHostSequence(),
            replaceQueue = action == PlaybackActions.CHANGE_TRACK,
        )
    }

    private fun sendPlayOrHold(trackId: String?, position: Long) {
        val barrier = pendingBarrierTrackId
        if (barrier != null && trackId == barrier) {
            heldPlayPosition = position
            return
        }
        sendHostAction(PlaybackActions.PLAY, trackId = trackId, position = position)
    }

    private fun holdPlayFor(trackId: String) {
        pendingBarrierTrackId = trackId
        scope.launch {
            delay(15_000L)
            if (pendingBarrierTrackId == trackId) flushHeldPlay(trackId)
        }
    }

    private fun flushHeldPlay(trackId: String) {
        if (pendingBarrierTrackId != trackId) return
        pendingBarrierTrackId = null
        val position = heldPlayPosition
        heldPlayPosition = null
        if (position != null) sendHostAction(PlaybackActions.PLAY, trackId = trackId, position = position)
    }

    private fun clearBarrier() {
        pendingBarrierTrackId = null
        heldPlayPosition = null
    }

    private fun onSuggestionApproved(track: TrackInfo?) {
        val t = track ?: return
        if (!isHost) return
        val pvm = player ?: return
        if (pvm.uiState.value.queue.any { it.id == t.id }) return
        Napier.i("$TAG Suggestion approved, adding ${t.title}")
        pvm.addToQueue(t.toMediaMetadata())
    }

    private fun buildPingSnapshot(): PingSnapshot? {
        val pvm = player ?: return null
        val st = pvm.uiState.value
        val song = st.currentSong ?: return null
        val position = pvm.progressState.value.positionMs
        lastPingPositionMs = position
        val crc = java.util.zip.CRC32()
        crc.update((song.id + "\n").toByteArray())
        st.queue.drop(st.currentIndex + 1).forEach { crc.update((it.id + "\n").toByteArray()) }
        return PingSnapshot(song.id, position, System.currentTimeMillis(), crc.value.toUInt())
    }

    private fun handlePong(pong: PongPayload) {
        if (isHost) return
        if (pong.stateMismatch) {
            Napier.w("$TAG State mismatch reported by server, requesting sync")
            client.requestSync()
            return
        }
        if (!pong.driftValid) return
        val pvm = player ?: return
        val canonical = lastPingPositionMs - pong.driftMs
        if (canonical < 0L) return
        if (kotlin.math.abs(pvm.progressState.value.positionMs - canonical) > 1500L) {
            Napier.i("$TAG Drift correction: drift=${pong.driftMs}ms -> seek $canonical")
            withRemote { pvm.seekTo(canonical) }
        }
    }
    /** Ejecutar [block] con la bandera de aplicación remota activada para que los observadores del anfitrión no lo repliquen. */
    private inline fun withRemote(block: () -> Unit) {
        val pvm = player
        isApplyingRemote = true
        pvm?.allowInternalSync = true
        try {
            block()
        } finally {
            isApplyingRemote = false
            pvm?.allowInternalSync = false
        }
    }
}

private fun MediaMetadata.toTrackInfo(): TrackInfo = TrackInfo(
    id = id,
    title = title,
    artist = artists.joinToString(", ") { it.name },
    album = album?.title ?: "",
    duration = duration * 1000L,
    thumbnail = thumbnailUrl ?: "",
)

private fun TrackInfo.toMediaMetadata(): MediaMetadata = MediaMetadata(
    id = id,
    title = title,
    artists = listOf(MediaMetadata.Artist(id = null, name = artist)),
    duration = (duration / 1000L).toInt(),
    thumbnailUrl = thumbnail.ifEmpty { null },
    album = album.ifEmpty { null }?.let { MediaMetadata.Album(id = "", title = it) },
)
