package example.nucleus.player

import example.nucleus.data.repository.AudioQuality
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import java.net.HttpURLConnection
import java.net.URI
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Smoke test opt-in para directos: comprueba que el player response se marca como live,
 * que se obtiene un manifiesto HLS/DASH y que el CDN lo sirve. Ejecutar con
 * PALTA_LIVE_SMOKE_VIDEO_ID=<videoId de un directo activo>.
 */
class LiveStreamSmokeTest {
    @Test
    fun resolvesLiveManifestAndIsPlayable() = runBlocking {
        val videoId = System.getenv("PALTA_LIVE_SMOKE_VIDEO_ID")
            ?.trim()
            ?.takeIf(String::isNotEmpty)
            ?: return@runBlocking // No ejecutar llamadas externas en el test suite normal.

        val playback = YTPlayerutils.playerResponseForPlayback(videoId, audioQuality = AudioQuality.NORMAL)
            .getOrNull()
        assertNotNull(playback, "No se pudo resolver el directo $videoId")
        assertTrue(
            playback.isLive,
            "El player response no marcó $videoId como directo (client=${playback.clientName})",
        )
        val url = assertNotNull(playback.streamUrl, "Sin manifiesto HLS/DASH para $videoId")

        val connection = URI(url).toURL().openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 15_000
            connection.readTimeout = 20_000
            connection.setRequestProperty("User-Agent", "Mozilla/5.0")
            connection.setRequestProperty("Referer", "https://www.youtube.com/")
            val code = connection.responseCode
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            assertTrue(code == 200, "El manifiesto live respondió HTTP $code")
            val isDash = playback.format.mimeType.contains("dash")
            assertTrue(
                if (isDash) body.contains("<MPD") else body.contains("#EXTM3U"),
                "El manifiesto no tiene el formato esperado: ${body.take(120)}",
            )
            println(
                "LIVE OK client=${playback.clientName} mime=${playback.format.mimeType} " +
                    "urlLen=${url.length} head=${body.lineSequence().take(4).joinToString(" | ")}",
            )
        } finally {
            connection.disconnect()
        }

        // Reproduce en silencio (volumen 0) para confirmar que libmpv abre el manifiesto live
        // con las mismas opciones de audio de la app y avanza la posición.
        val player = MpvAudioPlayer()
        try {
            player.init()
            player.volume = 0f
            player.openUri(url)
            val started = player.awaitPlaybackStarted(15_000)
            assertTrue(started, "libmpv no pudo iniciar el directo $videoId")
            delay(1_500)
            val pos = player.getCurrentPosition()
            assertTrue(player.isPlaying.value, "libmpv se detuvo tras iniciar el directo")
            assertTrue(pos > 0L, "libmpv no avanzó en el directo (pos=${pos}ms)")
            println("MPV LIVE OK pos=${pos}ms")
        } finally {
            player.dispose()
        }
    }
}
