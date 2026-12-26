package example.nucleus.ui.components.layout

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import example.nucleus.data.repository.HorizontalScrollMode
import example.nucleus.generated.resources.Res
import example.nucleus.generated.resources.horizontal_scroll_next
import example.nucleus.generated.resources.horizontal_scroll_previous
import example.nucleus.ui.themes.LocalContentStartInset
import example.nucleus.ui.themes.expressiveFadeTween
import example.nucleus.utils.LocalAnimationsEnabled
import example.nucleus.utils.LocalUserPreferences
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

@Composable
fun HorizontalScrollableRow(
    modifier: Modifier = Modifier,
    state: LazyListState,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    horizontalArrangement: Arrangement.Horizontal = Arrangement.Start,
    verticalAlignment: Alignment.Vertical = Alignment.Top,
    leftFadeBehindRail: Boolean = false,
    content: LazyListScope.() -> Unit
) {
    val scrollMode by LocalUserPreferences.current.horizontalScrollMode
        .collectAsState(HorizontalScrollMode.SCROLLBAR)

    if (scrollMode == HorizontalScrollMode.BUTTONS) {
        HorizontalScrollableRowWithButtons(
            modifier = modifier,
            state = state,
            contentPadding = contentPadding,
            horizontalArrangement = horizontalArrangement,
            verticalAlignment = verticalAlignment,
            leftFadeBehindRail = leftFadeBehindRail,
            content = content,
        )
    } else {
        HorizontalScrollableRowWithScrollbar(
            modifier = modifier,
            state = state,
            contentPadding = contentPadding,
            horizontalArrangement = horizontalArrangement,
            verticalAlignment = verticalAlignment,
            leftFadeBehindRail = leftFadeBehindRail,
            content = content,
        )
    }
}

@Composable
private fun HorizontalScrollableRowWithScrollbar(
    modifier: Modifier,
    state: LazyListState,
    contentPadding: PaddingValues,
    horizontalArrangement: Arrangement.Horizontal,
    verticalAlignment: Alignment.Vertical,
    leftFadeBehindRail: Boolean,
    content: LazyListScope.() -> Unit,
) {
    Box(modifier = modifier) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(modifier = Modifier.fillMaxWidth()) {
                LazyRow(
                    state = state,
                    contentPadding = contentPadding,
                    horizontalArrangement = horizontalArrangement,
                    verticalAlignment = verticalAlignment,
                    modifier = Modifier.fillMaxWidth(),
                    content = content
                )
                HorizontalScrollEdgeFades(
                    state = state,
                    leftFadeBehindRail = leftFadeBehindRail,
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
        }

        // El track sigue al padding del contenido de la fila (incluido el
        // inset del rail cuando la fila es full-bleed), sin duplicarlo en
        // filas que ya viven dentro de un contenedor desplazado.
        val layoutDirection = LocalLayoutDirection.current
        val startPad = contentPadding.calculateStartPadding(layoutDirection)
        val endPad = contentPadding.calculateEndPadding(layoutDirection)
        val scrollbarStart = maxOf(startPad, 20.dp) + 8.dp
        val scrollbarEnd = maxOf(endPad, 20.dp) + 8.dp
        AppHorizontalScrollbar(
            state = state,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth() // Ocupa todo el ancho para simular la integración nativa
                .padding(vertical = 2.dp)
                .padding(start = scrollbarStart, end = scrollbarEnd),
        )
    }
}

@Composable
private fun HorizontalScrollableRowWithButtons(
    modifier: Modifier,
    state: LazyListState,
    contentPadding: PaddingValues,
    horizontalArrangement: Arrangement.Horizontal,
    verticalAlignment: Alignment.Vertical,
    leftFadeBehindRail: Boolean,
    content: LazyListScope.() -> Unit,
) {
    val rowInteraction = remember { MutableInteractionSource() }
    val isHovered by rowInteraction.collectIsHoveredAsState()
    val canScrollBackward by remember(state) { derivedStateOf { state.canScrollBackward } }
    val canScrollForward by remember(state) { derivedStateOf { state.canScrollForward } }
    val scope = rememberCoroutineScope()
    val animationsEnabled = LocalAnimationsEnabled.current
    val layoutDirection = LocalLayoutDirection.current
    val startPad = contentPadding.calculateStartPadding(layoutDirection)
    val hasAnyScroll = canScrollBackward || canScrollForward

    val scrollByPage: (Int) -> Unit = { direction ->
        scope.launch {
            val viewport = state.layoutInfo.viewportSize.width
            if (viewport > 0) {
                val delta = direction * viewport * 0.85f
                if (animationsEnabled) {
                    state.animateScrollBy(delta)
                } else {
                    state.scrollBy(delta)
                }
            }
        }
    }

    Box(modifier = modifier.hoverable(rowInteraction)) {
        Box(modifier = Modifier.fillMaxWidth()) {
            LazyRow(
                state = state,
                contentPadding = contentPadding,
                horizontalArrangement = horizontalArrangement,
                verticalAlignment = verticalAlignment,
                modifier = Modifier.fillMaxWidth(),
                content = content,
            )
            HorizontalScrollEdgeFades(
                state = state,
                leftFadeBehindRail = leftFadeBehindRail,
            )
        }

        HorizontalScrollButton(
            isLeft = true,
            visible = isHovered && hasAnyScroll,
            enabled = canScrollBackward,
            onClick = { scrollByPage(-1) },
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = startPad + 4.dp),
        )
        HorizontalScrollButton(
            isLeft = false,
            visible = isHovered && hasAnyScroll,
            enabled = canScrollForward,
            onClick = { scrollByPage(1) },
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 4.dp),
        )
    }
}

