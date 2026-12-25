package example.nucleus.ui.components.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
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
import example.nucleus.lyrics.LyricVoice
import example.nucleus.lyrics.LyricWord
import example.nucleus.lyrics.timedWordSegments
import example.nucleus.lyrics.Romanizer
import example.nucleus.generated.resources.Res
import example.nucleus.generated.resources.lyrics_instrumental
import example.nucleus.generated.resources.lyrics_provider_credit
import example.nucleus.generated.resources.lyrics_sync_jump
import example.nucleus.ui.themes.LocalMiniPlayerInset
import example.nucleus.ui.themes.expressiveTween
import example.nucleus.ui.themes.uiTween
import example.nucleus.utils.LocalAnimationsEnabled
import example.nucleus.utils.LocalUserPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs

internal fun lyricsSweepEdge(progress: Float, edge: Float): Pair<Float, Float> {
    val fraction = progress.coerceIn(0f, 1f)
    val softness = minOf(edge.coerceAtLeast(0f), fraction, 1f - fraction)
    return (fraction - softness) to (fraction + softness)
}

/** Cuanto más rápido que el ritmo medio de la canción puede correr el barrido. */
internal const val LYRICS_PACE_HEADROOM = 2f
/** Ritmo mínimo de relleno (letras por segundo), incluso en baladas lentas. */
internal const val LYRICS_PACE_LEAST = 10f
/** Cuanto puede quedarse el relleno por detrás del canto antes de acelerar. */
internal const val LYRICS_PACE_LAG_MS = 400L

private fun lettersIn(word: LyricWord): Int =
    word.text.trim().let { if (it.isEmpty()) 1 else it.codePointCount(0, it.length) }

/** Ventana de una palabra sin solapar con la siguiente; un silencio corta el barrido. */
internal fun lyricsKaraokeWindow(
    lineStartMs: Long,
    words: List<LyricWord>,
    index: Int,
): Pair<Long, Long> {
    val word = words[index]
    val start = if (index == 0) minOf(lineStartMs, word.startMs) else word.startMs
    val sung = maxOf(word.endMs, start)
    val end = words.getOrNull(index + 1)?.let { next ->
        if (sung > start) minOf(maxOf(next.startMs, start), sung)
        else maxOf(next.startMs, start)
    } ?: sung
    return start to end
}

/**
 * Ritmo máximo del barrido a partir de la mediana de palabras de la canción,
 * como en Sonora: una palabra con timings demasiado rápidos (error o slip del
 * proveedor) no debe parpadear de golpe.
 */
internal fun lyricsPaceLimit(lines: List<LyricLine>): Float {
    val paces = ArrayList<Float>()
    lines.forEach { line ->
        for (index in line.words.indices) {
            val (from, to) = lyricsKaraokeWindow(line.timeMs, line.words, index)
            val seconds = ((to - from).coerceAtLeast(1L)) / 1000f
            paces.add(lettersIn(line.words[index]) / maxOf(seconds, 0.01f))
        }
    }
    if (paces.isEmpty()) return Float.POSITIVE_INFINITY
    paces.sort()
    return maxOf(paces[paces.size / 2] * LYRICS_PACE_HEADROOM, LYRICS_PACE_LEAST)
}

/**
 * Retima las ventanas de una línea para que el relleno no corra más que [pace]
 * letras por segundo. Si una palabra se pasa, empuja a las siguientes hasta que
 * un silencio le deja recuperar; nunca se retrasa más de [LYRICS_PACE_LAG_MS].
 */
