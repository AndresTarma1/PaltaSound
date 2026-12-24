package example.nucleus.player

import example.nucleus.data.repository.AudioQuality
import example.nucleus.platform.findExecutableOnPath
import example.nucleus.utils.cipher.PoTokenManager
import example.nucleus.innertube.YouTube
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit
import java.util.logging.Logger

/**
 * Resolvedor de último recurso que invoca **yt-dlp** para obtener una URL de audio directa.
 *
 * El pipeline interno de MusicPlayer (WEB_REMIX + EJS sig/n + JCEF poToken) cubre los videos
 * normales, pero algunos videos "difíciles" dan error 403 en todos los clientes que podemos
 * construir (necesitan el flujo web_embedded cifrado de yt-dlp). yt-dlp maneja esos casos,
 * por lo que recurrimos a él cuando mpv no logra iniciar la reproducción del stream resuelto.
 *
 * La resolución solo se invoca al fallar la reproducción, por lo que su costo de inicio de ~1-3s
 * nunca afecta el camino común (funcional).
 */
object YtDlpResolver {
    private val log = Logger.getLogger("YtDlpResolver")

    // Videos que el pipeline interno no pudo reproducir en esta sesión (todos los clientes 403).
    // Recordarlos permite al llamador omitir el ciclo lento de proceso-interno + fallo-de-mpv en
    // reproducciones repetidas y ir directo a yt-dlp. Solo durante la sesión (se limpia al reiniciar,
    // por si YouTube/los clientes cambian).
    private val knownYtDlpOnly = java.util.Collections.synchronizedSet(mutableSetOf<String>())

    fun markNeedsYtDlp(videoId: String) { knownYtDlpOnly.add(videoId) }

    /** Limpia las marcas de la sesión (p. ej. al reactivar SABR en ajustes). */
    fun clearNeedsYtDlp() { knownYtDlpOnly.clear() }
    fun needsYtDlp(videoId: String): Boolean = knownYtDlpOnly.contains(videoId)

    /**
     * Devuelve un selector de formato de yt-dlp para la calidad de audio especificada.
     *
     * @param quality El nivel de calidad de audio deseado.
     * @return Un selector de formato `-f` de yt-dlp.
     */
    // El fallback final /best (o /worst) es obligatorio: con sesión iniciada, YouTube exige un
    // GVS PO Token para los formatos de solo-audio y yt-dlp los omite; sin ese fallback la
    // selección queda vacía ("Requested format is not available") aunque el itag 18 muxed
    // (con audio) sí sea servible.
    private fun formatSelector(quality: AudioQuality): String = when (quality) {
        AudioQuality.LOW -> "worstaudio/bestaudio[abr<=70]/bestaudio/worst/best"
        AudioQuality.NORMAL -> "bestaudio[abr<=128]/bestaudio/best"
        AudioQuality.HIGH -> "bestaudio/best"
    }

    /** Un directo necesita un manifiesto HLS/DASH continuo, no un audio progresivo finito. */
    private fun liveFormatSelector(): String =
        "bestaudio[protocol^=m3u8]/best[protocol^=m3u8]/bestaudio/best"

    /**
     * Resuelve una URL de stream de audio directa para el ID de video dado.
     *
     * Requiere que yt-dlp esté disponible como ejecutable incluido o en el PATH del sistema.
     *
     * @return Una URL de stream de audio directa, o `null` si yt-dlp no está disponible o la resolución falla.
     */
    /**
     * TTL de la URL resuelta por yt-dlp en [StreamCache]: las URLs progresivas
     * de googlevideo viven ~6 h, pero 1 h es más que suficiente para cubrir
     * skips/replays dentro de una sesión y suficientemente corto para que una
     * URL muerta se recupere sola (y el stall-recovery invalida de inmediato).
     */
    private const val YTDLP_URL_TTL_MS = 60L * 60_000L

