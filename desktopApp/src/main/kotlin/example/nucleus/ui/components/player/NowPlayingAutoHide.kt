@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalComposeUiApi::class)

package example.nucleus.ui.components.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import example.nucleus.generated.resources.*
import example.nucleus.utils.LocalAnimationsEnabled
import example.nucleus.utils.LocalUserPreferences
import example.nucleus.windows.HiddenCursor
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Espera por defecto (ms) sin actividad del puntero antes de ocultar el cromo. */
private const val DEFAULT_AUTO_HIDE_REST_MS = 2_000L

/**
 * Desplazamiento (px) a partir del cual se considera que el puntero se ha movido de
 * verdad. Filtra los eventos sinteticos que Windows emite al cambiar el cursor de la
 * ventana, que llegan siempre con la posicion intacta.
 */
private const val MIN_POINTER_MOVE_PX = 2f

/**
 * Estado del auto-hide del cromo de Now Playing (barra superior, progreso, transporte,
 * volumen y botón de colapso), inspirado en Sonora.
 *
 * `hidden` va de 0 (visible) a 1 (oculto). El cromo permanece despierto mientras el
 * puntero esté sobre alguno de sus elementos (`topBarHover`/`chromeHover`), mientras el
 * popup de volumen esté abierto (`volumePopup`), mientras haya un botón del ratón
 * presionado (`pointerDown`, cubre seeks y reordenados lentos) o mientras corran menús
 * locales. Cualquier movimiento/press/scroll hace `wake()`; hasta que eso no ocurre
 * una vez, el cromo nunca se oculta (al abrir Now Playing permanece visible).
 */
@Stable
internal class NowPlayingAutoHide {
    var lastActiveNanos by mutableStateOf(System.nanoTime())
        private set
    var interacted by mutableStateOf(false)
        private set
    var topBarHover by mutableStateOf(false)
    var chromeHover by mutableStateOf(false)
    var volumePopup by mutableStateOf(false)
    var pointerDown by mutableStateOf(false)

    val busy: Boolean
        get() = topBarHover || chromeHover || volumePopup || pointerDown

    val hidden = Animatable(0f)

    /**
     * Ultima posicion conocida del puntero, en pixeles de la ventana.
     *
     * Windows reenvia eventos de movimiento al fijar el cursor de una ventana
     * (`WM_SETCURSOR`), y al ocultar el cromo se cambia el cursor en cada tick. Esos
     * eventos llegan con la posicion intacta, asi que sin esta comprobacion la rafaga
     * artificial reiniciaba el temporizador de inactividad y la pantalla nunca terminaba
     * de dormirse. Comparar la posicion separa un movimiento real de uno sintetico.
     */
    private var lastPointer = Offset.Unspecified

    fun wake() {
        lastActiveNanos = System.nanoTime()
        interacted = true
    }

    /**
     * El cursor se va con el cromo y vuelve con el primer movimiento real. Se recupera
     * aqui y no al carretar la animación, porque cualquier movimiento lo devuelve.
     */
    fun wakeWithCursor() {
        wake()
        HiddenCursor.show()
    }

    /** Solo despierta si el puntero se ha desplazado de verdad. */
    fun onPointerMoved(position: Offset) {
        val previous = lastPointer
        lastPointer = position
        // Sin posicion valida no se puede comparar, asi que se despierta: es preferible
        // un cromo que reaparece de mas a un cursor invisible que no se recupera.
        val moved = !position.isValid() || previous == Offset.Unspecified ||
            abs(position.x - previous.x) > MIN_POINTER_MOVE_PX ||
            abs(position.y - previous.y) > MIN_POINTER_MOVE_PX
        if (moved) wakeWithCursor()
    }

    /**
     * Avisa de una interacción deliberada (clic, rueda, tecla) que sí debe despertar,
     * aunque el puntero no se haya desplazado.
     */
    fun wakeFromIntent() = wakeWithCursor()

