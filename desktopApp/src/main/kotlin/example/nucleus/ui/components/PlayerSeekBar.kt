@file:OptIn(ExperimentalComposeUiApi::class)

package example.nucleus.ui.components
import example.nucleus.ui.themes.AppShapes

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import example.nucleus.data.repository.SeekBarStyle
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
    if (previewFraction != null) {
        lastBubbleFraction = previewFraction.coerceIn(0f, 1f)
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
            // Burbuja de tiempo sobre el thumb al arrastrar o bajo el puntero al pasar.
            val bubbleFraction = (scrubFraction ?: hoverFraction ?: lastBubbleFraction).coerceIn(0f, 1f)
            val bubbleWidth = 54.dp
            AnimatedVisibility(
                visible = previewFraction != null && durationMs > 0L,
                enter = fadeIn() + scaleIn(initialScale = 0.7f),
                exit = fadeOut() + scaleOut(targetScale = 0.7f),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset {
                        // Todo en px de layout: sin conversiones por densidad.
                        val widthPx = trackWidthPx.toFloat()
                        val insetPx = 10.dp.toPx()
                        val travelPx = (widthPx - insetPx * 2).coerceAtLeast(1f)
                        val bubbleWidthPx = bubbleWidth.toPx()
                        val rawCenterPx = insetPx + travelPx * bubbleFraction
                        val centerPx = if (widthPx >= bubbleWidthPx) {
                            rawCenterPx.coerceIn(bubbleWidthPx / 2f, widthPx - bubbleWidthPx / 2f)
                        } else {
                            widthPx / 2f
                        }
                        val xPx = centerPx - bubbleWidthPx / 2f
                        IntOffset(xPx.roundToInt(), (-24).dp.roundToPx())
                    },
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.inverseSurface,
                    shape = AppShapes.small,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.inverseOnSurface.copy(alpha = 0.35f)),
                    shadowElevation = 4.dp,
                    modifier = Modifier.width(bubbleWidth),
                ) {
                    Text(
                        text = formatClock((bubbleFraction * durationMs).toLong()),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.inverseOnSurface,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }
        }
    }
}
