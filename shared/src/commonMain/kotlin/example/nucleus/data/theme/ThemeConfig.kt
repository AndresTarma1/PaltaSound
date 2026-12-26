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
import kotlinx.serialization.Serializable

@Serializable
data class ThemeColorConfig(
    val mode: ThemeMode = ThemeMode.DARK,
    val palette: ThemePalette = ThemePalette.DEFAULT,
    val paletteStyle: ThemePaletteStyle = ThemePaletteStyle.CONTENT,
    val customSeedArgb: Long? = null,
    val dynamicFromArtwork: Boolean = false,
    val darkLevel: DarkLevel = DarkLevel.DIM,
    /**
     * Overrides de color por token (`background`, `primary`, `chrome_surface`…)
     * en hex `RRGGBB` / `RRGGBBAA`. Modo experto: va POR ENCIMA del esquema
     * generado (paleta/estilo/seed); los tokens que faltan salen del esquema.
     * Los nombres siguen los roles de Material 3 en snake_case.
     */
    val colorOverrides: Map<String, String> = emptyMap(),
)

@Serializable
data class ThemeTypographyConfig(
    val fontFamilyName: String? = null,
    val uiScale: Float = 1f,
    val textScale: Float = 1f,
)

/** Borde de la ventana donde se ancla el rail de navegacion. */
enum class NavigationRailPosition {
    LEFT, RIGHT, TOP, BOTTOM
}

/** Borde de la ventana donde se ancla el mini reproductor. */
enum class MiniPlayerPosition {
    BOTTOM, TOP, LEFT, RIGHT
}

@Serializable
data class ThemeLayoutConfig(
    val layoutMode: LayoutMode = LayoutMode.ATTACHED,
    val cornerStyle: CornerStyle = CornerStyle.SOFT,
    val navigationRailStyle: NavigationRailStyle = NavigationRailStyle.DEFAULT,
    // Personalizacion del rail (dp enteros: primitivos serializables y sin
    // NaN). Defaults = medidas actuales de cada variante, para que un
    // config recien creado no cambie el aspecto de la app.
    val navigationRailWidthDp: Int = 90,
    val navigationRailWideCollapsedWidthDp: Int = 96,
    val navigationRailWideExpandedWidthDp: Int = 236,
    val navigationRailCompactCollapsedWidthDp: Int = 76,
    val navigationRailCompactExpandedWidthDp: Int = 216,
    val navigationRailIconSizeDp: Int = 24,
    val navigationRailAlwaysShowLabel: Boolean = false,
    val navigationRailShowIndicator: Boolean = true,
    val navigationRailExpandedByDefault: Boolean = false,
    val navigationRailPosition: NavigationRailPosition = NavigationRailPosition.LEFT,
    // Alto del rail cuando va en horizontal (arriba/abajo).
    val navigationRailHeightDp: Int = 64,
    val titleBarCenter: TitleBarCenterContent = TitleBarCenterContent.NOW_PLAYING,
    val libraryViewMode: LibraryViewMode = LibraryViewMode.GRID,
)

@Serializable
data class ThemeSurfaceConfig(
    val appBackground: BackgroundStyle = BackgroundStyle.SOLID_COLOR,
    val nowPlayingBackground: BackgroundStyle = BackgroundStyle.SOLID_COLOR,
)

@Serializable
data class ThemeComponentsConfig(
    val miniPlayerPosition: MiniPlayerPosition = MiniPlayerPosition.BOTTOM,
    val miniPlayerStyle: MiniPlayerStyle = MiniPlayerStyle.BAR,
    val miniPlayerDesign: MiniPlayerDesign = MiniPlayerDesign.EXPRESSIVE,
    val miniPlayerBackground: MiniPlayerBackgroundStyle = MiniPlayerBackgroundStyle.TRANSLUCENT,
    val seekBarStyle: SeekBarStyle = SeekBarStyle.WAVY,
    val nowPlayingDesign: NowPlayingDesign = NowPlayingDesign.YOUTUBE_MUSIC,
    val nowPlayingAutoHide: Boolean = true,
)

@Serializable
data class ThemeMotionConfig(
    val animationsEnabled: Boolean = true,
    val fadeMs: Int = 240,
    val colorMs: Int = 300,
    val layoutMs: Int = 320,
)

@Serializable
data class ThemeEffectsConfig(
    val liquidGlassEnabled: Boolean = false,
    val liquidGlassBlurDp: Float = 16f,
    val liquidGlassBaseAlpha: Float = 0.9f,
    val liquidGlassSpecular: Float = 0.55f,
    val liquidGlassRefraction: Float = 0.8f,
)

