package example.nucleus.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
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
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/** Slider M3 con stops para elegir la duración del crossfade entre 5 y 10 s (pasos de 1 s). */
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
    val sliderState = remember { SliderState(draft.toFloat(), 4, 5f..10f) }
    sliderState.value = draft.toFloat()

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
                color = if (enabled) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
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
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
