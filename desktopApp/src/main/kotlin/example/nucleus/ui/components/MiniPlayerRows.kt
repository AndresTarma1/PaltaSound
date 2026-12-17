@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package example.nucleus.ui.components

import example.nucleus.ui.components.common.PButtonGlass

import example.nucleus.ui.components.common.PButtonIconTonal
import example.nucleus.ui.components.common.PButtonIcon

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.hazeBlur
import dev.chrisbanes.haze.blur.materials.HazeMaterials
import dev.chrisbanes.haze.glass.GlassStyle
import dev.chrisbanes.haze.glass.OpticalSizeValue
import dev.chrisbanes.haze.glass.hazeGlass
import example.nucleus.data.repository.LayoutMode
import example.nucleus.data.repository.MiniPlayerBackgroundStyle
import example.nucleus.models.MediaMetadata
import example.nucleus.player.PlaybackState
import example.nucleus.viewmodels.PlayerUiState
import example.nucleus.viewmodels.PlayerViewModel
import example.nucleus.generated.resources.Res
import example.nucleus.generated.resources.mp_collapse
import example.nucleus.generated.resources.mp_error
import example.nucleus.generated.resources.mp_expand
import example.nucleus.generated.resources.mp_queue
import example.nucleus.generated.resources.play_item
import example.nucleus.ui.components.artwork.LocalArtworkColors
import example.nucleus.ui.components.images.MusicPlayerImage
import example.nucleus.ui.components.images.PlaceholderType
import example.nucleus.ui.components.glass.LocalGlassHaze
import example.nucleus.ui.components.glass.rememberLiquidGlassStyle
import example.nucleus.ui.components.player.heroCoverElement

import example.nucleus.ui.components.player.HeroCoverMorphMs
import example.nucleus.ui.components.player.PlayerIconToggle
import example.nucleus.ui.components.player.PlayerProgressRow
import example.nucleus.ui.components.player.PlayerTransportRow
import example.nucleus.ui.components.player.PlayerVolumeControl
import example.nucleus.ui.components.player.LikeToggle
import example.nucleus.ui.components.player.LiveBadge
import example.nucleus.ui.components.player.LiveBadgeRed
import example.nucleus.ui.themes.AppShapes
import example.nucleus.ui.themes.LocalChromeSurface
import example.nucleus.ui.themes.LocalDimens
import example.nucleus.ui.themes.LocalLayoutMode
import example.nucleus.ui.themes.expressiveFadeTween
import example.nucleus.ui.themes.expressiveTween
import example.nucleus.ui.themes.rememberUiTween
import example.nucleus.ui.themes.songTitle
import example.nucleus.utils.LocalAnimationsEnabled
import example.nucleus.utils.LocalPlayerViewModel
import example.nucleus.utils.isWideThumbnail
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.jewel.foundation.modifier.onHover

/**
 * Barra de reproducción compacta para ventanas estrechas, siguiendo el criterio de
 * Metrolist: en vez de recortar el layout de escritorio, se cambia a la firma de móvil —
 * portada con anillo de progreso, información y las acciones que caben. El progreso
 * pasa al anillo de la portada y desaparecen la barra de búsqueda, el volumen y los
 * controles de transporte, que es donde estaba el problema.
 */
