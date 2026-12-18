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
 * Dibuja la onda senoidal en color hasta el progreso y una recta tenue en la parte
 * no reproducida, con fase animada en bucle mientras suena.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WavyTrack(
    sliderState: SliderState,
    activeColor: Color = MaterialTheme.colorScheme.primary,
    inactiveColor: Color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f),
    bufferedColor: Color = inactiveColor.copy(alpha = (inactiveColor.alpha + 0.32f).coerceAtMost(0.72f)),
    bufferedFraction: Float = 0f,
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
        val progressFraction = sliderState.coercedValueAsFraction
        val progressX = (width * progressFraction).coerceIn(0f, width)
        val buffered = bufferedFraction.coerceIn(0f, 1f).coerceAtLeast(progressFraction)
        val bufferedX = (width * buffered).coerceIn(progressX, width)

        // Tramo ya cargado en caché: entre el progreso actual y lo que mpv tiene adelantado.
        if (bufferedX > progressX) {
            drawLine(
                color = bufferedColor,
                start = Offset(progressX, centerY),
                end = Offset(bufferedX, centerY),
                strokeWidth = trackThickness.toPx(),
                cap = StrokeCap.Round,
            )
        }

        // Parte no reproducida: recta, pero SOLO desde lo cacheado a la derecha. Dibujarla
        // a todo lo ancho la dejaba visible atravesando la onda por detrás en la izquierda.
        drawLine(
            color = inactiveColor,
            start = Offset(bufferedX, centerY),
            end = Offset(width, centerY),
            strokeWidth = trackThickness.toPx(),
            cap = StrokeCap.Round,
        )

        if (progressX <= 0f) return@Canvas

        // Onda senoidal hasta el progreso. Con waveHeight = 0 (pausa) la amplitud es 0
        // y colapsa a la recta activa de siempre.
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
