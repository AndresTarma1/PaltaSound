@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package example.nucleus.ui.components.player
import example.nucleus.ui.components.common.PButtonGlass

import example.nucleus.ui.components.common.PButtonIcon
import example.nucleus.ui.components.common.PButtonIconFilled
import example.nucleus.ui.components.common.PButtonIconTonal

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.*
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import example.nucleus.data.repository.SeekBarStyle
import example.nucleus.generated.resources.Res
import example.nucleus.generated.resources.mp_like
import example.nucleus.generated.resources.mp_next
import example.nucleus.generated.resources.mp_previous
import example.nucleus.generated.resources.mp_repeat
import example.nucleus.generated.resources.mp_shuffle
import example.nucleus.generated.resources.mp_volume
import example.nucleus.generated.resources.tray_pause
import example.nucleus.generated.resources.tray_play
import example.nucleus.player.PlaybackState
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.glass.GlassStyle
import example.nucleus.ui.components.glass.rememberLiquidGlassStyle
import dev.chrisbanes.haze.glass.hazeGlass
import example.nucleus.ui.components.PlayerSeekBar
import example.nucleus.ui.components.TimeText
import example.nucleus.ui.components.glass.LocalContentHaze
import example.nucleus.ui.components.glass.LocalLiquidGlass
import example.nucleus.ui.components.glass.LocalRailHaze
import example.nucleus.ui.helpers.onHover
import example.nucleus.ui.helpers.pointerScrollToInt
import example.nucleus.ui.themes.AppShapes
import example.nucleus.utils.LocalAnimationsEnabled
import example.nucleus.utils.LocalPlayerViewModel
import example.nucleus.viewmodels.PlayerViewModel
import example.nucleus.viewmodels.RepeatMode
import example.nucleus.viewmodels.SongVideoViewModel
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import example.nucleus.ui.themes.rememberInteractionSpring
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

/**
 * Toggle M3E: contenedor tonal suave cuando está activo, transparente al reposo.
 * Hover desktop con state-layer sutil vía IconButtonDefaults.
 */
@Composable
fun PlayerIconToggle(
    selected: Boolean,
    onClick: () -> Unit,
    imageVector: ImageVector,
    contentDescription: String,
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
    iconSize: Dp = 20.dp,
    hazeState: HazeState? = LocalRailHaze.current ?: LocalContentHaze.current,
    glass: PButtonGlass = PButtonGlass.Auto,
    selectedContainer: Color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.85f),
    selectedContent: Color = MaterialTheme.colorScheme.onSecondaryContainer,
    unselectedContent: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val container = when {
        selected -> selectedContainer
        hovered -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
        else -> Color.Transparent
    }

    PButtonIcon(
        onClick = onClick,
        modifier = modifier
            .size(size)
            .pointerHoverIcon(PointerIcon.Hand),
        interactionSource = interaction,
        hazeState = hazeState,
        glass = glass,
        selected = selected,
        colors = IconButtonDefaults.iconButtonColors(
            containerColor = container,
            contentColor = if (selected) selectedContent else unselectedContent,
        ),
    ) {
        Icon(
            imageVector = imageVector,
            contentDescription = contentDescription,
            modifier = Modifier.size(iconSize),
        )
    }
}

/**
 * Fila de transporte Expressive: shuffle · anterior · play pill · siguiente · repeat.
 * Compartida por el MiniPlayer y la columna izquierda de Now Playing.
 */