internal fun pacedLyricsWindows(
    lineStartMs: Long,
    words: List<LyricWord>,
    pace: Float,
): List<Pair<Long, Long>> {
    if (words.isEmpty()) return emptyList()
    val raw = words.indices.map { lyricsKaraokeWindow(lineStartMs, words, it) }
    if (!pace.isFinite()) return raw
    var free = 0L
    return raw.mapIndexed { index, (start, end) ->
        val begin = maxOf(start, free).coerceAtMost(start + LYRICS_PACE_LAG_MS)
        val least = (lettersIn(words[index]) / pace * 1000f).toLong().coerceAtLeast(1L)
        val finish = minOf(begin + least, end + LYRICS_PACE_LAG_MS)
            .coerceAtLeast(end)
            .coerceAtLeast(begin)
        free = finish
        begin to finish
    }
}

/** How far a fully sung word rises above its line, relative to the verse size. */
internal const val LYRICS_WORD_RISE_EM = 0.07f
/** Minimum travel time of a word's rise; longer syllables stretch it to match. */
internal const val LYRICS_RISE_LEAST_MS = 1_100L

/** Visible word tokens for FlowRow; trailing gaps are measured separately. */
internal fun lyricsFlowTokens(segments: List<String>): List<String> = segments.map { it.trim() }

/** Tokens for a line without word timings, so a wrapped phrase sweeps in reading order. */
internal fun lyricsPlainFlowTokens(text: String): List<String> {
    val words = text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (words.size == 1) {
        val only = words.single()
        val wideScript = only.any {
            it.code in 0x3040..0x30FF || it.code in 0x3400..0x9FFF || it.code in 0xAC00..0xD7AF
        }
        if (wideScript && only.length > 1) return only.map { it.toString() }
    }
    return words
}

/** Character-width shares [start, end) for each plain token; gaps never overlap. */
internal fun lyricsPlainTokenFractions(tokens: List<String>): List<Pair<Float, Float>> {
    if (tokens.isEmpty()) return emptyList()
    val total = tokens.sumOf { it.length } + (tokens.size - 1)
    var cursor = 0
    return tokens.map { token ->
        val start = cursor.toFloat() / total
        val end = (cursor + token.length).toFloat() / total
        cursor += token.length + 1
        start to end
    }
}

/** Maximum leading between wrapped lines of the same phrase. */
internal const val LYRICS_WRAPPED_LINE_HEIGHT_MAX = 1.15f

/** Internal leading stays compact; the spacing setting adds room between phrases. */
internal fun lyricsWrappedLineHeightSp(fontSizeSp: Float, lineSpacingRatio: Float): Float =
    fontSizeSp * lineSpacingRatio.coerceIn(1f, LYRICS_WRAPPED_LINE_HEIGHT_MAX)

/** Extra top room for a new phrase, driven by the line spacing preference. */
internal fun lyricsPhraseTopPaddingSp(verseSp: Float, lineSpacingRatio: Float): Float =
    verseSp * (0.36f + (lineSpacingRatio - 1f).coerceAtLeast(0f) * 0.35f)

