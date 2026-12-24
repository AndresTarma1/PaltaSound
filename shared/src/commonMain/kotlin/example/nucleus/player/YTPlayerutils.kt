package example.nucleus.player

import example.nucleus.data.repository.AudioQuality
import example.nucleus.utils.cipher.PoTokenManager
import example.nucleus.utils.cipher.PoTokenGenerator
import example.nucleus.utils.cipher.PoTokenResult
import example.nucleus.innertube.YouTube
import example.nucleus.innertube.models.YouTubeClient
import example.nucleus.innertube.models.response.PlayerResponse
import example.nucleus.utils.cipher.PlayerJsFetcher
import io.github.aakira.napier.Napier
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext

object YTPlayerutils {
    private val webResponseClients = setOf("WEB", "WEB_REMIX", "WEB_CREATOR", "TVHTML5")

    private fun responseAccountTag(): Int = YouTube.cookie?.hashCode() ?: 0

    /** Clientes cuya respuesta /player se puede reutilizar sin PoToken web ni transformación n. */
    private fun canReuseResponseForVideo(client: YouTubeClient): Boolean =
        !client.useWebPoTokens && client.clientName !in webResponseClients
    /**
     * Resuelve los datos de reproducción y la URL del stream para un video con la calidad de audio especificada.
     *
     * @return Un `Result` que contiene los datos de reproducción resueltos y la URL del stream.
     */
    suspend fun playerResponseForPlayback(
        videoId: String,
        playlistId: String? = null,
        audioQuality: AudioQuality = AudioQuality.NORMAL,
    ): Result<PlaybackData> = runCatching {

        val signatureTimestamp = getSignatureTimestampOrNull(videoId)
        Napier.i { "Signature timestamp for $videoId: $signatureTimestamp" }

        val isLoggedIn = YouTube.cookie != null

        if (YouTube.visitorData == null) {
            YouTube.visitorData().onSuccess { vd ->
                YouTube.visitorData = vd
                Napier.i("visitorData obtained: ${vd.take(8)}...")
            }.onFailure {
                Napier.w("Failed to fetch visitorData: ${it.message}")
            }
        }

        // PoToken vía sidecar rustypipe-botguard (ver RustyPipeBotGuardSidecar): el runtime
        // de BotGuard corre en un proceso externo con entorno JSDOM (desde 2026 el minter
        // WebPO no se entrega a runtimes embebidos con shims stub).
        //  - playerRequestPoToken va en el body del /player del cliente principal.
        //  - streamingDataPoToken se agrega como pot= a las URLs de los clientes web,
        //    lo que re-habilita sus formatos de solo-audio de alta calidad.
        // Si visitorData aún no está listo o la generación falla/excede el timeout,
        // seguimos sin poToken: los clientes no-web + yt-dlp cubren el playback.
        var poTokenResult: PoTokenResult? = YouTube.visitorData?.let { vd ->
            PoTokenManager.getWebClientPoToken(videoId, vd)
        }

        val clientAttempts = mutableListOf<ClientAttempt>()
        fun recordAttempt(name: String, outcome: String) {
            clientAttempts += ClientAttempt(name, outcome)
        }

        val mainPlayerResult = YouTube.player(
                videoId,
                playlistId,
                FallbackClients.mainClient,
                signatureTimestamp,
                poTokenResult?.playerRequestPoToken,
            )
        var mainPlayerResponse = mainPlayerResult.getOrNull()
        if (mainPlayerResponse == null) {
            recordAttempt(
                FallbackClients.mainClient.clientName,
                "sin respuesta: ${mainPlayerResult.exceptionOrNull()?.message?.take(100) ?: "error"}",
            )
            Napier.w(
                "Player request failed for ${FallbackClients.mainClient.clientName} on $videoId " +
                    "(${mainPlayerResult.exceptionOrNull()?.message}); continuing with fallback clients",
            )
        }
        Napier.d("Resolving playback stream for $videoId with quality=$audioQuality signatureTimestamp=$signatureTimestamp")
        var audioConfig = mainPlayerResponse?.playerConfig?.audioConfig
        var videoDetails = mainPlayerResponse?.videoDetails
        var playbackTracking = mainPlayerResponse?.playbackTracking
        var resolvedClientName = FallbackClients.mainClient.clientName
        var resolvedClient = FallbackClients.mainClient
        var format: PlayerResponse.StreamingData.Format? = null
        var streamUrl: String? = null
        var streamExpiresInSeconds: Int? = null
        var streamPlayerResponse: PlayerResponse? = null
        var resolvedLive = false
        // Si un cliente web falla validate (403 del CDN con pot de snapshot envejecido),
        // se reintenta la cadena UNA vez con pot de streaming fresco (--no-snapshot).
        var refreshed = false
        var snapshotResetDone = false
        var sawWeb403 = false

        while (true) {
            format = null
            streamUrl = null
            streamExpiresInSeconds = null
            streamPlayerResponse = null
            sawWeb403 = false

            for (clientIndex in (-1 until FallbackClients.streamFallbackClients.size)) {
            format = null
            streamUrl = null
            streamExpiresInSeconds = null
            resolvedLive = false

            val client = if (clientIndex == -1) {
                streamPlayerResponse = mainPlayerResponse
                null
            } else {
                val fallbackClient = FallbackClients.streamFallbackClients[clientIndex]
                if (fallbackClient.loginRequired && !isLoggedIn && YouTube.cookie == null) {
                    recordAttempt(fallbackClient.clientName, "omitido: requiere sesión")
                    Napier.d("Skipping playback client ${fallbackClient.clientName} for $videoId because login is required")
                    continue
                }
                val clientPoToken =
                    if (fallbackClient.useWebPoTokens) poTokenResult?.playerRequestPoToken else null
                val result = YouTube.player(videoId, playlistId, fallbackClient, signatureTimestamp, clientPoToken)
                streamPlayerResponse = result.getOrNull()
                if (streamPlayerResponse == null) {
                    recordAttempt(
                        fallbackClient.clientName,
                        "sin respuesta: ${result.exceptionOrNull()?.message?.take(100) ?: "error"}",
                    )
                    Napier.w("Player response null for ${fallbackClient.clientName} for $videoId: ${result.exceptionOrNull()?.message}")
                }
                fallbackClient
            }

            // Sin poToken, los clientes web (useWebPoTokens) dan error 403 en el CDN y cargarían
            // player.js para sig/n: se omite su resolución de stream. CON poToken válido pasan a
            // ser candidatos (formatos de solo-audio de alta calidad); WEB_REMIX sigue sirviendo
            // como fuente de metadatos arriba. Excepción: si el response trae un manifiesto HLS/DASH
            // de directo, se acepta aunque no haya PoToken (el manifiesto no usa URLs de formatos).
            val webNeedsPoToken =
                (client ?: FallbackClients.mainClient).useWebPoTokens && poTokenResult == null
            val responseHasLiveManifest = streamPlayerResponse?.streamingData?.let { sd ->
                !sd.hlsManifestUrl.isNullOrBlank() || !sd.dashManifestUrl.isNullOrBlank()
            } == true
            if (webNeedsPoToken && !responseHasLiveManifest) {
                recordAttempt(
                    (client ?: FallbackClients.mainClient).clientName,
                    "omitido: sin PoToken",
                )
                continue
            }

            if (streamPlayerResponse?.playabilityStatus?.status == "OK") {
                val responseToUse = streamPlayerResponse
                val clientName = client?.clientName ?: FallbackClients.mainClient.clientName
                // The initial client is only a preference, not a prerequisite. When
                // it fails, keep metadata tied to the first playable response instead.
                audioConfig = responseToUse.playerConfig?.audioConfig ?: audioConfig
                videoDetails = responseToUse.videoDetails ?: videoDetails
                playbackTracking = responseToUse.playbackTracking ?: playbackTracking
                Napier.d("Trying playback client $clientName for $videoId")
                val liveClient = client ?: FallbackClients.mainClient
                resolvedClient = liveClient
                val livePot = poTokenResult?.streamingDataPoToken
                val responseStreaming = responseToUse.streamingData
                val declaredLive = responseToUse.videoDetails?.isLiveContent == true ||
                    responseToUse.videoDetails?.isLive == true
                val hlsManifest = responseStreaming?.hlsManifestUrl?.takeIf { it.isNotBlank() }
                val liveManifest = hlsManifest
                    ?: responseStreaming?.dashManifestUrl?.takeIf { it.isNotBlank() }
                fun livePlayback(): PlaybackData {
                    val manifestUrl = appendStreamingPot(liveManifest!!, liveClient, livePot)
                    resolvedClientName = clientName
                    recordAttempt(clientName, "resuelto (directo)")
                    Napier.i("Resolved LIVE manifest for $videoId using client $clientName")
                    return PlaybackData(
                        audioConfig = audioConfig,
                        videoDetails = videoDetails,
                        playbackTracking = playbackTracking,
                        format = liveFormat(manifestUrl, isHls = hlsManifest != null),
                        streamUrl = manifestUrl,
                        streamExpiresInSeconds = responseStreaming?.expiresInSeconds?.takeIf { it > 0 } ?: 21600,
                        clientName = clientName,
                        clientAttempts = clientAttempts.toList(),
                        isLive = true,
                    )
                }
                if (declaredLive && liveManifest != null) {
                    return@runCatching livePlayback()
                }

                format = FormatSelector.findFormat(responseToUse, audioQuality)
                if (format == null) {
                    if (liveManifest != null) {
                        return@runCatching livePlayback()
                    }
                    recordAttempt(clientName, "sin formato de audio")
                    Napier.w("No audio format found for $videoId using client $clientName")
                    continue
                }
                resolvedLive = declaredLive

                resolvedClientName = clientName
                val cacheKey = "$videoId|${format.itag}|$clientName"
                val cachedFinal = StreamCache.get(cacheKey)
                val fromCache = cachedFinal != null
                streamUrl = cachedFinal

                if (streamUrl == null) {
                    streamUrl = withContext(Dispatchers.IO) {
                        StreamUrlResolver.resolveUrl(format, videoId, responseToUse)
                    }
                }

                if (streamUrl == null) {
                    recordAttempt(clientName, "sin URL de stream")
                    Napier.w("No stream URL found for $videoId itag=${format.itag} using client $clientName")
                    continue
                }

                // Agregar pot=streamingDataPoToken para clientes con PoToken habilitado (WEB_REMIX, WEB, TVHTML5).
                val effectiveClient = client ?: FallbackClients.mainClient
                val streamingPot = poTokenResult?.streamingDataPoToken

                // Si vino de caché, la URL ya es final (n + pot); no re-transformar.
                if (!fromCache) {
                    // Transformación de n solo para clientes web (igual que Metrolist). Los clientes no-web (VISIONOS,
                    // IOS, ANDROID_VR, ...) obtienen URLs cuya n está ausente o ya es manejada por NewPipe;
                    // transformarlas con la función n del reproductor web las rompería.
                    val needsNTransform = effectiveClient.useWebPoTokens ||
                        effectiveClient.clientName in listOf("WEB", "WEB_REMIX", "WEB_CREATOR", "TVHTML5")
                    if (needsNTransform) {
                        val transformed = StreamUrlResolver.applyNTransform(streamUrl)
                        if (transformed == null) {
                            recordAttempt(clientName, "falló la transformación n")
                            Napier.w("N-transform failed for $videoId itag=${format.itag}; trying fallback client")
                            if (effectiveClient.useWebPoTokens && streamingPot != null) sawWeb403 = true
                            continue
                        }
                        streamUrl = transformed
                    }
                    if (effectiveClient.useWebPoTokens && streamingPot != null) {
                        val separator = if (streamUrl.contains('?')) "&" else "?"
                        // El token es base64url ([A-Za-z0-9_-]); solo el padding '=' requiere escape.
                        streamUrl = streamUrl + separator + "pot=" + streamingPot.replace("=", "%3D")
                    }

                    // Cachear la URL FINAL (n + pot).
                    val ttl = minOf(
                        streamPlayerResponse.streamingData?.expiresInSeconds?.times(1000L)
                            ?: 300_000L,
                        300_000L,
                    )
                    StreamCache.put(cacheKey, streamUrl, ttl)
                }

                streamExpiresInSeconds = streamPlayerResponse.streamingData?.expiresInSeconds
                if (streamExpiresInSeconds == null) {
                    Napier.w("Missing stream expiry for $videoId using client $clientName; defaulting to 6h")
                    streamExpiresInSeconds = 21600 // 6 hours default
                }

                if (clientIndex == FallbackClients.streamFallbackClients.size - 1) {
                    recordAttempt(clientName, "resuelto")
                    break
                }

                if (StreamUrlResolver.validate(streamUrl)) {
                    recordAttempt(clientName, "resuelto")
                    Napier.d("Resolved stream for $videoId using client $clientName itag=${format.itag}")
                    break
                } else {
                    recordAttempt(clientName, "validación HTTP fallida")
                    Napier.w("Stream URL validation failed for $videoId using client $clientName itag=${format.itag}; trying fallback client")
                    // Un 403 aquí con pot de snapshot suele ser integrity token envejecido:
                    // el reintento de abajo lo reemplaza por un mint fresco.
                    if (effectiveClient.useWebPoTokens && streamingPot != null) sawWeb403 = true
                }
            } else if (streamPlayerResponse != null) {
                recordAttempt(
                    (client ?: FallbackClients.mainClient).clientName,
                    "no reproducible: ${streamPlayerResponse.playabilityStatus.status}" +
                        (streamPlayerResponse.playabilityStatus.reason?.let { " — $it" } ?: ""),
                )
                Napier.w(
                    "Playback client response not OK for $videoId: status=${streamPlayerResponse.playabilityStatus.status}, reason=${streamPlayerResponse.playabilityStatus.reason}",
                )
            }
        }

        val complete = streamPlayerResponse != null &&
            streamPlayerResponse.playabilityStatus.status == "OK" &&
            streamExpiresInSeconds != null && format != null && streamUrl != null
        if (complete) {
            if (canReuseResponseForVideo(resolvedClient)) {
                VideoResponseCache.put(
                    videoId = videoId,
                    accountTag = responseAccountTag(),
                    response = streamPlayerResponse,
                    client = resolvedClient,
                    expiresInSeconds = streamExpiresInSeconds,
                )
            }
            return@runCatching PlaybackData(
                audioConfig,
                videoDetails,
                playbackTracking,
                format,
                streamUrl,
                streamExpiresInSeconds,
                resolvedClientName,
                clientAttempts.toList(),
                isLive = resolvedLive,
            )
        }

        // Reintentos ante 403 de clientes web, ANTES de rendirse: estos bloques
        // estaban tras los throw de abajo y casi nunca se alcanzaban.
        // 1) Pot de streaming fresco (--no-snapshot) dentro de la misma sesión.
        if (sawWeb403 && !refreshed && poTokenResult != null) {
            refreshed = true
            val fresh = PoTokenGenerator.mintVideoFresh(videoId)
            if (fresh != null) {
                poTokenResult = poTokenResult.copy(streamingDataPoToken = fresh)
                Napier.i("[PoToken] reintento de $videoId con pot de streaming fresco")
                continue
            }
        }
        // 2) El 403 persiste: el snapshot puede estar ligado a otra sesión/IP.
        // Invalidarlo y recrear la sesión PoToken una vez, en vez de seguir
        // acuñando desde el mismo snapshot rancio toda la sesión.
        if (sawWeb403 && refreshed && !snapshotResetDone) {
            snapshotResetDone = true
            Napier.w("[PoToken] 403 web persistente en $videoId: invalidando snapshot y recreando sesión")
            PoTokenManager.invalidateSnapshotAndRecreate()
            val vd = YouTube.visitorData
            if (vd != null) {
                poTokenResult = PoTokenManager.getWebClientPoToken(videoId, vd) ?: poTokenResult
            }
            continue
        }

        if (streamPlayerResponse == null) {
            throw mainPlayerResult.exceptionOrNull()
                ?: Exception("No player response from any playback client")
        }
        if (streamPlayerResponse.playabilityStatus.status != "OK") {
            throw Error(streamPlayerResponse.playabilityStatus.reason ?: "Unknown error")
        }
        if (streamExpiresInSeconds == null) throw Exception("Missing stream expire time")
        if (format == null) throw Exception("Could not find format")
        if (streamUrl == null) throw Exception("Could not find stream url")


        error("unreachable: complete o retry debieron resolver arriba")
    }
    throw AssertionError("unreachable: el loop de clientes siempre retorna o lanza")
}