    /** Reinicia el estado al entrar en Now Playing (instancia compartida con App). */
    fun resetForEntry() {
        lastActiveNanos = System.nanoTime()
        interacted = false
        topBarHover = false
        chromeHover = false
        volumePopup = false
        pointerDown = false
    }
}

/** Auto-hide compartido App ↔ Now Playing (p. ej. para el centro del TitleBar). */
internal val LocalNowPlayingAutoHide = compositionLocalOf<NowPlayingAutoHide?> { null }

/**
 * Motor del auto-hide: cada 100 ms decide si el cromo debe ocultarse y anima `hidden`
 * con un muelle (o snap si las animaciones están desactivadas). `extraBusy` cubre
 * overlays locales (menú de la barra, ecualizador).
 */
@Composable
internal fun NowPlayingAutoHideDriver(
    autoHide: NowPlayingAutoHide,
    enabled: Boolean,
    extraBusy: () -> Boolean,
) {
    val scope = rememberCoroutineScope()
    val animationsEnabled = LocalAnimationsEnabled.current
    val preferences = LocalUserPreferences.current
    val autoHideDelaySeconds by remember(preferences) {
        preferences.nowPlayingAutoHideDelaySeconds
    }.collectAsState(initial = 2)
    val autoHideRestMs = (autoHideDelaySeconds.coerceIn(1, 10) * 1000L)
        .takeIf { it > 0L } ?: DEFAULT_AUTO_HIDE_REST_MS

    // Si Now Playing se cierra con el cromo hundido, el cursor se quedaria invisible en
    // el resto de la app. Se devuelve siempre al salir de la pantalla.
    DisposableEffect(Unit) {
        onDispose { HiddenCursor.show() }
    }

    LaunchedEffect(enabled, animationsEnabled, autoHideRestMs) {
        var target = 0f
        // Ultima posicion real del raton en pantalla. Se guarda aqui, y no en la clase,
        // porque el cursor se recupera desde el propio motor.
        var lastScreenPosition: HiddenCursor.Point? = null

        while (true) {
            // Al ocultar el cromo se cambia el cursor y Windows reenvia eventos de
            // movimiento con la posicion intacta. Comprobar la posicion real del raton
            // distingue esa rafaga sintetica de un movimiento de verdad, y de paso es la
            // red de seguridad que devuelve el cursor aunque el evento se perdiera.
            val realPosition = HiddenCursor.cursorPosition()
            if (realPosition != null) {
                val previousScreen = lastScreenPosition
                if (previousScreen != null &&
                    abs(realPosition.x - previousScreen.x) > MIN_POINTER_MOVE_PX
                ) {
                    // El raton se ha movido de verdad: vuelve el cromo y el cursor.
                    autoHide.wakeWithCursor()
                }
                lastScreenPosition = realPosition
            }

            val idleMs = (System.nanoTime() - autoHide.lastActiveNanos) / 1_000_000
            val next =
                if (enabled && autoHide.interacted && !autoHide.busy && !extraBusy() &&
                    idleMs >= autoHideRestMs
                ) {
                    1f
                } else {
                    0f
                }
            if (next != target) {
                target = next
                if (animationsEnabled) {
                    // En un scope aparte para no bloquear el tick: cada animateTo sobre el
                    // mismo Animatable cancela al anterior, así el wake corta el hundimiento.
                    scope.launch {
                        autoHide.hidden.animateTo(
                            targetValue = next,
                            animationSpec = spring(
                                dampingRatio = 0.86f,
                                stiffness = Spring.StiffnessMediumLow,
                            ),
                        )
                    }
                } else {
                    autoHide.hidden.snapTo(next)
                }
            }
            // El cursor se oculta con el cromo y solo se recupera con el primer movimiento
            // del puntero (Sonora: cx.hide_cursor() al dormir el cromo). Se refresca cada
            // tick porque cualquier WM_SETCURSOR de la ventana repone la flecha. Se espera
            // a que la animación termine (`hidden.value >= 1f`): ocultarlo con el resorte a
            // medio camino dejaba el puntero invisible sobre controles todavía visibles.
            if (next >= 1f && autoHide.hidden.value >= 1f) {
                HiddenCursor.hide()
            }
            delay(100)
        }
    }
}

