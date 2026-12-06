package example.nucleus.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin

/**
 * Pista ondulada propia para el estilo WAVY del seekbar.
 *
 * Sustituye a `WavySlider` de mahozad (2.2.0), incompatible con Material 3
 * 1.13: creaba `SliderState` con un constructor eliminado y tocaba internos
 * (`onValueChange`, `thumbWidth`) con el mangling antiguo. Esta versión solo
 * usa API pública (`coercedValueAsFraction`) sobre el `track` del `Slider`
 * de M3, así que no se rompe con futuras subidas.
 *
 * Dibuja la línea inactiva completa y la onda activa (seno) hasta el progreso,
 * con fase animada en bucle mientras suena.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WavyTrack(
    sliderState: SliderState,
    activeColor: Color = MaterialTheme.colorScheme.primary,
    inactiveColor: Color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f),
    waveLength: Dp = 32.dp,
    waveHeight: Dp = 10.dp,
    waveThickness: Dp = 4.dp,
    trackThickness: Dp = 4.dp,
    animateWave: Boolean = true,
    modifier: Modifier = Modifier,
) {
    // Un ciclo completo (32dp a 23dp/s) tarda ~1.4 s, como el library.
    val phase = if (animateWave && waveHeight > 0.dp) {
        val transition = rememberInfiniteTransition(label = "wavePhase")
        val animated by transition.animateFloat(
            initialValue = 0f,
            targetValue = (2 * PI).toFloat(),
            animationSpec = infiniteRepeatable(tween(1400, easing = LinearEasing), RepeatMode.Restart),
            label = "wavePhase",
        )
        animated
    } else {
        0f
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(maxOf(waveHeight + waveThickness, trackThickness)),
    ) {
        val width = size.width
        val centerY = size.height / 2f
        val progressX = (width * sliderState.coercedValueAsFraction).coerceIn(0f, width)

        // Línea inactiva completa.
        drawLine(
            color = inactiveColor,
            start = Offset(0f, centerY),
            end = Offset(width, centerY),
            strokeWidth = trackThickness.toPx(),
            cap = StrokeCap.Round,
        )

        if (progressX <= 0f) return@Canvas

        if (waveHeight <= 0.dp) {
            // Sin onda: línea activa recta (mismo look que waveHeight = 0 en el library).
            drawLine(
                color = activeColor,
                start = Offset(0f, centerY),
                end = Offset(progressX, centerY),
                strokeWidth = waveThickness.toPx(),
                cap = StrokeCap.Round,
            )
            return@Canvas
        }

        // Onda senoidal hasta el progreso.
        val wavelengthPx = waveLength.toPx().coerceAtLeast(1f)
        val amplitudePx = waveHeight.toPx() / 2f
        val path = Path().apply {
            val steps = maxOf(8, (progressX / 4f).toInt())
            for (i in 0..steps) {
                val x = progressX * i / steps
                val y = centerY + amplitudePx * sin(2 * PI * x / wavelengthPx + phase).toFloat()
                if (i == 0) moveTo(x, y) else lineTo(x, y)
            }
        }
        drawPath(
            path = path,
            color = activeColor,
            style = Stroke(width = waveThickness.toPx(), cap = StrokeCap.Round),
        )
    }
}
