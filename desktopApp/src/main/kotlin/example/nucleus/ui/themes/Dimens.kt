package example.nucleus.ui.themes

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import example.nucleus.data.repository.LayoutMode

/**
 * Spacing / sizing design tokens. A single consistent scale (replaces ad-hoc hardcoded dp) plus
 * a few values derived from the [LayoutMode] so "islands" (rounded, spaced cards) and "attached"
 * (edge-to-edge, compact) share one source of truth.
 */
data class Dimens(
    // Base spacing scale (4dp rhythm)
    val xs: Dp = 4.dp,
    val sm: Dp = 8.dp,
    val md: Dp = 12.dp,
    val lg: Dp = 16.dp,
    val xl: Dp = 24.dp,
    val xxl: Dp = 32.dp,

    // Layout-mode derived
    /** Corner radius of top-level "surfaces" (cards, miniplayer, panels). 0 in attached mode. */
    val surfaceCorner: Dp,
    /** Gap between top-level surfaces. 0 in attached mode. */
    val surfaceGap: Dp,
    /** Outer padding of the window content around surfaces. */
    val windowPadding: Dp,
    /** Inner padding inside a surface/card. */
    val surfacePadding: Dp,
    /** Corner radius for inner items (list rows, thumbnails, chips). */
    val itemCorner: Dp,
    /** Drop-shadow elevation that lifts islands off the background. 0 in attached mode (flat). */
    val surfaceElevation: Dp,
    /** Width of the chrome borders separating top-level regions (rail, content, queue, miniplayer). */
    val chromeBorderWidth: Dp,

    // Mini player
    /** Height of the mini player surface (bar or floating card). */
    val miniPlayerHeight: Dp = 88.dp,
    /** Outer margin of the floating mini player card (bottom inset and gap above content). */
    val miniPlayerFloatingMargin: Dp = 8.dp,
    /**
     * Height of the floating compact pill (shorter than the floating card).
     * 78dp: transporte de 44 + fila de seek de 24 + padding vertical de 8 + 2 de aire.
     * Con 66dp la fila de seek se comprimía a 14dp y se recortaba.
     */
    val miniPlayerCompactHeight: Dp = 78.dp,
    /** Shorter internal minimal design; independent from the floating + compact preset. */
    val miniPlayerMinimalHeight: Dp = 68.dp,
)

fun dimensFor(
    layoutMode: LayoutMode,
): Dimens = when (layoutMode) {
    LayoutMode.ATTACHED -> Dimens(
        // Pegado/compacto NO es un modo sin esquinas: es sin margenes ni sombras. El armazón se
        // apoya en el borde de la ventana pero conserva el redondeo, asi que surfaceCorner
        // necesita un radio real. Antes valia 0.dp y eso dejaba el contenido de pegado con
        // esquinas rectas, que es justo lo que se quejaba de "cuadrado/bordes".
        surfaceCorner = 20.dp,
        surfaceGap = 0.dp,
        windowPadding = 0.dp,
        surfacePadding = 12.dp,
        itemCorner = 8.dp,
        surfaceElevation = 0.dp,
        chromeBorderWidth = 0.dp,
    )
    LayoutMode.SQUARE -> Dimens(
        surfaceCorner = 0.dp,
        surfaceGap = 0.dp,
        windowPadding = 0.dp,
        surfacePadding = 12.dp,
        itemCorner = 8.dp,
        surfaceElevation = 0.dp,
        chromeBorderWidth = 1.dp,
    )
}

val LocalDimens = staticCompositionLocalOf { dimensFor(LayoutMode.ATTACHED) }
val LocalLayoutMode = staticCompositionLocalOf { LayoutMode.ATTACHED }

/**
 * Espacio inferior que el mini reproductor flotante y el FAB de navegación
 * ocupan sobre las pantallas. Las listas lo suman al `contentPadding` de sus
 * `LazyColumn`/`LazyGrid` para que el último elemento quede visible por encima
 * del player, sin quedar tapado por el overlay inferior.
 */
val LocalMiniPlayerInset = staticCompositionLocalOf { 0.dp }

/**
 * Idem [LocalMiniPlayerInset] cuando el mini reproductor se ancla ARRIBA:
 * espacio superior que el player flotante/acoplado ocupa sobre las
 * pantallas (el shell lo aplica como padding superior del contenido).
 * Cuando el player va abajo vale 0.dp.
 */
val LocalMiniPlayerTopInset = staticCompositionLocalOf { 0.dp }

/**
 * Altura que el carril del scrollbar debe dejar libre abajo para no dibujarse
 * detrás del mini player acoplado (pegado a los bordes, ancho completo).
 * Con el player flotante el carril llega hasta el borde inferior, como pide el
 * diseño; en ese caso vale 0.dp.
 */
val LocalScrollbarBottomInset = staticCompositionLocalOf { 0.dp }

/**
 * Alto que el contenido de la pantalla debe dejar libre ARRIBA porque la barra de título se
 * dibuja **encima** en lugar de apilada encima del contenido.
 *
 * Es 0 en todas las pantallas salvo en Now Playing. Allí la barra se superpone para que el fondo
 * ambiental de la pantalla llegue hasta el borde superior de la ventana, en vez de quedar cortado
 * por una franja opaca de 36dp.
 *
 * El fondo se pinta en el contenedor que llena la ventana entera, así que el padding va en la
 * columna de contenido de dentro. Si se aplicara al fondo, la franja de la barra volvería a
 * verse del color del chrome y esto no serviría para nada.
 */
val LocalTitleBarOverlayInset = staticCompositionLocalOf { 0.dp }

/**
 * Espacio lateral que ocupa un NavigationRail superpuesto sobre el contenido
 * (efecto cristal/blur). Las pantallas lo suman a su padding lateral para que
 * lo importante no quede tapado por el rail; las filas horizontales pueden
 * seguir desplazándose por debajo del cristal.
 */
val LocalContentStartInset = staticCompositionLocalOf { 0.dp }
val LocalContentEndInset = staticCompositionLocalOf { 0.dp }