    suspend fun playerResponseForMetadata(
        videoId: String,
        playlistId: String? = null,
    ): Result<PlayerResponse> {
        return YouTube.player(videoId, playlistId, client = FallbackClients.mainClient)
    }

    /**
     * URL de `videostatsPlaybackUrl` para registrar la reproducción en el historial de la cuenta.
     *
     * POR QUÉ UNA LLAMADA APARTE, Y CON OTRO CLIENTE
     * -----------------------------------------------
     * `playerResponseForMetadata` usa [FallbackClients.mainClient], que es `VISIONOS`: vale para
     * resolver audio, pero ese cliente está declarado con `loginSupported = false`, así que su
     * `playbackTracking` no lleva ningún contexto de cuenta. La URL que sale de ahí lleva `cl=`
     * de visionOS, y al pedirla declarando `c=WEB_REMIX` YouTube no tiene contra qué escribir el
     * historial: o lo ignora o lo rechaza, y en ambos casos no sale nada.
     *
     * Aquí se pide con `WEB_REMIX`, que sí es cliente de Music autenticado, y solo se extrae el
     * tracking. No se toca el cliente del stream: ese camino esta optimizado y cambiarlo seria
     * arriesgar la reproduccion por una question de historial.
     *
     * Ojo: la respuesta cacheada durante la resolucion del stream sigue viniendo de `VISIONOS`
     * (ver [playerResponseForPlayback]), y es la que se usa cuando hay cache. Por eso, si el
     * registro sigue sin aparecer, hay que mirar tambien ahi y no solo en esta funcion.
     */
    suspend fun playbackTrackingUrl(videoId: String): String? =
        YouTube.player(videoId, client = YouTubeClient.WEB_REMIX)
            .getOrNull()
            ?.playbackTracking
            ?.videostatsPlaybackUrl
            ?.baseUrl
            ?.takeIf { it.isNotBlank() }