private val HorizontalEdgeFadeWidth = 56.dp

/**
 * Desvanecido de los bordes de una fila horizontal. Solo aparece en el lado
 * por el que todavía queda contenido por descubrir:
 *  - derecha: hay más elementos fuera del viewport.
 *  - izquierda: la fila ya se desplazó; si la fila cruza por detrás del rail
 *    superpuesto, la zona opaca cubre el rail y el degradado empieza a fundirse
 *    justo después de su borde, como el blur progresivo del SearchBar.
 */
@Composable
private fun BoxScope.HorizontalScrollEdgeFades(
    state: LazyListState,
    leftFadeBehindRail: Boolean,
) {
    val background = MaterialTheme.colorScheme.background
    val animationsEnabled = LocalAnimationsEnabled.current
    val canScrollBackward by remember(state) { derivedStateOf { state.canScrollBackward } }
    val canScrollForward by remember(state) { derivedStateOf { state.canScrollForward } }
    val fadeSpec = if (animationsEnabled) expressiveFadeTween() else snap()
    val leftAlpha by animateFloatAsState(
        targetValue = if (canScrollBackward) 1f else 0f,
        animationSpec = fadeSpec,
        label = "horizontalRowLeftFade",
    )
    val rightAlpha by animateFloatAsState(
        targetValue = if (canScrollForward) 1f else 0f,
        animationSpec = fadeSpec,
        label = "horizontalRowRightFade",
    )
    val railInset = if (leftFadeBehindRail) LocalContentStartInset.current else 0.dp
    val leftWidth = railInset + HorizontalEdgeFadeWidth
    val leftBrush = remember(background, railInset) {
        val opaqueEnd = (railInset.value / leftWidth.value).coerceIn(0f, 1f)
        val transparent = background.copy(alpha = 0f)
        val mid = background.copy(alpha = 0.42f)
        val stops = if (opaqueEnd > 0.001f) {
            arrayOf(
                0f to background,
                opaqueEnd to background,
                opaqueEnd + (1f - opaqueEnd) * 0.55f to mid,
                1f to transparent,
            )
        } else {
            arrayOf(
                0f to background,
                0.55f to mid,
                1f to transparent,
            )
        }
        Brush.horizontalGradient(colorStops = stops)
    }
    val rightBrush = remember(background) {
        Brush.horizontalGradient(
            colorStops = arrayOf(
                0f to background.copy(alpha = 0f),
                0.45f to background.copy(alpha = 0.42f),
                1f to background,
            ),
        )
    }

    Box(modifier = Modifier.matchParentSize()) {
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .fillMaxHeight()
                .width(leftWidth)
                .graphicsLayer { alpha = leftAlpha }
                .background(leftBrush),
        )
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .width(HorizontalEdgeFadeWidth)
                .graphicsLayer { alpha = rightAlpha }
                .background(rightBrush),
        )
    }
}

@Composable
private fun HorizontalScrollButton(
    isLeft: Boolean,
    visible: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val animationsEnabled = LocalAnimationsEnabled.current
    val interaction = remember { MutableInteractionSource() }
    val isButtonHovered by interaction.collectIsHoveredAsState()
    val isButtonPressed by interaction.collectIsPressedAsState()
    val hoverAlpha by animateFloatAsState(
        targetValue = if (isButtonHovered && enabled) 1f else 0f,
        animationSpec = if (animationsEnabled) expressiveFadeTween() else androidx.compose.animation.core.snap(),
        label = "scrollButtonHover",
    )
    val pressScale by animateFloatAsState(
        targetValue = if (isButtonPressed && enabled) 0.94f else 1f,
        animationSpec = if (animationsEnabled) expressiveFadeTween() else androidx.compose.animation.core.snap(),
        label = "scrollButtonPress",
    )

    AnimatedVisibility(
        visible = visible,
        enter = if (animationsEnabled) fadeIn(expressiveFadeTween()) else EnterTransition.None,
        exit = if (animationsEnabled) fadeOut(expressiveFadeTween()) else ExitTransition.None,
        modifier = modifier,
    ) {
        Surface(
            modifier = Modifier
                .width(40.dp)
                .height(52.dp)
                .then(
                    if (enabled) Modifier.pointerHoverIcon(PointerIcon.Hand) else Modifier,
                )
                .graphicsLayer {
                    scaleX = pressScale
                    scaleY = pressScale
                }
                .hoverable(interaction, enabled = enabled)
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    enabled = enabled,
                    role = Role.Button,
                    onClick = onClick,
                )
                .focusable(enabled = enabled, interactionSource = interaction),
            shape = RoundedCornerShape(percent = 50),
            color = MaterialTheme.colorScheme.surfaceContainerHighest,
            contentColor = MaterialTheme.colorScheme.onSurface,
            tonalElevation = 3.dp,
            shadowElevation = 6.dp,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f * hoverAlpha),
                    )
                    .alpha(if (enabled) 1f else 0.38f),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (isLeft) Icons.Rounded.ChevronLeft else Icons.Rounded.ChevronRight,
                    contentDescription = stringResource(
                        if (isLeft) Res.string.horizontal_scroll_previous
                        else Res.string.horizontal_scroll_next
                    ),
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}
