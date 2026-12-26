@file:OptIn(ExperimentalComposeUiApi::class)

package example.nucleus.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import example.nucleus.data.repository.SeekBarStyle
import example.nucleus.ui.themes.expressiveFadeTween
import example.nucleus.ui.themes.rememberInteractionSpring
import example.nucleus.utils.LocalAnimationsEnabled
import kotlin.math.roundToInt

/**
 * Punto de entrada único para renderizar la barra de progreso de reproducción en el [style] que
 * el usuario haya elegido. Tanto el mini-reproductor real como la vista previa de ajustes pasan
 * por aquí, para que un estilo siempre se vea igual en el selector que en el reproductor. Pasa
 * [enabled] = false para una vista previa estática sin búsqueda.
 *
 * Incluye:
 *  - [bufferedFraction] pintado como tramo intermedio (lo ya cargado por mpv, estilo YouTube);
 *  - burbuja de tiempo que sigue al puntero al pasar por encima y al thumb mientras se arrastra.
 */
@Composable
fun PlayerSeekBar(
    style: SeekBarStyle,
    value: Float,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    modifier: Modifier = Modifier,
    isPlaying: Boolean = true,
    enabled: Boolean = true,
    activeColor: Color = MaterialTheme.colorScheme.primary,
    inactiveColor: Color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f),
    bufferedColor: Color = inactiveColor.copy(
        alpha = (inactiveColor.alpha + 0.32f).coerceAtMost(0.72f),
    ),
    bufferedFraction: Float = 0f,
    durationMs: Long = 0L,
) {
    // Constrain M3's touch target at the source; no rectangular clipping layer
    // around the slider inside a refracting Glass surface.
    // Burbuja de tiempo (como en YouTube): al arrastrar sigue al thumb, y al pasar
    // el ratón muestra la posición prevista bajo el puntero.
    var scrubFraction by remember { mutableStateOf<Float?>(null) }
    var hoverFraction by remember { mutableStateOf<Float?>(null) }
    var lastBubbleFraction by remember { mutableStateOf(0f) }
    var trackWidthPx by remember { mutableStateOf(0) }
    val density = LocalDensity.current
    val trackInsetPx = with(density) { 10.dp.toPx() }
    val handleValueChange: (Float) -> Unit = { fraction ->
        hoverFraction = null
        scrubFraction = fraction
        lastBubbleFraction = fraction
        onValueChange(fraction)
    }
    val handleValueChangeFinished: () -> Unit = {
        scrubFraction = null
        onValueChangeFinished()
    }
    val previewFraction = scrubFraction ?: hoverFraction
    val bubbleVisible = previewFraction != null && durationMs > 0L
    val bubbleFraction = (previewFraction ?: lastBubbleFraction).coerceIn(0f, 1f)
    val animationsEnabled = LocalAnimationsEnabled.current
    val bubbleTransition = remember { MutableTransitionState(false) }
    bubbleTransition.targetState = bubbleVisible
    val bubbleOrigin = TransformOrigin(0.5f, 1f)
    val bubbleEnter = if (animationsEnabled) {
        fadeIn(expressiveFadeTween()) +
            scaleIn(
                animationSpec = rememberInteractionSpring(),
                initialScale = 0.72f,
                transformOrigin = bubbleOrigin,
            )
    } else {
        EnterTransition.None
    }
    val bubbleExit = if (animationsEnabled) {
        fadeOut(expressiveFadeTween()) +
            scaleOut(
                animationSpec = rememberInteractionSpring(),
                targetScale = 0.72f,
                transformOrigin = bubbleOrigin,
            )
    } else {
        ExitTransition.None
    }
    val bubblePositionProvider = remember(bubbleFraction, trackInsetPx) {
        SeekBubblePositionProvider(
            fraction = bubbleFraction,
            trackInsetPx = trackInsetPx,
            gapPx = with(density) { 8.dp.toPx() },
        )
    }
    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 0.dp) {
        Box(
            modifier = modifier
                .height(24.dp)
                .onSizeChanged { size -> trackWidthPx = size.width }
                .onPointerEvent(PointerEventType.Move) { event ->
                    if (!enabled || trackWidthPx <= 0) return@onPointerEvent
                    val x = event.changes.firstOrNull()?.position?.x ?: return@onPointerEvent
                    val travel = (trackWidthPx - trackInsetPx * 2).coerceAtLeast(1f)
                    val fraction = ((x - trackInsetPx) / travel).coerceIn(0f, 1f)
                    hoverFraction = fraction
                    lastBubbleFraction = fraction
                }
                .onPointerEvent(PointerEventType.Exit) {
                    hoverFraction = null
                },
            contentAlignment = Alignment.Center,
        ) {
            when (style) {
                SeekBarStyle.WAVY -> {
                    val animationsEnabled = LocalAnimationsEnabled.current
                    val interactionSource = remember { MutableInteractionSource() }
                    // Onda propia (ver WavyTrack): el library de mahozad murió con M3 1.13.
                    // En 1.13 el thumb/track custom solo existen en el overload con estado.
                    val sliderState = remember { SliderState(value) }
                    sliderState.value = value
                    val sliderColors = SliderDefaults.colors(
                        thumbColor = activeColor,
                        activeTrackColor = activeColor,
                        inactiveTrackColor = inactiveColor,
                    )
                    Slider(
                        state = sliderState,
                        onValueChange = handleValueChange,
                        onValueChangeFinished = handleValueChangeFinished,
                        enabled = enabled,
                        colors = sliderColors,
                        interactionSource = interactionSource,
                        thumb = {
                            SliderDefaults.Thumb(
                                interactionSource = interactionSource,
                                colors = sliderColors,
                                enabled = enabled,
                            )
                        },
                        track = { state ->
                            WavyTrack(
                                sliderState = state,
                                activeColor = activeColor,
                                inactiveColor = inactiveColor,
                                bufferedColor = bufferedColor,
                                bufferedFraction = bufferedFraction,
                                waveLength = 32.dp,
                                waveHeight = if (isPlaying) 10.dp else 0.dp,
                                waveThickness = 4.dp,
                                trackThickness = 4.dp,
                                animateWave = isPlaying && animationsEnabled,
                            )
                        },
                    )
                }

                SeekBarStyle.LINEAR -> SlimSlider(
                    value = value,
                    onValueChange = handleValueChange,
                    onValueChangeFinished = handleValueChangeFinished,
                    enabled = enabled,
                    modifier = Modifier.fillMaxWidth(),
                    activeColor = activeColor,
                    inactiveColor = inactiveColor,
                    bufferedColor = bufferedColor,
                    bufferedFraction = bufferedFraction,
                    trackHeight = 4.dp,
                    thumbSize = 12.dp,
                    draggedThumbSize = 16.dp,
                )

                SeekBarStyle.MATERIAL -> {
                    val materialState = remember { SliderState(value) }
                    materialState.value = value
                    val interactionSource = remember { MutableInteractionSource() }
                    val materialColors = SliderDefaults.colors(
                        thumbColor = activeColor,
                        activeTrackColor = activeColor,
                        inactiveTrackColor = inactiveColor,
                    )
                    Slider(
                        state = materialState,
                        onValueChange = handleValueChange,
                        onValueChangeFinished = handleValueChangeFinished,
                        enabled = enabled,
                        colors = materialColors,
                        interactionSource = interactionSource,
                        thumb = {
                            SliderDefaults.Thumb(
                                interactionSource = interactionSource,
                                colors = materialColors,
                                enabled = enabled,
                            )
                        },
                        track = { state ->
                            WavyTrack(
                                sliderState = state,
                                activeColor = activeColor,
                                inactiveColor = inactiveColor,
                                bufferedColor = bufferedColor,
                                bufferedFraction = bufferedFraction,
                                waveLength = 32.dp,
                                waveHeight = 0.dp,
                                waveThickness = 4.dp,
                                trackThickness = 4.dp,
                                animateWave = false,
                            )
                        },
                    )
                }

                SeekBarStyle.MINIMAL -> SlimSlider(
                    value = value,
                    onValueChange = handleValueChange,
                    onValueChangeFinished = handleValueChangeFinished,
                    enabled = enabled,
                    modifier = Modifier.fillMaxWidth(),
                    activeColor = activeColor,
                    inactiveColor = inactiveColor,
                    bufferedColor = bufferedColor,
                    bufferedFraction = bufferedFraction,
                    trackHeight = 2.dp,
                    thumbSize = 0.dp,
                    draggedThumbSize = 10.dp,
                )
            }
            // Burbuja de tiempo en un Popup real: flota sobre el seekbar sin
            // recortarse ni alterar el alto del contenedor (clave en los mini
            // players flotantes/compactos, que tienen alturas muy ajustadas).
            if (bubbleTransition.currentState || bubbleTransition.targetState) {
                Popup(
                    popupPositionProvider = bubblePositionProvider,
                    properties = PopupProperties(
                        focusable = false,
                        clippingEnabled = false,
                        dismissOnBackPress = false,
                        dismissOnClickOutside = false,
                    ),
                ) {
                    AnimatedVisibility(
                        visibleState = bubbleTransition,
                        enter = bubbleEnter,
                        exit = bubbleExit,
                    ) {
                        SeekTimeBubble(
                            timeMs = (bubbleFraction * durationMs).toLong(),
                            dragging = scrubFraction != null,
                        )
                    }
                }
            }
        }
    }
}

