package example.nucleus.data.theme

import example.nucleus.data.repository.DarkLevel
import example.nucleus.data.repository.ThemeMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/**
 * El codec de archivos de tema debe aceptar el sobre completo y, por
 * tolerancia, un ThemeConfig pelado; y rechazar formatos y schemas nuevos.
 */
class ThemeFilesCodecTest {

    @Test
    fun envelopeRoundTripsWithAuthor() {
        val config = ThemeConfig.Defaults.copy(
            color = ThemeConfig.Defaults.color.copy(
                mode = ThemeMode.DARK,
                customSeedArgb = 0xFF0033L,
            ),
        )
        val envelope = ThemeExportEnvelope(
            schemaVersion = ThemeConfig.CURRENT_SCHEMA_VERSION,
            name = "Palta Nocturno",
            author = "Alguien",
            config = config,
        )
        val raw = ThemeConfigJson.prettyJson.encodeToString(envelope)

        val decoded = ThemeConfigJson.decodeThemeFile(raw).getOrThrow()

        assertEquals("Palta Nocturno", decoded.name)
        assertEquals("Alguien", decoded.author)
        assertEquals(config.color.mode, decoded.config.color.mode)
        assertEquals(0xFF0033L, decoded.config.color.customSeedArgb)
    }

    @Test
    fun bareConfigIsAcceptedAndWrapped() {
        val raw = ThemeConfigJson.encode(
            ThemeConfig.Defaults.copy(
                color = ThemeConfig.Defaults.color.copy(mode = ThemeMode.LIGHT),
            ),
        )

        val decoded = ThemeConfigJson.decodeThemeFile(raw).getOrThrow()

        assertEquals("", decoded.name)
        assertEquals("", decoded.author)
        assertEquals(ThemeMode.LIGHT, decoded.config.color.mode)
    }

    @Test
    fun unknownEnvelopeFormatIsRejected() {
        val raw = """
            {"format":"other.format","schemaVersion":1,"name":"X","config":{}}
        """.trimIndent()

        val failure = assertFailsWith<IllegalArgumentException> {
            ThemeConfigJson.decodeThemeFile(raw).getOrThrow()
        }
        assertTrue(failure.message.orEmpty().contains("Unsupported theme file format"))
    }

    @Test
    fun newerSchemaVersionIsRejected() {
        val raw = """
            {"format":"paltasound.theme","schemaVersion":${ThemeConfig.CURRENT_SCHEMA_VERSION + 1},"name":"X","config":{}}
        """.trimIndent()

        val failure = assertFailsWith<IllegalArgumentException> {
            ThemeConfigJson.decodeThemeFile(raw).getOrThrow()
        }
        assertTrue(failure.message.orEmpty().contains("Unsupported theme file schemaVersion"))
    }

    @Test
    fun utf8BomIsTolerated() {
        val raw = "\uFEFF" + """{"format":"paltasound.theme","schemaVersion":1,"name":"BOM","config":{}}"""

        val decoded = ThemeConfigJson.decodeThemeFile(raw).getOrThrow()

        assertEquals("BOM", decoded.name)
    }

    @Test
    fun appleMusicSampleDecodes() {
        val raw = """
            {
              "format": "paltasound.theme",
              "schemaVersion": 1,
              "id": "",
              "name": "Apple Music",
              "author": "PaltaSound",
              "config": {
                "schemaVersion": 1,
                "color": {
                  "mode": "DARK",
                  "palette": "DEFAULT",
                  "paletteStyle": "TONAL_SPOT",
                  "customSeedArgb": 16395592,
                  "dynamicFromArtwork": false,
                  "darkLevel": "DIM",
                  "colorOverrides": {
                    "chrome_surface": "#161719",
                    "background": "#0D0D0F",
                    "on_background": "#F5F5F7",
                    "primary": "#FA2D48",
                    "on_primary": "#FFFFFF",
                    "primary_container": "#5A1220",
                    "on_primary_container": "#FFD9DE",
                    "scrim": "#00000099"
                  }
                }
              },
              "variants": {
                "Claro": {
                  "mode": "LIGHT",
                  "paletteStyle": "TONAL_SPOT",
                  "customSeedArgb": 16395592,
                  "colorOverrides": {"background": "#FFFFFF", "on_background": "#1D1D1F"}
                },
                "AMOLED": {
                  "mode": "DARK",
                  "darkLevel": "BLACK",
                  "paletteStyle": "TONAL_SPOT",
                  "customSeedArgb": 16395592,
                  "colorOverrides": {"background": "#000000", "chrome_surface": "#000000"}
                }
              }
            }
        """.trimIndent()

        val decoded = ThemeConfigJson.decodeThemeFile(raw).getOrThrow()

        assertEquals("Apple Music", decoded.name)
        assertEquals(0xFA2D48L, decoded.config.color.customSeedArgb)
        assertEquals(8, decoded.config.color.colorOverrides.size)
        assertEquals(2, decoded.variants.size)
        assertEquals(ThemeMode.LIGHT, decoded.variants["Claro"]?.mode)
        assertEquals(DarkLevel.BLACK, decoded.variants["AMOLED"]?.darkLevel)
    }
}
