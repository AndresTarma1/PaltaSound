@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package example.nucleus.ui.components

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
import androidx.compose.material3.FilledTonalIconButton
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
import dev.chrisbanes.haze.glass.hazeGlassContainer
import example.nucleus.data.repository.LayoutMode
import example.nucleus.data.repository.MiniPlayerBackgroundStyle
import example.nucleus.data.repository.MiniPlayerDesign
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
import example.nucleus.ui.components.player.GlassIconButton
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
 * Barra / tarjeta de reproducción compacta al estilo Media 3 Expressive (YouTube Music / Pixel).
 *
 * Firma visual: cover redondeado con hover expand, título emphasized, play pill central
 * y toggles tonales (shuffle/repeat/queue) — sin lógica de playback propia.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun MiniPlayer(
    isOnNowPlaying: Boolean,
    onNowPlaying: () -> Unit,
    onToggleQueue: () -> Unit,
    isQueueVisible: Boolean,
    bgTransparent: Boolean = false,
    floating: Boolean = false,
    isDocked: Boolean = false,
    backgroundStyle: MiniPlayerBackgroundStyle = MiniPlayerBackgroundStyle.TRANSLUCENT,
    hazeState: HazeState? = LocalGlassHaze.current,
    /** Diseño visual interno (independiente de la posición: barra, flotante o docked). */
    design: MiniPlayerDesign = MiniPlayerDesign.EXPRESSIVE,
    /** BETA: sustituye blur y botones por Liquid Glass (Haze Glass). */
    liquidGlass: Boolean = false,
    modifier: Modifier = Modifier,
    sharedTransitionScope: SharedTransitionScope? = null,
    // Scope del AnimatedVisibility externo (el que muestra/oculta el
    // MiniPlayer). Es el que tiene transición activa en AMBAS direcciones; el
    // AV interno del cover nace ya visible al volver y no anima.
    sharedVisibilityScope: AnimatedVisibilityScope? = null,
) {
    val playerViewModel = LocalPlayerViewModel.current
    val state by playerViewModel.uiState.collectAsState()
    val song = state.currentSong ?: return

    val isError = state.playbackState == PlaybackState.ERROR

    val ratio = remember(song.thumbnailUrl) {
        if (isWideThumbnail(song.thumbnailUrl)) 16f / 9f else 1f
    }
    val artworkColors = LocalArtworkColors.current

    val dimens = LocalDimens.current
    val chromeSurface = LocalChromeSurface.current
    val islands = LocalLayoutMode.current == LayoutMode.ISLANDS
    val square = LocalLayoutMode.current == LayoutMode.SQUARE
    val surfaceShape = if (islands) RoundedCornerShape(dimens.surfaceCorner) else RectangleShape
    val dockedGlassShape = if (islands) RoundedCornerShape(dimens.surfaceCorner) else RoundedCornerShape(0.dp)
    val colorScheme = MaterialTheme.colorScheme

    val playerContent: @Composable () -> Unit = {
        when (design) {
            MiniPlayerDesign.COMPACT -> MiniPlayerCompactLive(
                song = song,
                state = state,
                isError = isError,
                onNowPlaying = onNowPlaying,
                onToggleQueue = onToggleQueue,
                playerViewModel = playerViewModel,
                sharedTransitionScope = sharedTransitionScope,
                animatedVisibilityScope = sharedVisibilityScope,
            )
            MiniPlayerDesign.VINYL -> MiniPlayerVinylLive(
                song = song,
                state = state,
                isError = isError,
                onNowPlaying = onNowPlaying,
                onToggleQueue = onToggleQueue,
                playerViewModel = playerViewModel,
                sharedTransitionScope = sharedTransitionScope,
                animatedVisibilityScope = sharedVisibilityScope,
            )
            MiniPlayerDesign.EXPRESSIVE -> BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            if (maxWidth < MiniPlayerWideMinWidth) {
                MiniPlayerCompactRow(
                    song = song,
                    state = state,
                    isError = isError,
                    isOnNowPlaying = isOnNowPlaying,
                    isQueueVisible = isQueueVisible,
                    onNowPlaying = onNowPlaying,
                    onToggleQueue = onToggleQueue,
                    ratio = ratio,
                    sharedTransitionScope = sharedTransitionScope,
                    playerViewModel = playerViewModel,
                    colorScheme = colorScheme,
                    liquidGlass = liquidGlass,
                    hazeState = hazeState,
                )
            } else {
                MiniPlayerWideRow(
                    song = song,
                    state = state,
                    isError = isError,
                    isOnNowPlaying = isOnNowPlaying,
                    isQueueVisible = isQueueVisible,
                    onNowPlaying = onNowPlaying,
                    onToggleQueue = onToggleQueue,
                    ratio = ratio,
                    sharedTransitionScope = sharedTransitionScope,
                    sharedVisibilityScope = sharedVisibilityScope,
                    playerViewModel = playerViewModel,
                    colorScheme = colorScheme,
                    liquidGlass = liquidGlass,
                    hazeState = hazeState,
                )
            }
        }
    }
    }

    if (floating) {
        // Tarjeta flotante: SOLID / COVER / TRANSLUCENT (Haze).
        val floatingShape = AppShapes.extraLarge
        Box(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = dimens.miniPlayerFloatingMargin)
                .height(dimens.miniPlayerHeight)
                // Los huecos entre controles no deben dejar pasar clics ni
                // scroll a la lista de detrás. OJO: no usar blockPointerEventsBehind
                // aquí: consume en Main y el waitForUpOrCancellation de los botones
                // ve el evento consumido en el pase Final y cancela el tap
                // (PRESS → CANCEL sin moverse). El clickable vacío ya frena a los
                // hermanos de detrás vía hit-test, sin consumir nada.
                .clip(floatingShape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
                .then(
                    when {
                        liquidGlass -> {
                            // Cristal Regular sobre el contenido real (Sources del
                            // miniPlayerHazeState): la refracción/blur los aporta
                            // el estilo, sin fondo extra que lo aplane.
                            if (hazeState != null) {
                                val style = rememberMiniPlayerGlassStyle(
                                    containerColor = colorScheme.surfaceContainer,
                                    cornerShape = floatingShape,
                                )
                                Modifier.hazeGlass(
                                    input = HazeInput.Sources(hazeState),
                                    style = style,
                                )
                            } else {
                                Modifier
                            }
                        }
                        backgroundStyle == MiniPlayerBackgroundStyle.TRANSLUCENT && hazeState != null -> {
                            val style = HazeMaterials.ultraThin(
                                containerColor = colorScheme.surfaceContainer,
                            )
                            Modifier.hazeBlur(
                                input = HazeInput.Sources(hazeState),
                                style = style,
                            )
                        }
                        backgroundStyle == MiniPlayerBackgroundStyle.TRANSLUCENT -> {
                            Modifier.background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        colorScheme.surfaceContainer.copy(alpha = 0.94f),
                                        colorScheme.surfaceContainerHigh.copy(alpha = 0.88f),
                                    ),
                                ),
                            )
                        }
                        else -> Modifier.background(colorScheme.surfaceContainer)
                    },
                )
                .then(
                    if (liquidGlass) {
                        // El borde lo dibuja el propio cristal (specular + edge);
                        // este filete claro solo asegura el recorte sobre fondos
                        // planos donde la refracción no da contraste.
                        Modifier.border(
                            width = 1.dp,
                            color = Color.White.copy(alpha = 0.25f),
                            shape = floatingShape,
                        )
                    } else {
                        Modifier.border(
                            width = 1.dp,
                            color = colorScheme.outlineVariant.copy(alpha = 0.55f),
                            shape = floatingShape,
                        )
                    },
                ),
        ) {
            if (backgroundStyle == MiniPlayerBackgroundStyle.COVER && !liquidGlass) {
                // Cacheado por canción + radio 42.dp -> 20.dp (~4x menos costo)
                // y decode a 96px: el blur lo tapa todo.
                key(song.thumbnailUrl) {
                    MusicPlayerImage(
                        url = song.thumbnailUrl,
                        contentDescription = null,
                        modifier = Modifier
                            .matchParentSize()
                            .graphicsLayer(clip = true)
                            .blur(20.dp),
                        shape = RectangleShape,
                        contentScale = ContentScale.Crop,
                        placeholderType = PlaceholderType.SONG,
                        iconSize = 24.dp,
                        coilSizeOverride = 96,
                    )
                }
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    artworkColors.vibrant.copy(alpha = 0.72f),
                                    artworkColors.muted.copy(alpha = 0.58f),
                                ),
                            ),
                        ),
                )
            }
            playerContent()
        }
    } else if (isDocked) {
        // Pegado abajo, como flotante pero sin margenes flotantes — contenido de las rutas se ve por detras con Haze
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(dimens.miniPlayerHeight)
                // clickable vacío como en flotante: frena a los hermanos de
                // detrás vía hit-test sin consumir (blockPointerEventsBehind
                // cancelaba los taps: ver comentario arriba).
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
                .then(
                    if (isOnNowPlaying || bgTransparent) {
                        Modifier.background(Color.Transparent)
                    } else {
                        when {
                            liquidGlass -> {
                                // Igual que la flotante: Sources + estilo, sin fondo extra.
                                if (hazeState != null) {
                                    val style = rememberMiniPlayerGlassStyle(
                                        containerColor = colorScheme.surfaceContainer,
                                        cornerShape = dockedGlassShape,
                                    )
                                    Modifier.hazeGlass(
                                        input = HazeInput.Sources(hazeState),
                                        style = style,
                                    )
                                } else {
                                    Modifier
                                }
                            }
                            backgroundStyle == MiniPlayerBackgroundStyle.TRANSLUCENT && hazeState != null -> {
                                val style = HazeMaterials.ultraThin(
                                    containerColor = colorScheme.surfaceContainer,
                                )
                                Modifier.hazeBlur(
                                    input = HazeInput.Sources(hazeState),
                                    style = style,
                                )
                            }
                            backgroundStyle == MiniPlayerBackgroundStyle.TRANSLUCENT -> {
                                Modifier.background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            colorScheme.surfaceContainer.copy(alpha = 0.94f),
                                            colorScheme.surfaceContainerHigh.copy(alpha = 0.88f),
                                        ),
                                    ),
                                )
                            }
                            else -> Modifier.background(colorScheme.surfaceContainer)
                        }
                    }
                ),
        ) {
            if (backgroundStyle == MiniPlayerBackgroundStyle.COVER && !isOnNowPlaying && !bgTransparent && !liquidGlass) {
                // Cacheado por canción + radio 32.dp -> 18.dp (~3x menos costo).
                key(song.thumbnailUrl) {
                    MusicPlayerImage(
                        url = song.thumbnailUrl,
                        contentDescription = null,
                        modifier = Modifier
                            .matchParentSize()
                            .graphicsLayer(clip = true)
                            .blur(18.dp),
                        shape = RectangleShape,
                        contentScale = ContentScale.Crop,
                        placeholderType = PlaceholderType.SONG,
                        iconSize = 24.dp,
                        coilSizeOverride = 96,
                    )
                }
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    artworkColors.vibrant.copy(alpha = 0.6f),
                                    artworkColors.muted.copy(alpha = 0.5f),
                                ),
                            ),
                        ),
                )
            }
            playerContent()
        }
    } else if (square) {
        Column(modifier = modifier.fillMaxWidth().height(dimens.miniPlayerHeight)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(dimens.chromeBorderWidth)
                    .background(colorScheme.outlineVariant),
            )
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = chromeSurface,
                shape = RectangleShape,
                tonalElevation = 2.dp,
            ) {
                playerContent()
            }
        }
    } else {
        val useHazeBar = backgroundStyle == MiniPlayerBackgroundStyle.TRANSLUCENT && hazeState != null && !liquidGlass && !isOnNowPlaying && !bgTransparent
        val useGlassBar = liquidGlass && !isOnNowPlaying && !bgTransparent
        Surface(
            modifier = modifier
                .fillMaxWidth()
                .then(
                    if (useGlassBar) {
                        // Sources del miniPlayerHazeState: en overlay refracta
                        // las rutas; en barra, base esmerilada visible.
                        if (hazeState != null) {
                            val style = rememberMiniPlayerGlassStyle(
                                containerColor = colorScheme.surfaceContainer,
                                cornerShape = dockedGlassShape,
                            )
                            Modifier.hazeGlass(
                                input = HazeInput.Sources(hazeState),
                                style = style,
                            )
                        } else {
                            Modifier
                        }
                    } else if (useHazeBar) {
                        val style = HazeMaterials.ultraThin(containerColor = colorScheme.surfaceContainer)
                        Modifier.hazeBlur(
                            input = HazeInput.Sources(hazeState),
                            style = style,
                        )
                    } else Modifier
                )
                .then(
                    if (islands && !useGlassBar) {
                        Modifier
                            .padding(horizontal = dimens.surfaceGap, vertical = dimens.surfaceGap)
                            .border(
                                dimens.chromeBorderWidth,
                                colorScheme.outlineVariant.copy(alpha = 0.7f),
                                surfaceShape,
                            )
                    } else if (islands) {
                        Modifier
                            .padding(horizontal = dimens.surfaceGap, vertical = dimens.surfaceGap)
                    } else {
                        Modifier
                    },
                )
                .height(dimens.miniPlayerHeight),
            color = if (useHazeBar || useGlassBar) Color.Transparent else chromeSurface,
            shape = surfaceShape,
            tonalElevation = 2.dp,
            shadowElevation = if (islands) 2.dp else 0.dp,
        ) {
            playerContent()
        }
    }
}

