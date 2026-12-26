package example.nucleus.ui.themes

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import example.nucleus.data.theme.parseThemeColorHex

/**
 * Capa de overrides de color por token (modo experto del creador, estilo
 * Sonora): va POR ENCIMA del esquema generado (seed/estilo/nivel de negro/
 * tinte); los tokens que faltan salen del esquema tal cual.
 *
 * Las claves siguen los roles de Material 3 en snake_case, más
 * `chrome_surface` (el sólido detrás de titlebar/rail/mini player).
 */
fun ColorScheme.applyThemeOverrides(overrides: Map<String, String>): ColorScheme {
    if (overrides.isEmpty()) return this
    val parsed = buildMap {
        overrides.forEach { (key, raw) ->
            parseThemeColorHex(raw)?.let { argb -> put(key, Color(argb)) }
        }
    }
    if (parsed.isEmpty()) return this
    return copy(
        background = parsed["background"] ?: background,
        onBackground = parsed["on_background"] ?: onBackground,
        surface = parsed["surface"] ?: surface,
        surfaceDim = parsed["surface_dim"] ?: surfaceDim,
        surfaceBright = parsed["surface_bright"] ?: surfaceBright,
        surfaceContainerLowest = parsed["surface_container_lowest"] ?: surfaceContainerLowest,
        surfaceContainerLow = parsed["surface_container_low"] ?: surfaceContainerLow,
        surfaceContainer = parsed["surface_container"] ?: surfaceContainer,
        surfaceContainerHigh = parsed["surface_container_high"] ?: surfaceContainerHigh,
        surfaceContainerHighest = parsed["surface_container_highest"] ?: surfaceContainerHighest,
        surfaceVariant = parsed["surface_variant"] ?: surfaceVariant,
        onSurface = parsed["on_surface"] ?: onSurface,
        onSurfaceVariant = parsed["on_surface_variant"] ?: onSurfaceVariant,
        inverseSurface = parsed["inverse_surface"] ?: inverseSurface,
        inverseOnSurface = parsed["inverse_on_surface"] ?: inverseOnSurface,
        inversePrimary = parsed["inverse_primary"] ?: inversePrimary,
        outline = parsed["outline"] ?: outline,
        outlineVariant = parsed["outline_variant"] ?: outlineVariant,
        scrim = parsed["scrim"] ?: scrim,
        primary = parsed["primary"] ?: primary,
        onPrimary = parsed["on_primary"] ?: onPrimary,
        primaryContainer = parsed["primary_container"] ?: primaryContainer,
        onPrimaryContainer = parsed["on_primary_container"] ?: onPrimaryContainer,
        secondary = parsed["secondary"] ?: secondary,
        onSecondary = parsed["on_secondary"] ?: onSecondary,
        secondaryContainer = parsed["secondary_container"] ?: secondaryContainer,
        onSecondaryContainer = parsed["on_secondary_container"] ?: onSecondaryContainer,
        tertiary = parsed["tertiary"] ?: tertiary,
        onTertiary = parsed["on_tertiary"] ?: onTertiary,
        tertiaryContainer = parsed["tertiary_container"] ?: tertiaryContainer,
        onTertiaryContainer = parsed["on_tertiary_container"] ?: onTertiaryContainer,
        error = parsed["error"] ?: error,
        onError = parsed["on_error"] ?: onError,
        errorContainer = parsed["error_container"] ?: errorContainer,
        onErrorContainer = parsed["on_error_container"] ?: onErrorContainer,
    )
}

/** Override explícito de `chrome_surface` (superficie del chrome), si existe. */
fun Map<String, String>.chromeSurfaceOverride(): Color? =
    parseThemeColorHex(this["chrome_surface"])?.let(::Color)
