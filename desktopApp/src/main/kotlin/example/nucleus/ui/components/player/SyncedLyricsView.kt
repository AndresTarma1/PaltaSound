package example.nucleus.ui.components.player
import example.nucleus.ui.components.layout.AppVerticalScrollbar

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import example.nucleus.data.repository.LYRICS_FRAME_HEIGHT
import example.nucleus.data.repository.LYRICS_FRAME_MOST
import example.nucleus.data.repository.LYRICS_FRAME_WIDTH
import example.nucleus.data.repository.LYRICS_LINE_SPACING_DEFAULT
import example.nucleus.data.repository.LYRICS_TEXT_SCALE_DEFAULT
import example.nucleus.data.repository.LYRICS_TEXT_SIZE_BASE
import example.nucleus.lyrics.LyricLine
import example.nucleus.lyrics.activePrimaryLyricIndex
import example.nucleus.lyrics.Romanizer
import example.nucleus.ui.components.artwork.ArtworkColors
import example.nucleus.ui.components.artwork.rememberArtworkColors
import example.nucleus.generated.resources.Res
import example.nucleus.generated.resources.lyrics_instrumental
import example.nucleus.generated.resources.lyrics_line_copied
import example.nucleus.generated.resources.lyrics_provider_credit
import example.nucleus.generated.resources.lyrics_sync_jump
import example.nucleus.ui.themes.LocalMiniPlayerInset
import example.nucleus.ui.themes.expressiveTween
import example.nucleus.ui.themes.uiTween
import example.nucleus.utils.LocalAnimationsEnabled
import example.nucleus.utils.LocalSnackbarHostState
import example.nucleus.utils.LocalSnackbarScope
import example.nucleus.utils.LocalUserPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs

/**
 * Aplica un desvanecimiento suave con gradiente a los bordes superior e inferior
 * (estilo Spotify / Metrolist) para que el contenido de letras se difumine elegantemente.
 */
fun Modifier.lyricsFadingEdges(
    topFade: Dp = 56.dp,
    bottomFade: Dp = 80.dp,
): Modifier = this.then(
    Modifier
        .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
        .drawWithContent {
            drawContent()
            val topPx = topFade.toPx()
            val bottomPx = bottomFade.toPx()
            if (size.height <= 0f) return@drawWithContent

            if (topPx > 0f) {
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color.Transparent, Color.Black),
                        startY = 0f,
                        endY = topPx,
                    ),
                    blendMode = BlendMode.DstIn,
                )
            }
            if (bottomPx > 0f) {
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color.Black, Color.Transparent),
                        startY = size.height - bottomPx,
                        endY = size.height,
                    ),
                    blendMode = BlendMode.DstIn,
                )
            }
        }
)

/**
 * Retardo relativo de una fila respecto al ancla en la cascada. Las filas lejanas siguen
 * el salto mas despacio, hasta un tope: pasado un tope el retraso ya no se percibe y solo
 * costaria desincronizar el conjunto (LAG_STAGGER y LAG en Sonora).
 *
 * 0.12 y no 0.35: el bloque tiene que leerse como uno solo (asi rueda Apple Music); la
 * cascada queda como un acento de vida al asentarse, no como una ola que recorre la lista.
 */
const val LYRICS_LAG_ROWS = 24
const val LYRICS_LAG_STAGGER = 0.12f

fun rowLag(distanceFromActive: Int): Float =
    (distanceFromActive.coerceAtMost(LYRICS_LAG_ROWS).toFloat() / LYRICS_LAG_ROWS) *
        LYRICS_LAG_STAGGER

/**
 * Rampa de opacidad por distancia a la linea activa (estilo Apple Music): un solo foco a
 * plena opacidad y el resto cayendo en escalones por lejania. Dos tablas porque la
 * lectura cambia con el tema: sobre fondo claro la jerarquia la da el propio texto y las
 * alphas del tema oscuro se ven mas duras. Con el blur haciendo el trabajo de quitar
 * foco, la rampa puede ser generosa: las inactivas siguen presentes, solo que blandas.
 */
val LYRICS_ALPHA_DARK = floatArrayOf(1f, 0.66f, 0.54f, 0.44f, 0.38f)
val LYRICS_ALPHA_LIGHT = floatArrayOf(1f, 0.72f, 0.62f, 0.52f, 0.46f)
const val LYRICS_VERSE_REACH_EM = 24f
const val LYRICS_ROMANIZED_RATIO = 0.59f