    /**
     * `sts` real del player.js de YouTube asociado al [videoId], extraído del mismo base.js
     * que usa el solucionador EJS para sig/n ([PlayerJsFetcher]). Es el canal que usa Metrolist
     * (leer `signatureTimestamp` del player.js), funciona sin sesión y es estable frente a
     * cambios de layout. Si no se puede obtener, devuelve null y [InnerTube] omite `playbackContext`
     * (mejor que inventar un valor tipo "días desde epoch").
     */
    private suspend fun getSignatureTimestampOrNull(videoId: String): Int? =
        PlayerJsFetcher.getSignatureTimestamp()

    private fun appendStreamingPot(url: String, client: YouTubeClient, poToken: String?): String {
        if (poToken == null || !client.useWebPoTokens) return url
        if (url.contains("pot=", ignoreCase = true)) return url
        val separator = if (url.contains('?')) "&" else "?"
        return url + separator + "pot=" + poToken.replace("=", "%3D")
    }

    /**
     * Resuelve un vídeo de YouTube usando la misma cadena de clientes y PoTokens
     * que la reproducción de audio (VISIONOS + fallbacks con sesión/PoToken).
     *
     * Devuelve URLs directas de vídeo/audio listas para el proxy local de mpv.
     * Prefiere pistas adaptativas MP4 (H.264 hasta [maxHeight]) y recurre al
     * formato progresivo muxido si no hay pistas separadas válidas.
     */
    suspend fun resolveVideoPlayback(
        videoId: String,
        maxHeight: Int = 1080,
    ): Result<ResolvedVideoPlayback> = runCatching {
        val startedAtMs = System.currentTimeMillis()
        val accountTag = responseAccountTag()
        val cachedResponse = VideoResponseCache.get(videoId, accountTag)
        if (cachedResponse != null) {
            val reused = resolveVideoFromResponse(
                videoId = videoId,
                response = cachedResponse.response,
                client = cachedResponse.client,
                poTokenResult = null,
                maxHeight = maxHeight,
                onWeb403 = {},
            )
            if (reused != null) {
                Napier.i(
                    "[VideoResolve] " + videoId + " reutilizado de audio en " +
                        (System.currentTimeMillis() - startedAtMs) + "ms cliente=" +
                        reused.clientName + " muxed=" + reused.muxed,
                )
                return@runCatching reused
            }
            VideoResponseCache.invalidate(videoId)
            Napier.w(
                "[VideoResolve] respuesta de audio en caché no sirvió para " + videoId +
                    "; resolviendo de nuevo",
            )
        }
        val signatureTimestamp = getSignatureTimestampOrNull(videoId)
        val isLoggedIn = YouTube.cookie != null
        if (YouTube.visitorData == null) {
            YouTube.visitorData().onSuccess { vd -> YouTube.visitorData = vd }
        }
        var poTokenResult: PoTokenResult? = YouTube.visitorData?.let { vd ->
            PoTokenManager.getWebClientPoToken(videoId, vd)
        }
        var refreshedPot = false
        var snapshotResetDone = false
        val clients = buildList {
            add(FallbackClients.mainClient)
            addAll(FallbackClients.streamFallbackClients.toList())
        }

        while (true) {
            var sawWeb403 = false
            for (client in clients) {
                if (client !== FallbackClients.mainClient &&
                    client.loginRequired && !isLoggedIn && YouTube.cookie == null
                ) {
                    Napier.d("[VideoResolve] omitido " + client.clientName + ": requiere sesión para " + videoId)
                    continue
                }
                if (client.useWebPoTokens && poTokenResult == null) {
                    Napier.d("[VideoResolve] omitido " + client.clientName + ": sin PoToken para " + videoId)
                    continue
                }
                val clientPot =
                    if (client.useWebPoTokens) poTokenResult?.playerRequestPoToken else null
                val result = YouTube.player(
                    videoId = videoId,
                    playlistId = null,
                    client = client,
                    signatureTimestamp = signatureTimestamp,
                    poToken = clientPot,
                )
                val error = result.exceptionOrNull()
                if (error is CancellationException) throw error
                val response = result.getOrNull()
                if (response == null) {
                    Napier.w(
                        "[VideoResolve] " + client.clientName + " sin respuesta para " + videoId + ": " +
                            (error?.message ?: "error"),
                    )
                    continue
                }
                if (response.playabilityStatus.status != "OK") {
                    Napier.w(
                        "[VideoResolve] " + client.clientName + " " +
                            response.playabilityStatus.status + " para " + videoId + ": " +
                            (response.playabilityStatus.reason ?: ""),
                    )
                    continue
                }
                val resolved = resolveVideoFromResponse(
                    videoId = videoId,
                    response = response,
                    client = client,
                    poTokenResult = poTokenResult,
                    maxHeight = maxHeight,
                    onWeb403 = { sawWeb403 = true },
                )
                if (resolved != null) {
                    Napier.i(
                        "[VideoResolve] " + videoId + " resuelto con " + client.clientName +
                            " en " + (System.currentTimeMillis() - startedAtMs) + "ms" +
                            " (muxed=" + resolved.muxed +
                            ", video=" + resolved.videoUrl.length + ")",
                    )
                    return@runCatching resolved
                }
            }
            if (sawWeb403 && !refreshedPot) {
                refreshedPot = true
                val fresh = PoTokenGenerator.mintVideoFresh(videoId)
                if (fresh != null && poTokenResult != null) {
                    poTokenResult = poTokenResult.copy(streamingDataPoToken = fresh)
                    Napier.i("[VideoResolve] reintento de " + videoId + " con PoToken fresco")
                    continue
                }
            }
            if (sawWeb403 && refreshedPot && !snapshotResetDone) {
                snapshotResetDone = true
                PoTokenManager.invalidateSnapshotAndRecreate()
                val vd = YouTube.visitorData
                if (vd != null) {
                    PoTokenManager.getWebClientPoToken(videoId, vd)?.let { poTokenResult = it }
                    Napier.i("[VideoResolve] reintento de " + videoId + " con snapshot PoToken renovado")
                    continue
                }
            }
            throw Exception("No playable video stream for " + videoId)
        }
        error("unreachable")
    }