/**
 * Croma auto-ocultable: se desvanece y se hunde (o sube, con `sink` negativo) según
 * `autoHide.hidden`. Mientras está oculto bloquea los punteros con botón presionado para
 * que no se pulse a ciegas; mover el ratón lo devuelve en ≤100 ms.
 */
internal fun Modifier.autoHideChrome(
    autoHide: NowPlayingAutoHide,
    sink: Dp,
): Modifier = this
    .graphicsLayer {
        val h = autoHide.hidden.value
        alpha = 1f - h
        translationY = h * sink.toPx()
    }

/**
 * Colapsa el hueco de layout de un bloque de cromo a medida que `hidden` avanza,
 * para que el contenido hermano (p. ej. las letras) recupere todo el alto cuando
 * los controles se ocultan. Se lee en fase de layout, sin recomponer por frame.
 */
internal fun Modifier.autoHideCollapse(autoHide: NowPlayingAutoHide): Modifier = this
    .layout { measurable, constraints ->
        val h = autoHide.hidden.value.coerceIn(0f, 1f)
        val placeable = measurable.measure(constraints)
        val visibleHeight = (placeable.height * (1f - h)).roundToInt().coerceAtLeast(0)
        layout(placeable.width, visibleHeight) {
            if (visibleHeight > 0) placeable.placeRelative(0, 0)
        }
    }

/**
 * Geometría de layout (sin transformar) de la carátula y del área de Now Playing.
 * Se guarda en un objeto normal: no necesita recomposición, solo la leen los
 * modificadores de `graphicsLayer` cuando anima `hidden`.
 */
internal class ImmersiveCoverGeometry {
    var bodyBounds: Rect = Rect.Zero
    var coverBounds: Rect = Rect.Zero
    /** Columna izquierda cuando hay panel (Letras/Cola) abierto. */
    var sideBounds: Rect = Rect.Zero
}

/**
 * Al ocultarse el cromo, mueve y agranda la carátula en el compositor hasta casi ocupar
 * el área de Now Playing. El layout no cambia (cero reflow) y la carátula sigue siendo
 * el mismo nodo: el Canvas/libmpv no se recrea. La geometría base solo se refresca con
 * el cromo visible, cuando la capa todavía no está transformada.
 */
internal fun Modifier.immersiveCover(
    autoHide: NowPlayingAutoHide,
    geometry: ImmersiveCoverGeometry,
    constrainToSide: Boolean = false,
): Modifier = this
    .onGloballyPositioned { coordinates ->
        if (autoHide.hidden.value <= 0.001f) {
            geometry.coverBounds = coordinates.boundsInRoot()
        }
    }
    .zIndex(1f)
    .graphicsLayer {
        val hidden = autoHide.hidden.value
        if (hidden <= 0f) return@graphicsLayer
        val body = geometry.bodyBounds
        val cover = geometry.coverBounds
        if (body.width <= 0f || body.height <= 0f || cover.width <= 0f) return@graphicsLayer
        val horizontalRegion = if (constrainToSide && geometry.sideBounds.width > 0f) {
            geometry.sideBounds
        } else {
            body
        }
        val horizontalMargin = 32.dp.toPx()
        val maxByWidth = (horizontalRegion.width - horizontalMargin).coerceAtLeast(1f)
        val targetSize = minOf(body.height * 0.65f, maxByWidth).coerceAtLeast(1f)
        val targetScale = (targetSize / cover.width).coerceAtLeast(1f)
        val coverCenter = cover.center
        translationX = (horizontalRegion.center.x - coverCenter.x) * hidden
        translationY = (body.center.y - coverCenter.y) * hidden
        val scale = 1f + (targetScale - 1f) * hidden
        scaleX = scale
        scaleY = scale
        transformOrigin = TransformOrigin(0.5f, 0.5f)
    }
