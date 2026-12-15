package example.nucleus.ui.helpers

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.RectangleShape
import example.nucleus.ui.themes.expressiveEasing
import example.nucleus.utils.LocalAnimationsEnabled

/** Scope del SharedTransitionLayout raíz, para elementos fuera de Now Playing. */
val LocalSharedTransitionScope = staticCompositionLocalOf<SharedTransitionScope?> { null }

/** Scope de visibilidad de la pantalla hija actual dentro del ChildStack. */
val LocalSharedElementVisibilityScope = staticCompositionLocalOf<AnimatedVisibilityScope?> { null }

/** Duración del morph de portada entre una tarjeta/fila y la pantalla de colección. */
internal const val PlaylistCoverMorphMs = 300

enum class CollectionKind {
    PLAYLIST,
    ALBUM,
}

/** Metadatos mínimos para mostrar la portada mientras la colección carga. */
data class CollectionPreview(
    val kind: CollectionKind,
    val id: String,
    val title: String,
    val thumbnail: String?,
    val authorName: String?,
)

/**
 * Últimos metadatos de playlists/álbumes vistos en tarjetas y filas. Permite a la
 * pantalla destino pintar la portada (y el elemento compartido) durante Loading
 * aunque las canciones todavía no estén en caché.
 */
object CollectionPreviewStore {
    private const val MAX_ENTRIES = 192

    private val previews = object : LinkedHashMap<String, CollectionPreview>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CollectionPreview>?): Boolean =
            size > MAX_ENTRIES
    }

    private fun key(kind: CollectionKind, id: String): String = kind.name + ":" + id

    @Synchronized
    fun put(preview: CollectionPreview) {
        if (preview.id.isBlank()) return
        previews[key(preview.kind, preview.id)] = preview
    }

    @Synchronized
    fun get(kind: CollectionKind, id: String): CollectionPreview? = previews[key(kind, id)]
}

@Composable
fun RegisterCollectionPreview(
    kind: CollectionKind,
    id: String?,
    title: String,
    thumbnail: String?,
    authorName: String?,
) {
    if (id.isNullOrBlank()) return
    val preview = remember(kind, id, title, thumbnail, authorName) {
        CollectionPreview(
            kind = kind,
            id = id,
            title = title,
            thumbnail = thumbnail,
            authorName = authorName,
        )
    }
    SideEffect { CollectionPreviewStore.put(preview) }
}

/**
 * Shared bounds para la portada de una playlist entre una tarjeta/fila y la
 * cabecera de PlaylistScreen.
 */
@Composable
fun Modifier.playlistCoverElement(
    playlistId: String?,
    sharedTransitionScope: SharedTransitionScope? = LocalSharedTransitionScope.current,
    animatedVisibilityScope: AnimatedVisibilityScope? = LocalSharedElementVisibilityScope.current,
): Modifier = collectionCoverElement(
    key = playlistId?.takeIf { it.isNotBlank() }?.let { "playlist_cover_" + it },
    sharedTransitionScope = sharedTransitionScope,
    animatedVisibilityScope = animatedVisibilityScope,
)

/**
 * Shared bounds para la portada de un álbum entre una tarjeta/fila y la
 * cabecera de AlbumScreen.
 */
@Composable
fun Modifier.albumCoverElement(
    browseId: String?,
    sharedTransitionScope: SharedTransitionScope? = LocalSharedTransitionScope.current,
    animatedVisibilityScope: AnimatedVisibilityScope? = LocalSharedElementVisibilityScope.current,
): Modifier = collectionCoverElement(
    key = browseId?.takeIf { it.isNotBlank() }?.let { "album_cover_" + it },
    sharedTransitionScope = sharedTransitionScope,
    animatedVisibilityScope = animatedVisibilityScope,
)

/**
 * Usa el mismo patrón que HeroCoverTransition: ResizeMode.scaleToBounds
 * para escalar la portada en lugar de re-medirla, y overlay sin clip de padre
 * para que no se corte al salir de una lista/grid con clip propio.
 *
 * Debe colocarse ANTES de los modificadores de tamaño (.size, .aspectRatio).
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun Modifier.collectionCoverElement(
    key: String?,
    sharedTransitionScope: SharedTransitionScope?,
    animatedVisibilityScope: AnimatedVisibilityScope?,
): Modifier {
    if (key == null) return this
    if (sharedTransitionScope == null || animatedVisibilityScope == null) return this
    if (!LocalAnimationsEnabled.current) return this
    return with(sharedTransitionScope) {
        val contentState = rememberSharedContentState(key = key)
        sharedBounds(
            sharedContentState = contentState,
            animatedVisibilityScope = animatedVisibilityScope,
            resizeMode = SharedTransitionScope.ResizeMode.scaleToBounds(),
            boundsTransform = { _, _ ->
                tween<Rect>(durationMillis = PlaylistCoverMorphMs, easing = expressiveEasing)
            },
            clipInOverlayDuringTransition = OverlayClip(RectangleShape),
        )
    }
}