/** Eased 0..1 lift of a word: starts with its sweep and keeps travelling smoothly. */
internal fun lyricsWordRise(
    wordStartMs: Long,
    wordEndMs: Long,
    positionMs: Float,
    minRiseMs: Long = LYRICS_RISE_LEAST_MS,
): Float {
    val held = (wordEndMs - wordStartMs).coerceAtLeast(0L).toFloat()
    val span = maxOf(held, minRiseMs.toFloat()).coerceAtLeast(1f)
    val progress = ((positionMs - wordStartMs) / span).coerceIn(0f, 1f)
    return 1f - (1f - progress) * (1f - progress)
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun LyricLineRow(
    line: LyricLine,
    positionState: State<Float>,
    isActive: Boolean,
    isBackground: Boolean,
    isGroupActive: Boolean,
    isPast: Boolean,
    distanceFromActive: Int,
    startAligned: Boolean,
    activeTextSize: Float,
    lineSpacing: Float,
    emphasisColor: Color,
    karaokeEnabled: Boolean,
    blurEnabled: Boolean,
    romanize: Boolean,
    wordPace: Float = Float.POSITIVE_INFINITY,
    /** Next line or song end: the phrase's last known time window. */
    windowEndMs: Long?,
    /** Desfase de la cascada en px. Se lee en la capa, nunca en la composición. */
    lagOffsetPx: () -> Float = { 0f },
    onClick: () -> Unit,
    onDoubleClick: (() -> Unit)? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val animationsEnabled = LocalAnimationsEnabled.current

    val alignEnd = line.voice == LyricVoice.COUNTER && !isBackground
    val textAlign = when {
        alignEnd -> TextAlign.End
        startAligned -> TextAlign.Start
        else -> TextAlign.Center
    }
    val horizontalAlignment = when {
        alignEnd -> Alignment.End
        startAligned -> Alignment.Start
        else -> Alignment.CenterHorizontally
    }
    val baseArrangement = when {
        alignEnd -> Arrangement.End
        startAligned -> Arrangement.Start
        else -> Arrangement.Center
    }
    val sungColor = emphasisColor
    val activeColor = when {
        isBackground && isGroupActive -> emphasisColor
        isBackground -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> MaterialTheme.colorScheme.onSurface
    }

    // One presentation; the two settings control effects, not competing styles.
    val useSweep = animationsEnabled && karaokeEnabled
    val useBlur = blurEnabled
    val wordSegments = remember(line) { line.timedWordSegments() }
    val pacedWindows = remember(line.timeMs, line.words, wordPace) {
        pacedLyricsWindows(line.timeMs, line.words, wordPace)
    }

    // La vista comparte un reloj continuo (SyncedLyricsView) para que la línea
    // activa y el barrido avancen al mismo ritmo sin depender del intervalo del
    // ticker. Solo la fila activa lee la posición: las inactivas no se recomponen
    // a 60 Hz.
    val renderPosition = if (isActive && useSweep) positionState.value else 0f

    val motionSpec = uiTween<Float>(animationsEnabled, durationMillis = 280)

    // La rampa por distancia es la jerarquia (estilo Apple Music): un solo foco a plena
    // opacidad y el resto cayendo por lejania. Lo cantado cae un peldano extra — el foco
    // mira hacia adelante — asi que la linea a d=1 por venir es la mas viva de las
    // inactivas. Hover solo puede subir, nunca competir con la activa.
    val darkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val distanceStep = distanceAlpha(distanceFromActive, isPast, darkTheme)
    val targetAlpha = when {
        isActive -> 1f
        isHovered -> maxOf(distanceStep, 0.90f)
        isBackground && isGroupActive -> 0.82f
        else -> distanceStep
    }

    val rowAlpha by animateFloatAsState(
        targetValue = targetAlpha,
        animationSpec = motionSpec,
        label = "lyricAlpha",
    )

    // EL ALPHA VA EN EL COLOR, NO EN graphicsLayer
    // ---------------------------------------------
    // Con `alpha` dentro de un `graphicsLayer`, Compose promociona el nodo a una CAPA OFFSCREEN
    // para poder aislar la opacidad. Ahi dentro el texto se rasteriza a una textura y la textura
    // es la que se escala, no las letras: se re-muestrea al 85% y sale blando.
    //
    // Por eso se veia nitida justo la linea activa y borrosas todas las demas: la activa esta a
    // alpha 1.0 y escala 1.0, no cumple ninguna de las dos condiciones y se dibuja directamente;
    // las demas cumplian las dos.
    //
    // Poner la opacidad en el color no necesita capa: el texto se dibuja con el color ya
    // translucido, la escala es una transformacion de canvas normal y las letras se vuelven a
    // componer al tamano nuevo. Visualmente es el mismo desvanecido, pero sin el re-muestreo.
    // Sung words take the song's accessible artwork accent; the unsung tail
    // stays neutral and quieter so the sweep remains the clear focal point.
    val dimActive = activeColor.copy(
        alpha = activeColor.alpha * rowAlpha * if (isActive && useSweep) 0.72f else 1f,
    )
    val dimSung = sungColor.copy(alpha = sungColor.alpha * rowAlpha)

    // El tamano del texto NO cambia con el estado: se mide siempre con el mayor y el
    // realce se aplica en la capa. Si el tamano fuese real, al activarse una linea se
    // volveria a medir, una linea de una sola linea pasaria a ocupar dos y el alto de la
    // fila cambiaria. El LazyColumn recolocaria entonces todo lo que hay debajo y el
    // cambio se veria como un desborde, y al volver, igual. Es layout, no animacion.
    val spacingRatio = if (activeTextSize > 0f) lineSpacing / activeTextSize else 1.25f
    val fontSizeSp = activeTextSize * if (isBackground) 0.62f else 1f
    val lineHeightSp = lyricsWrappedLineHeightSp(fontSizeSp, spacingRatio)
    val phraseTopPadding = if (isBackground) 0.dp else with(LocalDensity.current) {
        lyricsPhraseTopPaddingSp(activeTextSize, spacingRatio).sp.toDp()
    }

    // Reducir en la capa no toca layout: el ancho disponible y el numero de lineas son
    // los mismos antes y despues, asi que la fila no se mueve al activarse. El 0.95 es
    // timido a proposito (Apple): la jerarquia la lleva la opacidad, no el tamano.
    val emphasisScale by animateFloatAsState(
        targetValue = if (isActive) 1f else LYRICS_INACTIVE_SCALE,
        animationSpec = motionSpec,
        label = "lyricEmphasis",
    )

    // La línea activa usa una sombra neutra suave para seguir legible
    // sobre el ambiente de la portada, sin colorear la letra.
    val activeShadow = if (isActive) Shadow(
        color = Color.Black.copy(alpha = if (darkTheme) 0.35f else 0.18f),
        blurRadius = 14f,
    ) else null

    // El peso tampoco cambia: el bold es mas ancho y por si solo puede anadir una linea.
    // La jerarquia la llevan la opacidad y la escala.
    val style = MaterialTheme.typography.headlineMedium.copy(
        fontSize = fontSizeSp.sp,
        lineHeight = lineHeightSp.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.2).sp,
        shadow = activeShadow,
    )

    // La activa va nítida; el hover enfoca la línea bajo el puntero.
    // El ajuste de desenfoque se aplica en la capa, sin cambiar el layout.
    val blurTarget = if (useBlur && !isActive && !isGroupActive && !isHovered) LYRICS_INACTIVE_BLUR_PX else 0f
    val blurRadius by animateFloatAsState(
        targetValue = blurTarget,
        animationSpec = motionSpec,
        label = "lyricBlur",
    )

    // Sin cajas ni fondos: la fila es solo texto clicable. El realce lo dan la escala y
    // la opacidad en la capa; ni siquiera el hover pinta fondo, para que la letra se
    // lea limpia sobre el fondo, sin contenedores.
    val baseModifier = Modifier
        .fillMaxWidth()
        .combinedClickable(
            interactionSource = interactionSource,
            indication = null,
            onDoubleClick = onDoubleClick,
            onClick = onClick,
        )
        .pointerHoverIcon(PointerIcon.Hand)
        .graphicsLayer {
            // SIN `alpha` aqui a proposito: ver la nota de [dimActive] mas arriba. Con alpha en la
            // capa, el texto se rasteriza a textura y se ve borroso al escalarlo.
            // Hover y emphasize se combinan en una sola escala: sumarlos por separado
            // haria que la fila creciera dos veces al pasar por la activa con el raton.
            val hoverScale = if (isHovered) 1.008f else 1f
            val totalScale = emphasisScale * hoverScale
            scaleX = totalScale
            scaleY = totalScale
            transformOrigin = if (startAligned) TransformOrigin(0f, 0.5f) else TransformOrigin(0.5f, 0.5f)
            translationY = lagOffsetPx()
            // El blur entra en la capa, no en el color: es el mismo nodo el que se
            // desenfoca. Por debajo de 0.05px no hay nada que ver y se quita el efecto
            // (sin el, la fila se dibuja directa y no paga el pase offscreen).
            renderEffect = if (blurRadius > 0.05f) BlurEffect(blurRadius, blurRadius) else null
        }
        .padding(horizontal = 12.dp, vertical = if (isBackground) 2.dp else 5.dp)

    // La fila no lleva caja ni relieve propio: el peso visual lo llevan escala y
    // opacidad, y el halo vive en el estilo del texto (activo), no en un contenedor.
    val rowModifier = baseModifier

    // Romanizacion cacheada por linea; si se activa para muchas lineas es CPU-bound pero
    // se hace una sola vez por linea gracias a remember (no por frame).
    val romanized = remember(line.text, romanize) {
        if (romanize && line.text.isNotBlank()) Romanizer.romanize(line.text) else null
    }

    val isInstrumental = line.text.isBlank() || line.text.trim() == "♪" || line.text.trim().lowercase() == "[instrumental]"

    Column(
        modifier = Modifier.fillMaxWidth().padding(top = phraseTopPadding),
        horizontalAlignment = horizontalAlignment,
    ) {
        if (isInstrumental) {
            InstrumentalLineRow(
                isActive = isActive,
                modifier = rowModifier,
                startAligned = startAligned,
                rowAlpha = rowAlpha,
                // Puntos de compas solo cuando la pausa es larga: en un hueco de dos
                // segundos serian ruido, en una intro de quince son el unico pulso vivo.
                pulseDots = isActive &&
                    (windowEndMs ?: line.timeMs) - line.timeMs >= LYRICS_INTERLUDE_GAP_MS,
            )
        // Con relleno por palabra la fila es SIEMPRE un FlowRow, no solo cuando es la
        // activa. Antes solo lo era al activarse, y al pasar de `Text` a `FlowRow` el
        // texto se re-median y envolvia de otra manera: una linea de una sola linea
        // saltaba a dos y todo lo de abajo se recolocaba. Estructura fija, y la fila no
        // cambia de alto al cambiar de estado.
        } else if (useSweep && line.text.isNotBlank()) {
            // Tokenizar para FlowRow sin arrastrar el espacio final: si el espacio vive
            // dentro del bloque de texto, ocupa ancho al final de cada fila y falsea el
            // salto de una frase de dos lineas. El hueco se mide aparte y solo se pone
            // entre palabras, nunca despues de la ultima de la fila.
            val textMeasurer = rememberTextMeasurer()
            val density = LocalDensity.current
            val plainTokens = remember(line.text) { lyricsPlainFlowTokens(line.text) }
            val displayWords = remember(wordSegments, plainTokens) {
                if (wordSegments != null) lyricsFlowTokens(wordSegments) else plainTokens
            }
            val hasWordSpaces = remember(wordSegments, plainTokens, line.text) {
                if (wordSegments != null) {
                    wordSegments.dropLast(1).any { it.lastOrNull()?.isWhitespace() == true }
                } else {
                    displayWords.size > 1 && line.text.any { it.isWhitespace() }
                }
            }
            val plainFractions = remember(plainTokens) { lyricsPlainTokenFractions(plainTokens) }
            val plainWindowEnd = if (isActive && wordSegments == null && line.text.isNotBlank()) {
                windowEndMs
                    ?.takeIf { it > line.timeMs }
                    ?.coerceAtMost(line.timeMs + LYRICS_LINE_SWEEP_MAX_MS)
            } else null
            val plainFraction = if (plainWindowEnd != null) {
                ((renderPosition - line.timeMs) / (plainWindowEnd - line.timeMs).toFloat())
                    .coerceIn(0f, 1f)
            } else 0f
            val wordSpacing = remember(style, density, textMeasurer) {
                with(density) {
                    textMeasurer.measure(AnnotatedString(" "), style).size.width.toDp()
                }
            }
            val wordArrangement = if (hasWordSpaces) {
                Arrangement.spacedBy(wordSpacing, horizontalAlignment)
            } else {
                baseArrangement
            }
            // Ancho real de cada palabra, medido una vez al activarse la linea: el borde
            // del barrido se calcula en px y sin la medida habria que adivinar que
            // fraccion de una palabra corta y de una larga es el mismo pixelaje.
            val wordWidths = remember(displayWords, style, isActive, textMeasurer) {
                if (isActive) {
                    displayWords.map { token ->
                        textMeasurer.measure(AnnotatedString(token), style).size.width.toFloat()
                    }
                } else {
                    emptyList()
                }
            }
            val sweepEdgePx = with(density) {
                (activeTextSize.sp.toPx() * LYRICS_SWEEP_EDGE_EM)
                    .coerceIn(LYRICS_SWEEP_EDGE_MIN_PX, LYRICS_SWEEP_EDGE_MAX_PX)
            }
            val risePx = with(density) {
                (activeTextSize * LYRICS_WORD_RISE_EM).sp.toPx()
            }

            FlowRow(
                modifier = rowModifier,
                horizontalArrangement = wordArrangement,
            ) {
                displayWords.forEachIndexed { wi, token ->
                    val word = line.words.getOrNull(wi)
                    val window = pacedWindows.getOrNull(wi)
                    val tokenProgress = when {
                        word != null && window != null -> when {
                            renderPosition >= window.second -> 1f
                            renderPosition > window.first -> ((renderPosition - window.first) /
                                (window.second - window.first).coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
                            else -> 0f
                        }
                        plainWindowEnd != null -> {
                            val (from, to) = plainFractions.getOrElse(wi) { 0f to 1f }
                            val span = (to - from).coerceAtLeast(0.0001f)
                            ((plainFraction - from) / span).coerceIn(0f, 1f)
                        }
                        else -> 0f
                    }
                    val rise = if (isActive && window != null) {
                        lyricsWordRise(window.first, window.second, renderPosition)
                    } else {
                        0f
                    }
                    val riseModifier = if (rise > 0f) {
                        Modifier.graphicsLayer { translationY = -risePx * rise }
                    } else {
                        Modifier
                    }
                    // El relleno solo tiene sentido en la linea que canta: en las demas,
                    // pintar lo ya cantado en primer plano las haria competir con la activa
                    // en vez de cederle el foco. dimActive/dimSung llevan ya la opacidad
                    // de la fila, para no volver a aplicarla en la capa.
                    when {
                        !isActive -> Text(
                            text = token,
                            style = style,
                            color = dimActive,
                        )
                        tokenProgress >= 1f -> Text(
                            text = token,
                            style = style,
                            color = dimSung,
                            modifier = riseModifier,
                        )
                        tokenProgress > 0f -> {
                            // Barrido estilo Apple Music: la palabra se rellena de
                            // izquierda a derecha con un borde de degradado suave, no
                            // salta de color. El margen sale del ancho medido (con topes)
                            // para que una palabra corta no complete de golpe.
                            val width = wordWidths.getOrNull(wi) ?: 0f
                            val edge = if (width > 0f) {
                                (sweepEdgePx / width).coerceIn(0.02f, 0.42f)
                            } else {
                                0.12f
                            }
                            val (start, end) = lyricsSweepEdge(tokenProgress, edge)
                            val sweep = Brush.horizontalGradient(
                                colorStops = arrayOf(
                                    0f to dimSung,
                                    start to dimSung,
                                    end to dimActive,
                                    1f to dimActive,
                                ),
                            )
                            Text(
                                text = token,
                                style = style.copy(brush = sweep),
                                modifier = riseModifier,
                            )
                        }
                        else -> Text(
                            text = token,
                            style = style,
                            color = dimActive,
                        )
                    }
                }
            }
        } else {
            Text(
                text = line.text,
                style = style,
                color = dimActive,
                modifier = rowModifier,
                textAlign = textAlign,
            )
        }

        if (romanized != null) {
            // Proporcion de la linea principal, no una resta en sp. El `-18f` de antes era un
            // numero magico que solo valia para el tamano por defecto: con la letra dependiendo
            // de la ventana, 27-18 daba 9sp (invisible) en vez de una cifra legible.
            // Sonora usa el pelano de cuerpo contra el de titulo: Body 1.0 / Title 1.69 ≈ 0.59.
            val romanSize = (activeTextSize * LYRICS_ROMANIZED_RATIO).coerceAtLeast(10f)
            Text(
                text = romanized,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = romanSize.sp,
                    lineHeight = lyricsWrappedLineHeightSp(romanSize, spacingRatio).sp,
                    fontWeight = FontWeight.Normal,
                ),
                // El 0.82/0.45 es el desvanecido propio de la romanizacion, compuesto con el de la fila.
                color = if (isActive) dimSung.copy(alpha = dimSung.alpha * 0.82f)
                else MaterialTheme.colorScheme.onSurface.copy(
                    alpha = MaterialTheme.colorScheme.onSurface.alpha * 0.45f * rowAlpha
                ),
                textAlign = textAlign,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 2.dp),
            )
        }
    }
}


