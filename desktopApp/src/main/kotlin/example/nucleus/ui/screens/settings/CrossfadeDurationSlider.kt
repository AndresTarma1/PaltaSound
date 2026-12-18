package example.nucleus.ui.screens.settings

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/** Slider discreto de 5 a 10 s con pista dividida en 6 segmentos. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CrossfadeDurationSlider(
    label: String,
    seconds: Int,
    enabled: Boolean,
    onCommit: (Int) -> Unit,
) {
    var draft by remember { mutableStateOf(seconds.coerceIn(5, 10)) }
    LaunchedEffect(seconds) {
        draft = seconds.coerceIn(5, 10)
    }
    val interactionSource = remember { MutableInteractionSource() }
    val sliderState = remember { SliderState(draft.toFloat(), 4, 5f..10f) }
    sliderState.value = draft.toFloat()
    val activeColor = MaterialTheme.colorScheme.primary
    val inactiveColor = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 0.16f else 0.08f)
    val sliderColors = SliderDefaults.colors(
        thumbColor = activeColor,
        activeTrackColor = activeColor,
        inactiveTrackColor = inactiveColor,
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else 0.55f),
            )
            Text(
                text = "$draft s",
                style = MaterialTheme.typography.labelLarge,
                color = if (enabled) activeColor else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
            )
        }
        Slider(
            state = sliderState,
            onValueChange = { raw ->
                val snapped = (5 + (raw - 5f).coerceIn(0f, 5f).roundToInt()).coerceIn(5, 10)
                draft = snapped
            },
            onValueChangeFinished = { onCommit(draft) },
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
                SegmentedDurationTrack(
                    sliderState = state,
                    activeColor = activeColor,
                    inactiveColor = inactiveColor,
                    enabled = enabled,
                )
            },
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "5 s",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (enabled) 1f else 0.55f),
            )
            Text(
                text = "10 s",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (enabled) 1f else 0.55f),
            )
        }
    }
}

@Composable
private fun SegmentedDurationTrack(
    sliderState: SliderState,
    activeColor: Color,
    inactiveColor: Color,
    enabled: Boolean,
) {
    Canvas(modifier = Modifier.fillMaxWidth().height(28.dp)) {
        val segments = 6
        val gap = 4.dp.toPx()
        val thickness = 6.dp.toPx()
        val segmentWidth = ((size.width - gap * (segments - 1)) / segments).coerceAtLeast(1f)
        val top = (size.height - thickness) / 2f
        val fraction = sliderState.coercedValueAsFraction.coerceIn(0f, 1f)
        val activeIndex = (fraction * (segments - 1)).roundToInt().coerceIn(0, segments - 1)
        val active = activeColor.copy(alpha = if (enabled) 1f else 0.38f)
        for (index in 0 until segments) {
            drawRoundRect(
                color = if (index <= activeIndex) active else inactiveColor,
                topLeft = Offset(index * (segmentWidth + gap), top),
                size = Size(segmentWidth, thickness),
                cornerRadius = CornerRadius(thickness / 2f, thickness / 2f),
            )
        }
    }
}
