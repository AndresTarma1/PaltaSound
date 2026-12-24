package example.nucleus.selftest

import example.nucleus.innertube.models.Artist
import example.nucleus.innertube.models.SongItem
import example.nucleus.data.AppDirs
import example.nucleus.data.repository.SongRepository
import example.nucleus.data.repository.UserPreferencesRepository
import example.nucleus.download.DownloadService
import example.nucleus.download.DownloadState
import example.nucleus.player.MpvAudioPlayer
import example.nucleus.utils.cipher.CipherDeobfuscator
import example.nucleus.utils.cipher.RustyPipeBotGuardSidecar
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import org.koin.core.Koin
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.logging.Level
import java.util.logging.Logger
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * Modo de autodiagnostico oculto para CI (no accesible desde la UI).
 *
 * Se activa con el argumento `--self-test` o la variable de entorno
 * `PALTASOUND_SELF_TEST=1`. Ejecuta sobre el binario nativo ya instalado
 * (GraalVM native-image + SQLite + QuickJS + libmpv + rustypipe-botguard):
 *  - preferencias DataStore (escritura/lectura)
 *  - biblioteca: guardar/actualizar/borrar cancion en SQLite
 *  - cipher QuickJS y sidecar BotGuard
 *  - mpv local (WAV sintetico) con play/pause/reanudar/seek/stop
 *  - mpv con archivo invalido (error controlado)
 *  - descarga real de YouTube + verificacion en disco/DB + reproduccion del
 *    archivo descargado + borrado y limpieza
 *  - descarga con videoId invalido -> estado Failed sin crash
 *
 * Escribe el resultado en `PALTASOUND_SELF_TEST_REPORT` (o en logsDir) y
 * termina con codigo 0 si todo paso o 1 si algo fallo.
 */
object SelfTest {
    private val log = Logger.getLogger("SelfTest")
    private const val SAVED_SONG_ID = "palta-selftest-song"
    private const val DEFAULT_VIDEO_ID = "dQw4w9WgXcQ"
    private const val INVALID_VIDEO_ID = "zzzzzzzzzzz"

    fun isRequested(args: Array<String>): Boolean =
        args.any { it == "--self-test" } || System.getenv("PALTASOUND_SELF_TEST") == "1"

