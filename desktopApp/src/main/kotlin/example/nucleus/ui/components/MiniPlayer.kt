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
import example.nucleus.data.repository.MiniPlayerDesign
import example.nucleus.models.MediaMetadata
import example.nucleus.navigation.ScreenConfig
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
import example.nucleus.ui.themes.AppShapes
import example.nucleus.ui.themes.LocalChromeSurface
import example.nucleus.ui.themes.LocalHighContrast
import example.nucleus.ui.themes.LocalReduceTransparency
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
    onToggleLyrics: () -> Unit,
    isLyricsVisible: Boolean,
    onNavigate: ((ScreenConfig) -> Unit)? = null,
    bgTransparent: Boolean = false,
    floating: Boolean = false,
    /** Estilo Flotante + Compacto: la barra envuelve su contenido en vez de ocupar todo el ancho. */
    compactFloating: Boolean = false,
    design: MiniPlayerDesign = MiniPlayerDesign.EXPRESSIVE,
    isDocked: Boolean = false,
    backgroundStyle: MiniPlayerBackgroundStyle = MiniPlayerBackgroundStyle.TRANSLUCENT,
    hazeState: HazeState? = LocalGlassHaze.current,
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
    val playerHeight = if (design == MiniPlayerDesign.MINIMAL && !compactFloating) {
        dimens.miniPlayerMinimalHeight
    } else {
        dimens.miniPlayerHeight
    }
    val chromeSurface = LocalChromeSurface.current
    val square = LocalLayoutMode.current == LayoutMode.SQUARE
    val surfaceShape = RectangleShape
    val dockedGlassShape = RoundedCornerShape(0.dp)
    val colorScheme = MaterialTheme.colorScheme
    val forceSolid = LocalReduceTransparency.current || LocalHighContrast.current
    val effectiveBackgroundStyle = if (forceSolid) MiniPlayerBackgroundStyle.SOLID else backgroundStyle

    val playerContent: @Composable () -> Unit = {
        if (compactFloating) {
            MiniPlayerFloatingCompactLive(
                song = song,
                state = state,
                isError = isError,
                onNowPlaying = onNowPlaying,
                onToggleQueue = onToggleQueue,
                onToggleLyrics = onToggleLyrics,
                isLyricsVisible = isLyricsVisible,
                onNavigate = onNavigate,
                playerViewModel = playerViewModel,
                sharedTransitionScope = sharedTransitionScope,
                animatedVisibilityScope = sharedVisibilityScope,
            )
        } else { BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            if (maxWidth < MiniPlayerWideMinWidth) {
                MiniPlayerCompactRow(
                    song = song,
                    state = state,
                    isError = isError,
                    isOnNowPlaying = isOnNowPlaying,
                    isQueueVisible = isQueueVisible,
                    isLyricsVisible = isLyricsVisible,
                    onNowPlaying = onNowPlaying,
                    onToggleQueue = onToggleQueue,
                    onToggleLyrics = onToggleLyrics,
                    onNavigate = onNavigate,
                    ratio = ratio,
                    sharedTransitionScope = sharedTransitionScope,
                    playerViewModel = playerViewModel,
                    colorScheme = colorScheme,
                    liquidGlass = liquidGlass,
                    hazeState = hazeState,
                )
            } else if (design == MiniPlayerDesign.EXPRESSIVE) {
                MiniPlayerWideRow(
                    song = song,
                    state = state,
                    isError = isError,
                    isOnNowPlaying = isOnNowPlaying,
                    isQueueVisible = isQueueVisible,
                    isLyricsVisible = isLyricsVisible,
                    onNowPlaying = onNowPlaying,
                    onToggleQueue = onToggleQueue,
                    onToggleLyrics = onToggleLyrics,
                    onNavigate = onNavigate,
                    ratio = ratio,
                    sharedTransitionScope = sharedTransitionScope,
                    sharedVisibilityScope = sharedVisibilityScope,
                    playerViewModel = playerViewModel,
                    colorScheme = colorScheme,
                    liquidGlass = liquidGlass,
                    hazeState = hazeState,
                )
            } else {
                MiniPlayerAlternativeRow(
                    design = design,
                    song = song,
                    state = state,
                    isError = isError,
                    isOnNowPlaying = isOnNowPlaying,
                    isQueueVisible = isQueueVisible,
                    isLyricsVisible = isLyricsVisible,
                    onNowPlaying = onNowPlaying,
                    onToggleQueue = onToggleQueue,
                    onToggleLyrics = onToggleLyrics,
                    onNavigate = onNavigate,
                    playerViewModel = playerViewModel,
                    sharedTransitionScope = sharedTransitionScope,
                    sharedVisibilityScope = sharedVisibilityScope,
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
        Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
        Box(
            modifier = (if (compactFloating) Modifier.widthIn(min = 720.dp, max = 1000.dp).fillMaxWidth(0.75f) else Modifier.fillMaxWidth())
                .padding(horizontal = 16.dp)
                .padding(bottom = dimens.miniPlayerFloatingMargin)
                .height(if (compactFloating) dimens.miniPlayerCompactHeight else playerHeight)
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
                        effectiveBackgroundStyle == MiniPlayerBackgroundStyle.TRANSLUCENT && hazeState != null -> {
                            val style = HazeMaterials.ultraThin(
                                containerColor = colorScheme.surfaceContainer,
                            )
                            Modifier.hazeBlur(
                                input = HazeInput.Sources(hazeState),
                                style = style,
                            )
                        }
                        effectiveBackgroundStyle == MiniPlayerBackgroundStyle.TRANSLUCENT -> {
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
                            color = Color.Transparent, // sin filete: lo dibuja Haze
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
            if (effectiveBackgroundStyle == MiniPlayerBackgroundStyle.COVER && !liquidGlass) {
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
        }
    } else if (isDocked) {
        // Pegado abajo, como flotante pero sin margenes flotantes — contenido de las rutas se ve por detras con Haze
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(playerHeight)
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
                            effectiveBackgroundStyle == MiniPlayerBackgroundStyle.TRANSLUCENT && hazeState != null -> {
                                val style = HazeMaterials.ultraThin(
                                    containerColor = colorScheme.surfaceContainer,
                                )
                                Modifier.hazeBlur(
                                    input = HazeInput.Sources(hazeState),
                                    style = style,
                                )
                            }
                            effectiveBackgroundStyle == MiniPlayerBackgroundStyle.TRANSLUCENT -> {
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
            if (effectiveBackgroundStyle == MiniPlayerBackgroundStyle.COVER && !isOnNowPlaying && !bgTransparent && !liquidGlass) {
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
        Column(modifier = modifier.fillMaxWidth().height(playerHeight)) {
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
        // La barra fija no tiene selector de fondo (solo aplica a flotante/integrado):
        // usa el chrome sólido del tema. En AMOLED eso deja ver el fondo negro puro en
        // vez de teñirla con surfaceContainer (#101010) mediante Haze.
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
                    } else Modifier
                )

                .height(playerHeight),
            color = if (useGlassBar) Color.Transparent else chromeSurface,
            shape = surfaceShape,
            tonalElevation = 2.dp,
            shadowElevation = 0.dp,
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