    /**
     * Resuelve la URL de audio de un video vía yt-dlp.
     *
     * Con caché en [StreamCache] (clave `videoId|ytdlp|quality`): re-skip y
     * replay-one ya no re-lanzan el proceso. Pasa [invalidate] = true desde
     * la recuperación de stall — la URL cacheada es justo la que murió.
     */
    suspend fun resolveAudioUrl(
        videoId: String,
        quality: AudioQuality = AudioQuality.NORMAL,
        invalidate: Boolean = false,
    ): String? = withContext(Dispatchers.IO) {
        val cacheKey = "$videoId|ytdlp|$quality"
        if (invalidate) {
            StreamCache.invalidateForVideo(videoId)
        } else {
            StreamCache.get(cacheKey)?.let { cached ->
                log.info("yt-dlp cache hit para $videoId (urlLen=${cached.length})")
                return@withContext cached
            }
        }

        val exe = ytDlpPath ?: run {
            log.warning("yt-dlp not found (not bundled and not on PATH); cannot fall back")
            return@withContext null
        }
        val watchUrl = "https://music.youtube.com/watch?v=$videoId"
        try {
            log.info("yt-dlp fallback: resolving $videoId (quality=$quality) via $exe")
            // Primero SIN cookies: una sesión web iniciada sin PO token hace que
            // YouTube responda "The page needs to be reloaded" a yt-dlp. Las cookies
            // quedan como segundo intento para videos con restricción de edad/login.
            var url = runResolve(exe, watchUrl, videoId, quality, useCookies = false)
            if (url == null) {
                val cookies = cookiesFile()
                if (cookies != null) {
                    // La sesión web exige PO token. Reutilizamos el que la app ya
                    // calienta al arrancar: el de streaming (gvs) va atado al video y
                    // el visitorData debe coincidir con el que lo acuñó.
                    val visitorData = YouTube.visitorData
                    val pot = visitorData?.let {
                        runCatching { PoTokenManager.getWebClientPoToken(videoId, it) }.getOrNull()
                    }
                    url = runResolve(
                        exe, watchUrl, videoId, quality,
                        useCookies = true,
                        poToken = pot?.streamingDataPoToken,
                        visitorData = visitorData,
                    )
                }
            }
            if (url != null) {
                StreamCache.put(cacheKey, url, YTDLP_URL_TTL_MS)
                log.info("yt-dlp fallback resolved $videoId (urlLen=${url.length}, cached ${YTDLP_URL_TTL_MS / 60_000}min)")
            }
            url
        } catch (e: Exception) {
            log.warning("yt-dlp invocation failed for $videoId: ${e.message}")
            null
        }
    }

    /**
     * Resuelve un directo vía yt-dlp. No usa caché porque los manifiestos HLS/DASH
     * pueden expirar o cambiar de segmentos; cada reconexión debe resolver fresco.
     */
    suspend fun resolveLiveAudioUrl(videoId: String): String? = withContext(Dispatchers.IO) {
        val exe = ytDlpPath ?: run {
            log.warning("yt-dlp not found; cannot resolve live stream $videoId")
            return@withContext null
        }
        val watchUrl = "https://www.youtube.com/watch?v=$videoId"
        try {
            log.info("yt-dlp live: resolving $videoId via $exe")
            var url = runResolve(exe, watchUrl, videoId, AudioQuality.NORMAL, useCookies = false, live = true)
            if (url == null) {
                val cookies = cookiesFile()
                if (cookies != null) {
                    val visitorData = YouTube.visitorData
                    val pot = visitorData?.let {
                        runCatching { PoTokenManager.getWebClientPoToken(videoId, it) }.getOrNull()
                    }
                    url = runResolve(
                        exe, watchUrl, videoId, AudioQuality.NORMAL,
                        useCookies = true,
                        poToken = pot?.streamingDataPoToken,
                        visitorData = visitorData,
                        live = true,
                    )
                }
            }
            if (url != null) log.info("yt-dlp live resolved $videoId (urlLen=${url.length})")
            url
        } catch (e: Exception) {
            log.warning("yt-dlp live invocation failed for $videoId: ${e.message}")
            null
        }
    }

