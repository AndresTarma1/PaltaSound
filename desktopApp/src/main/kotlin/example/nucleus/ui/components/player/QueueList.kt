@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package example.nucleus.ui.components.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import example.nucleus.generated.resources.Res
import example.nucleus.generated.resources.*
import example.nucleus.ui.components.ExpressiveEmptyState
import example.nucleus.ui.components.layout.AppVerticalScrollbar
import example.nucleus.ui.components.layout.appScrollContentPadding
import example.nucleus.ui.themes.LocalDimens
import example.nucleus.ui.themes.expressiveFadeTween
import example.nucleus.viewmodels.PlayerUiState
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import kotlin.time.Duration.Companion.milliseconds

/**
 * Piezas de la cola compartidas por el panel acoplado ([PlaybackQueuePanel]) y
 * la pestaña de Now Playing ([NowPlayingQueuePanel]): auto-scroll al tema
 * actual, lista reordenable, insignia de metadatos y encabezado de sección.
 *
 * Compartirlas mantiene los dos contextos sincronizados: cualquier mejora de
 * la lista (morphing, reorder, teclas) aterriza en los dos a la vez.
 */

/**
 * Desplazamiento al elemento en reproducción SOLO si quedó fuera de pantalla:
 * avanzar no debe mover la lista si el tema actual ya es visible. La primera
 * posición (al abrir el panel) es instantánea para evitar el rebote animado.
 */
@Composable
internal fun QueueAutoScrollEffect(listState: LazyListState, state: PlayerUiState) {
    var previousIndex by remember { mutableStateOf(state.currentIndex) }
    var firstPositioning by remember { mutableStateOf(true) }
    LaunchedEffect(state.currentIndex, state.isShuffled) {
        if (state.queue.isNotEmpty() && state.currentIndex in state.queue.indices) {
            val distance = kotlin.math.abs(state.currentIndex - previousIndex)
            previousIndex = state.currentIndex
            val target = (state.currentIndex - 1).coerceAtLeast(0)
            if (firstPositioning) {
                firstPositioning = false
                listState.scrollToItem(target)
            } else {
                val visible = listState.layoutInfo.visibleItemsInfo.map { it.index }.toSet()
                if (state.currentIndex !in visible) {
                    if (distance > 3) listState.scrollToItem(target)
                    else {
                        delay(120.milliseconds)
                        listState.animateScrollToItem(target)
                    }
                }
            }
        }
    }
}

/**
 * Lista reordenable de la cola con su scrollbar. El hueco del scrollbar usa
 * [appScrollContentPadding] y el ritmo vertical sale de los tokens de
 * [LocalDimens], así que respeta el modo de layout activo.
 */
@Composable
internal fun QueueList(
    state: PlayerUiState,
    queueLocked: Boolean,
    isPlaying: Boolean,
    onMove: (Int, Int) -> Unit,
    onPlayAt: (Int) -> Unit,
    onRemoveAt: (Int) -> Unit,
    onPlayNextAt: ((Int) -> Unit)? = null,
    modifier: Modifier = Modifier,
    listStartPadding: Dp = 12.dp,
    emptyContent: @Composable () -> Unit = { EmptyQueuePlaceholder() },
) {
    val listState = rememberLazyListState()
    QueueAutoScrollEffect(listState, state)

    val reorderableState = rememberReorderableLazyListState(listState) { from, to ->
        onMove(from.index, to.index)
    }

    Box(modifier = modifier.fillMaxSize()) {
        if (state.queue.isEmpty()) {
            emptyContent()
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = appScrollContentPadding(
                    start = listStartPadding,
                    top = 4.dp,
                    bottom = 16.dp,
                    // El panel de cola es de alto completo; el bottom coincide
                    // con el borde inferior de la ventana. No debe heredar el
                    // inset del rail: dentro del panel acoplado duplicaba el
                    // margen izquierdo.
                    includeMiniPlayerInset = false,
                    includeRailInset = false,
                ),
                verticalArrangement = Arrangement.spacedBy(LocalDimens.current.sm),
            ) {
                itemsIndexed(
                    items = state.queue,
                    key = { index, song ->
                        "q${state.queueSession.order.getOrElse(index) { index }}:${song.id}"
                    }
                ) { index, queueSong ->
                    val isCurrent = index == state.currentIndex
                    ReorderableItem(
                        reorderableState,
                        key = "q${state.queueSession.order.getOrElse(index) { index }}:${queueSong.id}",
                    ) { isDragging ->
                        val dragModifier = if (!queueLocked) Modifier.draggableHandle() else Modifier
                        QueueItem(
                            song = queueSong,
                            isCurrent = isCurrent,
                            isPlaying = isPlaying,
                            queueLocked = queueLocked,
                            isDragging = isDragging,
                            dragModifier = dragModifier,
                            onClick = { onPlayAt(index) },
                            onRemove = { onRemoveAt(index) },
                            onPlayNext = onPlayNextAt?.let { callback -> { callback(index) } },
                        )
                    }
                }
            }

            AppVerticalScrollbar(
                state = listState,
                modifier = Modifier.align(Alignment.TopEnd)
            )
        }
    }
}

/**
 * Insignia con el número de temas y la duración total de la cola.
 *
 * M3 Expressive pide color de verdad en los contenedores de jerarquía: pasa de
 * un chip gris a `primaryContainer`, y su contenido hace crossfade cuando la
 * cola cambia para que el número no salte.
 */
@Composable
internal fun QueueMetaBadge(
    count: Int,
    durationText: String,
    modifier: Modifier = Modifier,
) {
    if (count <= 0) return
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    ) {
        AnimatedContent(
            targetState = count to durationText,
            transitionSpec = {
                fadeIn(expressiveFadeTween()) togetherWith fadeOut(expressiveFadeTween())
            },
            label = "queueMetaBadge",
        ) { (c, duration) ->
            Text(
                text = if (duration.isNotEmpty()) "$c • $duration" else "$c",
                style = MaterialTheme.typography.labelMediumEmphasized.copy(
                    fontFeatureSettings = "tnum",
                ),
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
            )
        }
    }
}

/** Encabezado de sección ("A continuación") con su insignia alineada al final. */
@Composable
internal fun QueueSectionHeader(
    title: String,
    count: Int,
    durationText: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMediumEmphasized,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        QueueMetaBadge(count = count, durationText = durationText)
    }
}

@Composable
internal fun EmptyQueuePlaceholder() {
    ExpressiveEmptyState(
        icon = Icons.AutoMirrored.Filled.QueueMusic,
        title = stringResource(Res.string.queue_empty),
        subtitle = stringResource(Res.string.queue_empty_hint),
    )
}
