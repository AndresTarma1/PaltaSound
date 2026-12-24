package example.nucleus.player

import example.nucleus.data.repository.AudioQuality
import example.nucleus.utils.cipher.RustyPipeBotGuardSidecar
import example.nucleus.innertube.YouTube
import kotlinx.coroutines.runBlocking
import java.net.HttpURLConnection
import java.net.URI
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Smoke test opt-in para comprobar BotGuard + player WEB_REMIX + SABR sin
 * arrancar la aplicación. Ejecutar con PALTA_BOTGUARD_SMOKE_VIDEO_ID.
 */
class BotGuardSabrSmokeTest {
    @Test
    fun botGuardCanMintAndSabrCanServeAudioWithoutLaunchingApp() = runBlocking {
        val videoId = System.getenv("PALTA_BOTGUARD_SMOKE_VIDEO_ID")
            ?.trim()
            ?.takeIf(String::isNotEmpty)
            ?: return@runBlocking // No ejecutar llamadas externas en el test suite normal.

        assertTrue(RustyPipeBotGuardSidecar.isAvailable, "No se encontró rustypipe-botguard")

        // Reporta si el fallo inicial concreto de los logs sigue ocurriendo, pero
        // permite que el test funcione si YouTube ya volvió a aceptar VISIONOS.
        val preferredClientAccepted =
            YouTube.player(videoId, client = FallbackClients.mainClient).isSuccess
        val token = RustyPipeBotGuardSidecar.mint(videoId, fresh = true)
        assertNotNull(token, "BotGuard no pudo acuñar un PoToken para $videoId")
        assertTrue(token.length >= 100, "PoToken inesperadamente corto (${token.length} chars)")

        val directPlayback = YTPlayerutils.playerResponseForPlayback(videoId).getOrNull()
        assertNotNull(
            directPlayback,
            "La resolución de audio no encontró un cliente alternativo para $videoId " +
                "(VISIONOS aceptado=$preferredClientAccepted)",
        )
        assertTrue(directPlayback.clientName != "unknown", "No se informó qué cliente resolvió el audio")
        if (!preferredClientAccepted) {
            assertTrue(
                directPlayback.clientName != FallbackClients.mainClient.clientName,
                "VISIONOS falló, pero no se devolvió un stream de un cliente alternativo",
            )
        }

        val localStream = SabrResolver.resolveLocalUrl(videoId, AudioQuality.NORMAL)
        assertNotNull(localStream, "Player/SABR no pudo resolver $videoId pese al PoToken")

        val connection = URI(localStream).toURL().openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 15_000
            connection.readTimeout = 60_000
            connection.setRequestProperty("Range", "bytes=0-65535")

            assertTrue(
                connection.responseCode == HttpURLConnection.HTTP_PARTIAL,
                "El proxy SABR respondió HTTP ${connection.responseCode} para el rango inicial",
            )
            val audioBytes = connection.inputStream.use { it.readNBytes(16_384) }
            assertTrue(audioBytes.isNotEmpty(), "SABR no entregó bytes de audio para $videoId")
        } finally {
            connection.disconnect()
        }
    }
}
