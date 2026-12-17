package example.nucleus.ui.helpers

import androidx.compose.runtime.compositionLocalOf

/** Estado del botón experimental de pantalla completa de Ajustes (solo testing). */
data class WindowFullscreenTestState(
    val isFullscreen: Boolean,
    val onToggle: () -> Unit,
)

val LocalWindowFullscreenTest = compositionLocalOf<WindowFullscreenTestState?> { null }
