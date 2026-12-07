package example.nucleus.ui.components

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
) {
    // Constrain M3's touch target at the source; no rectangular clipping layer
    // around the slider inside a refracting Glass surface.
    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 0.dp) {
    Box(
        modifier = modifier.height(24.dp),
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
                    onValueChange = onValueChange,
                    onValueChangeFinished = onValueChangeFinished,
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
                onValueChange = onValueChange,
                onValueChangeFinished = onValueChangeFinished,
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
                    onValueChange = onValueChange,
                    onValueChangeFinished = onValueChangeFinished,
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
                onValueChange = onValueChange,
                onValueChangeFinished = onValueChangeFinished,
                enabled = enabled,
                modifier = Modifier.fillMaxWidth(),
                activeColor = activeColor,
                inactiveColor = inactiveColor,
                trackHeight = 2.dp,
                thumbSize = 0.dp,
                draggedThumbSize = 10.dp,
            )
        }
    }
}
}