    suspend fun run(koin: Koin): Int {
        val videoId = System.getenv("PALTASOUND_SELF_TEST_VIDEO_ID")
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: DEFAULT_VIDEO_ID
        val reportLines = mutableListOf<String>()
        var passed = 0
        var failed = 0

        suspend fun step(name: String, block: suspend () -> String) {
            val startedAt = System.currentTimeMillis()
            try {
                val detail = block()
                passed++
                val line = "[SELFTEST] PASS $name" + if (detail.isNotEmpty()) " ($detail)" else ""
                println(line)
                System.out.flush()
                reportLines += "PASS $name" + if (detail.isNotEmpty()) " | $detail" else ""
            } catch (t: Throwable) {
                failed++
                val ms = System.currentTimeMillis() - startedAt
                val msg = "${t.javaClass.simpleName}: ${t.message ?: "sin detalle"}"
                val line = "[SELFTEST] FAIL $name (${ms}ms) — $msg"
                println(line)
                System.out.flush()
                reportLines += "FAIL $name | $msg"
                log.log(Level.WARNING, "selftest step failed: $name", t)
            }
        }

        step("prefs-roundtrip") {
            val prefs = koin.get<UserPreferencesRepository>()
            prefs.setOfflineModeEnabled(true)
            check(prefs.offlineModeEnabled.first()) { "offlineModeEnabled no reflejo true" }
            prefs.setOfflineModeEnabled(false)
            check(!prefs.offlineModeEnabled.first()) { "offlineModeEnabled no volvio a false" }
            "DataStore escritura/lectura OK"
        }

        step("library-save") {
            val songs = koin.get<SongRepository>()
            val song = SongItem(
                id = SAVED_SONG_ID,
                title = "PaltaSound Selftest v1",
                artists = listOf(Artist("Selftest", null)),
                duration = 120,
                thumbnail = "https://i.ytimg.com/vi/$DEFAULT_VIDEO_ID/hqdefault.jpg",
            )
            songs.saveSong(song)
            val saved = songs.getSavedSongs().first().firstOrNull { it.id == SAVED_SONG_ID }
            check(saved != null) { "cancion no encontrada tras guardar" }
            check(saved.title == "PaltaSound Selftest v1") { "titulo guardado incorrecto: ${saved.title}" }
            songs.saveSong(song.copy(title = "PaltaSound Selftest v2"))
            val updated = songs.getSavedSongs().first().filter { it.id == SAVED_SONG_ID }
            check(updated.size == 1) { "upsert duplico filas (${updated.size})" }
            check(updated[0].title == "PaltaSound Selftest v2") { "upsert no actualizo titulo" }
            songs.removeSong(SAVED_SONG_ID)
            check(!songs.isSongSaved(SAVED_SONG_ID).first()) { "cancion sigue guardada tras borrar" }
            "guardar/actualizar/borrar en SQLite OK"
        }

        step("cipher-quickjs") {
            val ok = CipherDeobfuscator.warmup()
            check(ok) { "CipherDeobfuscator.warmup() devolvio false" }
            "solver nativo QuickJS listo"
        }

        step("botguard-sidecar") {
            check(RustyPipeBotGuardSidecar.isAvailable) { "rustypipe-botguard no disponible" }
            val token = RustyPipeBotGuardSidecar.mint(videoId, fresh = true)
            check(token != null) { "mint devolvio null" }
            check(token.length >= 50) { "token demasiado corto (${token.length} chars)" }
            "token len=${token.length}"
        }

        step("mpv-local-audio") {
            val wav = File(AppDirs.tmpDir.apply { mkdirs() }, "selftest-tone.wav")
            writeTestWav(wav, durationSec = 6.0)
            val player = MpvAudioPlayer(forceNullAudioOutput = true)
            try {
                player.init()
                player.volume = 0f
                player.openUri(fileUri(wav))
                val started = player.awaitPlaybackStarted(15_000)
                check(started) { "mpv no inicio el WAV (available=${MpvAvailability.describe()})" }
                delay(1_200)
                val pos1 = player.getCurrentPosition()
                check(player.isPlaying.value) { "isPlaying=false tras iniciar" }
                check(pos1 >= 400) { "posicion no avanza (pos=${pos1}ms)" }
                player.pause()
                delay(350)
                val paused1 = player.getCurrentPosition()
                delay(700)
                val paused2 = player.getCurrentPosition()
                check(abs(paused2 - paused1) <= 300) { "posicion avanza en pausa (${paused1}->${paused2})" }
                player.play()
                delay(800)
                val resumed = player.getCurrentPosition()
                check(resumed > paused2 + 200) { "posicion no avanza al reanudar (${paused2}->${resumed})" }
                player.seekToMs(2_500)
                delay(700)
                val afterSeek = player.getCurrentPosition()
                check(afterSeek >= 1_900) { "seek no aplicado (pos=${afterSeek})" }
                player.stop()
                delay(250)
                "play/pause/seek/stop OK (pos=${pos1}/${afterSeek}ms)"
            } finally {
                runCatching { player.dispose() }
            }
        }

        step("mpv-invalid-file") {
            val missing = File(AppDirs.tmpDir.apply { mkdirs() }, "selftest-missing-${System.nanoTime()}.mp3")
            val player = MpvAudioPlayer(forceNullAudioOutput = true)
            try {
                player.init()
                player.volume = 0f
                player.openUri(fileUri(missing))
                val started = player.awaitPlaybackStarted(8_000)
                check(!started) { "mpv reporto playback iniciado para archivo inexistente" }
                "error controlado sin crash"
            } finally {
                runCatching { player.dispose() }
            }
        }

        step("download-and-play") {
            val downloadService = koin.get<DownloadService>()
            val songs = koin.get<SongRepository>()
            // Limpiar restos de ejecuciones previas
            DownloadService.getCachedFile(videoId)?.let {
                downloadService.removeDownload(videoId)
                awaitUntil(10_000) { DownloadService.getCachedFile(videoId) == null }
            }
            val song = SongItem(
                id = videoId,
                title = "PaltaSound Selftest Download",
                artists = listOf(Artist("Selftest", null)),
                duration = null,
                thumbnail = "https://i.ytimg.com/vi/$videoId/hqdefault.jpg",
            )
            downloadService.downloadSong(song)
            val deadline = System.currentTimeMillis() + 180_000
            var finalState: DownloadState? = null
            while (System.currentTimeMillis() < deadline) {
                val st = downloadService.downloadStates.value[videoId]
                when (st) {
                    is DownloadState.Completed -> { finalState = st; break }
                    is DownloadState.Failed -> error("descarga fallo: ${st.error}")
                    is DownloadState.Cancelled -> error("descarga cancelada")
                    else -> delay(500)
                }
            }
            check(finalState is DownloadState.Completed) { "timeout esperando descarga de $videoId" }
            val file = DownloadService.getCachedFile(videoId)
            check(file != null && file.exists()) { "archivo descargado no existe" }
            check(file.length() > 1_000) { "archivo descargado demasiado pequeno (${file.length()} bytes)" }
            check(downloadService.isDownloaded(videoId)) { "isDownloaded=false tras Completed" }
            val downloadedInDb = songs.getDownloadedSongs().any { it.id == videoId }
            check(downloadedInDb) { "cancion no marcada como descargada en DB" }
            val size = file.length()

            // Reproducir el archivo descargado real (AAC/Opus) con libmpv
            val player = MpvAudioPlayer(forceNullAudioOutput = true)
            try {
                player.init()
                player.volume = 0f
                player.openUri(fileUri(file))
                val started = player.awaitPlaybackStarted(15_000)
                check(started) { "mpv no pudo reproducir el archivo descargado" }
                delay(1_200)
                val pos = player.getCurrentPosition()
                check(player.isPlaying.value) { "mpv dejo de reproducir el archivo descargado" }
                check(pos >= 300) { "mpv no avanzo en el archivo descargado (pos=${pos}ms)" }
            } finally {
                runCatching { player.dispose() }
            }

            // Borrar descarga y verificar limpieza de archivo y DB
            downloadService.removeDownload(videoId)
            val removed = awaitUntil(15_000) {
                DownloadService.getCachedFile(videoId) == null &&
                    !downloadService.isDownloaded(videoId) &&
                    downloadService.downloadStates.value[videoId] == null
            }
            check(removed) { "removeDownload no elimino archivo/estado" }
            val cleanedDb = awaitUntil(10_000) {
                songs.getDownloadedSongs().none { it.id == videoId }
            }
            check(cleanedDb) { "DB sigue marcando la cancion como descargada" }
            "descarga ${size}B + reproduccion + borrado OK"
        }

        step("download-invalid-id") {
            val downloadService = koin.get<DownloadService>()
            val song = SongItem(
                id = INVALID_VIDEO_ID,
                title = "PaltaSound Selftest Invalid",
                artists = listOf(Artist("Selftest", null)),
                duration = null,
                thumbnail = "https://i.ytimg.com/vi/$INVALID_VIDEO_ID/hqdefault.jpg",
            )
            downloadService.downloadSong(song)
            val deadline = System.currentTimeMillis() + 90_000
            var failedState: DownloadState.Failed? = null
            while (System.currentTimeMillis() < deadline) {
                when (val st = downloadService.downloadStates.value[INVALID_VIDEO_ID]) {
                    is DownloadState.Failed -> { failedState = st; break }
                    is DownloadState.Completed -> error("ID invalido se marco como Completed")
                    else -> delay(500)
                }
            }
            check(failedState != null) { "timeout esperando estado Failed para ID invalido" }
            check(DownloadService.getCachedFile(INVALID_VIDEO_ID) == null) { "ID invalido dejo archivo en cache" }
            downloadService.removeDownload(INVALID_VIDEO_ID)
            "estado Failed: ${failedState.error.take(80)}"
        }

        val summary = "SELFTEST_RESULT failed=$failed passed=$passed videoId=$videoId"
        println(summary)
        System.out.flush()
        reportLines += summary
        val reportPath = System.getenv("PALTASOUND_SELF_TEST_REPORT")?.trim()?.takeIf { it.isNotEmpty() }
            ?: File(AppDirs.logsDir.apply { mkdirs() }, "selftest-report.txt").absolutePath
        runCatching {
            File(reportPath).apply { parentFile?.mkdirs() }
                .writeText(reportLines.joinToString("\n") + "\n")
        }
        runCatching { koin.get<DownloadService>().release() }
        return if (failed == 0) 0 else 1
    }

