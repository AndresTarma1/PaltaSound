package example.nucleus.canvas

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import java.util.Base64

/**
 * Carátulas animadas de Apple Music (editorialVideo).
 *
 * Busca la canción en iTunes, resuelve el token de desarrollo AMP desde el bundle web
 * y consulta el álbum en amp-api para obtener el MP4/HLS editorialVideo. Sin login.
 */
internal class AppleMusicCanvasProvider(
    private val http: CanvasHttp = CanvasHttp(),
) : CanvasProvider {
    override val source: CanvasSource = CanvasSource.APPLE_MUSIC

    private data class DevToken(
        val value: String,
        val expiresAtEpochSeconds: Long,
    )

    private data class ITunesTrack(
        val trackName: String,
        val artistName: String,
        val collectionId: String,
        val collectionName: String?,
    )

    @Volatile
    private var tokenCache: DevToken? = null
    private val tokenMutex = Mutex()
    private val storefront = "us"

    override suspend fun resolve(
        title: String,
        artist: String,
        primaryArtist: String,
        album: String?,
        durationMs: Long?,
        explicit: Boolean?,
    ): String? {
        if (title.isBlank() || primaryArtist.isBlank()) return null
        val tracks = ArrayList<ITunesTrack>()
        tracks += searchITunes(if (!album.isNullOrBlank()) "$artist $album" else "$artist $title")
        var collectionIds = matchingCollectionIds(tracks, title, primaryArtist, album)
        if (collectionIds.isEmpty()) {
            tracks += searchITunes("$artist $title")
            collectionIds = matchingCollectionIds(tracks, title, primaryArtist, album)
        }
        if (collectionIds.isEmpty()) return null

        for (collectionId in collectionIds.take(MAX_COLLECTION_CANDIDATES)) {
            val motionUrl = fetchMotionVideoUrl(collectionId) ?: continue
            val resolved = resolvePlayableVideoUrl(motionUrl) ?: continue
            if (isTrustedAppleArtworkUrl(resolved)) return resolved
        }
        return null
    }

    private suspend fun searchITunes(query: String): List<ITunesTrack> {
        val response = http.get(
            url = "https://itunes.apple.com/search",
            parameters = mapOf(
                "term" to query,
                "entity" to "song",
                "limit" to "25",
                "country" to storefront,
            ),
            timeoutMs = 8_000L,
        )
        if (!response.isSuccessful || response.body.length > MAX_JSON_CHARS) return emptyList()
        val root = parseObject(response.body) ?: return emptyList()
        val results = root["results"] as? JsonArray ?: return emptyList()
        return results.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            if (obj.canvasStr("kind") != "song") return@mapNotNull null
            val collectionId = obj.canvasStr("collectionId")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            ITunesTrack(
                trackName = obj.canvasStr("trackName").orEmpty(),
                artistName = obj.canvasStr("artistName").orEmpty(),
                collectionId = collectionId,
                collectionName = obj.canvasStr("collectionName"),
            )
        }
    }

    private fun matchingCollectionIds(
        tracks: List<ITunesTrack>,
        title: String,
        primaryArtist: String,
        album: String?,
    ): List<String> =
        tracks
            .asSequence()
            .filter { track ->
                matchesAppleMusicTrack(
                    title = title,
                    artist = primaryArtist,
                    album = album,
                    foundTitle = track.trackName,
                    foundArtist = track.artistName,
                    foundAlbum = track.collectionName,
                )
            }
            .map { it.collectionId }
            .distinct()
            .take(MAX_COLLECTION_CANDIDATES)
            .toList()

    private suspend fun fetchMotionVideoUrl(collectionId: String): String? {
        var token = getDevToken() ?: return null
        var response = requestAlbum(collectionId, token)
        if (response.status == 401) {
            invalidateToken(token)
            token = getDevToken() ?: return null
            response = requestAlbum(collectionId, token)
        }
        if (!response.isSuccessful || response.body.length > MAX_JSON_CHARS) return null
        val root = parseObject(response.body) ?: return null
        val attributes =
            root.canvasObj("resources")
                ?.canvasObj("albums")
                ?.canvasObj(collectionId)
                ?.canvasObj("attributes")
                ?: (root["data"] as? JsonArray)
                    ?.firstOrNull()
                    ?.let { it as? JsonObject }
                    ?.canvasObj("attributes")
                    ?: return null
        val editorialVideo = attributes.canvasObj("editorialVideo") ?: return null
        val preferredKeys = listOf(
            "motionSquareVideo1x1",
            "motionDetailSquare",
            "motionTallVideo3x4",
            "motionDetailTall",
        )
        val entry =
            preferredKeys.firstNotNullOfOrNull { key ->
                editorialVideo.canvasObj(key)?.takeIf { !it.canvasStr("video").isNullOrBlank() }
            } ?: editorialVideo.values.firstNotNullOfOrNull { value ->
                (value as? JsonObject)?.takeIf { !it.canvasStr("video").isNullOrBlank() }
            }
        return entry?.canvasStr("video")?.takeIf { it.isNotBlank() }
    }

    private suspend fun requestAlbum(collectionId: String, token: String): CanvasHttpResponse =
        http.get(
            url = "https://amp-api.music.apple.com/v1/catalog/$storefront/albums/$collectionId",
            headers = mapOf(
                "Authorization" to "Bearer $token",
                "Origin" to "https://music.apple.com",
                "Accept" to "application/json",
                "User-Agent" to USER_AGENT,
            ),
            parameters = mapOf(
                "art[url]" to "f",
                "extend" to "editorialVideo",
                "platform" to "web",
            ),
            timeoutMs = 10_000L,
        )

    private suspend fun getDevToken(): String? {
        val nowSeconds = System.currentTimeMillis() / 1000L
        tokenMutex.withLock {
            tokenCache?.let { cached ->
                if (cached.expiresAtEpochSeconds - nowSeconds > 300L) return cached.value
            }
        }

        val browse = http.get(
            url = "https://music.apple.com/$storefront/browse",
            headers = mapOf(
                "User-Agent" to USER_AGENT,
                "Accept" to "text/html",
            ),
            timeoutMs = 12_000L,
        )
        if (!browse.isSuccessful || browse.body.length > MAX_HTML_CHARS) return null
        val bundlePath = BUNDLE_PATH_REGEX.find(browse.body)?.value ?: return null
        val bundle = http.get(
            url = "https://music.apple.com$bundlePath",
            headers = mapOf("User-Agent" to USER_AGENT),
            timeoutMs = 15_000L,
        )
        if (!bundle.isSuccessful || bundle.body.length > MAX_SCRIPT_CHARS) return null

        val token = JWT_REGEX.findAll(bundle.body)
            .mapNotNull { decodeToken(it.value, nowSeconds) }
            .maxByOrNull { it.expiresAtEpochSeconds }
            ?: return null
        tokenMutex.withLock { tokenCache = token }
        return token.value
    }

    private fun decodeToken(jwt: String, nowSeconds: Long): DevToken? {
        val parts = jwt.split('.')
        if (parts.size < 3) return null
        val payloadText = runCatching {
            Base64.getUrlDecoder().decode(parts[1]).toString(Charsets.UTF_8)
        }.getOrNull() ?: return null
        val payload = parseObject(payloadText) ?: return null
        if (payload.canvasStr("iss") != "AMPWebPlay") return null
        val expiry = payload.canvasStr("exp")?.toLongOrNull()?.takeIf { it > nowSeconds + 300L } ?: return null
        return DevToken(jwt, expiry)
    }

    private suspend fun invalidateToken(usedToken: String) {
        tokenMutex.withLock {
            if (tokenCache?.value == usedToken) tokenCache = null
        }
    }

    private suspend fun resolvePlayableVideoUrl(masterUrl: String): String? {
        if (!isTrustedAppleArtworkUrl(masterUrl)) return null
        val path = runCatching { java.net.URI(masterUrl).path.orEmpty() }.getOrDefault("")
        if (path.endsWith(".mp4", ignoreCase = true)) return masterUrl
        if (!path.endsWith(".m3u8", ignoreCase = true)) return null

        val playlist = http.get(masterUrl, timeoutMs = 10_000L)
        if (!playlist.isSuccessful || playlist.body.length > MAX_PLAYLIST_CHARS) return null

        var pendingInfo: String? = null
        var best: Pair<Int, String>? = null
        var fallback: Pair<Int, String>? = null
        var firstVariant: String? = null
        for (rawLine in playlist.body.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            if (line.startsWith("#EXT-X-STREAM-INF:")) {
                pendingInfo = line
                continue
            }
            if (line.startsWith("#")) continue
            val info = pendingInfo
            pendingInfo = null
            val variantUrl = resolvePlaylistUrl(masterUrl, line) ?: continue
            if (!isTrustedAppleArtworkUrl(variantUrl)) continue
            if (firstVariant == null) firstVariant = variantUrl
            val resolution = info?.let { RESOLUTION_REGEX.find(it) } ?: continue
            val width = resolution.groupValues[1].toIntOrNull() ?: continue
            val height = resolution.groupValues[2].toIntOrNull() ?: continue
            val pixels = width * height
            if (pixels < (fallback?.first ?: Int.MAX_VALUE)) fallback = pixels to variantUrl
            if (minOf(width, height) <= MAX_DIMENSION && pixels > (best?.first ?: -1)) {
                best = pixels to variantUrl
            }
        }
        return best?.second ?: fallback?.second ?: firstVariant
    }

    private fun parseObject(text: String): JsonObject? =
        runCatching { http.json.parseToJsonElement(text) as? JsonObject }.getOrNull()

    private companion object {
        const val USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
        const val MAX_COLLECTION_CANDIDATES = 4
        const val MAX_DIMENSION = 1440
        const val MAX_JSON_CHARS = 4 * 1024 * 1024
        const val MAX_HTML_CHARS = 4 * 1024 * 1024
        const val MAX_SCRIPT_CHARS = 20 * 1024 * 1024
        const val MAX_PLAYLIST_CHARS = 1024 * 1024
        val BUNDLE_PATH_REGEX = Regex("""/assets/index[^"'\s]*\.js""")
        val JWT_REGEX = Regex("""eyJ[A-Za-z0-9_-]{20,}\.[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+""")
        val RESOLUTION_REGEX = Regex("""RESOLUTION=(\d+)x(\d+)""")
    }
}
