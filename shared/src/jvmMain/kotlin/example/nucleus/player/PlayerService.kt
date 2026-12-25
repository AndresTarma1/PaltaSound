package example.nucleus.player

import example.nucleus.data.repository.UserPreferencesRepository
import example.nucleus.platform.Platform
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.logging.Logger
import kotlin.time.Duration.Companion.milliseconds

class PlayerService(
    private val userPreferences: UserPreferencesRepository,
) {
    private val log = Logger.getLogger("PlayerService")
    private val deckA = MpvAudioPlayer()
    // El deck de crossfade solo necesita precargar el arranque de la siguiente pista:
    // caché más pequeña para no duplicar el consumo de memoria del reproductor principal.
    private val deckB = MpvAudioPlayer(cacheSeconds = 15, demuxerMaxBytes = 16L * 1024 * 1024)

    /** Deck activo: el que suena y reporta estado/posición/duración. */
    @Volatile
    private var mpvPlayer: MpvAudioPlayer = deckA

    /** Deck inactivo donde se precarga la siguiente pista para el crossfade. */
    @Volatile
    private var standbyPlayer: MpvAudioPlayer = deckB

    /** Deck anterior que sigue sonando mientras se desvanece en un crossfade. */
    @Volatile
    private var crossfadeOutPlayer: MpvAudioPlayer? = null
    private var crossfadeRampJob: Job? = null
    @Volatile
    private var crossfadePrepared = false
    @Volatile
    private var crossfadeInGain = 1f
    @Volatile
    private var crossfadeOutGain = 0f

    private var lastEqualizer: List<Float>? = null
    private var lastLoudness: Int = -1
    private var lastSpeed: Float = 1f
    private var lastGapless: Boolean = true

    private val isMpvDisabled = false

    private val _playbackState = MutableStateFlow(PlaybackState.IDLE)
    val playbackState: StateFlow<PlaybackState> = _playbackState.asStateFlow()

    private val _position = MutableStateFlow(0L)
    val position: StateFlow<Long> = _position.asStateFlow()

    private val _duration = MutableStateFlow(0L)
    val duration: StateFlow<Long> = _duration.asStateFlow()

    /** Fin (ms) de lo que mpv ya tiene cacheado; para la barra de progreso cargada. */
    private val _bufferedUntil = MutableStateFlow(0L)
    val bufferedUntil: StateFlow<Long> = _bufferedUntil.asStateFlow()

    private val _volume = MutableStateFlow(100)
    val volume: StateFlow<Int> = _volume.asStateFlow()

    /**
     * Emite la posición (ms) en la que se detectó un stall / stream muerto para que el
     * ViewModel re-resuelva la URL y haga seek de vuelta.
     */
    private val _recoveryRequests = MutableSharedFlow<Long>(extraBufferCapacity = 1)
    val recoveryRequests: SharedFlow<Long> = _recoveryRequests.asSharedFlow()

    private var _previousVolume = 100

    private var initAttempted = false
    private val _mpvError = MutableStateFlow<String?>(null)
    val mpvError: StateFlow<String?> = _mpvError.asStateFlow()
    fun clearMpvError() { _mpvError.value = null }

    /** ¿Hay un medio cargado en mpv? Falso tras arrancar o tras [stop]. */
    @Volatile
    private var hasMedia = false

    fun hasLoadedMedia(): Boolean = hasMedia

    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private var tickJob: Job? = null

    @Volatile
    private var isTransitioning = false
    @Volatile
    private var isLiveStream = false

    @Volatile
    private var endNotified = false

    /** El usuario quiere audio (play/resume/load); false solo tras pause/stop manual. */
    @Volatile
    private var userWantsPlay = false

    private var lastPolledPos = -1L
    private var frozenTicks = 0
    private var lastRecoveryAtMs = 0L

    private companion object {
        const val TICK_MS = 400L
        /** ~4.8 s de posición congelada con intención de play → recovery (evita re-resolve temprano). */
        const val STALL_TICKS = 12
        const val RECOVERY_COOLDOWN_MS = 15_000L
        const val MIN_POS_FOR_STALL_MS = 1_500L
        /**
         * Margen anti-EOF en seeks de usuario: buscar al último aliento + una
         * duración estimada de más = EOF espurio = salto a la siguiente pista.
         */
        const val END_SEEK_MARGIN_MS = 2_000L
        const val CROSSFADE_STEP_MS = 25L
    }

    fun init() {
        if (initAttempted) return
        initAttempted = true
        if (isMpvDisabled) {
            log.warning("mpv disabled via -Dmusicplayer.disableMpv=true")
            return
        }
        if (!MpvLib.isAvailable) {
            val msg = MpvLib.getLoadError()?.message ?: "libmpv no disponible"
            val libName = if (Platform.isWindows) "libmpv-2.dll" else "libmpv (libmpv2 o libmpv1)"
            _mpvError.value = "No se pudo cargar $libName. $msg — Reinstala la aplicación."
            log.severe("mpv init skipped: $msg")
            return
        }
        try {
            mpvPlayer.init()
        } catch (e: Throwable) {
            val msg = e.message ?: "desconocido"
            _mpvError.value = "Error al inicializar audio (libmpv): $msg — Reinstala la aplicación."
            log.severe("mpv init failed: $msg")
            return
        }
        startPositionTicker()
        loadSavedVolume()
        observeDeck(deckA)
        observeDeck(deckB)
    }

    private fun observeDeck(deck: MpvAudioPlayer) {
        scope.launch {
            deck.ended.collect {
                // Solo el deck activo decide el fin de pista; el que se desvanece en un
                // crossfade puede llegar a EOF antes de terminar el fundido y debe ignorarse.
                if (deck !== mpvPlayer) return@collect
                if (!endNotified) {
                    endNotified = true
                    userWantsPlay = false
                    frozenTicks = 0
                    _playbackState.value = PlaybackState.ENDED
                }
            }
        }

        scope.launch {
            deck.streamFailed.collect {
                if (deck !== mpvPlayer) return@collect
                if (!hasMedia || isTransitioning) return@collect
                val pos = _position.value.coerceAtLeast(0L)
                log.warning("streamFailed mid-track @${pos}ms — requesting recovery")
                requestRecovery(pos)
            }
        }
    }

    /**
     * Hidrata el volumen guardado en la UI SIN inicializar mpv.
     */
    fun primeVolume() {
        loadSavedVolume()
    }

    private fun loadSavedVolume() {
        val savedVolume = runBlocking {
            userPreferences.readSavedVolume()
        }
        _volume.value = savedVolume
        _previousVolume = savedVolume
        applyVolumeToDecks()
    }

    private fun applyVolumeToDecks() {
        if (isMpvDisabled) return
        val base = (_volume.value / 100f).coerceIn(0f, 1f)
        if (mpvPlayer.isInitialized) {
            mpvPlayer.volume = base * crossfadeInGain
        }
        crossfadeOutPlayer?.takeIf { it.isInitialized }?.volume = base * crossfadeOutGain
    }

    /**
     * Carga e inicia la reproducción de la URL de audio especificada.
     */
    fun play(url: String, isLive: Boolean = false) {
        init()
        endCrossfadeGracefully()
        stopStandbyAndClearPrepared()
        isLiveStream = isLive
        if (isMpvDisabled || !MpvLib.isAvailable || !mpvPlayer.isInitialized) {
            _playbackState.value = PlaybackState.ERROR
            _position.value = 0L
            _duration.value = 0L
            _bufferedUntil.value = 0L
            if (_mpvError.value == null) {
                _mpvError.value = "libmpv no disponible — reinstala la aplicación."
            }
            return
        }
        try {
            _playbackState.value = PlaybackState.LOADING
            isTransitioning = false
            endNotified = false
            userWantsPlay = true
            frozenTicks = 0
            lastPolledPos = -1L
            _position.value = 0L
            _duration.value = 0L
            _bufferedUntil.value = 0L
            hasMedia = true
            applyVolumeToDecks()
            mpvPlayer.openUri(url)
        } catch (e: Exception) {
            _playbackState.value = PlaybackState.ERROR
            log.severe("Error al reproducir: ${e.message}")
        }
    }

    /**
     * Reanuda un stream re-resuelto en [seekMs] (anti-stall mid-track).
     */
    fun playFrom(url: String, seekMs: Long, isLive: Boolean = false) {
        play(url, isLive)
        if (!isLive && seekMs > 500L) {
            scope.launch {
                val started = awaitPlaybackStarted(timeoutMs = 12_000)
                if (started && hasMedia && userWantsPlay) {
                    delay(80)
                    mpvPlayer.seekToMs(seekMs)
                    _position.value = seekMs
                }
            }
        }
    }

    /**
     * Precarga [url] en el deck inactivo, en pausa y a volumen 0, para un crossfade.
     * Devuelve true si el archivo quedó listo para arrancar sin esperar red.
     */
    suspend fun prepareCrossfade(url: String, timeoutMs: Long = 10_000): Boolean {
        init()
        if (isMpvDisabled || !MpvLib.isAvailable) return false
        if (crossfadeRampJob?.isActive == true || crossfadeOutPlayer != null) return false
        val standby = standbyPlayer
        if (standby === mpvPlayer) return false
        return try {
            if (!standby.isInitialized) {
                standby.setGaplessAudio(lastGapless)
                lastEqualizer?.let { standby.setEqualizer(it) }
                if (lastLoudness > 0) standby.setLoudness(lastLoudness)
                standby.setSpeed(lastSpeed)
                standby.init()
            }
            crossfadePrepared = false
            runCatching { standby.stop() }
            standby.volume = 0f
            standby.setSpeed(lastSpeed)
            standby.prepareUri(url)
            val ok = standby.awaitPlaybackStarted(timeoutMs)
            crossfadePrepared = ok
            if (!ok) runCatching { standby.stop() }
            ok
        } catch (e: CancellationException) {
            runCatching { standby.stop() }
            crossfadePrepared = false
            throw e
        } catch (e: Throwable) {
            log.warning("Crossfade prepare failed: ${e.message}")
            runCatching { standby.stop() }
            crossfadePrepared = false
            false
        }
    }

    /** Descarta la pista precargada sin tocar el deck activo. */
    fun discardPreparedCrossfade() {
        if (!crossfadePrepared) return
        crossfadePrepared = false
        val standby = standbyPlayer
        if (!isMpvDisabled && standby.isInitialized && standby !== mpvPlayer && standby !== crossfadeOutPlayer) {
            runCatching { standby.stop() }
        }
    }

    /**
     * Arranca el fundido cruzado: el deck precargado pasa a ser el activo y el anterior
     * sigue sonando desvaneciéndose durante [rampMs]. Devuelve false si no había nada listo.
     */
    fun startCrossfade(rampMs: Long): Boolean {
        init()
        if (isMpvDisabled || !MpvLib.isAvailable) return false
        val old = mpvPlayer
        val next = standbyPlayer
        if (next === old || !next.isInitialized || !crossfadePrepared) return false
        crossfadeRampJob?.cancel()
        crossfadeRampJob = null
        crossfadeOutPlayer?.let { runCatching { it.stop() } }

        mpvPlayer = next
        standbyPlayer = old
        crossfadeOutPlayer = old
        crossfadePrepared = false
        isLiveStream = false
        isTransitioning = false
        endNotified = false
        userWantsPlay = true
        frozenTicks = 0
        lastPolledPos = -1L
        hasMedia = true

        val totalMs = rampMs.coerceAtLeast(300L)
        val baseVolume = (_volume.value / 100f).coerceIn(0f, 1f)
        crossfadeInGain = 0f
        crossfadeOutGain = 1f
        next.volume = 0f
        next.play()
        old.volume = baseVolume
        _position.value = 0L
        _duration.value = next.getDuration().takeIf { it > 0L } ?: 0L
        _bufferedUntil.value = 0L
        _playbackState.value = PlaybackState.PLAYING

        crossfadeRampJob = scope.launch {
            val myJob = coroutineContext[Job]
            var elapsedMs = 0L
            var lastNs = System.nanoTime()
            try {
                while (isActive) {
                    val nowNs = System.nanoTime()
                    val dtMs = ((nowNs - lastNs) / 1_000_000L).coerceAtLeast(0L)
                    lastNs = nowNs
                    if (!userWantsPlay) {
                        delay(40L)
                        continue
                    }
                    elapsedMs = (elapsedMs + dtMs).coerceAtMost(totalMs)
                    val progress = (elapsedMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
                    val (inGain, outGain) = CrossfadeEnvelope.gains(progress)
                    crossfadeInGain = inGain
                    crossfadeOutGain = outGain
                    val vol = (_volume.value / 100f).coerceIn(0f, 1f)
                    next.volume = vol * inGain
                    old.volume = vol * outGain
                    if (progress >= 1f) break
                    delay(CROSSFADE_STEP_MS)
                }
                if (crossfadeOutPlayer === old) {
                    runCatching { old.stop() }
                    old.volume = (_volume.value / 100f).coerceIn(0f, 1f)
                    crossfadeOutPlayer = null
                }
                if (crossfadeRampJob === myJob) {
                    crossfadeRampJob = null
                    crossfadeInGain = 1f
                    crossfadeOutGain = 0f
                    if (mpvPlayer === next && mpvPlayer.isInitialized) {
                        mpvPlayer.volume = (_volume.value / 100f).coerceIn(0f, 1f)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            }
        }
        return true
    }

    /** Corta el fundido en curso (si lo hay) dejando el deck activo a volumen normal. */
    private fun endCrossfadeGracefully() {
        crossfadeRampJob?.cancel()
        crossfadeRampJob = null
        val old = crossfadeOutPlayer
        crossfadeOutPlayer = null
        crossfadeInGain = 1f
        crossfadeOutGain = 0f
        if (old != null) {
            runCatching { old.stop() }
            old.volume = (_volume.value / 100f).coerceIn(0f, 1f)
        }
        applyVolumeToDecks()
    }

    private fun stopStandbyAndClearPrepared() {
        crossfadePrepared = false
        val standby = standbyPlayer
        if (!isMpvDisabled && standby.isInitialized && standby !== mpvPlayer && standby !== crossfadeOutPlayer) {
            runCatching { standby.stop() }
        }
    }

    suspend fun awaitPlaybackStarted(timeoutMs: Long = 6000): Boolean {
        return !isMpvDisabled && mpvPlayer.awaitPlaybackStarted(timeoutMs)
    }

    fun pause() {
        isTransitioning = false
        endNotified = false
        userWantsPlay = false
        frozenTicks = 0
        _playbackState.value = PlaybackState.PAUSED
        if (isMpvDisabled) return
        mpvPlayer.pause()
        crossfadeOutPlayer?.pause()
        // Captura la posición exacta al pausar: el ticker de 400 ms puede quedarse
        // hasta un tick por detrás y al reanudar las letras arrancarían tarde.
        if (!isLiveStream) {
            mpvPlayer.getCurrentPositionOrNull()?.let { _position.value = it }
        }
    }

    fun resume() {
        isTransitioning = false
        endNotified = false
        userWantsPlay = true
        frozenTicks = 0
        _playbackState.value = PlaybackState.PLAYING
        if (isMpvDisabled) return
        if (!isLiveStream) {
            mpvPlayer.getCurrentPositionOrNull()?.let { _position.value = it }
        }
        mpvPlayer.play()
        crossfadeOutPlayer?.play()
    }

    fun togglePlayPause() {
        when (_playbackState.value) {
            PlaybackState.PLAYING, PlaybackState.BUFFERING, PlaybackState.LOADING -> pause()
            else -> resume()
        }
    }

    fun stop() {
        isTransitioning = false
        endNotified = false
        userWantsPlay = false
        isLiveStream = false
        frozenTicks = 0
        lastPolledPos = -1L
        hasMedia = false
        endCrossfadeGracefully()
        stopStandbyAndClearPrepared()
        _playbackState.value = PlaybackState.IDLE
        _position.value = 0L
        _duration.value = 0L
        _bufferedUntil.value = 0L
        if (isMpvDisabled) return
        mpvPlayer.stop()
    }

    /**
     * Seek de usuario en ms exactos (no porcentaje): mpv mapea
     * `absolute-percent` con SU estimación de duración — desviada en streams —,
     * así que el porcentaje caía en otro punto y `hr-seek=no` lo retrasaba al
     * keyframe anterior. Con segundos absolutos + exact cae donde se pidió.
     * Siempre se quiere SEGUIR en esta pista, así que el ended que mpv pueda
     * disparar al re-resolver se ignora.
     */
    fun seekTo(millis: Long) {
        if (isMpvDisabled || isLiveStream) return
        endCrossfadeGracefully()
        endNotified = false
        frozenTicks = 0
        val dur = _duration.value
        val seekTarget = if (dur > 0) {
            millis.coerceIn(0L, (dur - END_SEEK_MARGIN_MS).coerceAtLeast(0L))
        } else {
            millis.coerceAtLeast(0L)
        }
        lastPolledPos = seekTarget
        mpvPlayer.seekToMs(seekTarget)
        _position.value = seekTarget
    }

    fun setVolume(value: Int) {
        _volume.value = value
        applyVolumeToDecks()
    }

    fun toggleMute() {
        if (_volume.value > 0) {
            _previousVolume = _volume.value
            setVolume(0)
        } else {
            setVolume(_previousVolume)
        }
    }

    fun setEqualizer(bands: List<Float>) {
        lastEqualizer = bands
        if (isMpvDisabled) return
        deckA.setEqualizer(bands)
        deckB.setEqualizer(bands)
    }

    /** Normalización de volumen LUFS (-1 = desactivado). */
    fun setLoudness(lufs: Int) {
        lastLoudness = lufs
        if (isMpvDisabled) return
        deckA.setLoudness(lufs)
        deckB.setLoudness(lufs)
    }

    fun setCrossfadeEnabled(enabled: Boolean) {
        lastGapless = enabled
        if (isMpvDisabled) return
        deckA.setGaplessAudio(enabled)
        deckB.setGaplessAudio(enabled)
    }

    fun setPlaybackSpeed(value: Float) {
        lastSpeed = value
        if (isMpvDisabled) return
        deckA.setSpeed(value)
        deckB.setSpeed(value)
    }

    fun release() {
        tickJob?.cancel()
        crossfadeRampJob?.cancel()
        if (!isMpvDisabled) {
            runCatching { deckA.dispose() }
            runCatching { deckB.dispose() }
        }
        scope.cancel()
    }

    private fun requestRecovery(atMs: Long) {
        val now = System.currentTimeMillis()
        if (now - lastRecoveryAtMs < RECOVERY_COOLDOWN_MS) return
        lastRecoveryAtMs = now
        frozenTicks = 0
        if (_playbackState.value != PlaybackState.LOADING) {
            _playbackState.value = PlaybackState.BUFFERING
        }
        _recoveryRequests.tryEmit(atMs.coerceAtLeast(0L))
    }

    private fun startPositionTicker() {
        if (isMpvDisabled) return
        tickJob = scope.launch {
            while (isActive) {
                try {
                    val state = _playbackState.value
                    val shouldPoll = state == PlaybackState.PLAYING ||
                        state == PlaybackState.LOADING ||
                        state == PlaybackState.BUFFERING ||
                        (userWantsPlay && hasMedia && state != PlaybackState.ENDED)

                    if (shouldPoll) {
                        val dur = if (isLiveStream) {
                            0L
                        } else {
                            mpvPlayer.getDurationOrNull() ?: _duration.value
                        }
                        if (_duration.value != dur) _duration.value = dur
                        // Si mpv no entrega time-pos en este instante, conservar la
                        // última posición en vez de saltar a 0 (letras/progreso).
                        val pos = mpvPlayer.getCurrentPositionOrNull() ?: _position.value.coerceAtLeast(0L)
                        if (_position.value != pos) _position.value = pos
                        val cacheAheadMs = if (isLiveStream) 0L else mpvPlayer.getDemuxerCacheDurationMs()
                        _bufferedUntil.value = if (dur > 0L) {
                            (pos.coerceAtLeast(0L) + cacheAheadMs).coerceIn(0L, dur)
                        } else {
                            0L
                        }

                        if (!isTransitioning && hasMedia) {
                            val buffering = mpvPlayer.refreshBufferingState(userWantsPlay)
                            val playing = mpvPlayer.isPlaying.value

                            when {
                                !userWantsPlay -> {
                                    // pause/stop manual ya fijaron PAUSED/IDLE
                                }
                                buffering -> {
                                    endNotified = false
                                    if (_playbackState.value != PlaybackState.LOADING) {
                                        _playbackState.value = PlaybackState.BUFFERING
                                    }
                                }
                                playing -> {
                                    endNotified = false
                                    if (_playbackState.value != PlaybackState.PLAYING) {
                                        _playbackState.value = PlaybackState.PLAYING
                                    }
                                }
                                _playbackState.value == PlaybackState.PLAYING ||
                                    _playbackState.value == PlaybackState.BUFFERING -> {
                                    // Sin playing ni buffer claro: no flip a PAUSED si el usuario
                                    // quiere play (evita el “pause fantasma” del stall).
                                    if (_playbackState.value != PlaybackState.BUFFERING) {
                                        _playbackState.value = PlaybackState.BUFFERING
                                    }
                                }
                            }

                            // Watchdog: posición congelada con intención de reproducir.
                            if (userWantsPlay &&
                                pos >= MIN_POS_FOR_STALL_MS &&
                                state != PlaybackState.LOADING &&
                                state != PlaybackState.ENDED
                            ) {
                                if (lastPolledPos >= 0 && kotlin.math.abs(pos - lastPolledPos) < 200L) {
                                    frozenTicks++
                                    if (frozenTicks >= STALL_TICKS) {
                                        log.warning("position stall @${pos}ms (${frozenTicks} ticks) — recovery")
                                        requestRecovery(pos)
                                    }
                                } else {
                                    frozenTicks = 0
                                }
                                lastPolledPos = pos
                            } else if (!userWantsPlay) {
                                frozenTicks = 0
                                lastPolledPos = pos
                            }
                        }
                    }
                } catch (_: Throwable) {
                    // ticker en segundo plano
                }
                delay(TICK_MS.milliseconds)
            }
        }
    }

    fun stopAudioOnly() {
        isTransitioning = true
        endNotified = false
        userWantsPlay = true // vamos a cargar otra URL enseguida
        frozenTicks = 0
        lastPolledPos = -1L
        _position.value = 0L
        _duration.value = 0L
        _bufferedUntil.value = 0L
        endCrossfadeGracefully()
        crossfadePrepared = false
        if (isMpvDisabled) return
        scope.launch {
            try {
                if (standbyPlayer !== crossfadeOutPlayer) standbyPlayer.stop()
            } catch (_: Throwable) { /* ignorar */ }
            try {
                mpvPlayer.pause()
            } catch (_: Throwable) { /* ignorar */ }
        }
    }
}