    private suspend fun awaitUntil(timeoutMs: Long, condition: suspend () -> Boolean): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (condition()) return true
            delay(200)
        }
        return condition()
    }

    private fun fileUri(file: File): String {
        val path = file.absolutePath.replace('\\', '/')
        return if (path.startsWith("/")) "file://$path" else "file:///$path"
    }

    private object MpvAvailability {
        fun describe(): String = runCatching {
            "isAvailable=${example.nucleus.player.MpvLib.isAvailable}, " +
                "error=${example.nucleus.player.MpvLib.getLoadError()?.message ?: "none"}"
        }.getOrElse { "error consultando MpvLib: ${it.message}" }
    }

    private fun writeTestWav(file: File, durationSec: Double, sampleRate: Int = 22_050) {
        val sampleCount = (durationSec * sampleRate).toInt()
        val dataSize = sampleCount * 2
        val out = ByteArray(44 + dataSize)
        val bb = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN)
        fun ascii(s: String) { bb.put(s.toByteArray(Charsets.US_ASCII)) }
        ascii("RIFF"); bb.putInt(36 + dataSize); ascii("WAVE")
        ascii("fmt "); bb.putInt(16); bb.putShort(1); bb.putShort(1)
        bb.putInt(sampleRate); bb.putInt(sampleRate * 2); bb.putShort(2); bb.putShort(16)
        ascii("data"); bb.putInt(dataSize)
        for (i in 0 until sampleCount) {
            val v = (sin(2.0 * PI * 440.0 * i / sampleRate) * 0.2 * 32767.0).toInt()
            bb.putShort(v.toShort())
        }
        file.parentFile?.mkdirs()
        file.writeBytes(out)
    }
}