@Composable
internal fun MiniPlayerCompactRow(
    song: MediaMetadata,
    state: PlayerUiState,
    isError: Boolean,
    isOnNowPlaying: Boolean,
    isQueueVisible: Boolean,
    onNowPlaying: () -> Unit,
    onToggleQueue: () -> Unit,
    ratio: Float,
    sharedTransitionScope: SharedTransitionScope?,
    playerViewModel: PlayerViewModel,
    colorScheme: ColorScheme,
    liquidGlass: Boolean,
    hazeState: HazeState?,
) {
    val progress by playerViewModel.progressState.collectAsState()
    val isPlaying = state.playbackState == PlaybackState.PLAYING
    val isLive = song.isLive
    val fraction =
        if (!isLive && progress.durationMs > 0) {
            (progress.positionMs.toFloat() / progress.durationMs).coerceIn(0f, 1f)
        } else {
            0f
        }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Portada con el anillo de progreso: hace de botón de play/pause.
        Box(
            modifier = Modifier
                .size(48.dp)
                .drawBehind {
                    val stroke = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                    val diameter = size.minDimension
                    val topLeft = Offset((size.width - diameter) / 2, (size.height - diameter) / 2)
                    val arcSize = Size(diameter, diameter)
                    if (isLive) {
                        drawArc(
                            color = LiveBadgeRed,
                            startAngle = -90f,
                            sweepAngle = 360f,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = stroke,
                        )
                    } else {
                        drawArc(
                            color = colorScheme.onSurfaceVariant.copy(alpha = 0.25f),
                            startAngle = 0f,
                            sweepAngle = 360f,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = stroke,
                        )
                        if (fraction > 0f) {
                            drawArc(
                                color = colorScheme.primary,
                                startAngle = -90f,
                                sweepAngle = 360f * fraction,
                                useCenter = false,
                                topLeft = topLeft,
                                size = arcSize,
                                style = stroke,
                            )
                        }
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .clickable(role = Role.Button) { playerViewModel.togglePlayPause() }
                    .pointerHoverIcon(PointerIcon.Hand),
                contentAlignment = Alignment.Center,
            ) {
                MusicPlayerImage(
                    url = song.thumbnailUrl,
                    contentDescription = song.title,
                    modifier = Modifier.fillMaxSize(),
                    shape = CircleShape,
                    contentScale = ContentScale.Crop,
                    placeholderType = PlaceholderType.SONG,
                    iconSize = 20.dp,
                )

                if (!isPlaying) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.4f), CircleShape),
                    )
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(
            modifier = Modifier
                .weight(1f)
                .clickable(onClick = onNowPlaying, role = Role.Button)
                .pointerHoverIcon(PointerIcon.Hand),
            verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (song.isLive) LiveBadge(compact = true)
                Text(
                    text = song.title,
                    style = MaterialTheme.typography.songTitle,
                    color = colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
            }
            Text(
                text = if (isError) {
                    state.error ?: stringResource(Res.string.mp_error)
                } else {
                    song.artists.joinToString(", ") { it.name }
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (isError) colorScheme.error else colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        // Acciones independientes: cada lente respeta sus propios límites.
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LikeToggle(
                liked = song.liked,
                onToggle = { playerViewModel.toggleLike() },
                liquidGlass = liquidGlass,
                hazeState = hazeState,
            )

            PlayerIconToggle(
                hazeState = hazeState,
                glass = if (liquidGlass) PButtonGlass.On else PButtonGlass.Off,
                selected = isQueueVisible,
                onClick = onToggleQueue,
                imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                contentDescription = stringResource(Res.string.mp_queue),
                size = 36.dp,
                iconSize = 20.dp,
            )

            PButtonIconTonal(
                hazeState = hazeState,
                glass = if (liquidGlass) PButtonGlass.On else PButtonGlass.Off,
                onClick = onNowPlaying,
                modifier = Modifier.size(40.dp).pointerHoverIcon(PointerIcon.Hand),
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = if (isOnNowPlaying) {
                        colorScheme.primaryContainer
                    } else {
                        colorScheme.surfaceContainerHighest.copy(alpha = 0.65f)
                    },
                    contentColor = if (isOnNowPlaying) {
                        colorScheme.onPrimaryContainer
                    } else {
                        colorScheme.onSurfaceVariant
                    },
                ),
            ) {
                Icon(
                    imageVector = if (isOnNowPlaying) {
                        Icons.Rounded.ExpandMore
                    } else {
                        Icons.Rounded.ExpandLess
                    },
                    contentDescription = stringResource(Res.string.mp_expand),
                    modifier = Modifier.size(24.dp),
                )
            }
        }
    }
}


