package example.nucleus.ui.components.player

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import example.nucleus.utils.LocalAnimationsEnabled
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Arrastrar hacia abajo sobre la portada de Now Playing para volver al mini
 * reproductor. El gesto sigue al puntero con un pequeño desvanecido y, si no se
 * supera el umbral, vuelve a su sitio con un muelle; si se supera, colapsa.
 */
@Composable
internal fun Modifier.dragDownToCollapse(
    onCollapse: () -> Unit,
    enabled: Boolean = true,
): Modifier {
    if (!enabled) return this
    val animationsEnabled = LocalAnimationsEnabled.current
    val latestAnimationsEnabled by rememberUpdatedState(animationsEnabled)
    val latestOnCollapse by rememberUpdatedState(onCollapse)
    val threshold = with(LocalDensity.current) { 76.dp.toPx() }
    val scope = rememberCoroutineScope()
    var dragOffset by remember { mutableFloatStateOf(0f) }
    var resetJob by remember { mutableStateOf<Job?>(null) }

    fun resetWithAnimation() {
        val start = dragOffset
        if (start <= 0f) return
        if (!latestAnimationsEnabled) {
            dragOffset = 0f
            return
        }
        resetJob?.cancel()
        resetJob = scope.launch {
            animate(
                initialValue = start,
                targetValue = 0f,
                animationSpec = spring(
                    dampingRatio = 0.82f,
                    stiffness = Spring.StiffnessMediumLow,
                ),
            ) { value, _ -> dragOffset = value }
        }
    }

    return this
        .graphicsLayer {
            translationY = dragOffset
            alpha = 1f - (dragOffset / (threshold * 4f)).coerceIn(0f, 0.35f)
        }
        .pointerInput(threshold) {
            detectVerticalDragGestures(
                onDragStart = { resetJob?.cancel() },
                onVerticalDrag = { change, dragAmount ->
                    change.consume()
                    dragOffset = (dragOffset + dragAmount).coerceAtLeast(0f)
                },
                onDragEnd = {
                    if (dragOffset >= threshold) {
                        latestOnCollapse()
                        dragOffset = 0f
                    } else {
                        resetWithAnimation()
                    }
                },
                onDragCancel = { resetWithAnimation() },
            )
        }
}
