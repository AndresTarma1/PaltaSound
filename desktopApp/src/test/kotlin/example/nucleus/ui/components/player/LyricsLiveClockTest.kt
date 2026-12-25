package example.nucleus.ui.components.player

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LyricsLiveClockTest {
    @Test
    fun advancesWithWallClockBetweenSamples() {
        var now = 0L
        val clock = LyricsLiveClock { now }
        clock.reset(1_000, running = true, nowNanos = now)

        now = 400_000_000L

        assertEquals(1_400.0, clock.positionAt(now), 0.01)
    }

    @Test
    fun lateReportDoesNotProduceFastBurst() {
        var now = 0L
        val clock = LyricsLiveClock { now }
        clock.reset(0, running = true, nowNanos = now)

        // El ticker real puede tardar más de 400 ms; el reloj debe seguir a 1x.
        now = 500_000_000L
        clock.correct(500, nowNanos = now)
        assertEquals(500.0, clock.positionAt(now), 0.01)

        now = 750_000_000L
        assertEquals(750.0, clock.positionAt(now), 0.01)

        now = 1_000_000_000L
        clock.correct(1_000, nowNanos = now)
        assertEquals(1_000.0, clock.positionAt(now), 0.01)
    }

    @Test
    fun smallCorrectionIsEasedWithoutGoingBackwards() {
        var now = 0L
        val clock = LyricsLiveClock { now }
        clock.reset(0, running = true, nowNanos = now)

        now = 500_000_000L
        // El reloj va por 500 ms y la muestra llega 50 ms atrás: no debe saltar atrás.
        clock.correct(450, nowNanos = now)
        assertEquals(500.0, clock.positionAt(now), 0.01)

        var previous = clock.positionAt(now)
        repeat(100) {
            now += 10_000_000L
            val position = clock.positionAt(now)
            assertTrue(position >= previous, "El reloj no puede retroceder")
            previous = position
        }

        // La corrección se reparte durante 1000 + |gap| = 1050 ms.
        now = 500_000_000L + 1_050_000_000L
        assertEquals(1_500.0, clock.positionAt(now), 0.01)
    }

    @Test
    fun largeSeekJumpsImmediately() {
        var now = 0L
        val clock = LyricsLiveClock { now }
        clock.reset(1_000, running = true, nowNanos = now)

        now = 400_000_000L
        clock.correct(10_000, nowNanos = now)

        assertEquals(10_000.0, clock.positionAt(now), 0.01)
    }

    @Test
    fun resetParkedHoldsPosition() {
        var now = 0L
        val clock = LyricsLiveClock { now }
        clock.reset(1_234, running = false, nowNanos = now)

        now = 5_000_000_000L

        assertEquals(1_234.0, clock.positionAt(now), 0.01)
    }

    @Test
    fun playbackSpeedScalesTheClock() {
        var now = 0L
        val clock = LyricsLiveClock { now }
        clock.setRate(1.5, nowNanos = now)
        clock.reset(0, running = true, nowNanos = now)

        now = 400_000_000L

        assertEquals(600.0, clock.positionAt(now), 0.01)
    }
}
