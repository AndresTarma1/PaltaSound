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
import example.nucleus.data.repository.LyricsAnimationStyle
import example.nucleus.lyrics.LyricLine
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

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun LyricLineRow(
    line: LyricLine,
    positionMs: Long,
    isActive: Boolean,
    isPast: Boolean,
    distanceFromActive: Int,
    startAligned: Boolean,
    activeTextSize: Float,
    lineSpacing: Float,
    animationStyle: LyricsAnimationStyle,
    romanize: Boolean,
    /** Inicio de la siguiente linea: tope de la ventana de barrido y de la pausa instrumental. */
    windowEndMs: Long?,
    /** Ancho maximo real del texto en px (columna menos rellenos), para medir el verso. */
    maxTextWidthPx: Int,
    /** Desfase de la cascada en px. Se lee en la capa, nunca en la composición. */
    lagOffsetPx: () -> Float = { 0f },
    onClick: () -> Unit,
    onDoubleClick: (() -> Unit)? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val animationsEnabled = LocalAnimationsEnabled.current

    val sungColor = MaterialTheme.colorScheme.primary
    val activeColor = MaterialTheme.colorScheme.onSurface

    val useScale = animationStyle.usesScale
    val useAlpha = animationStyle != LyricsAnimationStyle.NONE
    val useSweep = animationStyle.usesSweep
    val useBlur = animationStyle.usesBlur

    val motionSpec = uiTween<Float>(animationsEnabled, durationMillis = 280)

    // La rampa por distancia es la jerarquia (estilo Apple Music): un solo foco a plena
    // opacidad y el resto cayendo por lejania. Lo cantado cae un peldano extra — el foco
    // mira hacia adelante — asi que la linea a d=1 por venir es la mas viva de las
    // inactivas. Hover solo puede subir, nunca competir con la activa.
    val darkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val distanceStep = distanceAlpha(distanceFromActive, isPast, darkTheme)
    val targetAlpha = when {
        !useAlpha -> 1f
        isActive -> 1f
        isHovered -> maxOf(distanceStep, 0.90f)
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
    val dimActive = activeColor.copy(alpha = activeColor.alpha * rowAlpha)
    val dimSung = sungColor.copy(alpha = sungColor.alpha * rowAlpha)

    // El tamano del texto NO cambia con el estado: se mide siempre con el mayor y el
    // realce se aplica en la capa. Si el tamano fuese real, al activarse una linea se
    // volveria a medir, una linea de una sola linea pasaria a ocupar dos y el alto de la
    // fila cambiaria. El LazyColumn recolocaria entonces todo lo que hay debajo y el
    // cambio se veria como un desborde, y al volver, igual. Es layout, no animacion.
    val fontSizeSp = activeTextSize
    val lineHeightSp = lineSpacing

    // Reducir en la capa no toca layout: el ancho disponible y el numero de lineas son
    // los mismos antes y despues, asi que la fila no se mueve al activarse. El 0.95 es
    // timido a proposito (Apple): la jerarquia la lleva la opacidad, no el tamano.
    val emphasisScale by animateFloatAsState(
        targetValue = if (isActive || !useScale) 1f else LYRICS_INACTIVE_SCALE,
        animationSpec = motionSpec,
        label = "lyricEmphasis",
    )

    // Halo de la activa. GLOW lo tine con el primario (el preset completo); el resto de
    // estilos usan una sombra negra muy baja para despegar la linea del fondo difuminado
    // sin colorearla. Sin offset: es un halo, no una sombra proyectada.
    val activeShadow = when {
        !isActive -> null
        animationStyle.usesGlow -> Shadow(
            color = sungColor.copy(alpha = 0.30f),
            blurRadius = 20f,
        )
        else -> Shadow(
            color = Color.Black.copy(alpha = if (darkTheme) 0.35f else 0.18f),
            blurRadius = 14f,
        )
    }

    // El peso tampoco cambia: el bold es mas ancho y por si solo puede anadir una linea.
    // La jerarquia la llevan la opacidad y la escala.
    val style = MaterialTheme.typography.headlineMedium.copy(
        fontSize = fontSizeSp.sp,
        lineHeight = lineHeightSp.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.2).sp,
        shadow = activeShadow,
    )

    // Blur de las inactivas: la activa va nitida y el resto desenfocado; el hover enfoca
    // la fila bajo el puntero para leerla sin saltar a ella, y al salir vuelve. Solo en
    // los estilos animados: NONE/FADE son listas planas y difuminarlas cambiaria lo que
    // prometen. Se lee en la capa (renderEffect), nunca por recomposición.
    val blurTarget = if (useBlur && !isActive && !isHovered) LYRICS_INACTIVE_BLUR_PX else 0f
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
            val hoverScale = if (useScale && isHovered) 1.008f else 1f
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
        .padding(horizontal = 16.dp, vertical = 10.dp)

    // La fila no lleva caja ni relieve propio: el peso visual lo llevan escala y
    // opacidad, y el halo vive en el estilo del texto (activo), no en un contenedor.
    val rowModifier = baseModifier

    val horizontalArrangement = if (startAligned) Arrangement.Start else Arrangement.Center

    // Romanizacion cacheada por linea; si se activa para muchas lineas es CPU-bound pero
    // se hace una sola vez por linea gracias a remember (no por frame).
    val romanized = remember(line.text, romanize) {
        if (romanize && line.text.isNotBlank()) Romanizer.romanize(line.text) else null
    }

    val isInstrumental = line.text.isBlank() || line.text.trim() == "♪" || line.text.trim().lowercase() == "[instrumental]"

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (startAligned) Alignment.Start else Alignment.CenterHorizontally,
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
        } else if (line.words.isNotEmpty() && useSweep) {
            // Ancho real de cada palabra, medido una vez al activarse la linea: el borde
            // del barrido se calcula en px y sin la medida habria que adivinar que
            // fraccion de una palabra corta y de una larga es el mismo pixelaje. Solo se
            // mide la activa; no es por frame.
            val textMeasurer = rememberTextMeasurer()
            val wordWidths = remember(line.words, style, isActive) {
                if (isActive) {
                    line.words.map { w ->
                        textMeasurer.measure(AnnotatedString(w.text + " "), style).size.width.toFloat()
                    }
                } else {
                    emptyList()
                }
            }
            val sweepEdgePx = with(LocalDensity.current) {
                (activeTextSize.sp.toPx() * LYRICS_SWEEP_EDGE_EM)
                    .coerceIn(LYRICS_SWEEP_EDGE_MIN_PX, LYRICS_SWEEP_EDGE_MAX_PX)
            }

            FlowRow(
                modifier = rowModifier,
                horizontalArrangement = horizontalArrangement,
            ) {
                line.words.forEachIndexed { wi, w ->
                    // El relleno solo tiene sentido en la linea que canta: en las demas,
                    // pintar lo ya cantado en `primary` las haria competir con la activa
                    // en vez de cederle el foco. dimActive/dimSung llevan ya la opacidad
                    // de la fila, para no volver a aplicarla en la capa.
                    when {
                        !isActive -> Text(
                            text = w.text + " ",
                            style = style,
                            color = dimActive,
                        )
                        positionMs >= w.endMs -> Text(
                            text = w.text + " ",
                            style = style,
                            color = dimSung,
                        )
                        positionMs >= w.startMs -> {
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
                            val frac = ((positionMs - w.startMs).toFloat() /
                                (w.endMs - w.startMs).coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
                            val sweep = Brush.horizontalGradient(
                                colorStops = arrayOf(
                                    0f to dimSung,
                                    (frac - edge).coerceIn(0f, 1f) to dimSung,
                                    (frac + edge).coerceIn(0f, 1f) to dimActive,
                                    1f to dimActive,
                                ),
                            )
                            Text(text = w.text + " ", style = style.copy(brush = sweep))
                        }
                        else -> Text(
                            text = w.text + " ",
                            style = style,
                            color = dimActive,
                        )
                    }
                }
            }
        } else {
            // Sin timings por palabra (LRC plano) el barrido baja a nivel de linea: de
            // `timeMs` a la siguiente, con tope para que un hueco instrumental de treinta
            // segundos no deje el verso rellenandose media cancion. Solo aplica si el
            // verso ocupa una sola linea fisica: en un bloque envuelto el gradiente
            // horizontal cubriria el alto completo y las dos lineas se rellenarian a la
            // vez, que se lee raro. La medicion solo corre con la linea activa y su
            // estilo (que ya cambia al activarse por el halo), asi que no es por frame.
            val textMeasurer = rememberTextMeasurer()
            val sweepWindowEnd = if (isActive && useSweep && line.text.isNotBlank()) {
                windowEndMs
                    ?.takeIf { it > line.timeMs }
                    ?.coerceAtMost(line.timeMs + LYRICS_LINE_SWEEP_MAX_MS)
            } else {
                null
            }
            val singleLine = remember(line.text, style, maxTextWidthPx) {
                if (sweepWindowEnd != null) {
                    textMeasurer.measure(
                        text = AnnotatedString(line.text),
                        style = style,
                        constraints = Constraints(maxWidth = maxTextWidthPx),
                    ).lineCount <= 1
                } else {
                    false
                }
            }
            val lineSweep = if (sweepWindowEnd != null && singleLine) {
                val frac = ((positionMs - line.timeMs).toFloat() /
                    (sweepWindowEnd - line.timeMs).toFloat()).coerceIn(0f, 1f)
                // Borde ancho en fraccion del verso entero: en una linea completa (~600px)
                // son ~24px, la misma suavidad que el borde por palabra.
                val edge = 0.04f
                Brush.horizontalGradient(
                    colorStops = arrayOf(
                        0f to dimSung,
                        (frac - edge).coerceIn(0f, 1f) to dimSung,
                        (frac + edge).coerceIn(0f, 1f) to dimActive,
                        1f to dimActive,
                    ),
                )
            } else {
                null
            }
            Text(
                text = line.text,
                style = if (lineSweep != null) style.copy(brush = lineSweep) else style,
                color = if (lineSweep != null) Color.Unspecified else dimActive,
                modifier = rowModifier,
                textAlign = if (startAligned) TextAlign.Start else TextAlign.Center,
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
                    lineHeight = (romanSize * lineSpacing / activeTextSize).sp,
                    fontWeight = FontWeight.Normal,
                ),
                // El 0.82/0.45 es el desvanecido propio de la romanizacion, compuesto con el de la fila.
                color = if (isActive) dimSung.copy(alpha = dimSung.alpha * 0.82f)
                else MaterialTheme.colorScheme.onSurface.copy(
                    alpha = MaterialTheme.colorScheme.onSurface.alpha * 0.45f * rowAlpha
                ),
                textAlign = if (startAligned) TextAlign.Start else TextAlign.Center,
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