/**
 * Estilo Glass compartido por las variantes del mini player (BETA).
 *
 * Se recuerda porque `GlassStyle` compara por identidad: reconstruirlo en cada
 * composición reemplazaría el estilo de todos los nodos Glass. El tinte mantiene
 * el color del contenedor del tema con la transparencia justa para que el texto
 * siga siendo legible, y la forma adapta el rim/refracción al borde real.
 */
@Composable
private fun rememberMiniPlayerGlassStyle(
    containerColor: Color,
    cornerShape: RoundedCornerShape,
): GlassStyle = rememberLiquidGlassStyle(
    shape = cornerShape,
    containerColor = containerColor,
)

/**
 * Ancho mínimo para el layout de tres zonas (portada · transporte · volumen/cola/expand).
 * Medido: la zona central necesita ~232dp de transporte, la derecha ~232dp de volumen,
 * cola y expandir, y la portada ~240dp con el texto. Por debajo de esto las tres zonas se
 * comprimen y los botones de la derecha se salen de la barra, que es lo que pasaba al
 * reducir la ventana.
 */
private val MiniPlayerWideMinWidth = 800.dp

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
    val fraction =
        if (progress.durationMs > 0) {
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
            Text(
                text = song.title,
                style = MaterialTheme.typography.songTitle,
                color = colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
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

        // Cluster de acciones: contenedor Glass para que las lentes vecinas
        // fusionen en una sola forma (mergeDistance) en vez de recortes sueltos.
        val actionsGlass = liquidGlass && hazeState != null
        Row(
            modifier = Modifier.then(
                if (actionsGlass) Modifier.hazeGlassContainer(mergeDistance = 12.dp) else Modifier,
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            LikeToggle(
                liked = song.liked,
                onToggle = { playerViewModel.toggleLike() },
                liquidGlass = liquidGlass,
                hazeState = hazeState,
            )

            if (actionsGlass) {
                GlassIconButton(
                    onClick = onToggleQueue,
                    imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                    contentDescription = stringResource(Res.string.mp_queue),
                    hazeState = hazeState,
                    selected = isQueueVisible,
                    size = 36.dp,
                    iconSize = 20.dp,
                )
            } else {
                PlayerIconToggle(
                    selected = isQueueVisible,
                    onClick = onToggleQueue,
                    imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                    contentDescription = stringResource(Res.string.mp_queue),
                    size = 36.dp,
                    iconSize = 20.dp,
                )
            }

            if (actionsGlass) {
                GlassIconButton(
                    onClick = onNowPlaying,
                    imageVector = if (isOnNowPlaying) {
                        Icons.Rounded.ExpandMore
                    } else {
                        Icons.Rounded.ExpandLess
                    },
                    contentDescription = stringResource(Res.string.mp_expand),
                    hazeState = hazeState,
                    selected = isOnNowPlaying,
                    size = 40.dp,
                    iconSize = 24.dp,
                )
            } else {
                FilledTonalIconButton(
                    onClick = onNowPlaying,
                    modifier = Modifier.size(40.dp).pointerHoverIcon(PointerIcon.Hand),
                    shape = CircleShape,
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
                    Text(
                        text = song.title,
                        style = MaterialTheme.typography.songTitle,
                        color = colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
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
        // Contenedor Glass: las tres lentes fusionan bordes al estar juntas.
        val rightGlass = liquidGlass && hazeState != null
        Row(
            modifier = Modifier
                .weight(1f)
                .then(
                    if (rightGlass) Modifier.hazeGlassContainer(mergeDistance = 12.dp) else Modifier,
                ),
            horizontalArrangement = Arrangement.spacedBy(2.dp, Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PlayerVolumeControl(
                modifier = Modifier.padding(end = 6.dp),
                liquidGlass = liquidGlass,
                hazeState = hazeState,
            )

            if (liquidGlass && hazeState != null) {
                GlassIconButton(
                    onClick = onToggleQueue,
                    imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                    contentDescription = stringResource(Res.string.mp_queue),
                    hazeState = hazeState,
                    selected = isQueueVisible,
                    size = 40.dp,
                    iconSize = 22.dp,
                )
            } else {
                PlayerIconToggle(
                    selected = isQueueVisible,
                    onClick = onToggleQueue,
                    imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                    contentDescription = stringResource(Res.string.mp_queue),
                    size = 40.dp,
                    iconSize = 22.dp,
                )
            }

            if (liquidGlass && hazeState != null) {
                GlassIconButton(
                    onClick = onNowPlaying,
                    imageVector = if (isOnNowPlaying) {
                        Icons.Rounded.ExpandMore
                    } else {
                        Icons.Rounded.ExpandLess
                    },
                    contentDescription = stringResource(Res.string.play_item),
                    hazeState = hazeState,
                    selected = isOnNowPlaying,
                    size = 40.dp,
                    iconSize = 24.dp,
                )
            } else {
                FilledTonalIconButton(
                    onClick = onNowPlaying,
                    modifier = Modifier.size(40.dp).pointerHoverIcon(PointerIcon.Hand),
                    shape = CircleShape,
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
}

@Composable
fun TimeText(millis: Long, seekValue: Float? = null) {
    Text(
        text = formatClock(millis),
        style = MaterialTheme.typography.labelSmall.copy(
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            fontFeatureSettings = "tnum",
        ),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.width(36.dp),
        textAlign = TextAlign.Center,
    )
}