private val SeekBubbleCaretWidth = 12.dp
private val SeekBubbleCaretHeight = 6.dp

/**
 * Píldora de tiempo expresiva: contenedor tonal primario, tipografía
 * enfatizada con cifras tabulares y puntero inferior integrado en la misma
 * forma (con sombra propia, sin costuras). Al arrastrar crece ligeramente con
 * un muelle para dar feedback táctil.
 */
@Composable
private fun SeekTimeBubble(
    timeMs: Long,
    dragging: Boolean,
) {
    val scheme = MaterialTheme.colorScheme
    val animationsEnabled = LocalAnimationsEnabled.current
    val density = LocalDensity.current
    val caretWidthPx = with(density) { SeekBubbleCaretWidth.toPx() }
    val caretHeightPx = with(density) { SeekBubbleCaretHeight.toPx() }
    val bubbleShape = remember(caretWidthPx, caretHeightPx) {
        GenericShape { size, _ ->
            val bodyHeight = (size.height - caretHeightPx).coerceAtLeast(1f)
            val radius = bodyHeight / 2f
            val caretHalf = caretWidthPx / 2f
            val centerX = size.width / 2f
            moveTo(radius, 0f)
            lineTo(size.width - radius, 0f)
            arcTo(
                rect = Rect(size.width - radius * 2f, 0f, size.width, bodyHeight),
                startAngleDegrees = -90f,
                sweepAngleDegrees = 180f,
                forceMoveTo = false,
            )
            lineTo(centerX + caretHalf, bodyHeight)
            lineTo(centerX, size.height)
            lineTo(centerX - caretHalf, bodyHeight)
            lineTo(radius, bodyHeight)
            arcTo(
                rect = Rect(0f, 0f, radius * 2f, bodyHeight),
                startAngleDegrees = 90f,
                sweepAngleDegrees = 180f,
                forceMoveTo = false,
            )
            close()
        }
    }
    val dragScale by animateFloatAsState(
        targetValue = if (dragging) 1.08f else 1f,
        animationSpec = if (animationsEnabled) rememberInteractionSpring() else snap(),
        label = "seekBubbleScale",
    )

    Surface(
        shape = bubbleShape,
        color = scheme.primaryContainer,
        contentColor = scheme.onPrimaryContainer,
        tonalElevation = 0.dp,
        shadowElevation = 8.dp,
        modifier = Modifier.graphicsLayer {
            scaleX = dragScale
            scaleY = dragScale
            transformOrigin = TransformOrigin(0.5f, 1f)
        },
    ) {
        Text(
            text = formatClock(timeMs),
            style = MaterialTheme.typography.labelLargeEmphasized.copy(
                fontFeatureSettings = "tnum",
            ),
            color = scheme.onPrimaryContainer,
            textAlign = TextAlign.Center,
            maxLines = 1,
            modifier = Modifier
                .widthIn(min = 56.dp)
                .padding(
                    start = 14.dp,
                    end = 14.dp,
                    top = 5.dp,
                    bottom = 5.dp + SeekBubbleCaretHeight,
                ),
        )
    }
}

