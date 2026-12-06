package example.nucleus.ui.components.artwork

import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.graphics.luminance
import coil3.BitmapImage
import coil3.SingletonImageLoader
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import com.kmpalette.color
import com.kmpalette.loader.ImageBitmapLoader
import com.kmpalette.rememberPaletteState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.time.Duration.Companion.milliseconds

/**
 * Extracted color palette from a song's artwork.
 */
data class ArtworkColors(
    val dominant: Color,
    val vibrant: Color,
    val muted: Color,
    val darkMuted: Color,
    val isLight: Boolean,
    /** False while the palette is still being extracted (or after a failure). */
    val resolved: Boolean = true,
) {
    companion object {
        val Default = ArtworkColors(
            dominant = Color(0xFF1A1A2E),
            vibrant = Color(0xFF6C63FF),
            muted = Color(0xFF2D2D44),
            darkMuted = Color(0xFF121225),
            isLight = false,
            resolved = false,
        )
    }
}

val LocalArtworkColors = staticCompositionLocalOf { ArtworkColors.Default }

// Opciones de caché optimizadas para lectura directa
private class ArtworkPaletteCache(private val maxSize: Int = 64) {
    private val map = LinkedHashMap<String, ArtworkColors>(maxSize, 0.75f, true)

    // Usamos funciones con Intrínsecos de sincronización simples o accesos directos
    fun get(key: String): ArtworkColors? = synchronized(map) { map[key] }

    fun put(key: String, value: ArtworkColors) = synchronized(map) {
        map[key] = value
        if (map.size > maxSize) {
            val eldest = map.keys.iterator().next()
            map.remove(eldest)
        }
    }
}

private val artworkPaletteCache = ArtworkPaletteCache()

/** La imagen ya la trae Coil: kmpalette solo la necesita como ImageBitmap. */
private val passthroughBitmapLoader = object : ImageBitmapLoader<ImageBitmap> {
    override suspend fun load(input: ImageBitmap): ImageBitmap = input
}

/** Lado de la miniatura que basta para extraer la paleta (el cuantizador reduce más). */
private const val PALETTE_SAMPLE_SIZE_PX = 64

@Composable
fun rememberArtworkColors(url: String?, enabled: Boolean = true): ArtworkColors {
    val platformContext = LocalPlatformContext.current
    val paletteState = rememberPaletteState(loader = passthroughBitmapLoader)

    // 1. SOLUCIÓN AL PARPADEO: Inicializamos el estado directamente buscando en la caché.
    // Si ya existe, se renderiza instantáneamente con los colores correctos sin esperar al LaunchedEffect.
    var colors by remember(url) {
        mutableStateOf(
            if (!url.isNullOrBlank()) artworkPaletteCache.get(url) ?: ArtworkColors.Default
            else ArtworkColors.Default
        )
    }

    LaunchedEffect(url, enabled) {
        if (url.isNullOrBlank()) {
            colors = ArtworkColors.Default
            return@LaunchedEffect
        }

        // La caché puede haberse llenado después de componer esta tarjeta.
        artworkPaletteCache.get(url)?.let {
            colors = it
            return@LaunchedEffect
        }
        if (!enabled) return@LaunchedEffect

        try {
            delay(120.milliseconds)
            // Reutiliza la caché en memoria/disco de Coil y decodifica a 64 px: antes
            // NetworkLoader.Default descargaba y decodificaba la portada original por una
            // ruta paralela a Coil, duplicando red y bitmaps temporales por cada tarjeta.
            val result = SingletonImageLoader.get(platformContext).execute(
                ImageRequest.Builder(platformContext)
                    .data(url)
                    .size(PALETTE_SAMPLE_SIZE_PX)
                    .build(),
            )
            val sample = ((result as? SuccessResult)?.image as? BitmapImage)
                ?.bitmap
                ?.asComposeImageBitmap()
            if (sample == null) return@LaunchedEffect
            withContext(Dispatchers.IO) {
                paletteState.generate(sample)
            }

            val dominant = paletteState.palette?.dominantSwatch?.color
            val vibrant = paletteState.palette?.vibrantSwatch?.color
            val muted = paletteState.palette?.mutedSwatch?.color
            val darkMuted = paletteState.palette?.darkMutedSwatch?.color

            val finalDominant = dominant ?: Color(0xFF1A1A2E)

            val resolved = ArtworkColors(
                dominant = finalDominant,
                vibrant = vibrant ?: finalDominant,
                muted = muted ?: finalDominant,
                darkMuted = darkMuted ?: finalDominant,
                isLight = finalDominant.luminance() > 0.5f,
                resolved = true,
            )

            artworkPaletteCache.put(url, resolved)
            colors = resolved

        } catch (e: Exception) {
            // 2. CORRECCIÓN DE CORRUTINAS: Si la excepción es por cancelación, la dejamos pasar.
            // Si no, destruimos el ciclo cooperativo de Compose.
            if (e is CancellationException) throw e
            // Conserva el último color válido en caso de error de red
        }
    }

    return colors
}