/** Cuanto cae de mas una linea ya cantada frente a una por venir a la misma distancia. */
const val LYRICS_PAST_DIP = 0.08f

/**
 * Opacidad de reposo de una fila inactiva. Lo cantado cae un peldano extra: el foco mira
 * hacia adelante, y asi la linea a d=1 por venir queda por encima de la simetrica.
 */
fun distanceAlpha(distance: Int, isPast: Boolean, dark: Boolean): Float {
    val steps = if (dark) LYRICS_ALPHA_DARK else LYRICS_ALPHA_LIGHT
    val index = distance.coerceAtMost(steps.lastIndex)
    val base = steps[index]
    return if (isPast && index > 0) (base - LYRICS_PAST_DIP).coerceAtLeast(steps.last()) else base
}

/** Escala de reposo de las lineas no activas: timida, la jerarquia la lleva la opacidad. */
const val LYRICS_INACTIVE_SCALE = 0.95f

/**
 * Blur de las lineas inactivas: la activa va nitida y el resto desenfocado; el hover
 * enfoca la fila bajo el puntero para leerla sin saltar a ella. Sobre la tipografia
 * base (~27sp) 3px dejan el verso cercano presente pero fuera de foco.
 */
const val LYRICS_INACTIVE_BLUR_PX = 3f

/** Borde difuso del barrido karaoke, en em del tamano de letra, con topes en px. */
const val LYRICS_SWEEP_EDGE_EM = 0.35f
const val LYRICS_SWEEP_EDGE_MIN_PX = 4f
const val LYRICS_SWEEP_EDGE_MAX_PX = 16f

/** Hueco minimo (ms) para que una pausa instrumental muestre los puntos de compas. */
const val LYRICS_INTERLUDE_GAP_MS = 8_000L

/** Tope del barrido de linea sin timings por palabra: rellenar un hueco de 30s se lee raro. */
const val LYRICS_LINE_SWEEP_MAX_MS = 10_000L

/** Contraste minimo del acento de la portada sobre el fondo (AA para texto grande). */
const val LYRICS_ACCENT_CONTRAST = 4.5f

internal fun lyricsContrastRatio(a: Color, b: Color): Float {
    val first = a.luminance()
    val second = b.luminance()
    return (maxOf(first, second) + 0.05f) / (minOf(first, second) + 0.05f)
}

/**
 * Acento de la cancion para las palabras ya cantadas. Si el color vibrante de la
 * portada no contrasta con el fondo, se mezcla hacia el color de texto hasta que
 * se lee con comodidad sin perder el matiz de la caratula.
 */
internal fun lyricsAccentColor(
    artwork: ArtworkColors,
    fallback: Color,
    onSurface: Color,
    background: Color,
): Color {
    val accent = if (artwork.resolved) artwork.vibrant else fallback
    if (lyricsContrastRatio(accent, background) >= LYRICS_ACCENT_CONTRAST) return accent
    var low = 0f
    var high = 1f
    var best = lerpColor(accent, onSurface, 1f)
    repeat(12) {
        val mid = (low + high) / 2f
        val mixed = lerpColor(accent, onSurface, mid)
        if (lyricsContrastRatio(mixed, background) >= LYRICS_ACCENT_CONTRAST) {
            best = mixed
            high = mid
        } else {
            low = mid
        }
    }
    return best
}

/**
 * Muelle del desplazamiento, con los valores de Sonora (`Springs::LYRICS_SCROLL`,
 * rigidez 170 y amortiguacion 23 sobre masa 1). El amortiguamiento relativo resultante es
 * 0,88: llega rapido y frena sin rebote.
 */
fun lyricsScrollSpring() = spring<Float>(
    dampingRatio = 0.88f,
    stiffness = 170f,
    visibilityThreshold = 0.5f,
)

/**
 * Muelle de una fila. Es el del scroll con la frecuencia escalada por la distancia al
 * ancla, que es lo que hace `lag_spring` en Sonora (aside.rs:2691): la fila activa usa la
 * misma frecuencia y por tanto no se separa, y las lejanas llegan progressive mas tarde.
 *
 * El amortiguamiento relativo se deja igual que en el scroll a proposito. Si bajase, la fila
 * pasaria de largo y volveria, y eso se lee como un temblor; aqui lo unico que cambia es
 * cuando llega, no si se pasa.
 */