    /** Ejecuta yt-dlp para audio; [useCookies] controla el segundo intento con sesión. */
    private fun runResolve(
        exe: String,
        watchUrl: String,
        videoId: String,
        quality: AudioQuality,
        useCookies: Boolean,
        poToken: String? = null,
        visitorData: String? = null,
        live: Boolean = false,
    ): String? {
        val args = buildList {
            add(exe); add("--no-warnings"); add("--no-playlist")
            add("-f"); add(if (live) liveFormatSelector() else formatSelector(quality))
            if (useCookies) {
                cookiesFile()?.let { add("--cookies"); add(it.absolutePath) }
            }
            if (poToken != null && visitorData != null) {
                // Forzar el cliente web para que use el token; sin él, yt-dlp cae a
                // visionos y la sesión con cookies devuelve "page needs to be reloaded".
                add("--extractor-args")
                add("youtube:player_client=web;po_token=web.gvs+$poToken;visitor_data=$visitorData")
            }
            add("-g"); add(watchUrl)
        }
        val proc = ProcessBuilder(args).start()
        // stderr en su propio hilo: leer stdout hasta EOF y LUEGO stderr puede
        // bloquear si el proceso llena el buffer del pipe de error.
        val stderrRef = java.util.concurrent.atomic.AtomicReference("")
        val errThread = Thread {
            runCatching { stderrRef.set(proc.errorStream.bufferedReader().readText()) }
        }.apply { isDaemon = true; start() }
        val stdout = proc.inputStream.bufferedReader().readText()
        if (!proc.waitFor(45, TimeUnit.SECONDS)) {
            proc.destroyForcibly()
            log.warning("yt-dlp timed out for $videoId (cookies=$useCookies)")
            return null
        }
        errThread.join(1_000)
        val url = stdout.lineSequence().map { it.trim() }.firstOrNull { it.startsWith("http") }
        if (url == null) {
            log.warning("yt-dlp returned no URL for $videoId (cookies=$useCookies): ${stderrRef.get().take(300)}")
        }
        return url
    }
    data class ResolvedVideoStreams(
        val videoUrl: String,
        val audioUrl: String?,
        val muxed: Boolean,
    )

    /**
     * Resolves a YouTube-main video for mpv. H.264 is preferred because it
     * decodes reliably on Windows (hardware or software) without depending on
     * AV1/VP9 support in the user's GPU.
     */
    suspend fun resolveVideoUrls(
        videoId: String,
        maxHeight: Int = 1080,
    ): ResolvedVideoStreams? = withContext(Dispatchers.IO) {
        val exe = ytDlpPath ?: run {
            log.warning("yt-dlp not found (not bundled and not on PATH); cannot resolve video")
            return@withContext null
        }
        val watchUrl = "https://www.youtube.com/watch?v=$videoId"
        try {
            log.info("yt-dlp video: resolving $videoId (maxHeight=$maxHeight) via $exe")
            // Anonymous URLs are often friendlier to the local proxy than
            // account-bound ones. Only the fallback sends the session cookies.
            runYtDlp(exe, watchUrl, videoId, maxHeight, useCookies = false)
                ?: runYtDlp(exe, watchUrl, videoId, maxHeight, useCookies = true)
        } catch (e: Exception) {
            log.warning("yt-dlp video invocation failed for $videoId: ${e.message}")
            null
        }
    }

    private fun runYtDlp(
        exe: String,
        watchUrl: String,
        videoId: String,
        maxHeight: Int,
        useCookies: Boolean,
    ): ResolvedVideoStreams? {
        val args = buildList {
            add(exe); add("--no-warnings"); add("--no-playlist")
            add("--user-agent"); add(VIDEO_USER_AGENT)
            add("-f")
            // Muxed first: it is the most reliable path for the local proxy.
            add(
                "best[height<=$maxHeight][vcodec^=avc1]/best[height<=$maxHeight]/" +
                    "bestvideo[height<=$maxHeight][vcodec^=avc1]+bestaudio/best",
            )
            if (useCookies) {
                cookiesFile()?.let { add("--cookies"); add(it.absolutePath) }
            }
            add("-g"); add(watchUrl)
        }
        val proc = ProcessBuilder(args).start()
        val stdout = proc.inputStream.bufferedReader().readText()
        val stderr = proc.errorStream.bufferedReader().readText()
        if (!proc.waitFor(60, TimeUnit.SECONDS)) {
            proc.destroyForcibly()
            log.warning("yt-dlp video timed out for $videoId (cookies=$useCookies)")
            return null
        }
        val urls = stdout.lineSequence()
            .map { it.trim() }
            .filter { it.startsWith("http") }
            .toList()
        if (urls.isEmpty()) {
            log.warning(
                "yt-dlp video returned no URL for $videoId (cookies=$useCookies): " +
                    stderr.take(300),
            )
            return null
        }
        val result = if (urls.size >= 2) {
            ResolvedVideoStreams(urls[0], urls[1], muxed = false)
        } else {
            ResolvedVideoStreams(urls[0], null, muxed = true)
        }
        log.info(
            "yt-dlp video resolved $videoId (muxed=${result.muxed}, " +
                "cookies=$useCookies, urlLen=${result.videoUrl.length})",
        )
        return result
    }

