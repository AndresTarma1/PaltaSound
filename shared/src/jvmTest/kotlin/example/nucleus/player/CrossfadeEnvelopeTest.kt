package example.nucleus.player

import kotlin.test.Test
import kotlin.test.assertEquals

class CrossfadeEnvelopeTest {
    @Test
    fun equalPowerGainsStartAndEndAtOppositeExtremes() {
        val (inStart, outStart) = CrossfadeEnvelope.gains(0f)
        assertEquals(0f, inStart, 1e-4f)
        assertEquals(1f, outStart, 1e-4f)

        val (inEnd, outEnd) = CrossfadeEnvelope.gains(1f)
        assertEquals(1f, inEnd, 1e-4f)
        assertEquals(0f, outEnd, 1e-4f)

        val (inMid, outMid) = CrossfadeEnvelope.gains(0.5f)
        assertEquals(0.7071f, inMid, 1e-3f)
        assertEquals(0.7071f, outMid, 1e-3f)
        assertEquals(1f, inMid * inMid + outMid * outMid, 1e-3f)
    }

    @Test
    fun progressIsClamped() {
        assertEquals(CrossfadeEnvelope.gains(0f), CrossfadeEnvelope.gains(-1f))
        assertEquals(CrossfadeEnvelope.gains(1f), CrossfadeEnvelope.gains(2f))
    }
}