fun lyricsRowSpring(distanceFromActive: Int): FiniteAnimationSpec<Float> {
    val frequency = 1f - rowLag(distanceFromActive)
    return spring<Float>(
        dampingRatio = 0.88f,
        stiffness = 170f * frequency * frequency,
        visibilityThreshold = 0.5f,
    )
}

/**
 * Letras sincronizadas interactivas al estilo Apple Music:
 * - Un solo foco: la línea activa a plena opacidad y el resto en rampa por distancia
 * - Desvanecido continuo en bordes superior e inferior
 * - Relleno karaoke con barrido y borde degradado (por palabra, o por línea sin timings)
 * - Sin caja en la activa: el realce es de tamaño y opacidad, no un fondo, que es lo
 *   que hace que la letra respire
 * - Columna acotada a 24em y centrada, para que los versos no se estiren
 * - Cascada mínima por fila al cambiar de línea: acento de vida, no coreografía
 * - Las líneas inactivas van difuminadas; el hover enfoca la que está bajo el puntero
 * - Halo de la activa (preset GLOW)
 * - Detección de navegación manual con botón flotante para resincronizar
 * - Soporte para pausas instrumentales con puntos de compás animados
 * - Crédito del proveedor de las letras al final de la lista
 * - Romanización integrada
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SyncedLyricsView(
    lines: List<LyricLine>,
    positionMs: Long,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
    textAlign: Boolean = true, // true = alineado al inicio (estilo Spotify/Metrolist), false = centrado
    provider: String? = null, // fuente de las letras, acreditada al final de la lista
    isPlaying: Boolean = false,
    songEndMs: Long? = null,
    artworkUrl: String? = null,
    playbackSpeed: Float = 1f,
) {
    val userPreferences = LocalUserPreferences.current
    val clipboardManager = LocalClipboardManager.current
    val snackbarHostState = LocalSnackbarHostState.current
    val snackbarScope = LocalSnackbarScope.current
    val lineCopiedMessage = stringResource(Res.string.lyrics_line_copied)
    // Multiplicadores, no sp absolutos. Los valores por defecto son los mismos que devuelve el
    // repositorio: el fallback solo se ve un frame, pero si se desincroniza con el default real
    // la letra aparece a un tamaño que el usuario nunca eligio.
    val textScale by userPreferences.lyricsTextSize.collectAsState(LYRICS_TEXT_SCALE_DEFAULT)
    val lineSpacingRatio by userPreferences.lyricsLineSpacing.collectAsState(LYRICS_LINE_SPACING_DEFAULT)
    val karaokeEnabled by userPreferences.lyricsKaraokeEnabled.collectAsState(true)
    val blurEnabled by userPreferences.lyricsBlurEnabled.collectAsState(true)
    val romanizeEnabled by userPreferences.lyricsRomanize.collectAsState(false)
    val animationsEnabled = LocalAnimationsEnabled.current
    val coroutineScope = rememberCoroutineScope()
    val colors = MaterialTheme.colorScheme
    val artworkColors = rememberArtworkColors(artworkUrl)
    val targetAccent = remember(artworkColors, colors.background, colors.onSurface, colors.primary) {
        lyricsAccentColor(artworkColors, colors.primary, colors.onSurface, colors.background)
    }
    val accentSpec = if (animationsEnabled) tween<Color>(durationMillis = 420) else snap()
    val emphasisColor by animateColorAsState(
        targetValue = targetAccent,
        animationSpec = accentSpec,
        label = "lyrics_emphasis_color",
    )

    val listState = rememberLazyListState()
    val linesIdentity = remember(lines) { lines.firstOrNull()?.timeMs to lines.size }

    // Un solo reloj continuo para toda la vista: la línea activa cambia en el
    // instante real (no en el siguiente muestreo de mpv) y el barrido avanza a
    // velocidad constante aunque el ticker llegue tarde o irregular.
    val livePosition = remember(lines) { mutableFloatStateOf(positionMs.toFloat()) }
    val liveClock = remember(lines) { LyricsLiveClock() }
    val latestPosition by rememberUpdatedState(positionMs)
    LaunchedEffect(lines) {
        val now = System.nanoTime()
        liveClock.setRate(playbackSpeed.toDouble(), now)
        liveClock.reset(positionMs, isPlaying, now)
        livePosition.floatValue = positionMs.toFloat()
    }
    LaunchedEffect(playbackSpeed) {
        liveClock.setRate(playbackSpeed.toDouble(), System.nanoTime())
    }
    LaunchedEffect(lines, positionMs, isPlaying) {
        val now = System.nanoTime()
        when {
            !isPlaying -> {
                liveClock.reset(positionMs, running = false, nowNanos = now)
                livePosition.floatValue = positionMs.toFloat()
            }
            !liveClock.isRunning -> {
                liveClock.reset(positionMs, running = true, nowNanos = now)
                livePosition.floatValue = positionMs.toFloat()
            }
            else -> {
                liveClock.correct(positionMs, nowNanos = now)
                livePosition.floatValue = liveClock.positionAt(now).toFloat()
            }
        }
    }
    LaunchedEffect(isPlaying, lines) {
        if (!isPlaying) {
            livePosition.floatValue = latestPosition.toFloat()
            return@LaunchedEffect
        }
        while (true) {
            withFrameNanos {
                livePosition.floatValue = liveClock.positionAt(System.nanoTime()).toFloat()
            }
        }
    }

    // Cascada al cambiar de linea. Cada fila persigue su sitio con un muelle propio y algo
    // mas lento cuanto mas lejos esta del ancla, que es lo que hace que el cambio se
    // propague en vez de mover el bloque entero de golpe (Sonora, aside.rs:2691
    // `lag_spring`). Se aplica en la capa, asi que no toca layout.
    //
    // `cascadeJumpPx` es el desplazamiento total de la lista; `scrollProgress` su avance.
    // La fila se dibuja en `progress - scrollProgress`: en el instante del cambio ambas
    // valen cero (sin salto) y, como la fila va mas lenta, se queda atras hasta que
    // converge. Es lo que evita el tirón de un salto mas una correccion con tween.
    val cascadeJumpPx = remember { mutableFloatStateOf(0f) }
    val scrollProgress = remember { Animatable(1f) }

    // Backing vocals remain visible but never take focus from the lead verse.
    val primaryAnchors = remember(lines) {
        var lead = -1
        lines.mapIndexed { index, line ->
            if (!line.isBackground) lead = index
            lead
        }
    }
    val nextPrimaryTimes = remember(lines) {
        var next: Long? = null
        lines.indices.reversed().map { index ->
            val result = next
            if (!lines[index].isBackground) next = lines[index].timeMs
            result
        }.reversed()
    }
    val wordPace = remember(lines) { lyricsPaceLimit(lines) }
    val activeIndex by remember(lines) {
        derivedStateOf {
            activePrimaryLyricIndex(lines, livePosition.floatValue.toLong())
        }
    }

    // Estado para saber si el usuario hizo scroll manual y se alejó del renglón activo
    val latestActiveIndex by rememberUpdatedState(activeIndex)
    var userScrolledAway by remember { mutableStateOf(false) }

    // Si el usuario hace scroll manual y la línea activa sale del viewport, activamos el botón de resincronización
    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress) {
            val visible = listState.layoutInfo.visibleItemsInfo
            if (visible.isNotEmpty() && activeIndex >= 0) {
                val isCurrentVisible = visible.any { it.index == activeIndex }
                if (!isCurrentVisible) {
                    userScrolledAway = true
                }
            }
        }
    }

    // Al cambiar de canción o set de letras: reiniciar scroll al inicio
    LaunchedEffect(linesIdentity) {
        userScrolledAway = false
        listState.scrollToItem(0, 0)
    }

    Box(modifier = modifier) {
        // Solo Offscreen+blur cuando hay suficientes lineas para necesitar fade
        val useFading = lines.size > 6
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .then(if (useFading) Modifier.lyricsFadingEdges(topFade = 48.dp, bottomFade = 80.dp) else Modifier)
        ) {
            val viewportPx = with(LocalDensity.current) { maxHeight.toPx() }
            val topAnchorPx = viewportPx * 0.32f

            /**
             * Cuánto crece la letra con el tamaño de la ventana. Replica
             * `lyrics_frame_scale` de Sonora (crates/views/src/chrome/aside.rs:2410):
             *
             * ```rust
             * (viewport.width / 1152.0).min(viewport.height / 648.0).clamp(1.0, 2.0)
             * ```
             *
             * El `clamp` es lo importante y no es un detalle: sin él, una ventana pequeña
             * encogería la letra y una enorme la haría absurda. El texto mantiene su tamaño hasta
             * 1152x648 y a partir de ahí crece con la ventana, con techo en 2x. El mas pequeno de
             * los dos ejes manda, para que agrandar en vertical no desborde el ancho de la linea.
             */
            val frameScale = with(LocalDensity.current) {
                val w = maxWidth.toPx()
                val h = maxHeight.toPx()
                if (w <= 0f || h <= 0f) {
                    1f
                } else {
                    minOf(w / LYRICS_FRAME_WIDTH, h / LYRICS_FRAME_HEIGHT)
                        .coerceIn(1f, LYRICS_FRAME_MOST)
                }
            }

            // El tamaño sale de los tres factores, y solo este ultimo es cosa del usuario.
            val verseSp = LYRICS_TEXT_SIZE_BASE * frameScale * textScale
            val lineSpacingSp = verseSp * lineSpacingRatio

            // `REACH` de Sonora: una linea de letra no ocupa mas de 24 em. Sin tope, un verso
            // corto se estira de borde a borde del panel mientras otro largo se parte en tres,
            // y la caja deja de leerse como una columna (aside.rs:70-72).
            val reach = verseSp * LYRICS_VERSE_REACH_EM

            /**
             * Pixeles que faltan (o sobran) para dejar [target] en el ancla, o `null` si la
             * fila aun no esta medida. Coloca la fila sin animar para poder medirla.
             */
            suspend fun anchorDelta(target: Int): Float? {
                var item = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == target }
                if (item == null) {
                    listState.scrollToItem(target, -topAnchorPx.toInt())
                    snapshotFlow { listState.layoutInfo.visibleItemsInfo.any { it.index == target } }
                        .filter { it }.first()
                    item = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == target }
                }
                return item?.let { it.offset - topAnchorPx }
            }

            /**
             * Lleva [target] al ancla con el muelle de scroll. [cascade] ademas reparte el
             * movimiento entre las filas, que es lo que se ve al cambiar de linea de forma
             * automatica; al resincronizar a mano se llama sin cascada, porque el usuario ya
             * ha pedido un salto directo a la linea.
             *
             * Se ejecuta en el ambito de quien la llama: al cambiar de linea antes de que
             * termine el salto anterior, este se cancela en vez de acumularse.
             */
            suspend fun CoroutineScope.scrollToLine(target: Int, cascade: Boolean) {
                val jump = anchorDelta(target) ?: return
                if (abs(jump) < 1f) return

                if (!animationsEnabled) {
                    listState.scrollBy(jump)
                    scrollProgress.snapTo(1f)
                    cascadeJumpPx.value = 0f
                    return
                }

                cascadeJumpPx.value = if (cascade) jump else 0f
                scrollProgress.snapTo(0f)
                // Ambas avanzan a la vez y con el mismo muelle, asi que su resta es
                // exactamente el retardo de la fila. En paralelo y no en serie: en serie una
                // de las dos estaria avanzada cuando la otra arranca.
                coroutineScope {
                    launch { scrollProgress.animateTo(1f, lyricsScrollSpring()) }
                    listState.animateScrollBy(jump, animationSpec = lyricsScrollSpring())
                }
            }

            // Auto-scroll hacia la línea activa cuando no se ha alejado manualmente.
            LaunchedEffect(activeIndex, linesIdentity) {
                if (activeIndex < 0 || lines.isEmpty()) return@LaunchedEffect
                if (!userScrolledAway) scrollToLine(activeIndex, cascade = true)
            }

            // Si el usuario navegó lejos y dejó de desplazarse unos segundos mientras
            // suena música, la vista vuelve sola a la línea activa.
            LaunchedEffect(userScrolledAway, isPlaying) {
                if (!userScrolledAway || !isPlaying) return@LaunchedEffect
                while (true) {
                    delay(5_000)
                    if (!listState.isScrollInProgress) break
                }
                val target = latestActiveIndex
                if (target >= 0 && lines.isNotEmpty()) {
                    userScrolledAway = false
                    scrollToLine(target, cascade = true)
                }
            }

            // Columna acotada y centrada, con el tope en `reach` en vez de un dp fijo. Los 648.dp
            // que habia aqui eran el `REACH` de Sonora congelado en el tamano base (27 x 24 = 648):
            // al hacer la letra dependente de la ventana, un tope fijo se queda corto en las grandes
            // y wasteful en las pequenas.
            // El relleno inferior se calcula aqui porque maxHeight pertenece al
            // BoxWithConstraints exterior y el Box anidado lo oculta.
            val listBottomPadding = maxHeight * 0.65f + LocalMiniPlayerInset.current
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.TopCenter,
            ) {
            AppVerticalScrollbar(listState, Modifier.align(Alignment.CenterEnd))
            LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = reach.dp),
                    contentPadding = PaddingValues(
                        top = 40.dp,
                        bottom = listBottomPadding,
                        start = 16.dp,
                        end = 16.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    itemsIndexed(
                        items = lines,
                        key = { i, line -> "${line.timeMs}-$i-${line.text.hashCode()}" },
                    ) { i, line ->
                    val anchor = primaryAnchors[i]
                    val distance = if (activeIndex >= 0 && anchor >= 0) abs(anchor - activeIndex) else 0
                        // Progreso propio de la fila: se reinicia con cada cambio de linea y
                        // llega con un muelle mas lento segun la distancia. Solo se compone
                        // para las filas que la lista dibuja, asi que el coste es acotado.
                        val rowProgress = remember { Animatable(1f) }
                        LaunchedEffect(activeIndex, linesIdentity) {
                            if (activeIndex < 0 || !animationsEnabled) return@LaunchedEffect
                            rowProgress.snapTo(0f)
                            rowProgress.animateTo(1f, lyricsRowSpring(distance))
                        }
                        LyricLineRow(
                            line = line,
                            positionState = livePosition,
                            isActive = i == activeIndex,
                            isBackground = line.isBackground,
                            isGroupActive = anchor == activeIndex,
                            isPast = anchor < activeIndex,
                            distanceFromActive = distance,
                            startAligned = textAlign,
                            activeTextSize = verseSp,
                            lineSpacing = lineSpacingSp,
                            emphasisColor = emphasisColor,
                            karaokeEnabled = karaokeEnabled,
                            blurEnabled = blurEnabled,
                            romanize = romanizeEnabled,
                            wordPace = wordPace,
                            windowEndMs = nextPrimaryTimes[i] ?: songEndMs,
                            lagOffsetPx = {
                                // Se queda atras mientras su muelle va por detras del del
                                // scroll, y converge cuando lo alcanza.
                                val lag = cascadeJumpPx.value * rowLag(distance)
                                if (lag == 0f) 0f else lag * (rowProgress.value - scrollProgress.value)
                            },
                            onClick = {
                                userScrolledAway = false
                                val now = System.nanoTime()
                                liveClock.reset(line.timeMs, isPlaying, now)
                                livePosition.floatValue = line.timeMs.toFloat()
                                onSeek(line.timeMs)
                            },
                            onDoubleClick = {
                                clipboardManager.setText(AnnotatedString(line.text))
                                snackbarScope.launch {
                                    snackbarHostState.showSnackbar(lineCopiedMessage)
                                }
                            },
                        )
                    }

                    // Credito del proveedor: al final del texto, en tipografia de apoyo. Es
                    // informativo (de donde salio la letra), no interactivo.
                    provider?.takeIf { it.isNotBlank() }?.let { source ->
                        item(key = "lyrics_provider_credit") {
                            Text(
                                text = stringResource(Res.string.lyrics_provider_credit, source),
                                modifier = Modifier.padding(top = 20.dp, start = 4.dp),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            // Botón flotante para resincronizar si el usuario navegó lejos de la línea actual
            AnimatedVisibility(
                visible = userScrolledAway && activeIndex >= 0,
                enter = fadeIn(expressiveTween(200)) + slideInVertically(expressiveTween(250)) { it / 2 },
                exit = fadeOut(expressiveTween(150)) + slideOutVertically(expressiveTween(150)) { it / 2 },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 24.dp + LocalMiniPlayerInset.current),
            ) {
                Surface(
                    onClick = {
                        userScrolledAway = false
                        coroutineScope.launch {
                            scrollToLine(activeIndex, cascade = false)
                        }
                    },
                    shape = CircleShape,
                    // Glass de chrome (estilo Apple): translucido sobre el fondo ya
                    // difuminado, con borde neutro en vez de acento. El acento queda para
                    // el icono y el texto, que es lo que el usuario lee.
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f),
                    contentColor = MaterialTheme.colorScheme.primary,
                    shadowElevation = 8.dp,
                    border = BorderStroke(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                    ),
                    modifier = Modifier
                        .pointerHoverIcon(PointerIcon.Hand)
                        .padding(horizontal = 16.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Sync,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp),
                        )
                        Text(
                            text = stringResource(Res.string.lyrics_sync_jump),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }
}
