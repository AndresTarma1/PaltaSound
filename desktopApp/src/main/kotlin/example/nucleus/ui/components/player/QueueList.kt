@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package example.nucleus.ui.components.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import example.nucleus.generated.resources.Res
import example.nucleus.generated.resources.*
import example.nucleus.models.MediaMetadata
import example.nucleus.navigation.ScreenConfig
import example.nucleus.ui.components.ExpressiveEmptyState
import example.nucleus.ui.components.layout.AppVerticalScrollbar
import example.nucleus.ui.components.layout.appScrollContentPadding
import example.nucleus.ui.components.layout.verticalScrollEdgeFadeMask
import example.nucleus.ui.themes.LocalDimens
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

private data class QueueRow(
    val key: String,
    val song: MediaMetadata,
)

/**
 * Desplazamiento al elemento en reproducción SOLO si quedó fuera de pantalla:
 * avanzar no debe mover la lista si el tema actual ya es visible. La primera
 * posición (al abrir el panel) es instantánea para evitar el rebote animado.
 *
 * Se dispara por la clave de la ocurrencia actual, no por su índice: reordenar
 * la cola cambia índices sin cambiar de canción y no debe mover el viewport.
 */
private fun suggestionHeaderIndexOf(state: PlayerUiState): Int? =
    state.queueSession.suggestionStart?.takeIf { it in state.queue.indices }

private fun listIndexOfQueue(queueIndex: Int, headerIndex: Int?): Int =
    if (headerIndex != null && queueIndex >= headerIndex) queueIndex + 1 else queueIndex

private fun queueRowsOf(state: PlayerUiState): List<QueueRow> =
    state.queue.indices.mapNotNull { index ->
        val song = state.queue.getOrNull(index) ?: return@mapNotNull null
        val key = state.queueSession.occurrenceKeyAt(index) ?: return@mapNotNull null
        QueueRow(key = key, song = song)
    }

