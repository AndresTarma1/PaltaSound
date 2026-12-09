package example.nucleus.ui.components

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import example.nucleus.data.repository.SeekBarStyle
import example.nucleus.utils.LocalAnimationsEnabled

/**
 * Punto de entrada único para renderizar la barra de progreso de reproducción en el [style] que
 * el usuario haya elegido. Tanto el mini-reproductor real como la vista previa de ajustes pasan
 * por aquí, para que un estilo siempre se vea igual en el selector que en el reproductor. Pasa
 * [enabled] = false para una vista previa estática sin búsqueda.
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
    durationMs: Long = 0L,
) {
    // Constrain M3's touch target at the source; no rectangular clipping layer
    // around the slider inside a refracting Glass surface.
    // Burbuja de tiempo al arrastrar (como en YouTube): sigue al thumb y
    // muestra la posicion de destino mientras dura el gesto.
    var scrubFraction by remember { mutableStateOf<Float?>(null) }
    var lastScrubFraction by remember { mutableStateOf(0f) }
    var trackWidthPx by remember { mutableStateOf(0) }
    val handleValueChange: (Float) -> Unit = { fraction ->
        scrubFraction = fraction
        lastScrubFraction = fraction
        onValueChange(fraction)
    }
    val handleValueChangeFinished: () -> Unit = {
        scrubFraction = null
        onValueChangeFinished()
    }
    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 0.dp) {
    Box(
        modifier = modifier.height(24.dp).onSizeChanged { size ->
            trackWidthPx = size.width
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
                trackHeight = 4.dp,
                thumbSize = 12.dp,
                draggedThumbSize = 16.dp,
            )

            SeekBarStyle.MATERIAL -> {
                val materialState = remember { SliderState(value) }
                materialState.value = value
                Slider(
                    state = materialState,
                    onValueChange = handleValueChange,
                    onValueChangeFinished = handleValueChangeFinished,
                    enabled = enabled,
                    colors = SliderDefaults.colors(
                        thumbColor = activeColor,
                        activeTrackColor = activeColor,
                        inactiveTrackColor = inactiveColor,
                    ),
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
                trackHeight = 2.dp,
                thumbSize = 0.dp,
                draggedThumbSize = 10.dp,
            )
        }
        // Burbuja sobre el thumb mientras se arrastra.
        val bubbleFraction = lastScrubFraction.coerceIn(0f, 1f)
        val bubbleWidth = 54.dp
        AnimatedVisibility(
            visible = scrubFraction != null && durationMs > 0L,
            enter = fadeIn() + scaleIn(initialScale = 0.7f),
            exit = fadeOut() + scaleOut(targetScale = 0.7f),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .offset {
                    // Todo en px de layout: sin conversiones por densidad.
                    val widthPx = trackWidthPx.toFloat()
                    val insetPx = 10.dp.toPx()
                    val bubbleWidthPx = bubbleWidth.toPx()
                    val centerPx = insetPx + (widthPx - insetPx * 2) * bubbleFraction
                    val xPx = (centerPx - bubbleWidthPx / 2)
                        .coerceIn(0f, (widthPx - bubbleWidthPx).coerceAtLeast(0f))
                    IntOffset(xPx.roundToInt(), (-24).dp.roundToPx())
                },
        ) {
            Surface(
                color = MaterialTheme.colorScheme.inverseSurface,
                shape = RoundedCornerShape(8.dp),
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
