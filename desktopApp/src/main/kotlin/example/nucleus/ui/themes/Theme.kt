package example.nucleus.ui.themes

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.nucleusframework.systemcolor.systemAccentColor
import example.nucleus.data.repository.CornerStyle
import example.nucleus.data.repository.DarkLevel
import example.nucleus.data.repository.BackgroundStyle
import example.nucleus.data.repository.LayoutMode
import example.nucleus.data.repository.MotionProfile
import example.nucleus.data.repository.NavigationRailStyle
import example.nucleus.data.repository.ThemeMode
import example.nucleus.data.repository.TintIntensity
import example.nucleus.data.repository.UiDensity
import example.nucleus.data.repository.ThemePalette
import example.nucleus.data.repository.ThemePaletteStyle
import example.nucleus.data.repository.UserPreferencesRepository
import example.nucleus.data.theme.ThemeColorConfig
import example.nucleus.data.theme.ThemeComponentsConfig
import example.nucleus.data.theme.ThemeConfig
import example.nucleus.data.theme.ThemeEffectsConfig
import example.nucleus.data.theme.ThemeLayoutConfig
import example.nucleus.data.theme.ThemeMotionConfig
import example.nucleus.data.theme.ThemeSurfaceConfig
import example.nucleus.data.theme.ThemeTypographyConfig
import example.nucleus.ui.components.artwork.ArtworkColors
import com.materialkolor.PaletteStyle
import com.materialkolor.rememberDynamicMaterialThemeState

val LocalChromeSurface = staticCompositionLocalOf { Color.Transparent }

/**
 * Fondo con bloom (crossfade) al cambiar carátula/paleta. Se provee como
 * [State] para que quien lo lea en fase de dibujo no recompose nada; el
 * colorScheme de MaterialTheme NO se deriva de este color (ver AppTheme),
 * así el árbol no se invalida en cada frame de la animación. null = usar
 * el background del scheme (preview/tests fuera de AppTheme).
 */
val LocalAnimatedBackground = compositionLocalOf<State<Color>?> { null }

/**
 * Fondo global a pantalla completa (hoy: banner del artista). La pantalla que
 * lo alimenta pone [imageUrl]/[active] y va actualizando [scrollFraction]
 * (0 = arriba del todo, 1 = hero ya fuera). El chrome (titleBar/rail) se vuelve
 * transparente sobre la imagen y recupera su superficie al llegar a 1.
 * Manana una imagen de portada de la app puede reutilizar este mismo estado.
 * Holder unico: la app es de una sola ventana.
 */
class AppBackdropState {
    var imageUrl by mutableStateOf<String?>(null)
    var scrollFraction by mutableFloatStateOf(0f)
    /** Desplazamiento vertical real en px: la capa sube con el contenido. */
    var scrollOffsetPx by mutableFloatStateOf(0f)
    var active by mutableStateOf(false)
}

object AppBackdropHolder {
    val state = AppBackdropState()
}

val LocalAppBackdrop = compositionLocalOf { AppBackdropHolder.state }
val LocalIsSolidBackground = staticCompositionLocalOf { true }

/** Densidad general de la interfaz (filas, tarjetas y rejillas). */
val LocalUiDensity = staticCompositionLocalOf { UiDensity.COMFORTABLE }

/** Modo de alto contraste activo. */
val LocalHighContrast = staticCompositionLocalOf { false }

/** Modo de transparencia reducida activo (fuerza superficies sólidas). */
val LocalReduceTransparency = staticCompositionLocalOf { false }

/** Config efectiva del tema: la de [AppTheme] (modelo o construida desde las preferencias legacy). */
val LocalThemeConfig = compositionLocalOf { ThemeConfig.Defaults }

/**
 * Escala de formas Material 3 Expressive: superficies más suaves que el M3 clásico
 * (xLarge en 20dp en vez de 24) y extraLarge para diálogos y tarjetas hero.
 * Se usa directamente como [AppShapes] porque `xLarge` no tiene equivalente en
 * [MaterialTheme.shapes].
 */
object AppShapes {
    /**
     * Forma única de todos los botones (Material y Glass): círculo/píldora al 50 %.
     * Un radio fijo de 12-16 dp se lee cuadrado en controles pequeños; el 50 %
     * garantiza el borde completamente redondo en cualquier tamaño.
     */
    val control: RoundedCornerShape @Composable get() = CircleShape