    private suspend fun resolveVideoFromResponse(
        videoId: String,
        response: PlayerResponse,
        client: YouTubeClient,
        poTokenResult: PoTokenResult?,
        maxHeight: Int,
        onWeb403: () -> Unit,
    ): ResolvedVideoPlayback? {
        val streaming = response.streamingData ?: return null
        val title = response.videoDetails?.title

        val adaptiveVideo = selectAdaptiveVideoFormat(response, maxHeight)
        val adaptiveAudio = selectAdaptiveAudioFormat(response)
        if (adaptiveVideo != null && adaptiveAudio != null) {
            val videoUrl = resolveVideoFormatUrl(
                videoId, adaptiveVideo, response, client, poTokenResult,
            )
            if (videoUrl == null) {
                if (client.useWebPoTokens) onWeb403()
            } else {
                val audioUrl = resolveVideoFormatUrl(
                    videoId, adaptiveAudio, response, client, poTokenResult,
                )
                if (audioUrl != null) {
                    // Dos probes HTTP en paralelo en vez de encadenar dos round-trips.
                    val (videoOk, audioOk) = coroutineScope {
                        val videoCheck = async { StreamUrlResolver.validate(videoUrl) }
                        val audioCheck = async { StreamUrlResolver.validate(audioUrl) }
                        videoCheck.await() to audioCheck.await()
                    }
                    if (videoOk && audioOk) {
                        return ResolvedVideoPlayback(
                            videoUrl = videoUrl,
                            audioUrl = audioUrl,
                            muxed = false,
                            clientName = client.clientName,
                            title = title,
                        )
                    }
                    if (!videoOk && client.useWebPoTokens) onWeb403()
                }
            }
        }

        val muxed = selectMuxedFormat(response, maxHeight)
        if (muxed != null) {
            val url = resolveVideoFormatUrl(
                videoId, muxed, response, client, poTokenResult,
            )
            if (url != null && StreamUrlResolver.validate(url)) {
                return ResolvedVideoPlayback(
                    videoUrl = url,
                    audioUrl = null,
                    muxed = true,
                    clientName = client.clientName,
                    title = title,
                )
            }
            if (client.useWebPoTokens) onWeb403()
        }
        return null
    }