@Composable
fun PlayerTransportRow(
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    playerViewModel: PlayerViewModel = LocalPlayerViewModel.current,
    liquidGlass: Boolean = LocalLiquidGlass.current,
    hazeState: HazeState? = LocalRailHaze.current ?: LocalContentHaze.current,
) {
    val state by playerViewModel.uiState.collectAsState()
    val videoViewModel: SongVideoViewModel = koinInject()
    val videoEmbedded by remember(videoViewModel) { videoViewModel.embedded }
        .collectAsState(initial = false)
    // Solo nos interesan los cambios de estado del vídeo integrado, no su posición
    // (que cambia varias veces por segundo y recompondría el transporte sin motivo).
    val videoTransport by remember(videoViewModel) {
        videoViewModel.state
            .map { Triple(it.songId, it.isPlaying, it.loading || it.isBuffering) }
            .distinctUntilChanged()
    }.collectAsState(initial = Triple(null, false, false))
    val videoActiveForSong = videoEmbedded && videoTransport.first == state.currentSong?.id
    val colorScheme = MaterialTheme.colorScheme
    val isPlaying = if (videoActiveForSong) videoTransport.second
    else state.playbackState == PlaybackState.PLAYING
    val isLoading = if (videoActiveForSong) {
        videoTransport.third
    } else {
        state.playbackState == PlaybackState.LOADING ||
            state.playbackState == PlaybackState.BUFFERING
    }
    val togglePlayPause: () -> Unit = {
        if (videoActiveForSong) videoViewModel.togglePlayPause() else playerViewModel.togglePlayPause()
    }

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 8.dp, Alignment.CenterHorizontally),
    ) {
        PlayerIconToggle(
            hazeState = hazeState,
            glass = if (liquidGlass) PButtonGlass.On else PButtonGlass.Off,
            selected = state.isShuffled,
            onClick = { playerViewModel.toggleShuffle() },
            imageVector = Icons.Rounded.Shuffle,
            contentDescription = stringResource(Res.string.mp_shuffle),
            size = if (compact) 32.dp else 36.dp,
            iconSize = if (compact) 18.dp else 20.dp,
        )

        PButtonIcon(
            hazeState = hazeState,
            glass = if (liquidGlass) PButtonGlass.On else PButtonGlass.Off,
            onClick = {
                if (videoActiveForSong) videoViewModel.skipPrevious() else playerViewModel.previous()
            },
            modifier = Modifier
                .size(if (compact) 36.dp else 44.dp)
                .pointerHoverIcon(PointerIcon.Hand),
        ) {
            Icon(
                Icons.Rounded.SkipPrevious,
                contentDescription = stringResource(Res.string.mp_previous),
                tint = colorScheme.onSurface,
                modifier = Modifier.size(if (compact) 22.dp else 28.dp),
            )
        }

        // Play pill con acento Expressive principal
        if (isLoading) {
            PButtonIconFilled(
                onClick = togglePlayPause,
                modifier = Modifier
                    .size(width = if (compact) 48.dp else 56.dp, height = if (compact) 40.dp else 48.dp)
                    .pointerHoverIcon(PointerIcon.Hand),
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = colorScheme.primary,
                    contentColor = colorScheme.onPrimary,
                ),
            ) {
                LoadingIndicator(
                    modifier = Modifier.size(if (compact) 22.dp else 28.dp),
                    color = colorScheme.onPrimary,
                )
            }
        } else {
            PButtonIconFilled(
                hazeState = hazeState,
                glass = if (liquidGlass) PButtonGlass.On else PButtonGlass.Off,
                onClick = togglePlayPause,
                modifier = Modifier
                    .size(width = if (compact) 48.dp else 56.dp, height = if (compact) 40.dp else 48.dp)
                    .pointerHoverIcon(PointerIcon.Hand),
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = colorScheme.primary,
                    contentColor = colorScheme.onPrimary,
                ),
            ) {
                val animationsEnabled = LocalAnimationsEnabled.current
                AnimatedContent(
                    targetState = isPlaying,
                    transitionSpec = {
                        if (animationsEnabled) {
                            (fadeIn(tween(140)) + scaleIn(tween(180), initialScale = 0.65f))
                                .togetherWith(fadeOut(tween(110)) + scaleOut(tween(140), targetScale = 0.65f))
                        } else {
                            EnterTransition.None togetherWith ExitTransition.None
                        }
                    },
                    label = "play_pause_icon",
                ) { playing ->
                    Icon(
                        imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (playing) {
                            stringResource(Res.string.tray_pause)
                        } else {
                            stringResource(Res.string.tray_play)
                        },
                        modifier = Modifier.size(if (compact) 24.dp else 30.dp),
                    )
                }
            }
        }

        PButtonIcon(
            hazeState = hazeState,
            glass = if (liquidGlass) PButtonGlass.On else PButtonGlass.Off,
            onClick = {
                if (videoActiveForSong) videoViewModel.skipNext() else playerViewModel.next()
            },
            modifier = Modifier
                .size(if (compact) 36.dp else 44.dp)
                .pointerHoverIcon(PointerIcon.Hand),
        ) {
            Icon(
                Icons.Rounded.SkipNext,
                contentDescription = stringResource(Res.string.mp_next),
                tint = colorScheme.onSurface,
                modifier = Modifier.size(if (compact) 22.dp else 28.dp),
            )
        }

        val repeatOn = state.repeatMode != RepeatMode.OFF
        PlayerIconToggle(
            hazeState = hazeState,
            glass = if (liquidGlass) PButtonGlass.On else PButtonGlass.Off,
            selected = repeatOn,
            onClick = { playerViewModel.toggleRepeat() },
            imageVector = if (state.repeatMode == RepeatMode.ONE) {
                Icons.Rounded.RepeatOne
            } else {
                Icons.Rounded.Repeat
            },
            contentDescription = stringResource(Res.string.mp_repeat),
            size = if (compact) 32.dp else 36.dp,
            iconSize = if (compact) 18.dp else 20.dp,
        )
    }
}

