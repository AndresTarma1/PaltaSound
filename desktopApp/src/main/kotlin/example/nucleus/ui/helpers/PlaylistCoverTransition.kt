package example.nucleus.ui.helpers

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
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

/** Duración del morph de portada entre una tarjeta/fila de playlist y PlaylistScreen. */
internal const val PlaylistCoverMorphMs = 300

/**
 * Shared bounds para la portada de una playlist entre una tarjeta/fila y la
 * cabecera de PlaylistScreen.
 *
 * Usa el mismo patrón que HeroCoverTransition: ResizeMode.scaleToBounds
 * para escalar la portada en lugar de re-medirla, y overlay sin clip de padre
 * para que no se corte al salir de una lista/grid con clip propio.
 *
 * Debe colocarse ANTES de los modificadores de tamaño (.size, .aspectRatio).
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.playlistCoverElement(
    playlistId: String?,
    sharedTransitionScope: SharedTransitionScope? = LocalSharedTransitionScope.current,
    animatedVisibilityScope: AnimatedVisibilityScope? = LocalSharedElementVisibilityScope.current,
): Modifier {
    if (playlistId.isNullOrBlank()) return this
    if (sharedTransitionScope == null || animatedVisibilityScope == null) return this
    if (!LocalAnimationsEnabled.current) return this
    return with(sharedTransitionScope) {
        val contentState = rememberSharedContentState(key = "playlist_cover_" + playlistId)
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