    val extraSmall: RoundedCornerShape @Composable get() = LocalAppShapes.current.extraSmall
    val small: RoundedCornerShape @Composable get() = LocalAppShapes.current.small
    val medium: RoundedCornerShape @Composable get() = LocalAppShapes.current.medium
    val large: RoundedCornerShape @Composable get() = LocalAppShapes.current.large
    val xLarge: RoundedCornerShape @Composable get() = LocalAppShapes.current.xLarge
    val extraLarge: RoundedCornerShape @Composable get() = LocalAppShapes.current.extraLarge

    // Roles "increased" de M3 Expressive: un punto más de redondeo sobre large/extraLarge.
    // Los usan contenedores que alojan contenido (tarjetas de rejilla, bloques de sección).
    val largeIncreased: RoundedCornerShape @Composable get() = LocalAppShapes.current.largeIncreased
    val extraLargeIncreased: RoundedCornerShape @Composable get() = LocalAppShapes.current.extraLargeIncreased
    val extraExtraLarge: RoundedCornerShape @Composable get() = LocalAppShapes.current.extraExtraLarge
}

/**
 * Escala de formas completa de la app, ya escalada por la preferencia [CornerStyle].
 *
 * Es una data class y no un simple factor para poder fijar los roles "increased" de M3 Expressive
 * de forma independiente: aun subiendo el radio general, un `extraExtraLarge` tiene que seguir
 * siendo claramente más redondo que un `small`. Con un único multiplicador, `RECTANGULAR` los
 * aplastaría todos a 0 por igual; aquí cada rol tiene su propio peso para que la jerarquía se
 * mantenga incluso en los extremos.
 */
data class AppShapeScale(
    val extraSmall: RoundedCornerShape,
    val small: RoundedCornerShape,
    val medium: RoundedCornerShape,
    val large: RoundedCornerShape,
    val xLarge: RoundedCornerShape,
    val extraLarge: RoundedCornerShape,
    val largeIncreased: RoundedCornerShape,
    val extraLargeIncreased: RoundedCornerShape,
    val extraExtraLarge: RoundedCornerShape,
) {
    companion object {
        /**
         * Radios base (dp) de la escala de la app, antes de aplicar [CornerStyle]. Se guardan
         * como Int porque tienen que poder multiplicarse por un factor antes de convertirse en dp.
         */
        private const val BASE_EXTRA_SMALL = 4
        private const val BASE_SMALL = 8
        private const val BASE_MEDIUM = 12
        private const val BASE_LARGE = 16
        private const val BASE_X_LARGE = 20
        private const val BASE_EXTRA_LARGE = 28
        private const val BASE_LARGE_INCREASED = 20
        private const val BASE_EXTRA_LARGE_INCREASED = 32
        private const val BASE_EXTRA_EXTRA_LARGE = 40

        /**
         * `extraSmall` no se escala igual que el resto: es el radio de campos diminutos y
         * separadores, donde un factor 1.35 lo desproporcionaría. Sigue la preferencia pero con
         * la mitad de fuerza, para que en RECTANGULAR sea 0 y en ROUNDED no se vuelva una píldora.
         */
        fun forCornerStyle(style: CornerStyle): AppShapeScale {
            val f = style.scale
            val fSmall = f * 0.5f
            // coerceAtLeast por construccion: un radio negativo revienta con
            // IllegalArgumentException en CornerBasedShape.createOutline, y eso es un crash de
            // ventana, no un warning. Blindamos el punto por si el factor llegara negativo.
            fun scale(dp: Int, factor: Float = f) =
                RoundedCornerShape((dp * factor).coerceAtLeast(0f).dp)

            return AppShapeScale(
                extraSmall = scale(BASE_EXTRA_SMALL, fSmall),
                small = scale(BASE_SMALL),
                medium = scale(BASE_MEDIUM),
                large = scale(BASE_LARGE),
                xLarge = scale(BASE_X_LARGE),
                extraLarge = scale(BASE_EXTRA_LARGE),
                largeIncreased = scale(BASE_LARGE_INCREASED),
                extraLargeIncreased = scale(BASE_EXTRA_LARGE_INCREASED),
                extraExtraLarge = scale(BASE_EXTRA_EXTRA_LARGE),
            )
        }
    }
}

val LocalAppShapes = staticCompositionLocalOf { AppShapeScale.forCornerStyle(CornerStyle.SOFT) }

