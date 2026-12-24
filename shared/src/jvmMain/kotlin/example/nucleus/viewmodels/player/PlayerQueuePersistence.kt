package example.nucleus.viewmodels

import example.nucleus.data.repository.UserPreferencesRepository
import io.github.aakira.napier.Napier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Restaura la cola guardada y persiste cambios con debounce. */
internal class PlayerQueuePersistence(
    private val scope: CoroutineScope,
    private val uiState: MutableStateFlow<PlayerUiState>,
    private val queueRestored: MutableStateFlow<Boolean>,
    private val userPreferences: UserPreferencesRepository,
) {
    private val queueJson = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun start() {
        scope.launch {
            try {
                if (!userPreferences.queuePersistenceEnabled.first()) return@launch
                val savedJson = userPreferences.savedQueueJson.first()
                if (savedJson.isNullOrBlank()) return@launch
                val session = runCatching {
                    queueJson.decodeFromString<QueueSession>(savedJson)
                }.getOrNull() ?: return@launch
                if (session.items.isEmpty()) return@launch
                val shuffle = userPreferences.savedQueueShuffle.first()
                val repeat = runCatching {
                    RepeatMode.valueOf(userPreferences.savedQueueRepeat.first())
                }.getOrDefault(RepeatMode.OFF)
                Napier.i("Restaurando cola guardada (${session.items.size} canciones, shuffle=$shuffle, repeat=$repeat)")
                uiState.update {
                    it.copy(
                        currentSong = session.currentSong(),
                        queue = session.queueItems(),
                        currentIndex = session.currentIndex,
                        queueSource = session.source,
                        isShuffled = shuffle,
                        repeatMode = repeat,
                        queueSession = session,
                    )
                }
            } finally {
                queueRestored.value = true
            }
        }

        scope.launch {
            uiState
                .distinctUntilChangedBy { it.queueSession }
                .collectLatest { state ->
                    if (!userPreferences.queuePersistenceEnabled.first()) {
                        // Persistencia desactivada: limpiar cualquier cola guardada.
                        userPreferences.saveQueue(null)
                        return@collectLatest
                    }
                    if (state.queue.isEmpty()) {
                        userPreferences.saveQueue(null)
                        return@collectLatest
                    }
                    delay(1000) // debounce: solo guardar cuando la cola se estabiliza
                    // Serializar fuera de Main (puede ser pesado con colas grandes) y no loguear cancelaciones.
                    val json = try {
                        withContext(Dispatchers.Default) {
                            queueJson.encodeToString(state.queueSession)
                        }
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Napier.w("Falló al serializar cola: ${e.message}")
                        return@collectLatest
                    }
                    try {
                        userPreferences.saveQueue(json)
                        userPreferences.saveQueueShuffle(state.isShuffled)
                        userPreferences.saveQueueRepeat(state.repeatMode.name)
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Napier.w("Falló al persistir la cola: ${e.message}")
                    }
                }
        }
    }
}