    private suspend fun resolveVideoFormatUrl(
        videoId: String,
        format: PlayerResponse.StreamingData.Format,
        response: PlayerResponse,
        client: YouTubeClient,
        poTokenResult: PoTokenResult?,
    ): String? {
        var url = withContext(Dispatchers.IO) {
            StreamUrlResolver.resolveUrl(format, videoId, response)
        } ?: return null
        val needsNTransform = client.useWebPoTokens ||
            client.clientName in listOf("WEB", "WEB_REMIX", "WEB_CREATOR", "TVHTML5")
        if (needsNTransform) {
            url = StreamUrlResolver.applyNTransform(url) ?: return null
        }
        if (client.useWebPoTokens && poTokenResult?.streamingDataPoToken != null) {
            url = appendStreamingPot(url, client, poTokenResult.streamingDataPoToken)
        }
        return url
    }

    fun selectAdaptiveVideoFormat(
        response: PlayerResponse,
        maxHeight: Int,
    ): PlayerResponse.StreamingData.Format? {
        val adaptive = response.streamingData?.adaptiveFormats.orEmpty()
            .filter { !it.isAudio && it.mimeType.startsWith("video/mp4") && it.height != null }
        val underLimit = adaptive.filter { (it.height ?: 0) <= maxHeight }
        val pool = underLimit.ifEmpty { adaptive }
        val avc = pool.filter { it.mimeType.contains("avc1", ignoreCase = true) }.ifEmpty { pool }
        return avc.maxWithOrNull(
            compareBy<PlayerResponse.StreamingData.Format> { it.height ?: 0 }
                .thenBy { it.bitrate },
        )
    }