@Serializable
data class ThemeConfig(
    val schemaVersion: Int = 1,
    val revision: Long = 0,
    val updatedAtEpochMs: Long = 0,
    val color: ThemeColorConfig = ThemeColorConfig(),
    val typography: ThemeTypographyConfig = ThemeTypographyConfig(),
    val layout: ThemeLayoutConfig = ThemeLayoutConfig(),
    val surface: ThemeSurfaceConfig = ThemeSurfaceConfig(),
    val components: ThemeComponentsConfig = ThemeComponentsConfig(),
    val motion: ThemeMotionConfig = ThemeMotionConfig(),
    val effects: ThemeEffectsConfig = ThemeEffectsConfig(),
    val extensions: Map<String, String> = emptyMap(),
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 1

        /** extensions[EXT_ACTIVE_THEME_FILE] = ruta relativa del tema-archivo activo (hot-reload). */
        const val EXT_ACTIVE_THEME_FILE = "activeThemeFile"

        /** extensions[EXT_ACTIVE_THEME_NAME] = nombre visible del tema-archivo activo. */
        const val EXT_ACTIVE_THEME_NAME = "activeThemeName"

        /** extensions[EXT_ACTIVE_THEME_VARIANT] = variante activa del tema archivo. */
        const val EXT_ACTIVE_THEME_VARIANT = "activeThemeVariant"

        val Defaults = ThemeConfig()
    }

    /**
     * Coercea los valores fuera de rango a limites seguros. Los floats no finitos
     * (NaN/infinito) vuelven a su default en vez de propagarse a la UI.
     */
    fun sanitized(): ThemeConfig = copy(
        revision = revision.coerceAtLeast(0L),
        updatedAtEpochMs = updatedAtEpochMs.coerceAtLeast(0L),
        color = color.copy(
            customSeedArgb = if (color.customSeedArgb == 0L) null else color.customSeedArgb,
        ),
        typography = typography.copy(
            uiScale = typography.uiScale.finiteOrDefault(1f).coerceIn(0.7f, 2f),
            textScale = typography.textScale.finiteOrDefault(1f).coerceIn(0.85f, 1.3f),
        ),
        layout = layout.copy(
            // Temporal: posiciones fijas (rail izquierda, miniplayer abajo).
            navigationRailPosition = NavigationRailPosition.LEFT,
            navigationRailWidthDp = layout.navigationRailWidthDp.coerceIn(64, 140),
            navigationRailWideCollapsedWidthDp = layout.navigationRailWideCollapsedWidthDp.coerceIn(64, 140),
            navigationRailWideExpandedWidthDp = layout.navigationRailWideExpandedWidthDp.coerceIn(160, 320),
            navigationRailCompactCollapsedWidthDp = layout.navigationRailCompactCollapsedWidthDp.coerceIn(56, 100),
            navigationRailCompactExpandedWidthDp = layout.navigationRailCompactExpandedWidthDp.coerceIn(160, 300),
            navigationRailIconSizeDp = layout.navigationRailIconSizeDp.coerceIn(16, 32),
            navigationRailHeightDp = layout.navigationRailHeightDp.coerceIn(48, 96),
        ),
        surface = surface.copy(
            // Los fondos de app/Now Playing distintos del sólido están retirados.
            appBackground = BackgroundStyle.SOLID_COLOR,
            nowPlayingBackground = BackgroundStyle.SOLID_COLOR,
        ),
        components = components.copy(
            // Temporal: miniplayer siempre abajo.
            miniPlayerPosition = MiniPlayerPosition.BOTTOM,
        ),
        motion = motion.copy(
            fadeMs = motion.fadeMs.coerceIn(0, 2000),
            colorMs = motion.colorMs.coerceIn(0, 2000),
            layoutMs = motion.layoutMs.coerceIn(0, 2000),
        ),
        effects = effects.copy(
            liquidGlassBlurDp = effects.liquidGlassBlurDp.finiteOrDefault(16f).coerceIn(0f, 32f),
            liquidGlassBaseAlpha = effects.liquidGlassBaseAlpha.finiteOrDefault(0.9f).coerceIn(0.3f, 0.98f),
            liquidGlassSpecular = effects.liquidGlassSpecular.finiteOrDefault(0.55f).coerceIn(0f, 1f),
            liquidGlassRefraction = effects.liquidGlassRefraction.finiteOrDefault(0.8f).coerceIn(0f, 1f),
        ),
    )
}

@Serializable
data class ThemeProfile(
    val id: String,
    val name: String,
    val config: ThemeConfig,
    val builtin: Boolean = false,
)

private fun Float.finiteOrDefault(default: Float): Float = if (isFinite()) this else default