/**
 * [MaterialTheme.shapes] alimentado por la escala viva, para que cualquier componente de M3 que
 * pida su forma por defecto (un `Button`, un `Card` sin `shape`) herede la preferencia sin tocar
 * nada. Se construye dentro de la composicion porque `AppShapes` ya es dinamico.
 *
 * Los tres ultimos roles son los increased de M3 Expressive, que antes se emulaban pasando
 * [AppShapes.large] a mano y quedaban fuera del tema.
 */
@Composable
private fun materialShapes(): Shapes {
    val s = LocalAppShapes.current
    return Shapes(
        extraSmall = s.extraSmall,
        small = s.small,
        medium = s.medium,
        large = s.large,
        extraLarge = s.extraLarge,
        largeIncreased = s.largeIncreased,
        extraLargeIncreased = s.extraLargeIncreased,
        extraExtraLarge = s.extraExtraLarge,
    )
}

@Composable
fun AppTheme(
    artworkColors: ArtworkColors? = null,
    userPreferences: UserPreferencesRepository,
    config: ThemeConfig? = null,
    content: @Composable () -> Unit,
) {
    val themeMode by userPreferences.themeMode.collectAsState(ThemeMode.SYSTEM)
    val dynamicEnabled by userPreferences.dynamicColorFromArtwork.collectAsState(false)
    val systemAccentEnabled by userPreferences.useSystemAccentColor.collectAsState(false)
    // Acento del SO (Windows/macOS/Linux). Recomposición automática si cambia.
    val osAccent = systemAccentColor()
    val palette by userPreferences.themePalette.collectAsState(ThemePalette.DEFAULT)
    val paletteStyle by userPreferences.themePaletteStyle.collectAsState(ThemePaletteStyle.CONTENT)
    val customSeed by userPreferences.themeCustomSeed.collectAsState(0)
    val darkLevel by userPreferences.darkLevel.collectAsState(DarkLevel.DIM)
    val backgroundStyle by userPreferences.appBackgroundStyle.collectAsState(BackgroundStyle.SOLID_COLOR)
    val layoutMode by userPreferences.layoutMode.collectAsState(LayoutMode.ATTACHED)
    val cornerStyle by userPreferences.cornerStyle.collectAsState(CornerStyle.SOFT)
    val selectedFont by userPreferences.selectedFont.collectAsState("")
    val animationsEnabled by userPreferences.animationsEnabled.collectAsState(true)
    val motionProfile by userPreferences.motionProfile.collectAsState(MotionProfile.BALANCED)
    val reduceTransparency by userPreferences.reduceTransparency.collectAsState(false)
    val highContrast by userPreferences.highContrast.collectAsState(false)
    val tintIntensity by userPreferences.tintIntensity.collectAsState(TintIntensity.FULL)
    val uiDensity by userPreferences.uiDensity.collectAsState(UiDensity.COMFORTABLE)
    val legacyUiScale by userPreferences.uiScale.collectAsState(1f)
    val railStyle by userPreferences.navigationRailStyle.collectAsState(NavigationRailStyle.DEFAULT)
    SideEffect { MotionRuntime.profile = motionProfile }

    // Puente ThemeConfig: con config manda el modelo; sin el, el efectivo se construye
    // desde los flujos legacy para conservar exactamente el comportamiento actual.
    // El repositorio ya entrega la config saneada; aqui solo se neutraliza el seed 0.
    val hasConfig = config != null
    val effectiveConfig = remember(
        config, themeMode, dynamicEnabled, palette, paletteStyle, customSeed, darkLevel,
        backgroundStyle, layoutMode, cornerStyle, selectedFont, animationsEnabled, railStyle, legacyUiScale,
    ) {
        config ?: ThemeConfig(
            color = ThemeColorConfig(
                mode = themeMode,
                palette = palette,
                paletteStyle = paletteStyle,
                customSeedArgb = if (customSeed != 0) customSeed.toLong() and 0xFFFFFFFFL else null,
                dynamicFromArtwork = dynamicEnabled,
                darkLevel = darkLevel,
            ),
            typography = ThemeTypographyConfig(
                fontFamilyName = if (selectedFont.isBlank()) null else selectedFont,
                uiScale = legacyUiScale,
            ),
            layout = ThemeLayoutConfig(
                layoutMode = layoutMode,
                cornerStyle = cornerStyle,
                navigationRailStyle = railStyle,
            ),
            surface = ThemeSurfaceConfig(appBackground = backgroundStyle),
            components = ThemeComponentsConfig(),
            motion = ThemeMotionConfig(animationsEnabled = animationsEnabled),
            effects = ThemeEffectsConfig(),
        )
    }
    val effMode = effectiveConfig.color.mode
    val effDynamic = effectiveConfig.color.dynamicFromArtwork
    val effPalette = effectiveConfig.color.palette
    val effPaletteStyle = effectiveConfig.color.paletteStyle
    val effCustomSeedArgb = effectiveConfig.color.customSeedArgb?.takeIf { it != 0L }
    val effDarkLevel = effectiveConfig.color.darkLevel
    val effLayoutMode = effectiveConfig.layout.layoutMode
    val effCornerStyle = effectiveConfig.layout.cornerStyle
    val effBackgroundStyle = effectiveConfig.surface.appBackground
    val effFontName = effectiveConfig.typography.fontFamilyName
    val effAnimationsEnabled = effectiveConfig.motion.animationsEnabled && motionProfile != MotionProfile.INSTANT
    val effUiScale = effectiveConfig.typography.uiScale.coerceIn(0.7f, 2f)
    val effTextScale = effectiveConfig.typography.textScale.coerceIn(0.85f, 1.3f)

    val isDarkTheme = when (effMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        else -> isSystemInDarkTheme()
    }

    val targetSeeds = remember(artworkColors, effDynamic, effPalette, effCustomSeedArgb, systemAccentEnabled, osAccent) {
        val custom = effCustomSeedArgb?.let { Color(it) }
        // El acento del sistema manda sobre carátula y seed custom cuando está activo.
        val systemSeed = if (systemAccentEnabled) osAccent else null
        val fromArtwork = if (effDynamic && artworkColors != null && artworkColors != ArtworkColors.Default) {
            artworkColors
        } else {
            null
        }
        // Con colores dinamicos activos manda la caratula sobre el seed custom
        // (precedencia legacy, tambien con config); el custom solo aplica sin
        // dinamica o sin caratula disponible. En el preview no hay caratula,
        // asi que el custom se sigue viendo ahi.
        val basePrimary = systemSeed ?: fromArtwork?.vibrant ?: custom ?: Color(effPalette.primary)
        val baseSecondary = systemSeed ?: fromArtwork?.muted ?: custom ?: Color(effPalette.secondary)
        basePrimary to baseSecondary
    }

    // El scheme se genera una sola vez desde los seeds objetivo. Animar los
    // seeds acá recreaba el ColorScheme (y el scheme dinámico de materialkolor)
    // en cada frame del bloom, invalidando MaterialTheme para todo el árbol
    // (~80k recomposiciones/3s al cambiar de álbum, debug de Nucleus).
    // El crossfade queda solo en el color de fondo (ver animatedBackground).
    val seedSpec = if (effAnimationsEnabled) {
        expressiveTween<Color>(durationMillis = expressiveColorDuration)
    } else {
        snap()
    }
    val seeds = targetSeeds

    val dynamicThemeState = rememberDynamicMaterialThemeState(
        // seedColor (no primary/secondary): esos son overrides que pisaban el color
        // generado por el PaletteStyle y hacían que cambiar de estilo no se notara.
        seedColor = seeds.first,
        isDark = isDarkTheme,
        style = effPaletteStyle.toMaterial(),
    )

    val baseScheme = dynamicThemeState.colorScheme
    val colorScheme = remember(baseScheme, isDarkTheme, effDarkLevel, seeds.first, tintIntensity, highContrast, effectiveConfig.color.colorOverrides) {
        var scheme = if (isDarkTheme) baseScheme.darkened(effDarkLevel, seeds.first) else baseScheme
        scheme = scheme.applyTintIntensity(tintIntensity)
        // Overrides por token (modo experto): ganan a lo generado.
        scheme = scheme.applyThemeOverrides(effectiveConfig.color.colorOverrides)
        if (highContrast) scheme = scheme.highContrast()
        scheme
    }

    // Bloom del fondo: crossfade del background entre el scheme anterior y el
    // nuevo. Se publica como State (LocalAnimatedBackground) para que leerlo en
    // dibujo no recompose; el scheme de arriba no depende de este color.
    val animatedBackground = animateColorAsState(
        targetValue = colorScheme.background,
        animationSpec = seedSpec,
        label = "themeBackgroundBloom",
    )

    // Override explícito del sólido del chrome (token `chrome_surface`).
    val chromeSurfaceOverride = remember(effectiveConfig.color.colorOverrides) {
        effectiveConfig.color.colorOverrides.chromeSurfaceOverride()
    }

    // Roboto (empaquetada) es la fuente por defecto; el selector solo la reemplaza
    // cuando el usuario elige otra fuente del sistema.
    val defaultFamily = robotoFamily()
    val customFamily = remember(effFontName) {
        if (effFontName.isNullOrBlank()) null else systemFontFamily(effFontName)
    }
    val fontFamily = customFamily ?: defaultFamily

    // Escala de formas segun la preferencia del usuario. Va en un CompositionLocal aparte porque
    // AppTheme.colorScheme cambia con el tema pero las formas no dependen de el.
    val appShapes = remember(effCornerStyle) { AppShapeScale.forCornerStyle(effCornerStyle) }

    // Escalas del modelo: con config mandan uiScale/textScale del borrador.
    // La densidad compensa el multiplicador de App.kt (dentro de
    // NucleusDecoratedWindowTheme, cuyo tema fuerza la densidad de ventana):
    // fuera de ese ambito manda este valor y dentro se multiplica por la
    // escala sincronizada, quedando la escala efectiva del modelo.
    // Sin config no se toca nada porque App.kt ya aplica uiScale.
    val baseDensity = LocalDensity.current
    val appDensity = if (hasConfig) {
        Density(
            density = baseDensity.density * (effUiScale / legacyUiScale.coerceIn(0.5f, 2.5f)),
            fontScale = baseDensity.fontScale * effTextScale,
        )
    } else {
        baseDensity
    }
    CompositionLocalProvider(LocalAppShapes provides appShapes, LocalThemeConfig provides effectiveConfig, LocalDensity provides appDensity) {
    MaterialTheme(
        colorScheme = colorScheme,
        shapes = materialShapes(),
        typography = remember(fontFamily) { paltaTypography(fontFamily) },
        // Scheme oficial de M3 Expressive: los componentes M3 que lo consulten (menús,
        // chips, indicators) toman ya sus curvas. Con las animaciones apagadas se
        // sustituye por uno neutro, porque esos componentes leen el scheme por dentro y
        // no aceptan un spec propio.
        motionScheme = if (effAnimationsEnabled) MotionScheme.expressive() else InstantMotionScheme,
    ) {
        val backdrop = LocalAppBackdrop.current
        val forceSolidSurface = reduceTransparency || highContrast
        CompositionLocalProvider(
            LocalAnimatedBackground provides animatedBackground,
            LocalDimens provides dimensFor(effLayoutMode),
            LocalLayoutMode provides effLayoutMode,
            LocalUiDensity provides uiDensity,
            LocalHighContrast provides highContrast,
            LocalReduceTransparency provides reduceTransparency,
            LocalIsSolidBackground provides (forceSolidSurface || (effBackgroundStyle == BackgroundStyle.SOLID_COLOR && !backdrop.active)),
            LocalChromeSurface provides when {
                forceSolidSurface -> chromeSurfaceOverride ?: colorScheme.surfaceContainer
                effDarkLevel == DarkLevel.BLACK || effBackgroundStyle != BackgroundStyle.SOLID_COLOR -> Color.Transparent
                backdrop.active -> (chromeSurfaceOverride ?: colorScheme.surfaceContainer).copy(
                    alpha = backdrop.scrollFraction.coerceIn(0f, 1f),
                )
                else -> chromeSurfaceOverride ?: colorScheme.surfaceContainer
            },
            content = content,
        )
    }
    }
}

