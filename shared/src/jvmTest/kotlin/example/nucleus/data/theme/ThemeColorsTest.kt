package example.nucleus.data.theme

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ThemeColorsTest {

    @Test
    fun parsesSixDigitHex() {
        assertEquals(0xFF2E3440L, parseThemeColorHex("#2e3440"))
        assertEquals(0xFF2E3440L, parseThemeColorHex("2E3440"))
    }

    @Test
    fun parsesEightDigitHexWithAlpha() {
        assertEquals(0x50505066L, parseThemeColorHex("#50505066"))
        assertEquals(0x00000000L, parseThemeColorHex("#00000000"))
    }

    @Test
    fun rejectsInvalidInput() {
        assertNull(parseThemeColorHex(""))
        assertNull(parseThemeColorHex("#12345"))
        assertNull(parseThemeColorHex("#GGHHII"))
        assertNull(parseThemeColorHex("#1234567"))
    }

    @Test
    fun formatsOpaqueAsSixDigitsAndTranslucentAsEight() {
        assertEquals("#2E3440", formatThemeColorHex(0xFF2E3440L))
        assertEquals("#50505066", formatThemeColorHex(0x50505066L))
    }
}