/**
 * Fila de progreso: tiempo actual · seek bar (estilo configurable) · duración.
 * Arrastrable con seek local hasta soltar, igual que en el MiniPlayer.
 */
@Composable
fun PlayerProgressRow(
    modifier: Modifier = Modifier,
    playerViewModel: PlayerViewModel = LocalPlayerViewModel.current,
) {
    val state by playerViewModel.uiState.collectAsState()
    val progressState by playerViewModel.progressState.collectAsState()
    val videoViewModel: SongVideoViewModel = koinInject()
    val videoEmbedded by remember(videoViewModel) { videoViewModel.embedded }
        .collectAsState(initial = false)
    val videoState by videoViewModel.state.collectAsState()
    val videoActiveForSong = videoEmbedded && videoState.songId == state.currentSong?.id
    val isPlaying = if (videoActiveForSong) videoState.isPlaying
    else state.playbackState == PlaybackState.PLAYING
    val isLive = if (videoActiveForSong) false else state.currentSong?.isLive == true
    val effectivePositionMs = if (videoActiveForSong) videoState.positionMs else progressState.positionMs
    val effectiveDurationMs = if (videoActiveForSong) videoState.durationMs else progressState.durationMs
    val effectiveBufferedUntilMs =
        if (videoActiveForSong) videoState.bufferedUntilMs else progressState.bufferedUntilMs
    val seekEnabled = if (videoActiveForSong) {
        !videoState.loading && videoState.error == null
    } else {
        true
    }

    if (isLive) {
        Box(
            modifier = modifier.fillMaxWidth().padding(horizontal = 4.dp).height(28.dp),
            contentAlignment = Alignment.Center,
        ) {
            LivePulseLine(modifier = Modifier.fillMaxWidth().height(3.dp))
        }
        return
    }

    var localSliderValue by remember { mutableStateOf(0f) }
    var isDragging by remember { mutableStateOf(false) }
    val seekBarStyle by playerViewModel.seekBarStyle.collectAsState(SeekBarStyle.WAVY)
    val bufferedFraction = if (effectiveDurationMs > 0L) {
        (effectiveBufferedUntilMs.toFloat() / effectiveDurationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    LaunchedEffect(effectivePositionMs, effectiveDurationMs) {
        if (!isDragging && effectiveDurationMs > 0) {
            localSliderValue = effectivePositionMs.toFloat() / effectiveDurationMs
        }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        TimeText(
            if (isDragging) {
                (localSliderValue * effectiveDurationMs).toLong()
            } else {
                effectivePositionMs
            },
        )

        PlayerSeekBar(
            style = seekBarStyle,
            value = localSliderValue,
            onValueChange = {
                isDragging = true
                localSliderValue = it
            },
            onValueChangeFinished = {
                val targetPosition = (localSliderValue * effectiveDurationMs).toLong()
                if (videoActiveForSong) {
                    videoViewModel.seekTo(targetPosition)
                } else {
                    playerViewModel.seekTo(targetPosition)
                }
                isDragging = false
            },
            modifier = Modifier.weight(1f),
            enabled = seekEnabled,
            isPlaying = isPlaying || isDragging,
            bufferedFraction = bufferedFraction,
            durationMs = effectiveDurationMs,
        )

        TimeText(effectiveDurationMs)
    }
}

/**
 * Control de volumen del MiniPlayer: botón de mute + pista vertical al hover + tooltip del % .
 *
 * Sustituye a la antigua "píldora" (porcentaje + slider horizontal + mute en línea) que vivía aquí.
 * Era cramped: 24dp de ancho para el número, 72dp de pista y tres elementos compitiendo en el alto
 * de una barra estrecha, con tipografía ad-hoc de 10sp que se veía como maqueta.
 *
 * El layout no se mueve nunca porque la pista y el tooltip viven en un popup. Se unificó el
 * componente para que MiniPlayer y Now Playing compartan implementación.
 */
@Composable
fun PlayerVolumeControl(
    modifier: Modifier = Modifier,
    trackHeight: Dp = 132.dp,
    playerViewModel: PlayerViewModel = LocalPlayerViewModel.current,
    onBusyChange: ((Boolean) -> Unit)? = null,
    liquidGlass: Boolean = LocalLiquidGlass.current,
    hazeState: HazeState? = LocalRailHaze.current ?: LocalContentHaze.current,
) {
    PlayerVolumeTooltip(
        modifier = modifier,
        trackHeight = trackHeight,
        playerViewModel = playerViewModel,
        onBusyChange = onBusyChange,
        liquidGlass = liquidGlass,
        hazeState = hazeState,
    )
}

/**
 * Implementación única del volumen.
 *
 * Al pasar el ratón por el icono emerge **la pista vertical arrastrable** (una tarjeta con solo la
 * pista, sin cápsula ni mute) y, justo encima, **un tooltip con el porcentaje**. El mute se queda en
 * el icono, que es donde ya estaba y donde cabe bien.
 *
 * POR QUÉ [TooltipBox] Y NO UN `Popup` A MANO
 * ------------------------------------------
 * Antes esto era un `Popup` con dos `PopupPositionProvider` escritos a mano, un `AnimatedVisibility`
 * con `tween` + `spring` a pulso y un `LaunchedEffect` que tenía que mantener tres estados de hover
 * (botón, popup, arrastre) en sincronía con un periodo de gracia de 250 ms para que no parpadease al
 * cruzar del icono a la tarjeta. Todo eso lo trae ya `TooltipBox`:
 *
 *  - **Posición**: `TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above, …)`
 *    centra y además da la vuelta a "debajo" si no cabe arriba. Los dos posicionadores a mano solo
 *    centtaban, y con la ventana estrecha la tarjeta se salía por arriba.
 *  - **Aparición**: escala 0.8 -> 1 y alpha 0 -> 1 con los muelles del `MotionScheme`.
 *  - **Cierre al hacer click fuera**, que el `Popup` a mano no tenía.
 *
 * LO ÚNICO QUE HAY QUE CONTROLAR A MANO
 * -------------------------------------
 * Al salir el ratón del icono, M3 cierra el tooltip **salvo que sea persistente**:
 *
 * ```kotlin
 * PointerEventType.Exit -> if (!state.isPersistent) state.dismiss()
 * ```
 *
 * Aquí hace falta persistente, porque el puntero tiene que poder **entrar** en la pista para
 * arrastrar. Eso deja el cierre en nuestras manos y el periodo de gracia evita el parpadeo al
 * cruzar del icono a la tarjeta.
 *
 * `focusable = false` para que no robe el foco ni cierre los menús que hubiera abiertos, y
 * `hasAction = true` porque la pista es arrastrable.
 *
 * El tooltip lleva dentro las dos cosas apiladas (etiqueta + tarjeta) porque el ancla tiene que
 * estar en la composición principal: si la pista fuera el ancla, se estaría posicionando respecto a
 * algo que solo existe porque ella misma está visible.
 */
@Composable
fun PlayerVolumeTooltip(
    modifier: Modifier = Modifier,
    trackHeight: Dp = 132.dp,
    playerViewModel: PlayerViewModel = LocalPlayerViewModel.current,
    onBusyChange: ((Boolean) -> Unit)? = null,
    liquidGlass: Boolean = LocalLiquidGlass.current,
    hazeState: HazeState? = LocalRailHaze.current ?: LocalContentHaze.current,
) {
    val volume by playerViewModel.volume.collectAsState()
    val colorScheme = MaterialTheme.colorScheme
    val volumePercent = volume.coerceIn(0, 100)
    val fraction = volumePercent / 100f
    val isMuted = volumePercent == 0
    val volumeIcon = when {
        isMuted -> Icons.AutoMirrored.Rounded.VolumeOff
        volumePercent < 40 -> Icons.AutoMirrored.Rounded.VolumeDown
        else -> Icons.AutoMirrored.Rounded.VolumeUp
    }

    var isButtonHovered by remember { mutableStateOf(false) }
    var isCardHovered by remember { mutableStateOf(false) }
    var isDragging by remember { mutableStateOf(false) }

    // Persistente a proposito: es lo que permite pasar el raton del icono a la pista sin que se
    // cierre. El cierre lo hace el LaunchedEffect de abajo.
    val tooltipState = rememberTooltipState(isPersistent = true)
    val isVisible = tooltipState.isVisible

    // El tooltip abierto (o el arrastre) mantiene despierto el auto-hide de Now Playing
    LaunchedEffect(isVisible) { onBusyChange?.invoke(isVisible) }
    DisposableEffect(Unit) { onDispose { onBusyChange?.invoke(false) } }

    // El abrir lo hace M3 con el hover del ancla (enableUserInput = true). Aqui solo se decide
    // cuando cerrar, con un periodo de gracia para que no parpadee al cruzar a la pista.
    LaunchedEffect(isButtonHovered, isCardHovered, isDragging) {
        if (!isButtonHovered && !isCardHovered && !isDragging) {
            delay(250.milliseconds)
            if (!isButtonHovered && !isCardHovered && !isDragging) {
                tooltipState.dismiss()
            }
        }
    }

    val positionProvider = TooltipDefaults.rememberTooltipPositionProvider(
        positioning = TooltipAnchorPosition.Above,
        spacingBetweenTooltipAndAnchor = 8.dp,
    )

    TooltipBox(
        modifier = modifier,
        positionProvider = positionProvider,
        state = tooltipState,
        focusable = false,
        enableUserInput = true,
        hasAction = true,
        tooltip = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                PlainTooltip {
                    Text("$volumePercent%")
                }
                VolumeTrackCard(
                    fraction = fraction,
                    isMuted = isMuted,
                    isHovered = isCardHovered,
                    isDragging = isDragging,
                    trackHeight = trackHeight,
                    onHoverChange = { isCardHovered = it },
                    onDragStateChange = { isDragging = it },
                    onVolumeChange = { playerViewModel.setVolume(it) },
                    liquidGlass = liquidGlass,
                    hazeState = hazeState,
                )
            }
        },
    ) {
        PButtonIconTonal(
            hazeState = hazeState,
            glass = if (liquidGlass) PButtonGlass.On else PButtonGlass.Off,
            onClick = { playerViewModel.toggleMute() },
            modifier = Modifier
                .size(40.dp)
                .onHover { isButtonHovered = it }
                .pointerScrollToInt(
                    value = volumePercent,
                    range = 0..100,
                    onValueChange = { playerViewModel.setVolume(it) },
                )
                .pointerHoverIcon(PointerIcon.Hand),
            colors = IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = if (isButtonHovered || isVisible) {
                    colorScheme.secondaryContainer
                } else {
                    Color.Transparent
                },
                contentColor = when {
                    isMuted -> colorScheme.error
                    isButtonHovered || isVisible -> colorScheme.onSecondaryContainer
                    else -> colorScheme.onSurfaceVariant
                },
            ),
        ) {
            Icon(
                imageVector = volumeIcon,
                contentDescription = stringResource(Res.string.mp_volume),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/**
 * La tarjeta de la pista vertical arrastrable. Solo la pista: el porcentaje va en el tooltip de
 * [PlayerVolumeTooltip] y el mute se quedó en el icono, así que aquí no cabe nada más.
 *
 * Va en su propio composable porque es la mitad "contenido" del tooltip, compartida por MiniPlayer
 * y Now Playing; el contenedor, la etiqueta y el botón los aporta [PlayerVolumeTooltip].
 *
 * NO se usa `RichTooltip` como contenedor: fuerza `TooltipMinWidth` y `TooltipMinHeight`, que están
 * calculados para un título y una línea de texto, y descuadrarían una pista vertical estrecha. Se
 * usa `Surface` con los tokens del tema.
 */
@Composable
private fun VolumeTrackCard(
    fraction: Float,
    isMuted: Boolean,
    isHovered: Boolean,
    isDragging: Boolean,
    trackHeight: Dp,
    onHoverChange: (Boolean) -> Unit,
    onDragStateChange: (Boolean) -> Unit,
    onVolumeChange: (Int) -> Unit,
    liquidGlass: Boolean = false,
    hazeState: HazeState? = null,
) {
    val colorScheme = MaterialTheme.colorScheme
    val useGlass = liquidGlass && hazeState != null
    val cardShape = AppShapes.large
    val glassStyle = if (useGlass) {
        rememberLiquidGlassStyle(
            shape = cardShape,
            containerColor = colorScheme.surfaceContainer,
        )
    } else null

    Surface(
        modifier = Modifier
            .onHover(onHoverChange)
            .then(
                Modifier,
            ),
        shape = cardShape,
        color = if (useGlass) Color.Transparent else colorScheme.surfaceContainerHigh,
        tonalElevation = if (useGlass) 0.dp else 6.dp,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val density = LocalDensity.current
            val trackHeightPx = with(density) { trackHeight.toPx() }

            // La perilla crece con hover/arrastre (muelle), como pide M3 Expressive.
            val thumbSize by animateDpAsState(
                targetValue = when {
                    isDragging -> 20.dp
                    isHovered -> 18.dp
                    else -> 14.dp
                },
                animationSpec = rememberInteractionSpring(),
                label = "volumeThumbSize",
            )

            fun setFromPosition(y: Float) {
                val newFraction = (1f - y / trackHeightPx).coerceIn(0f, 1f)
                onVolumeChange((newFraction * 100).roundToInt())
            }

            Box(
                modifier = Modifier
                    // 24dp de zona tactil, no de pista visible: la guia de targets pide 32-48dp y
                    // el resto se come el padding de la tarjeta.
                    .width(24.dp)
                    .height(trackHeight)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .pointerInput(Unit) {
                        detectTapGestures { offset -> setFromPosition(offset.y) }
                    }
                    .pointerInput(Unit) {
                        detectVerticalDragGestures(
                            onDragStart = { onDragStateChange(true) },
                            onDragEnd = { onDragStateChange(false) },
                            onDragCancel = { onDragStateChange(false) },
                        ) { change, _ ->
                            change.consume()
                            setFromPosition(change.position.y)
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                // Carril inactivo
                Box(
                    modifier = Modifier
                        .width(8.dp)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(
                            if (isMuted) {
                                colorScheme.errorContainer.copy(alpha = 0.5f)
                            } else {
                                colorScheme.onSurface.copy(alpha = 0.12f)
                            },
                        ),
                )

                // Relleno activo, desde abajo
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .width(8.dp)
                        .fillMaxHeight(fraction)
                        .clip(CircleShape)
                        .background(if (isMuted) colorScheme.error else colorScheme.primary),
                )

                // Perilla. El offset se calcula con el hueco que deja la propia perilla, para que
                // en 0 y en 100 quede entera dentro de la pista en vez de salirse media.
                val thumbOffsetPx = with(density) {
                    val usableHeight = trackHeightPx - thumbSize.toPx()
                    (usableHeight * (1f - fraction)).roundToInt()
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .offset { IntOffset(0, thumbOffsetPx) }
                        .size(thumbSize)
                        .clip(CircleShape)
                        .background(if (isMuted) colorScheme.error else colorScheme.primary),
                )
            }
        }
    }
}

/**
 * Volumen de Now Playing: mismo control que el MiniPlayer.
 *
 * Se mantiene este nombre porque lo usan dos sitios en NowPlayingLayouts; la lógica vive toda en
 * [PlayerVolumeTooltip], así que ambos sitios comparten implementación.
 */
@Composable
fun PlayerVolumeVertical(
    modifier: Modifier = Modifier,
    trackHeight: Dp = 120.dp,
    playerViewModel: PlayerViewModel = LocalPlayerViewModel.current,
    onBusyChange: ((Boolean) -> Unit)? = null,
    liquidGlass: Boolean = LocalLiquidGlass.current,
    hazeState: HazeState? = LocalRailHaze.current ?: LocalContentHaze.current,
) {
    PlayerVolumeTooltip(
        modifier = modifier,
        trackHeight = trackHeight,
        playerViewModel = playerViewModel,
        onBusyChange = onBusyChange,
        liquidGlass = liquidGlass,
        hazeState = hazeState,
    )
}

/**
 * Botón de "me gusta" (corazón) reutilizado por MiniPlayer y Now Playing.
 */
@Composable
fun LikeToggle(
    liked: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    liquidGlass: Boolean = LocalLiquidGlass.current,
    hazeState: HazeState? = LocalRailHaze.current ?: LocalContentHaze.current,
) {
    val colorScheme = MaterialTheme.colorScheme
    val animationsEnabled = LocalAnimationsEnabled.current
    val pop = remember { Animatable(1f) }
    var previousLiked by remember { mutableStateOf(liked) }
    LaunchedEffect(liked) {
        if (liked != previousLiked) {
            previousLiked = liked
            if (animationsEnabled) {
                pop.snapTo(if (liked) 0.72f else 0.86f)
                pop.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(
                        dampingRatio = 0.42f,
                        stiffness = Spring.StiffnessMedium,
                    ),
                )
            } else {
                pop.snapTo(1f)
            }
        }
    }
    Box(
        modifier = modifier.graphicsLayer {
            scaleX = pop.value
            scaleY = pop.value
        },
        contentAlignment = Alignment.Center,
    ) {
        PlayerIconToggle(
            hazeState = hazeState,
            glass = if (liquidGlass) PButtonGlass.On else PButtonGlass.Off,
            selected = liked,
            onClick = onToggle,
            imageVector = if (liked) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
            contentDescription = stringResource(Res.string.mp_like),
            selectedContent = colorScheme.error,
            unselectedContent = colorScheme.onSurfaceVariant,
        )
    }
}