    fun selectAdaptiveAudioFormat(
        response: PlayerResponse,
    ): PlayerResponse.StreamingData.Format? {
        val adaptive = response.streamingData?.adaptiveFormats.orEmpty()
            .filter { it.isAudio && it.isOriginal }
        val mp4 = adaptive.filter { it.mimeType.startsWith("audio/mp4") }
        return mp4.ifEmpty { adaptive }.maxByOrNull { it.bitrate }
    }

    fun selectMuxedFormat(
        response: PlayerResponse,
        maxHeight: Int,
    ): PlayerResponse.StreamingData.Format? {
        val formats = response.streamingData?.formats.orEmpty()
            .filter { !it.isAudio && it.mimeType.startsWith("video/mp4") }
        val underLimit = formats.filter { (it.height ?: 0) <= maxHeight }
        val pool = underLimit.ifEmpty { formats }
        val avc = pool.filter { it.mimeType.contains("avc1", ignoreCase = true) }.ifEmpty { pool }
        return avc.maxWithOrNull(
            compareBy<PlayerResponse.StreamingData.Format> { it.height ?: 0 }
                .thenBy { it.bitrate },
        )
    }

    private fun liveFormat(url: String, isHls: Boolean): PlayerResponse.StreamingData.Format =
        PlayerResponse.StreamingData.Format(
            itag = 0,
            url = url,
            mimeType = if (isHls) "application/vnd.apple.mpegurl" else "application/dash+xml",
            bitrate = 0,
            width = null,
            height = null,
            contentLength = null,
            quality = "LIVE",
            fps = null,
            qualityLabel = "LIVE",
            averageBitrate = null,
            audioQuality = "LIVE",
            approxDurationMs = null,
            audioSampleRate = null,
            audioChannels = null,
            loudnessDb = null,
            lastModified = null,
            signatureCipher = null,
            cipher = null,
            audioTrack = null,
        )
}