@Composable
internal fun QueueAutoScrollEffect(listState: LazyListState, state: PlayerUiState) {
    val currentKey = state.queueSession.occurrenceKeyAt(state.currentIndex)
    var previousIndex = remember { mutableStateOf(state.currentIndex) }
    var firstPositioning = remember { mutableStateOf(true) }
    LaunchedEffect(currentKey, state.isShuffled) {
        if (state.queue.isNotEmpty() && state.currentIndex in state.queue.indices) {
            val headerIndex = suggestionHeaderIndexOf(state)
            val distance = kotlin.math.abs(state.currentIndex - previousIndex.value)
            previousIndex.value = state.currentIndex
            val targetQueue = (state.currentIndex - 1).coerceAtLeast(0)
            val target = listIndexOfQueue(targetQueue, headerIndex)
            if (firstPositioning.value) {
                firstPositioning.value = false
                listState.scrollToItem(target)
            } else {
                val visible = listState.layoutInfo.visibleItemsInfo.map { it.index }.toSet()
                val currentListIndex = listIndexOfQueue(state.currentIndex, headerIndex)
                if (currentListIndex !in visible) {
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
 *
 * El arrastre mantiene un orden local optimista (como Metrolist Desktop) y
 * solo lo confirma en el ViewModel al soltar; así los índices/estado de
 * reproducción no cambian a mitad del gesto y el viewport se queda fijo
 * mientras se mueven las claves.
 */
@Composable
internal fun QueueList(
    state: PlayerUiState,
    isPlaying: Boolean,
    onReorder: (orderedKeys: List<String>) -> Unit,
    onPlayAt: (Int) -> Unit,
    onRemoveAt: (Int) -> Unit,
    modifier: Modifier = Modifier,
    listStartPadding: Dp = 12.dp,
    onNavigate: ((ScreenConfig) -> Unit)? = null,
    emptyContent: @Composable () -> Unit = { EmptyQueuePlaceholder() },
) {
    val listState = rememberLazyListState()
    val focusManager = LocalFocusManager.current
    QueueAutoScrollEffect(listState, state)

    val rows = remember(state.queue, state.queueSession.order, state.queueSession.suggestionStart) {
        queueRowsOf(state)
    }
    val headerIndex = suggestionHeaderIndexOf(state)
    val hasHeader = headerIndex != null
    val baseCount = (headerIndex ?: rows.size).coerceIn(0, rows.size)
    val baseRows = remember(rows, baseCount) { rows.take(baseCount) }
    val suggestionRows = remember(rows, baseCount) { rows.drop(baseCount) }
    val stateBaseKeys = remember(baseRows) { baseRows.map { it.key } }
    val stateIndexByKey = remember(rows) {
        rows.mapIndexed { index, row -> row.key to index }.toMap()
    }
    val currentKey = state.queueSession.occurrenceKeyAt(state.currentIndex)

    // Orden optimista mientras se arrastra; se limpia cuando el ViewModel
    // confirma el mismo orden o si la cola cambia por fuera.
    val pendingKeysState = remember { mutableStateOf<List<String>?>(null) }
    val pendingBaseKeys = pendingKeysState.value
    val latestStateBaseKeys = rememberUpdatedState(stateBaseKeys)
    val latestOnReorder = rememberUpdatedState(onReorder)

    val reorderableState = rememberReorderableLazyListState(listState) { from, to ->
        fun toQueueIndex(listIndex: Int): Int =
            if (hasHeader && listIndex > baseCount) listIndex - 1 else listIndex
        val fromQ = toQueueIndex(from.index)
        val toQ = toQueueIndex(to.index)
        if (fromQ !in 0 until baseCount || toQ !in 0 until baseCount) {
            return@rememberReorderableLazyListState
        }
        val keys = pendingKeysState.value ?: latestStateBaseKeys.value
        if (keys.size != baseCount) return@rememberReorderableLazyListState
        // Como Metrolist Desktop: fija el viewport antes de que cambien las claves.
        listState.requestScrollToItem(
            listState.firstVisibleItemIndex,
            listState.firstVisibleItemScrollOffset,
        )
        pendingKeysState.value = keys.toMutableList().apply {
            val moved = removeAt(fromQ)
            add(toQ, moved)
        }
    }

    val isAnyDragging = reorderableState.isAnyItemDragging
    LaunchedEffect(stateBaseKeys, isAnyDragging, pendingBaseKeys) {
        val pending = pendingBaseKeys ?: return@LaunchedEffect
        val stateKeys = stateBaseKeys
        val sameKeys = pending.size == stateKeys.size && pending.toSet() == stateKeys.toSet()
        if (!sameKeys) {
            pendingKeysState.value = null
            return@LaunchedEffect
        }
        if (!isAnyDragging && pending == stateKeys) {
            // No revertir por tiempo: si el render/foco retrasa la confirmación,
            // cambiar las claves visibles después del drop hace saltar la lista.
            // Solo la confirmación o un cambio real del conjunto de filas la limpia.
            pendingKeysState.value = null
        }
    }

    val commitPendingOrder = remember {
        {
            val pending = pendingKeysState.value
            if (pending != null && pending != latestStateBaseKeys.value) {
                latestOnReorder.value(pending)
            }
        }
    }

    val baseRowsByKey = remember(baseRows) { baseRows.associateBy { it.key } }
    val displayBaseRows = pendingBaseKeys
        ?.let { keys -> keys.mapNotNull { baseRowsByKey[it] } }
        ?.takeIf { it.size == baseRows.size }
        ?: baseRows

    Box(modifier = modifier.fillMaxSize()) {
        if (state.queue.isEmpty()) {
            emptyContent()
        } else {
            LazyColumn(
                state = listState,
                // La cola vive tanto sobre el fondo sólido del panel lateral
                // como sobre el fondo transparente de Now Playing: se funde el
                // contenido a transparente para no pintar una banda opaca
                // encima del ambiente.
                modifier = Modifier.fillMaxSize().verticalScrollEdgeFadeMask(listState),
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
                items(displayBaseRows, key = { it.key }) { row ->
                    var rowFocused by remember { mutableStateOf(false) }
                    ReorderableItem(
                        state = reorderableState,
                        key = row.key,
                        animateItemModifier = Modifier.animateItem(
                            // La fila enfocada queda fijada fuera del viewport.
                            // El resto conserva el spring del reordenado.
                            placementSpec = if (rowFocused) null
                            else spring(
                                stiffness = Spring.StiffnessMediumLow,
                                visibilityThreshold = IntOffset.VisibilityThreshold,
                            ),
                        ),
                    ) { isDragging ->
                        val queueIndex = stateIndexByKey[row.key]
                        if (queueIndex != null) {
                            QueueItem(
                                song = row.song,
                                isCurrent = row.key == currentKey,
                                isPlaying = isPlaying,
                                isDragging = isDragging,
                                onFocusChange = { rowFocused = it },
                                dragModifier = Modifier.draggableHandle(
                                    onDragStarted = { focusManager.clearFocus() },
                                    onDragStopped = {
                                        focusManager.clearFocus()
                                        commitPendingOrder()
                                    },
                                ),
                                onClick = { onPlayAt(queueIndex) },
                                onRemove = { onRemoveAt(queueIndex) },
                                onNavigate = onNavigate,
                            )
                        }
                    }
                }
                if (hasHeader) {
                    item(key = "suggestions_header") {
                        Text(
                            text = stringResource(Res.string.suggestions_title),
                            style = MaterialTheme.typography.titleSmallEmphasized,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.fillMaxWidth().padding(start = 8.dp, top = 10.dp, bottom = 2.dp),
                        )
                    }
                }
                items(suggestionRows, key = { it.key }) { row ->
                    val queueIndex = stateIndexByKey[row.key] ?: return@items
                    // Las sugerencias no se reordenan hasta que se fusionan con la cola.
                    QueueItem(
                        song = row.song,
                        isCurrent = row.key == currentKey,
                        isPlaying = isPlaying,
                        onClick = { onPlayAt(queueIndex) },
                        onRemove = { onRemoveAt(queueIndex) },
                        onNavigate = onNavigate,
                    )
                }
            }

            AppVerticalScrollbar(
                state = listState,
                modifier = Modifier.align(Alignment.TopEnd)
            )
        }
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
