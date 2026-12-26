package example.nucleus.data.theme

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
}
