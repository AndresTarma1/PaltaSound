package example.nucleus.navigation

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import example.nucleus.data.repository.SidePanelKind

/**
 * Estado del panel lateral derecho compartido entre el titlebar y el shell.
 * Recuerda el ultimo panel mostrado para reabrirlo y notifica los cambios para
 * persistirlos entre sesiones.
 */
@Stable
class SidePanelState(
    initialLast: SidePanelKind = SidePanelKind.QUEUE,
    initiallyOpen: Boolean = false,
    private val onPersist: (SidePanelKind, Boolean) -> Unit = { _, _ -> },
) {
    private val initialTab = initialLast.takeUnless { it == SidePanelKind.HIDDEN } ?: SidePanelKind.QUEUE

    var last: SidePanelKind by mutableStateOf(initialTab)
        private set

    var current: SidePanelKind by mutableStateOf(
        if (initiallyOpen) initialTab else SidePanelKind.HIDDEN,
    )
        private set

    val isOpen: Boolean get() = current != SidePanelKind.HIDDEN

    /** Boton del titlebar: abre el ultimo panel o cierra el que este visible. */
    fun toggleLast() {
        if (current == SidePanelKind.HIDDEN) open(last) else close()
    }

    /** Botones de Cola/Letras/Listen Together: alternan su propio panel. */
    fun toggle(kind: SidePanelKind) {
        if (kind == SidePanelKind.HIDDEN) close()
        else if (current == kind) close()
        else open(kind)
    }

    fun open(kind: SidePanelKind) {
        val target = kind.takeUnless { it == SidePanelKind.HIDDEN } ?: last
        if (current == target) return
        current = target
        last = target
        onPersist(last, true)
    }

    fun close() {
        if (current == SidePanelKind.HIDDEN) return
        current = SidePanelKind.HIDDEN
        onPersist(last, false)
    }

    /** Al cambiar de pestana del rail el panel se cierra salvo Listen Together. */
    fun hideIfNotListenTogether() {
        if (current != SidePanelKind.LISTEN_TOGETHER) close()
    }
}
