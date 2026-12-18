package example.nucleus.ui.helpers

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

/** Estado del botón experimental de pantalla completa de Ajustes (solo testing). */
data class WindowFullscreenTestState(
    val isFullscreen: Boolean,
    val isTransitioning: Boolean = false,
    val onToggle: () -> Unit,
)

val LocalWindowFullscreenTest = compositionLocalOf<WindowFullscreenTestState?> { null }

/**
 * Cortina que tapa el cambio nativo fullscreen <-> ventana mientras Tao/Compose
 * recolocan y repintan el contenido, para que la transición no se vea como un salto.
 */
@Composable
internal fun WindowFullscreenCurtain(
    alpha: () -> Float,
    color: Color = MaterialTheme.colorScheme.background,
) {
    val value = alpha().coerceIn(0f, 1f)
    if (value > 0.001f) {
        val interaction = remember { MutableInteractionSource() }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(color.copy(alpha = value))
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    onClick = {},
                ),
        )
    }
}
