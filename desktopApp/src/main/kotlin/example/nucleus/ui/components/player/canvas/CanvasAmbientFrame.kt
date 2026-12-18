package example.nucleus.ui.components.player.canvas

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import org.jetbrains.skia.Image

/**
 * Último frame del Canvas animado publicado para el fondo ambiental de Now Playing.
 *
 * El renderer del Canvas sigue siendo uno solo (el de la portada): aquí solo se
 * comparte la referencia a la textura Skia ya decodificada y se avisa con [stamp]
 * para que el fondo se redibuje cuando llega un frame nuevo. El fondo lee el
 * stamp dentro de su bloque de dibujo, así que los frames no recomponen la UI.
 */
class CanvasAmbientFrameState {
    var image: Image? = null
        private set
    var stamp by mutableLongStateOf(0L)
        private set

    fun publish(frame: Image) {
        image = frame
        stamp += 1L
    }

    fun clear() {
        if (image == null && stamp == 0L) return
        image = null
        stamp += 1L
    }
}

val LocalCanvasAmbientFrame = staticCompositionLocalOf<CanvasAmbientFrameState?> { null }
