package example.nucleus.player

import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Smoke test opt-in del resolvedor de vídeo por cadena de clientes.
 * Ejecutar con PALTA_SONG_VIDEO_SMOKE_VIDEO_ID.
 */
class SongVideoResolveSmokeTest {
    @Test
    fun resolvesVideoWithClientFallbacks() = runBlocking {
        val videoId = System.getenv("PALTA_SONG_VIDEO_SMOKE_VIDEO_ID")
            ?.trim()
            ?.takeIf(String::isNotEmpty)
            ?: return@runBlocking
        val result = YTPlayerutils.resolveVideoPlayback(videoId)
        val resolved = result.getOrNull()
        assertNotNull(resolved, "No se resolvió vídeo para $videoId: " + result.exceptionOrNull()?.message)
        assertTrue(resolved.videoUrl.startsWith("http"), "URL de vídeo inválida")
        if (!resolved.muxed) {
            assertNotNull(resolved.audioUrl, "Falta pista de audio en un vídeo no muxido")
            assertTrue(resolved.audioUrl.startsWith("http"), "URL de audio inválida")
        }
    }
}