/**
 * Coloca la píldora encima del seekbar (o debajo si no hay sitio arriba),
 * centrada en la fracción activa y siempre dentro de la ventana. El ancla es
 * la caja del propio seekbar, así que el popup sobrevive a clips de tarjetas
 * redondeadas (mini player flotante/compacto) sin cambiar su layout.
 */
private class SeekBubblePositionProvider(
    private val fraction: Float,
    private val trackInsetPx: Float,
    private val gapPx: Float,
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val travelPx = (anchorBounds.width - trackInsetPx * 2f).coerceAtLeast(1f)
        val rawCenterX = anchorBounds.left + trackInsetPx + travelPx * fraction
        val minCenterX = anchorBounds.left + popupContentSize.width / 2f
        val maxCenterX = anchorBounds.right - popupContentSize.width / 2f
        val centerX = if (minCenterX <= maxCenterX) {
            rawCenterX.coerceIn(minCenterX, maxCenterX)
        } else {
            anchorBounds.left + anchorBounds.width / 2f
        }
        val x = (centerX - popupContentSize.width / 2f).roundToInt()
            .coerceIn(0, (windowSize.width - popupContentSize.width).coerceAtLeast(0))
        var y = (anchorBounds.top - popupContentSize.height - gapPx).roundToInt()
        if (y < 0) y = (anchorBounds.bottom + gapPx).roundToInt()
        y = y.coerceIn(0, (windowSize.height - popupContentSize.height).coerceAtLeast(0))
        return IntOffset(x, y)
    }
}
