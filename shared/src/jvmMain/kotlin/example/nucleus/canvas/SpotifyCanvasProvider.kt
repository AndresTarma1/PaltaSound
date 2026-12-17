package example.nucleus.canvas

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.util.UUID
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Spotify Canvas sin login de usuario.
 *
 * Obtiene un token anónimo del web player (TOTP), busca el track por Pathfinder y lee el
 * Canvas de índices públicos validando siempre que la URL final sea de scdn.co.
 */
internal class SpotifyCanvasProvider(
    private val http: CanvasHttp = CanvasHttp(),
) : CanvasProvider {
    override val source: CanvasSource = CanvasSource.SPOTIFY_CANVAS

    @Volatile
    private var accessToken: String? = null
    @Volatile
    private var accessTokenExpiresAtMs: Long = 0L
    @Volatile
    private var clientToken: String? = null
    @Volatile
    private var clientTokenFetchedAtMs: Long = 0L
    private val authMutex = Mutex()
    private val deviceId = UUID.randomUUID().toString()

    override suspend fun resolve(
        title: String,
        artist: String,
        primaryArtist: String,
        album: String?,
        durationMs: Long?,
        explicit: Boolean?,
    ): String? {
        if (title.isBlank() || primaryArtist.isBlank()) return null
        val trackIds = searchMatchingTrackIds(title, artist, primaryArtist, album, durationMs)
        for (trackId in trackIds) {
            publicCanvas(trackId)?.let { return it }
        }
        return null
    }

    private suspend fun searchMatchingTrackIds(
        title: String,
        artist: String,
        primaryArtist: String,
        album: String?,
        durationMs: Long?,
    ): List<String> {
        val variables = buildJsonObject {
            put("query", "$title $artist")
            put("limit", 10)
            put("offset", 0)
            put("numberOfTopResults", 10)
            put("includeArtistHasConcertsField", false)
            put("includeAudiobooks", true)
            put("includeAuthors", false)
            put("includePreReleases", true)
            put("includeAlbumPreReleases", false)
            put("includeEpisodeContentRatingsV2", true)
            put(
                "sectionFilters",
                buildJsonArray {
                    add("GENERIC")
                    add("VIDEO_CONTENT")
                },
            )
        }
        val response = queryPathfinder("searchTopResultsList", SPOTIFY_SEARCH_HASH, variables)
            ?: return emptyList()
        if (!response.isSuccessful || response.body.length > 512 * 1024) return emptyList()
        val root = parseObject(response.body) ?: return emptyList()
        val items = root.canvasObj("data")
            ?.canvasObj("searchV2")
            ?.canvasObj("topResultsV2")
            ?.canvasArr("itemsV2")
            ?: return emptyList()
        val result = ArrayList<String>()
        for (item in items.take(10)) {
            val track = (item as? JsonObject)?.canvasObj("item")?.canvasObj("data") ?: continue
            if (track.canvasStr("__typename") != "Track") continue
            val id = track.canvasStr("id")?.takeIf { it.isNotBlank() } ?: continue
            val artistNames = track.canvasObj("artists")
                ?.canvasArr("items")
                .orEmpty()
                .mapNotNull { entry ->
                    (entry as? JsonObject)?.canvasObj("profile")?.canvasStr("name")
                }
            if (
                matchesSpotifyTrack(
                    title = title,
                    artist = artist,
                    album = album,
                    durationMs = durationMs,
                    foundTitle = track.canvasStr("name"),
                    foundArtists = artistNames,
                    foundAlbum = track.canvasObj("albumOfTrack")?.canvasStr("name"),
                    foundDurationMs = track.canvasObj("duration")?.canvasStr("totalMilliseconds")?.toLongOrNull(),
                    primaryArtist = primaryArtist,
                )
            ) {
                result += id
                if (result.size >= MAX_TRACK_CANDIDATES) break
            }
        }
        return result.distinct()
    }

    private suspend fun queryPathfinder(
        operation: String,
        hash: String,
        variables: JsonObject,
    ): CanvasHttpResponse? {
        for (attempt in 0 until 2) {
            val tokens = ensureTokens() ?: return null
            val (access, client) = tokens
            val payload = buildJsonObject {
                put("variables", variables)
                put("operationName", operation)
                put(
                    "extensions",
                    buildJsonObject {
                        put(
                            "persistedQuery",
                            buildJsonObject {
                                put("version", 1)
                                put("sha256Hash", hash)
                            },
                        )
                    },
                )
            }
            val body = http.json.encodeToString(JsonObject.serializer(), payload)
            val response = http.postJson(
                url = "https://api-partner.spotify.com/pathfinder/v2/query",
                body = body,
                headers = mapOf(
                    "Accept" to "application/json",
                    "Content-Type" to "application/json;charset=UTF-8",
                    "Origin" to "https://open.spotify.com",
                    "Referrer" to "https://open.spotify.com/",
                    "app-platform" to "WebPlayer",
                    "spotify-app-version" to APP_VERSION,
                    "Authorization" to "Bearer $access",
                    "client-token" to client,
                    "User-Agent" to USER_AGENT,
                ),
                timeoutMs = 8_000L,
            )
            if (response.status == 401 || response.status == 403) {
                invalidateTokens(access, client)
                if (attempt == 0) continue
            }
            return response
        }
        return null
    }

    private suspend fun ensureTokens(): Pair<String, String>? = authMutex.withLock {
        val now = System.currentTimeMillis()
        val currentAccess = accessToken
        val accessValid = currentAccess != null &&
            (accessTokenExpiresAtMs <= 0L || now < accessTokenExpiresAtMs - 60_000L)
        if (!accessValid) {
            val fetched = fetchAccessToken() ?: return@withLock null
            accessToken = fetched.first
            accessTokenExpiresAtMs = fetched.second ?: (now + 60L * 60L * 1000L)
        }
        val currentClient = clientToken
        val clientValid = currentClient != null &&
            now - clientTokenFetchedAtMs < 13L * 24L * 3600L * 1000L
        if (!clientValid) {
            val fetched = fetchClientToken() ?: return@withLock null
            clientToken = fetched
            clientTokenFetchedAtMs = now
        }
        val access = accessToken ?: return@withLock null
        val client = clientToken ?: return@withLock null
        access to client
    }

    private suspend fun fetchAccessToken(): Pair<String, Long?>? {
        val code = spotifyTotpCode()
        val url =
            "https://open.spotify.com/api/token?reason=init&productType=web-player" +
                "&totp=$code&totpServer=$code&totpVer=61"
        val response = http.get(
            url = url,
            headers = mapOf(
                "Accept" to "*/*",
                "Referrer" to "https://open.spotify.com/",
                "User-Agent" to USER_AGENT,
            ),
            timeoutMs = 8_000L,
        )
        if (!response.isSuccessful || response.body.length > 64 * 1024) return null
        val root = parseObject(response.body) ?: return null
        val token = root.canvasStr("accessToken")?.takeIf { it.isNotBlank() } ?: return null
        val expiry = root.canvasStr("accessTokenExpirationTimestampMs")?.toLongOrNull()
        return token to expiry
    }

    private suspend fun fetchClientToken(): String? {
        val payload = buildJsonObject {
            put(
                "client_data",
                buildJsonObject {
                    put("client_version", APP_VERSION)
                    put("client_id", WEB_CLIENT_ID)
                    put(
                        "js_sdk_data",
                        buildJsonObject {
                            put("device_brand", "unknown")
                            put("device_model", "unknown")
                            put("os", "android")
                            put("os_version", "unknown")
                            put("device_id", deviceId)
                            put("device_type", "computer")
                        },
                    )
                },
            )
        }
        val body = http.json.encodeToString(JsonObject.serializer(), payload)
        val response = http.postJson(
            url = "https://clienttoken.spotify.com/v1/clienttoken",
            body = body,
            headers = mapOf(
                "Accept" to "application/json",
                "Content-Type" to "application/json;charset=UTF-8",
                "Origin" to "https://open.spotify.com",
                "Referrer" to "https://open.spotify.com/",
                "User-Agent" to USER_AGENT,
            ),
            timeoutMs = 8_000L,
        )
        if (!response.isSuccessful || response.body.length > 64 * 1024) return null
        val root = parseObject(response.body) ?: return null
        return root.canvasObj("granted_token")?.canvasStr("token")?.takeIf { it.isNotBlank() }
    }

    private suspend fun invalidateTokens(access: String, client: String) {
        authMutex.withLock {
            if (accessToken == access) accessToken = null
            if (clientToken == client) clientToken = null
        }
    }

    private suspend fun publicCanvas(trackId: String): String? {
        if (!TRACK_ID_REGEX.matches(trackId)) return null
        try {
            val spicy = http.get(
                url = "https://regional.canvasstore.slnode.spicylyrics.org/provider/canvaslist/$trackId",
                timeoutMs = 6_000L,
            )
            if (spicy.isSuccessful && spicy.body.length <= 64 * 1024) {
                val url = parseObject(spicy.body)
                    ?.canvasObj("data")
                    ?.canvasObj(trackId)
                    ?.canvasStr("url")
                if (isTrustedSpotifyCanvasUrl(url)) return url
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            // Probar el siguiente índice público.
        }
        try {
            val aura = http.get(
                url = "https://canvas.auramusic.site/api/canvas",
                parameters = mapOf("trackId" to trackId),
                timeoutMs = 6_000L,
            )
            if (aura.isSuccessful && aura.body.length <= 256 * 1024) {
                val url = parseObject(aura.body)?.canvasStr("canvasUrl")
                if (isTrustedSpotifyCanvasUrl(url)) return url
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            // Sin Canvas disponible.
        }
        return null
    }

    private fun parseObject(text: String): JsonObject? =
        runCatching { http.json.parseToJsonElement(text) as? JsonObject }.getOrNull()

    /** TOTP del web player de Spotify (mismo algoritmo/versión que usa spotlib de Metrolist). */
    private fun spotifyTotpCode(nowMs: Long = System.currentTimeMillis()): String {
        val key = SECRET
            .mapIndexed { index, character -> character.code xor (index % 33 + 9) }
            .joinToString("")
            .toByteArray(Charsets.UTF_8)
        val counter = nowMs / 1000L / 30L
        val mac = Mac.getInstance("HmacSHA1")
        mac.init(SecretKeySpec(key, "HmacSHA1"))
        val data = ByteArray(8)
        for (index in 0 until 8) {
            data[7 - index] = ((counter shr (8 * index)) and 0xFF).toByte()
        }
        val digest = mac.doFinal(data)
        val offset = digest[digest.size - 1].toInt() and 0x0F
        val binary =
            ((digest[offset].toInt() and 0x7F) shl 24) or
                ((digest[offset + 1].toInt() and 0xFF) shl 16) or
                ((digest[offset + 2].toInt() and 0xFF) shl 8) or
                (digest[offset + 3].toInt() and 0xFF)
        return (binary % 1_000_000).toString().padStart(6, '0')
    }

    private companion object {
        const val USER_AGENT = "Mozilla/5.0 (X11; Linux x86_64; rv:153.0) Gecko/20100101 Firefox/153.0"
        const val APP_VERSION = "1.2.96.390.gd46a85db"
        const val WEB_CLIENT_ID = "d8a5ed958d274c2e8ee717e6a4b0971d"
        const val SPOTIFY_CANVAS_HASH = "575138ab27cd5c1b3e54da54d0a7cc8d85485402de26340c2145f0f6bb5e7a9f"
        const val SPOTIFY_SEARCH_HASH = "12d940b3f7381506a82ff5382eb59b0ed65118656e6bcdfbe4cebc528f75d29d"
        const val SECRET = ",7/*F(\"rLJ2oxaKL^f+E1xvP@N"
        const val MAX_TRACK_CANDIDATES = 5
        val TRACK_ID_REGEX = Regex("[A-Za-z0-9]{22}")
    }
}