@Composable
fun InstrumentalLineRow(
    isActive: Boolean,
    modifier: Modifier = Modifier,
    startAligned: Boolean = true,
    rowAlpha: Float = 1f,
    pulseDots: Boolean = false,
) {
    // La pausa instrumental es un verso mas, no un widget: mismo estilo de linea, sin
    // caja ni icono. Solo cambia el tinte con el estado y, cuando la pausa es larga, los
    // tres puntos de compas (estilo Apple Music).
    // El alpha de la fila entra en el color por el mismo motivo que en el resto: con
    // `graphicsLayer { alpha }` el texto se rasteriza a textura y sale blando.
    val tint = if (isActive) {
        MaterialTheme.colorScheme.primary.copy(alpha = MaterialTheme.colorScheme.primary.alpha * rowAlpha)
    } else {
        MaterialTheme.colorScheme.onSurface.copy(
            alpha = MaterialTheme.colorScheme.onSurface.alpha * 0.38f * rowAlpha
        )
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (startAligned) Arrangement.Start else Arrangement.Center,
    ) {
        Text(
            text = "♪ " + stringResource(Res.string.lyrics_instrumental),
            style = MaterialTheme.typography.headlineMedium.copy(
                fontSize = 22.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = (-0.2).sp,
            ),
            color = tint,
            textAlign = if (startAligned) TextAlign.Start else TextAlign.Center,
        )
        if (pulseDots) {
            Spacer(Modifier.width(12.dp))
            InterludeDots(color = tint)
        }
    }
}


/**
 * Tres puntos que respiran al compas durante una pausa instrumental larga: ciclo de
 * ~1.1s con desfase de 150ms por punto, asi la ola recorre de izquierda a derecha.
 * Con animaciones desactivadas quedan fijos a media intensidad.
 */
@Composable
fun InterludeDots(color: Color) {
    val animationsEnabled = LocalAnimationsEnabled.current
    val transition = rememberInfiniteTransition(label = "lyrics_interlude_dots")

    Row(
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(3) { i ->
            val pulse = if (animationsEnabled) {
                transition.animateFloat(
                    initialValue = 0f,
                    targetValue = 1f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(550, delayMillis = i * 150, easing = LinearEasing),
                        repeatMode = RepeatMode.Reverse,
                    ),
                    label = "interlude_dot_$i",
                ).value
            } else {
                0.5f
            }
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .graphicsLayer {
                        alpha = lerp(0.30f, 0.90f, pulse)
                        scaleX = lerp(0.80f, 1.10f, pulse)
                        scaleY = lerp(0.80f, 1.10f, pulse)
                    }
                    .background(color, CircleShape),
            )
        }
    }
}