/** Re-derives the dark scheme's surfaces for the chosen [level], tinting them with [accent].
 *  DIM parte de las surfaces generadas (que ya traen el hue del PaletteStyle)
 *  y las oscurece hacia negro + tinte del seed, en vez de pisarlas con grises
 *  fijos: así el fondo sí cambia con el estilo. BLACK sigue negro puro. */
internal fun ColorScheme.darkened(level: DarkLevel, accent: Color): ColorScheme = when (level) {
    DarkLevel.BLACK -> copy(
        background = Color(0xFF000000),
        surface = Color(0xFF000000),
        surfaceDim = Color(0xFF000000),
        surfaceBright = Color(0xFF1C1C1C),
        surfaceContainerLowest = Color(0xFF000000),
        surfaceContainerLow = Color(0xFF0A0A0A),
        surfaceContainer = Color(0xFF101010),
        surfaceContainerHigh = Color(0xFF181818),
        surfaceContainerHighest = Color(0xFF202020),
        surfaceVariant = Color(0xFF1A1A1A),
        // Pares on* neutros fijos, coherentes con las superficies de arriba:
        // sin esto, el texto tintado del seed caía sobre grises sin tinte.
        onBackground = Color(0xFFE2E2E2),
        onSurface = Color(0xFFE2E2E2),
        onSurfaceVariant = Color(0xFFC4C7C5),
        inverseSurface = Color(0xFFE2E2E2),
        inverseOnSurface = Color(0xFF000000),
        outline = Color(0xFF8E918F),
        outlineVariant = Color(0xFF444748),
    )
    DarkLevel.DIM -> {
        fun dark(c: Color) = lerp(c, Color.Black, 0.35f)
        fun t(c: Color, amount: Float) = lerp(c, accent, amount)
        copy(
            background = t(dark(background), 0.07f),
            surface = t(dark(surface), 0.08f),
            surfaceDim = t(dark(surfaceDim), 0.07f),
            surfaceBright = t(dark(surfaceBright), 0.09f),
            surfaceContainerLowest = t(dark(surfaceContainerLowest), 0.07f),
            surfaceContainerLow = t(dark(surfaceContainerLow), 0.08f),
            surfaceContainer = t(dark(surfaceContainer), 0.09f),
            surfaceContainerHigh = t(dark(surfaceContainerHigh), 0.09f),
            surfaceContainerHighest = t(dark(surfaceContainerHighest), 0.10f),
            surfaceVariant = t(dark(surfaceVariant), 0.08f),
        )
    }
}