/** Layout de escritorio del mini reproductor: portada · transporte + seek · volumen/cola. */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun MiniPlayerWideRow(
    song: MediaMetadata,
    state: PlayerUiState,
    isError: Boolean,
    isOnNowPlaying: Boolean,
    isQueueVisible: Boolean,
    onNowPlaying: () -> Unit,
    onToggleQueue: () -> Unit,
    ratio: Float,
    sharedTransitionScope: SharedTransitionScope?,
    sharedVisibilityScope: AnimatedVisibilityScope?,
    playerViewModel: PlayerViewModel,
    colorScheme: ColorScheme,
    liquidGlass: Boolean,
    hazeState: HazeState?,
) {
    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // —— IZQUIERDA: cover + metadatos + like ——
        BoxWithConstraints(
            modifier = Modifier.weight(1f).padding(vertical = 10.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            val infoHeight = maxHeight
            val thumbSize = (infoHeight * 0.88f).coerceIn(48.dp, 68.dp)
            val coverShape = AppShapes.small

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                var isHovered by remember { mutableStateOf(false) }
                val overlayAlpha by animateFloatAsState(
                    targetValue = if (isHovered) 0.42f else 0f,
                    animationSpec = rememberUiTween(durationMillis = 160),
                    label = "coverHover",
                )

                Box(
                    modifier = Modifier
                            // El shared modifier va ANTES de los modificadores de tamaño
                            // (guía oficial: "place size modifiers after the shared
                            // element modifiers"). Con el orden inverso, los bounds se
                            // derivaban de las constraints del padre y la portada
                            // "aparecía de cualquier lado" al viajar.
                            .heroCoverElement(
                                songId = song.id,
                                sharedTransitionScope = sharedTransitionScope,
                                animatedVisibilityScope = sharedVisibilityScope,
                                debugTag = "mini",
                            )
                            .sizeIn(maxWidth = thumbSize * ratio, maxHeight = thumbSize)
                            .aspectRatio(ratio)
                            .clip(coverShape)
                            .onHover { isHovered = it }
                            .clickable(onClick = onNowPlaying, role = Role.Button)
                            .pointerHoverIcon(PointerIcon.Hand),
                    ) {
                        MusicPlayerImage(
                            url = song.thumbnailUrl,
                            contentDescription = song.title,
                            modifier = Modifier.fillMaxSize(),
                            shape = coverShape,
                            contentScale = ContentScale.Crop,
                            placeholderType = PlaceholderType.SONG,
                            iconSize = 24.dp,
                        )

                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .alpha(overlayAlpha)
                                .background(Color.Black),
                        )

                        if (overlayAlpha > 0.01f) {
                            Icon(
                                imageVector = if (isOnNowPlaying) {
                                    Icons.Rounded.ExpandMore
                                } else {
                                    Icons.Rounded.ExpandLess
                                },
                                contentDescription = if (isOnNowPlaying) {
                                    stringResource(Res.string.mp_collapse)
                                } else {
                                    stringResource(Res.string.mp_expand)
                                },
                                tint = Color.White.copy(alpha = overlayAlpha.coerceIn(0f, 1f) / 0.42f),
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .size(28.dp)
                                    .alpha(overlayAlpha / 0.42f),
                            )
                        }
                    }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable(onClick = onNowPlaying, role = Role.Button)
                        .pointerHoverIcon(PointerIcon.Hand)
                        .padding(end = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (song.isLive) LiveBadge(compact = true)
                        Text(
                            text = song.title,
                            style = MaterialTheme.typography.songTitle,
                            color = colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    }
                    Text(
                        text = if (isError) {
                            state.error ?: stringResource(Res.string.mp_error)
                        } else {
                            song.artists.joinToString(", ") { it.name }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isError) {
                            colorScheme.error
                        } else {
                            colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                LikeToggle(
                    liked = song.liked,
                    onToggle = { playerViewModel.toggleLike() },
                    liquidGlass = liquidGlass,
                    hazeState = hazeState,
                )
            }
        }

        // —— CENTRO: transporte + seek (firma Google media) ——
        Column(
            modifier = Modifier.weight(1.55f),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
        ) {
            PlayerTransportRow(
                liquidGlass = liquidGlass,
                hazeState = hazeState,
            )
            PlayerProgressRow()
        }

        // —— DERECHA: volumen + cola + expand ——
        // Lentes independientes, sin morph ni agrupación de superficies.
        Row(
            modifier = Modifier
                .weight(1f),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PlayerVolumeControl(
                modifier = Modifier,
                liquidGlass = liquidGlass,
                hazeState = hazeState,
            )

            PlayerIconToggle(
                hazeState = hazeState,
                glass = if (liquidGlass) PButtonGlass.On else PButtonGlass.Off,
                selected = isQueueVisible,
                onClick = onToggleQueue,
                imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                contentDescription = stringResource(Res.string.mp_queue),
                size = 40.dp,
                iconSize = 22.dp,
            )

            PButtonIconTonal(
                hazeState = hazeState,
                glass = if (liquidGlass) PButtonGlass.On else PButtonGlass.Off,
                onClick = onNowPlaying,
                modifier = Modifier.size(40.dp).pointerHoverIcon(PointerIcon.Hand),
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = if (isOnNowPlaying) {
                        colorScheme.primaryContainer
                    } else {
                        colorScheme.surfaceContainerHighest.copy(alpha = 0.65f)
                    },
                    contentColor = if (isOnNowPlaying) {
                        colorScheme.onPrimaryContainer
                    } else {
                        colorScheme.onSurfaceVariant
                    },
                ),
            ) {
                Icon(
                    imageVector = if (isOnNowPlaying) {
                        Icons.Rounded.ExpandMore
                    } else {
                        Icons.Rounded.ExpandLess
                    },
                    contentDescription = stringResource(Res.string.play_item),
                    modifier = Modifier.size(24.dp),
                )
            }
        }
    }
}
