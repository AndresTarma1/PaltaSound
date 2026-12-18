package example.nucleus.player

import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import kotlin.math.PI
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Pruebas locales (sin red ni dispositivo de audio real) del deck pausado para crossfade. */
class MpvAudioPlayerCrossfadeTest {
    @Test
    fun preparedDeckStaysPausedAndStartsOnPlay() = runBlocking {
        if (!MpvLib.isAvailable) return@runBlocking
        val file = Files.createTempFile("paltasound-crossfade", ".wav").toFile()
        try {
            writeToneWav(file, seconds = 2.5)
            val player = MpvAudioPlayer(
                forceNullAudioOutput = true,
                cacheSeconds = 2,
                demuxerMaxBytes = 4L * 1024 * 1024,
            )
            try {
                player.init()
                player.prepareUri(file.absolutePath)
                assertTrue(player.awaitPlaybackStarted(5_000), "El deck no cargó el WAV en pausa")
                delay(150)
                assertFalse(player.isPlaying.value, "El deck preparado no debe estar reproduciendo")
                assertTrue(player.getCurrentPosition() < 200, "El deck preparado no debe avanzar")

                player.play()
                delay(600)
                assertTrue(player.isPlaying.value, "El deck no arrancó al llamar play()")
                assertTrue(player.getCurrentPosition() > 200, "La posición no avanzó tras play()")
            } finally {
                player.dispose()
            }
        } finally {
            file.delete()
        }
    }

    @Test
    fun twoDecksCanPlaySimultaneously() = runBlocking {
        if (!MpvLib.isAvailable) return@runBlocking
        val first = Files.createTempFile("paltasound-crossfade-a", ".wav").toFile()
        val second = Files.createTempFile("paltasound-crossfade-b", ".wav").toFile()
        val deckA = MpvAudioPlayer(forceNullAudioOutput = true, cacheSeconds = 2, demuxerMaxBytes = 4L * 1024 * 1024)
        val deckB = MpvAudioPlayer(forceNullAudioOutput = true, cacheSeconds = 2, demuxerMaxBytes = 4L * 1024 * 1024)
        try {
            writeToneWav(first, seconds = 2.5, freq = 330.0)
            writeToneWav(second, seconds = 2.5, freq = 440.0)
            deckA.init()
            deckB.init()
            deckA.volume = 0f
            deckB.volume = 0f
            deckA.openUri(first.absolutePath)
            assertTrue(deckA.awaitPlaybackStarted(5_000))
            deckB.prepareUri(second.absolutePath)
            assertTrue(deckB.awaitPlaybackStarted(5_000))
            deckB.play()
            delay(600)
            assertTrue(deckA.getCurrentPosition() > 200, "Deck A no avanzó")
            assertTrue(deckB.getCurrentPosition() > 200, "Deck B no avanzó")
        } finally {
            deckA.dispose()
            deckB.dispose()
            first.delete()
            second.delete()
        }
    }

    private fun writeToneWav(file: File, seconds: Double, freq: Double = 440.0) {
        val sampleRate = 8_000
        val samples = (sampleRate * seconds).toInt()
        val dataSize = samples * 2
        val buf = ByteBuffer.allocate(44 + dataSize).order(ByteOrder.LITTLE_ENDIAN)
        buf.put("RIFF".toByteArray())
        buf.putInt(36 + dataSize)
        buf.put("WAVE".toByteArray())
        buf.put("fmt ".toByteArray())
        buf.putInt(16)
        buf.putShort(1)
        buf.putShort(1)
        buf.putInt(sampleRate)
        buf.putInt(sampleRate * 2)
        buf.putShort(2)
        buf.putShort(16)
        buf.put("data".toByteArray())
        buf.putInt(dataSize)
        for (i in 0 until samples) {
            val v = (sin(2.0 * PI * freq * i / sampleRate) * 8000.0).toInt().toShort()
            buf.putShort(v)
        }
        file.writeBytes(buf.array())
    }
}