private fun Color.desaturated(amount: Float): Color {
    val gray = 0.2126f * red + 0.7152f * green + 0.0722f * blue
    fun mix(c: Float) = c + (gray - c) * amount
    return Color(mix(red), mix(green), mix(blue), alpha)
}

/** Neutraliza superficies cuando el usuario pide que la paleta solo tiña controles. */
internal fun ColorScheme.applyTintIntensity(intensity: TintIntensity): ColorScheme {
    if (intensity == TintIntensity.FULL) return this
    val amount = if (intensity == TintIntensity.BALANCED) 0.55f else 0.95f
    return copy(
        tertiary = tertiary.desaturated(amount),
        onTertiary = onTertiary,
        tertiaryContainer = tertiaryContainer.desaturated(amount),
        onTertiaryContainer = onTertiaryContainer,
        background = background.desaturated(amount),
        surface = surface.desaturated(amount),
        surfaceVariant = surfaceVariant.desaturated(amount),
        surfaceDim = surfaceDim.desaturated(amount),
        surfaceBright = surfaceBright.desaturated(amount),
        surfaceContainerLowest = surfaceContainerLowest.desaturated(amount),
        surfaceContainerLow = surfaceContainerLow.desaturated(amount),
        surfaceContainer = surfaceContainer.desaturated(amount),
        surfaceContainerHigh = surfaceContainerHigh.desaturated(amount),
        surfaceContainerHighest = surfaceContainerHighest.desaturated(amount),
        surfaceTint = surfaceTint.desaturated(amount),
        inverseSurface = inverseSurface.desaturated(amount),
    )
}

/** Refuerza bordes y texto secundario para accesibilidad. */
private fun ColorScheme.highContrast(): ColorScheme = copy(
    onSurfaceVariant = onSurface,
    outline = onSurface,
    outlineVariant = onSurface.copy(alpha = 0.55f),
)

internal fun ThemePaletteStyle.toMaterial(): PaletteStyle = when (this) {
    ThemePaletteStyle.TONAL_SPOT -> PaletteStyle.TonalSpot
    ThemePaletteStyle.VIBRANT -> PaletteStyle.Vibrant
    ThemePaletteStyle.EXPRESSIVE -> PaletteStyle.Expressive
    ThemePaletteStyle.RAINBOW -> PaletteStyle.Rainbow
    ThemePaletteStyle.FRUIT_SALAD -> PaletteStyle.FruitSalad
    ThemePaletteStyle.MONOCHROME -> PaletteStyle.Monochrome
    ThemePaletteStyle.NEUTRAL -> PaletteStyle.Neutral
    ThemePaletteStyle.CONTENT -> PaletteStyle.Content
}