    private const val VIDEO_USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    private var cachedCookiesFile: File? = null
    private var cachedCookieValue: String? = null

    /**
     * Escribe la cookie de sesión en un archivo Netscape `cookies.txt` (el formato que yt-dlp
     * aplica a las llamadas de extracción de youtube.com), tanto para `.youtube.com` como para
     * `.google.com`. Se cachea hasta que la cookie cambia. Devuelve null si no hay sesión activa.
     */
    private fun cookiesFile(): File? {
        val cookie = example.nucleus.innertube.YouTube.cookie?.takeIf { it.isNotBlank() } ?: return null
        cachedCookiesFile?.let { if (cachedCookieValue == cookie && it.exists()) return it }
        return try {
            val dir = File(example.nucleus.platform.AppPaths.tmpDir).apply { mkdirs() }
            val file = File(dir, "ytdlp-cookies.txt")
            val sb = StringBuilder("# Netscape HTTP Cookie File\n")
            cookie.split(';').forEach { pair ->
                val idx = pair.indexOf('=')
                if (idx <= 0) return@forEach
                val name = pair.substring(0, idx).trim()
                val value = pair.substring(idx + 1).trim()
                if (name.isEmpty()) return@forEach
                for (domain in listOf(".youtube.com", ".google.com")) {
                    // dominio \t includeSubdomains \t path \t secure \t expiry \t name \t value
                    sb.append(domain).append("\tTRUE\t/\tTRUE\t2147483647\t").append(name).append('\t').append(value).append('\n')
                }
            }
            file.writeText(sb.toString())
            cachedCookiesFile = file
            cachedCookieValue = cookie
            file
        } catch (e: Exception) {
            log.warning("Failed to write yt-dlp cookies file: ${e.message}")
            null
        }
    }

    val isAvailable: Boolean get() = ytDlpPath != null

    /** El binario incluido (junto a libmpv) tiene prioridad sobre una instalación en el PATH del sistema. */
    private val ytDlpPath: String? by lazy { locateYtDlp() }

    /**
     * Determina la ruta absoluta al ejecutable de yt-dlp.
     * 
     * Prefiere los ejecutables incluidos en directorios de recursos conocidos, luego recurre a
     * una búsqueda en todo el sistema.
     *
     * @return La ruta absoluta a yt-dlp, o `null` si no se encuentra.
     */
    private fun locateYtDlp(): String? {
        val userDir = File(System.getProperty("user.dir"))
        val rootDir = userDir.parentFile ?: userDir
        val resProp = System.getProperty("compose.application.resources.dir")
        val candidates = buildList {
            resProp?.let { add(File(it, "yt-dlp.exe")); add(File(File(it, "windows"), "yt-dlp.exe")) }
            add(File(userDir, "resources/yt-dlp.exe"))
            add(File(userDir, "mpv-resources/windows/yt-dlp.exe"))
            add(File(rootDir, "mpv-resources/windows/yt-dlp.exe"))
        }
        candidates.firstOrNull { it.exists() }?.let {
            log.info("Using bundled yt-dlp: ${it.absolutePath}")
            return it.absolutePath
        }
        return findExecutableOnPath("yt-dlp")?.also { log.info("Using system yt-dlp: $it") }
    }
}
