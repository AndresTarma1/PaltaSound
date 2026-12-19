package example.nucleus.player

import example.nucleus.utils.cipher.RustyPipeBotGuardSidecar
import io.github.aakira.napier.DebugAntilog
import io.github.aakira.napier.Napier
import kotlinx.coroutines.runBlocking
import java.net.HttpURLConnection
import java.net.URI
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Smoke opt-in del streaming SABR real: abre la sesión, comprueba que arranca
 * sin descargar todo el vídeo y que un seek de UI con byte desbordado por mpv se
 * sirve desde el segmento del destino. Ejecutar con
 * PALTA_SABR_STREAM_SMOKE_VIDEO_ID=<id>.
 */
class SabrVideoStreamingSmokeTest {
    private fun httpRead(url: String, range: String, maxBytes: Int): ByteArray {
        val connection = URI.create(url).toURL().openConnection() as HttpURLConnection
        connection.connectTimeout = 10_000
        connection.readTimeout = 30_000
        connection.setRequestProperty("Range", range)
        val code = connection.responseCode
        val body = connection.inputStream.readNBytes(maxBytes)
        connection.disconnect()
        assertEquals(206, code)
        return body
    }

    @Test
    fun streamsSeekAndRebasesOvershotRange() = runBlocking {
        val videoId = System.getenv("PALTA_SABR_STREAM_SMOKE_VIDEO_ID")
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: return@runBlocking
        Napier.base(DebugAntilog())
        assertTrue(
            RustyPipeBotGuardSidecar.isAvailable,
            "No se encontró rustypipe-botguard en el entorno de test",
        )
        val session = YouTubeSabrResolver.openStreaming(
            videoId = videoId,
            startPositionMs = 0L,
            positionProvider = { 0L },
        )
        assertNotNull(session, "openStreaming no arrancó para " + videoId)
        try {
            assertTrue(
                session.cachedBytes() < session.totalBytes(),
                "arrancó con todo descargado: " + session.cachedBytes() + "/" + session.totalBytes(),
            )
            val (videoUrl, _) = session.register()
            val first = httpRead(videoUrl, "bytes=0-7", 8)
            assertEquals("ftyp", first.copyOfRange(4, 8).decodeToString())

            session.seekTo(60_000L)
            val nearEnd = (session.videoState.mediaSize ?: 0L) - 1_000L
            val rebased = httpRead(videoUrl, "bytes=" + nearEnd + "-", 16)
            assertEquals(16, rebased.size)
            val box = rebased.copyOfRange(4, 8).decodeToString()
            assertTrue(box == "moof" || box == "styp", "caja inesperada en el segmento destino: " + box)
        } finally {
            session.close()
        }
    }
}
