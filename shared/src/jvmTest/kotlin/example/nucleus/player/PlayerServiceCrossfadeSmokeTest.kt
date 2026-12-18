package example.nucleus.player

import example.nucleus.data.local.createDataStore
import example.nucleus.data.repository.UserPreferencesRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import kotlin.math.PI
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Smoke test opt-in del crossfade real (dos decks libmpv + PlayerService + WASAPI/audio del sistema). */
class PlayerServiceCrossfadeSmokeTest {
    @Test
    fun crossfadesTwoLocalTracks() = runBlocking {
        if (System.getenv("PALTA_CROSSFADE_SMOKE") != "1") return@runBlocking
        if (!MpvLib.isAvailable) return@runBlocking
        val dataFile = Files.createTempFile("paltasound-crossfade-prefs", ".preferences_pb").toFile()
        val first = Files.createTempFile("paltasound-crossfade-track1", ".wav").toFile()
        val second = Files.createTempFile("paltasound-crossfade-track2", ".wav").toFile()
        val prefs = UserPreferencesRepository(createDataStore { dataFile.absolutePath })
        val service = PlayerService(prefs)
        try {
            writeToneWav(first, seconds = 6.0, freq = 330.0)
            writeToneWav(second, seconds = 5.0, freq = 440.0)
            service.init()
            service.setVolume(0)
            service.play(first.absolutePath)
            assertTrue(service.awaitPlaybackStarted(5_000), "No arrancó la primera pista")
            delay(900)
            val active0 = PlayerService::class.java.getDeclaredField("mpvPlayer").apply { isAccessible = true }
                .get(service) as MpvAudioPlayer
            assertTrue(active0.getCurrentPosition() > 150, "La primera pista no avanzó (pos=${active0.getCurrentPosition()})")

            val prepared = service.prepareCrossfade(second.absolutePath, timeoutMs = 5_000)
            assertTrue(prepared, "No se preparó el segundo deck")
            assertTrue(service.startCrossfade(rampMs = 900), "No arrancó el crossfade")
            delay(250)

            val outField = PlayerService::class.java.getDeclaredField("crossfadeOutPlayer").apply { isAccessible = true }
            val activeField = PlayerService::class.java.getDeclaredField("mpvPlayer").apply { isAccessible = true }
            val outgoing = outField.get(service) as? MpvAudioPlayer
            val active = activeField.get(service) as? MpvAudioPlayer
            assertNotNull(outgoing, "El deck saliente debería seguir sonando durante el fundido")
            assertNotNull(active, "El deck activo debería ser el entrante")
            assertTrue(outgoing !== active)
            assertTrue(active.getCurrentPosition() > 50, "El deck entrante no avanzó (pos=${active.getCurrentPosition()})")
            assertTrue(outgoing.getCurrentPosition() > 300, "El deck saliente debería seguir avanzando (pos=${outgoing.getCurrentPosition()})")

            delay(1_100)
            assertNull(outField.get(service), "El crossfade debería haber terminado")
            assertEquals(PlaybackState.PLAYING, service.playbackState.value)
            assertTrue(active.getCurrentPosition() > 500, "La pista entrante no siguió tras el fundido")
            assertTrue(service.duration.value in 4_000L..6_000L, "La duración activa no corresponde a la segunda pista: ${service.duration.value}")
        } finally {
            service.release()
            first.delete()
            second.delete()
            dataFile.delete()
        }
    }

    private fun writeToneWav(file: File, seconds: Double, freq: Double) {
        val sampleRate = 8_000
        val samples = (sampleRate * seconds).toInt()
        val dataSize = samples * 2
        val buf = ByteBuffer.allocate(44 + dataSize).order(ByteOrder.LITTLE_ENDIAN)
        buf.put("RIFF".toByteArray()); buf.putInt(36 + dataSize); buf.put("WAVE".toByteArray())
        buf.put("fmt ".toByteArray()); buf.putInt(16); buf.putShort(1); buf.putShort(1)
        buf.putInt(sampleRate); buf.putInt(sampleRate * 2); buf.putShort(2); buf.putShort(16)
        buf.put("data".toByteArray()); buf.putInt(dataSize)
        for (i in 0 until samples) {
            val v = (sin(2.0 * PI * freq * i / sampleRate) * 6000.0).toInt().toShort()
            buf.putShort(v)
        }
        file.writeBytes(buf.array())
    }
}
