package example.nucleus.data.theme

import example.nucleus.data.repository.BackgroundStyle
import example.nucleus.data.repository.CornerStyle
import example.nucleus.data.repository.DarkLevel
import example.nucleus.data.repository.LayoutMode
import example.nucleus.data.repository.LibraryViewMode
import example.nucleus.data.repository.MiniPlayerBackgroundStyle
import example.nucleus.data.repository.MiniPlayerDesign
import example.nucleus.data.repository.MiniPlayerStyle
import example.nucleus.data.repository.NavigationRailStyle
import example.nucleus.data.repository.NowPlayingDesign
import example.nucleus.data.repository.SeekBarStyle
import example.nucleus.data.repository.ThemeMode
import example.nucleus.data.repository.ThemePalette
import example.nucleus.data.repository.ThemePaletteStyle
import example.nucleus.data.repository.TitleBarCenterContent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ThemeConfigTest {

    @Test
    fun defaultsMatchContract() {
        val defaults = ThemeConfig.Defaults

        assertEquals(1, ThemeConfig.CURRENT_SCHEMA_VERSION)
        assertEquals(1, defaults.schemaVersion)
        assertEquals(0L, defaults.revision)
        assertEquals(0L, defaults.updatedAtEpochMs)
        assertEquals(emptyMap(), defaults.extensions)

        assertEquals(ThemeMode.DARK, defaults.color.mode)
        assertEquals(ThemePalette.DEFAULT, defaults.color.palette)
        assertEquals(ThemePaletteStyle.CONTENT, defaults.color.paletteStyle)
        assertNull(defaults.color.customSeedArgb)
        assertEquals(false, defaults.color.dynamicFromArtwork)
        assertEquals(DarkLevel.DIM, defaults.color.darkLevel)

        assertNull(defaults.typography.fontFamilyName)
        assertEquals(1f, defaults.typography.uiScale)
        assertEquals(1f, defaults.typography.textScale)

        assertEquals(LayoutMode.ATTACHED, defaults.layout.layoutMode)
        assertEquals(CornerStyle.SOFT, defaults.layout.cornerStyle)
        assertEquals(NavigationRailStyle.DEFAULT, defaults.layout.navigationRailStyle)
        assertEquals(TitleBarCenterContent.NOW_PLAYING, defaults.layout.titleBarCenter)
        assertEquals(LibraryViewMode.GRID, defaults.layout.libraryViewMode)

        assertEquals(BackgroundStyle.SOLID_COLOR, defaults.surface.appBackground)
        assertEquals(BackgroundStyle.SOLID_COLOR, defaults.surface.nowPlayingBackground)

        assertEquals(MiniPlayerStyle.BAR, defaults.components.miniPlayerStyle)
        assertEquals(MiniPlayerDesign.EXPRESSIVE, defaults.components.miniPlayerDesign)
        assertEquals(MiniPlayerBackgroundStyle.TRANSLUCENT, defaults.components.miniPlayerBackground)
        assertEquals(SeekBarStyle.WAVY, defaults.components.seekBarStyle)
        assertEquals(NowPlayingDesign.YOUTUBE_MUSIC, defaults.components.nowPlayingDesign)
        assertEquals(true, defaults.components.nowPlayingAutoHide)

        assertEquals(true, defaults.motion.animationsEnabled)
        assertEquals(240, defaults.motion.fadeMs)
        assertEquals(300, defaults.motion.colorMs)
        assertEquals(320, defaults.motion.layoutMs)

        assertEquals(false, defaults.effects.liquidGlassEnabled)
        assertEquals(16f, defaults.effects.liquidGlassBlurDp)
        assertEquals(0.9f, defaults.effects.liquidGlassBaseAlpha)
        assertEquals(0.55f, defaults.effects.liquidGlassSpecular)
        assertEquals(0.8f, defaults.effects.liquidGlassRefraction)
    }

    @Test
    fun defaultsRoundTrip() {
        val encoded = ThemeConfigJson.encode(ThemeConfig.Defaults)
        val decoded = ThemeConfigJson.decode(encoded)

        assertTrue(decoded.isSuccess)
        assertEquals(ThemeConfig.Defaults, decoded.getOrThrow())
    }

    @Test
    fun prettyRoundTrip() {
        val encoded = ThemeConfigJson.encodePretty(ThemeConfig.Defaults)
        val decoded = ThemeConfigJson.decode(encoded)

        assertTrue(encoded.contains("\n"))
        assertEquals(ThemeConfig.Defaults, decoded.getOrThrow())
    }

    @Test
    fun unknownKeysAreTolerated() {
        val raw = """
            {
              "schemaVersion": 1,
              "unknownTopLevel": 123,
              "color": {
                "mode": "LIGHT",
                "unknownNested": true
              }
            }
        """.trimIndent()

        val decoded = ThemeConfigJson.decode(raw)

        assertTrue(decoded.isSuccess)
        assertEquals(ThemeMode.LIGHT, decoded.getOrThrow().color.mode)
    }

    @Test
    fun tooNewSchemaIsRejected() {
        val decoded = ThemeConfigJson.decode("""{"schemaVersion": 999}""")

        assertTrue(decoded.isFailure)
    }

    @Test
    fun sanitizedMigratesRetiredBackgroundStylesToSolid() {
        val retired = ThemeConfig(
            surface = ThemeSurfaceConfig(
                appBackground = BackgroundStyle.GRADIENT,
                nowPlayingBackground = BackgroundStyle.BLURRED_COVER,
            ),
        ).sanitized()

        assertEquals(BackgroundStyle.SOLID_COLOR, retired.surface.appBackground)
        assertEquals(BackgroundStyle.SOLID_COLOR, retired.surface.nowPlayingBackground)
    }

    @Test
    fun sanitizedMigratesRetiredBackgroundsDecodedFromJson() {
        val raw = """
            {
              "schemaVersion": 1,
              "surface": {
                "appBackground": "GRADIENT",
                "nowPlayingBackground": "BLURRED_COVER"
              }
            }
        """.trimIndent()

        val migrated = ThemeConfigJson.decode(raw).getOrThrow().sanitized()

        assertEquals(BackgroundStyle.SOLID_COLOR, migrated.surface.appBackground)
        assertEquals(BackgroundStyle.SOLID_COLOR, migrated.surface.nowPlayingBackground)
    }

    @Test
    fun sanitizedClampsOutOfRangeValues() {
        val high = ThemeConfig(
            revision = -5,
            updatedAtEpochMs = -10,
            typography = ThemeTypographyConfig(uiScale = 99f, textScale = 5f),
            motion = ThemeMotionConfig(fadeMs = 9999, colorMs = -1, layoutMs = 9999),
            effects = ThemeEffectsConfig(
                liquidGlassBlurDp = 99f,
                liquidGlassBaseAlpha = 2f,
                liquidGlassSpecular = 2f,
                liquidGlassRefraction = -1f,
            ),
        ).sanitized()

        assertEquals(0L, high.revision)
        assertEquals(0L, high.updatedAtEpochMs)
        assertEquals(2f, high.typography.uiScale)
        assertEquals(1.3f, high.typography.textScale)
        assertEquals(2000, high.motion.fadeMs)
        assertEquals(0, high.motion.colorMs)
        assertEquals(2000, high.motion.layoutMs)
        assertEquals(32f, high.effects.liquidGlassBlurDp)
        assertEquals(0.98f, high.effects.liquidGlassBaseAlpha)
        assertEquals(1f, high.effects.liquidGlassSpecular)
        assertEquals(0f, high.effects.liquidGlassRefraction)

        val low = ThemeConfig(
            typography = ThemeTypographyConfig(uiScale = 0.1f, textScale = 0.1f),
            effects = ThemeEffectsConfig(
                liquidGlassBlurDp = -5f,
                liquidGlassBaseAlpha = 0f,
            ),
        ).sanitized()

        assertEquals(0.7f, low.typography.uiScale)
        assertEquals(0.85f, low.typography.textScale)
        assertEquals(0f, low.effects.liquidGlassBlurDp)
        assertEquals(0.3f, low.effects.liquidGlassBaseAlpha)
    }

    @Test
    fun sanitizedReplacesNonFiniteFloatsWithDefaults() {
        val sanitized = ThemeConfig(
            typography = ThemeTypographyConfig(
                uiScale = Float.NaN,
                textScale = Float.POSITIVE_INFINITY,
            ),
            effects = ThemeEffectsConfig(
                liquidGlassBlurDp = Float.NEGATIVE_INFINITY,
                liquidGlassBaseAlpha = Float.NaN,
                liquidGlassSpecular = Float.POSITIVE_INFINITY,
                liquidGlassRefraction = Float.NaN,
            ),
        ).sanitized()

        assertEquals(1f, sanitized.typography.uiScale)
        assertEquals(1f, sanitized.typography.textScale)
        assertEquals(16f, sanitized.effects.liquidGlassBlurDp)
        assertEquals(0.9f, sanitized.effects.liquidGlassBaseAlpha)
        assertEquals(0.55f, sanitized.effects.liquidGlassSpecular)
        assertEquals(0.8f, sanitized.effects.liquidGlassRefraction)
    }

    @Test
    fun sanitizedTurnsZeroCustomSeedToNull() {
        val sanitized = ThemeConfig(
            color = ThemeConfig.Defaults.color.copy(customSeedArgb = 0L),
        ).sanitized()

        assertNull(sanitized.color.customSeedArgb)
    }

    @Test
    fun sanitizedKeepsNonZeroCustomSeed() {
        val seed = 0xFF123456L
        val sanitized = ThemeConfig(
            color = ThemeConfig.Defaults.color.copy(customSeedArgb = seed),
        ).sanitized()

        assertEquals(seed, sanitized.color.customSeedArgb)
    }

    @Test
    fun exportEnvelopeRoundTrips() {
        val envelope = ThemeExportEnvelope(id = "mine", name = "Mine")
        val decoded = ThemeConfigJson.decodeExport(ThemeConfigJson.encodeExport(envelope))

        assertTrue(decoded.isSuccess)
        assertEquals(envelope, decoded.getOrThrow())
    }

    @Test
    fun exportEnvelopeRejectsWrongFormat() {
        val raw = ThemeConfigJson.encodeExport(
            ThemeExportEnvelope(format = "not-a-theme-file"),
        )

        assertTrue(ThemeConfigJson.decodeExport(raw).isFailure)
    }

    @Test
    fun exportEnvelopeRejectsTooNewSchema() {
        val raw = ThemeConfigJson.encodeExport(
            ThemeExportEnvelope(schemaVersion = 999),
        )

        assertTrue(ThemeConfigJson.decodeExport(raw).isFailure)
    }

    @Test
    fun sanitizedClampsRailFields() {
        val sanitized = ThemeConfig(
            layout = ThemeLayoutConfig(
                navigationRailWidthDp = 999,
                navigationRailWideCollapsedWidthDp = 1,
                navigationRailWideExpandedWidthDp = 9999,
                navigationRailCompactCollapsedWidthDp = 1,
                navigationRailCompactExpandedWidthDp = 9999,
                navigationRailIconSizeDp = 99,
                navigationRailHeightDp = 999,
            ),
        ).sanitized()

        assertEquals(140, sanitized.layout.navigationRailWidthDp)
        assertEquals(64, sanitized.layout.navigationRailWideCollapsedWidthDp)
        assertEquals(320, sanitized.layout.navigationRailWideExpandedWidthDp)
        assertEquals(56, sanitized.layout.navigationRailCompactCollapsedWidthDp)
        assertEquals(300, sanitized.layout.navigationRailCompactExpandedWidthDp)
        assertEquals(32, sanitized.layout.navigationRailIconSizeDp)
        assertEquals(96, sanitized.layout.navigationRailHeightDp)
    }

    @Test
    fun railAndMiniPlayerPositionsAreForcedLeftBottom() {
        fun sanitized(rail: NavigationRailPosition, mini: MiniPlayerPosition) =
            ThemeConfig(
                layout = ThemeLayoutConfig(
                    navigationRailPosition = rail,
                    navigationRailStyle = NavigationRailStyle.COMPACT,
                ),
                components = ThemeComponentsConfig(miniPlayerPosition = mini),
            ).sanitized()

        NavigationRailPosition.entries.forEach { rail ->
            MiniPlayerPosition.entries.forEach { mini ->
                val result = sanitized(rail, mini)
                assertEquals(NavigationRailPosition.LEFT, result.layout.navigationRailPosition)
                assertEquals(MiniPlayerPosition.BOTTOM, result.components.miniPlayerPosition)
                assertEquals(NavigationRailStyle.COMPACT, result.layout.navigationRailStyle)
            }
        }
    }

}