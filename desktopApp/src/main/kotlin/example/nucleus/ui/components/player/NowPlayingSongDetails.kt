@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package example.nucleus.ui.components.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import example.nucleus.generated.resources.Res
import example.nucleus.models.MediaMetadata
import example.nucleus.navigation.ScreenConfig
import example.nucleus.ui.components.context.isBrowsableArtistId
import example.nucleus.ui.themes.AppShapes
import example.nucleus.ui.themes.expressiveFadeTween
import example.nucleus.ui.themes.expressiveLayoutTween
import example.nucleus.ui.themes.expressiveTween
import example.nucleus.utils.LocalAnimationsEnabled
import example.nucleus.utils.LocalPlayerViewModel

/**
 * Detalles y metadatos de la canción: solo título con like y artistas clicables.
 * Al cambiar de pista el bloque entra/sale con un gesto Expressive para que el
 * cambio de canción no sea un corte seco.
 */
@Composable
internal fun NowPlayingSongDetails(
    song: MediaMetadata,
    textAlign: TextAlign,
    onNavigate: ((ScreenConfig) -> Unit)?,
    onCollapse: (() -> Unit)?,
    compact: Boolean,
    modifier: Modifier = Modifier,
) {
    val playerViewModel = LocalPlayerViewModel.current
    val animationsEnabled = LocalAnimationsEnabled.current

    AnimatedContent(
        targetState = song,
        contentKey = { it.id },
        transitionSpec = {
            if (animationsEnabled) {
                (fadeIn(expressiveFadeTween()) +
                    slideInVertically(animationSpec = expressiveLayoutTween()) { it / 14 })
                    .togetherWith(
                        fadeOut(expressiveTween(140)) +
                            slideOutVertically(animationSpec = expressiveLayoutTween()) { -it / 18 },
                    )
            } else {
                EnterTransition.None togetherWith ExitTransition.None
            }
        },
        label = "now_playing_song_details",
        modifier = modifier,
    ) { targetSong ->
        Column(
            horizontalAlignment = when (textAlign) {
                TextAlign.Start -> Alignment.Start
                else -> Alignment.CenterHorizontally
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            if (targetSong.isLive) {
                LiveBadge(
                    modifier = Modifier.padding(bottom = if (compact) 8.dp else 12.dp),
                    compact = compact,
                )
            }

            // Título de la pista + like (estilo referencia: título centrado con corazón al final)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = if (textAlign == TextAlign.Start) Arrangement.Start else Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = targetSong.title,
                    style = if (compact) MaterialTheme.typography.titleLargeEmphasized else MaterialTheme.typography.headlineMediumEmphasized,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = if (compact) 1 else 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = textAlign,
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .basicMarquee(),
                )

                Spacer(Modifier.width(3.dp))
                LikeToggle(
                    liked = targetSong.liked,
                    onToggle = { playerViewModel.toggleLike() },
                )
            }

            Spacer(Modifier.height(if (compact) 4.dp else 8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = if (textAlign == TextAlign.Start) Arrangement.Start else Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                targetSong.artists.forEachIndexed { i, artist ->
                    val artistId = artist.id.takeIf { it.isBrowsableArtistId() }
                    Text(
                        text = artist.name,
                        style = if (compact) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = if (artistId != null) {
                            Modifier
                                .clip(AppShapes.small)
                                .clickable {
                                    onCollapse?.invoke()
                                    onNavigate?.invoke(ScreenConfig.Artist(artistId))
                                }
                                .pointerHoverIcon(PointerIcon.Hand)
                                .padding(horizontal = 4.dp, vertical = 2.dp)
                        } else {
                            Modifier.padding(horizontal = 4.dp)
                        },
                    )
                    if (i < targetSong.artists.size - 1) {
                        Text(
                            text = " · ",
                            style = if (compact) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier.padding(horizontal = 2.dp),
                        )
                    }
                }
            }
        }
    }
}
