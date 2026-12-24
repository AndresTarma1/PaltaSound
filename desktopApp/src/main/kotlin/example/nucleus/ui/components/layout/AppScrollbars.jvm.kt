package example.nucleus.ui.components.layout

import androidx.compose.foundation.HorizontalScrollbar
import androidx.compose.foundation.LocalScrollbarStyle
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.v2.ScrollbarAdapter
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.lazy.grid.LazyGridItemInfo
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import example.nucleus.ui.themes.LocalContentEndInset
import example.nucleus.ui.themes.LocalContentStartInset
import example.nucleus.ui.themes.LocalMiniPlayerInset
import example.nucleus.ui.themes.LocalMiniPlayerTopInset
import example.nucleus.ui.themes.LocalScrollbarBottomInset
import kotlin.math.abs

/**
 * Scrollbaras de escritorio uniformes. El track es overlay (sin gutter lateral:
 * el contenido llega al borde y la barra flota encima) y se usa el adapter
 * oficial de Compose con un grosor y contraste unificados.
 */
val AppScrollbarTrackWidth = 10.dp
val AppScrollbarTrackHeight = 10.dp
val AppScreenContentHorizontal = 20.dp
/** Space between scrolling items and the overlaid vertical scrollbar. */
val AppScrollbarContentGutter = 16.dp

/**
 * Padding estándar de contenido scrolleable. El inset inferior local reserva
 * la altura del mini player cuando va abajo para que el último elemento
 * siempre quede visible y scrolleable. El margen derecho separa el contenido
 * del scrollbar superpuesto sin desplazar el carril. Con el player arriba el inset superior
 * lo aplica el shell como padding del contenido (cubre también cabeceras).
 */
@Composable
fun appScrollContentPadding(
    start: Dp = 0.dp,
    top: Dp = 0.dp,
    bottom: Dp = 0.dp,
    end: Dp = 0.dp,
    includeMiniPlayerInset: Boolean = true,
    includeMiniPlayerTopInset: Boolean = true,
    includeRailInset: Boolean = true,
): PaddingValues = PaddingValues(
    start = start + if (includeRailInset) LocalContentStartInset.current else 0.dp,
    top = top + if (includeMiniPlayerTopInset) LocalMiniPlayerTopInset.current else 0.dp,
    end = end + AppScrollbarContentGutter + if (includeRailInset) LocalContentEndInset.current else 0.dp,
    bottom = bottom + if (includeMiniPlayerInset) LocalMiniPlayerInset.current else 0.dp,
)

@Composable
fun appScrollbarStyle() = LocalScrollbarStyle.current.copy(
    thickness = 10.dp,
    unhoverColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.16f),
    hoverColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.42f),
    shape = RoundedCornerShape(5.dp),
)

private fun Modifier.appVerticalScrollbarModifier(bottomInset: Dp, railEndInset: Dp): Modifier =
    padding(end = railEndInset)
        .width(AppScrollbarTrackWidth)
        .padding(vertical = 2.dp)
        .padding(start = 4.dp)
        // El carril termina encima del player acoplado (ancho completo); con el
        // flotante baja hasta el borde, que es lo pedido.
        .padding(bottom = bottomInset)

@Composable
private fun AppVerticalScrollbar(
    adapter: ScrollbarAdapter,
    modifier: Modifier,
) {
    VerticalScrollbar(
        adapter = adapter,
        modifier = modifier.appVerticalScrollbarModifier(
            LocalScrollbarBottomInset.current,
            LocalContentEndInset.current,
        ),
        style = appScrollbarStyle(),
    )
}

@Composable
fun AppVerticalScrollbar(state: ScrollState, modifier: Modifier = Modifier) {
    AppVerticalScrollbar(rememberScrollbarAdapter(state), modifier)
}

@Composable
fun AppVerticalScrollbar(state: LazyListState, modifier: Modifier = Modifier) {
    AppVerticalScrollbar(rememberScrollbarAdapter(state), modifier)
}

@Composable
fun AppVerticalScrollbar(state: LazyGridState, modifier: Modifier = Modifier) {
    AppVerticalScrollbar(rememberScrollbarAdapter(state), modifier)
}

/**
 * Scrollbar de arrastre exacto para las cuadrículas de Library (cabecera
 * full-span + filas de celdas uniformes + espaciador final real).
 *
 * El adapter oficial estima el contenido con el promedio de las líneas
 * visibles: como la cabecera es más baja que las filas, subestima el máximo y
 * el drag se queda corto dejando la última fila bajo el mini player (la rueda
 * sí llega porque mueve píxeles reales). Este adapter mide la cabecera y la
 * fila una vez compuestas y calcula el rango en píxeles exactos, así el thumb
 * al fondo = última fila visible por encima del overlay, en flotante y en
 * acoplado. Solo se usa en los grids de Library; las listas siguen con el
 * oficial, que ahí sí cuadra.
 */
@Composable
fun LibraryGridScrollbar(
    state: LazyGridState,
    modifier: Modifier = Modifier,
    headerKey: Any = "library_header",
    footerKey: Any = "library_bottom_spacer",
) {
    val footerHeightPx = with(LocalDensity.current) { LocalMiniPlayerInset.current.roundToPx() }
    val adapter = remember(state, headerKey, footerKey) {
        LibraryExactGridScrollbarAdapter(state, headerKey, footerKey)
    }
    adapter.footerHeightPx = footerHeightPx
    VerticalScrollbar(
        adapter = adapter,
        modifier = modifier.appVerticalScrollbarModifier(
            LocalScrollbarBottomInset.current,
            LocalContentEndInset.current,
        ),
        style = appScrollbarStyle(),
    )
}

/**
 * Adapter exacto para grids con estructura conocida: cabecera full-span +
 * N items de una celda con altura uniforme + espaciador final full-span.
 * No promedia: suma líneas reales medidas del layout.
 */
private class LibraryExactGridScrollbarAdapter(
    private val state: LazyGridState,
    private val headerKey: Any,
    private val footerKey: Any,
) : ScrollbarAdapter {
    var footerHeightPx: Int = 0

    private var headerHeightPx: Int = 0
    private var rowHeightPx: Int = 0

    private val layout get() = state.layoutInfo
    private val vertical get() = layout.orientation == Orientation.Vertical

    private fun mainSize(size: IntSize): Int = if (vertical) size.height else size.width
    private fun mainOffset(offset: IntOffset): Int = if (vertical) offset.y else offset.x
    private fun lineOf(row: Int, column: Int): Int = if (vertical) row else column

    private fun columns(): Int = layout.maxSpan.coerceAtLeast(1)
    private fun spacing(): Int = layout.mainAxisItemSpacing
    private fun before(): Int = layout.beforeContentPadding
    private fun after(): Int = layout.afterContentPadding

    /** Items de una celda: cabecera (índice 0) y espaciador (índice total-1) fuera. */
    private fun singlesCount(): Int = (layout.totalItemsCount - 2).coerceAtLeast(0)
    private fun rowsCount(): Int {
        val n = singlesCount()
        return if (n == 0) 0 else (n - 1) / columns() + 1
    }

    /** Lee cabecera y fila de los items visibles; sin promedios. */
    private fun refresh() {
        var headerH = 0
        var rowH = 0
        for (vi in layout.visibleItemsInfo) {
            val line = lineOf(vi.row, vi.column)
            if (line == LazyGridItemInfo.UnknownRow) continue
            val h = mainSize(vi.size)
            when {
                vi.key == headerKey -> if (h > 0) headerH = h
                vi.key == footerKey -> Unit // altura conocida por el provider
                vi.span == 1 && h > rowH -> rowH = h
            }
        }
        if (headerH > 0) headerHeightPx = headerH
        if (rowH > 0) rowHeightPx = rowH
    }

    private fun ready(): Boolean =
        headerHeightPx > 0 && rowHeightPx > 0 && layout.totalItemsCount > 0

    /** Última línea: 0 = cabecera, 1..R filas, R+1 espaciador. */
    private fun lastLine(): Int = rowsCount() + 1

    /** Inicio en píxeles de cada línea (origen = inicio del contenedor). */
    private fun lineStart(line: Int): Int {
        val r = rowsCount()
        return when (line) {
            0 -> before()
            r + 1 -> before() + headerHeightPx + spacing() + r * (rowHeightPx + spacing())
            else -> before() + headerHeightPx + spacing() + (line - 1) * (rowHeightPx + spacing())
        }
    }

    private fun firstIndexOfLine(line: Int): Int {
        val n = singlesCount()
        val last = (layout.totalItemsCount - 1).coerceAtLeast(0)
        return when (line) {
            0 -> 0
            lastLine() -> n + 1
            else -> (1 + (line - 1) * columns()).coerceIn(0, last)
        }
    }

    override val viewportSize: Double
        get() = (if (vertical) layout.viewportSize.height else layout.viewportSize.width).toDouble()

    override val scrollOffset: Double
        get() {
            refresh()
            if (!ready()) return 0.0
            val first = layout.visibleItemsInfo.firstOrNull {
                lineOf(it.row, it.column) != LazyGridItemInfo.UnknownRow
            } ?: return 0.0
            return (lineStart(lineOf(first.row, first.column)) - mainOffset(first.offset)).toDouble()
        }

    override val contentSize: Double
        get() {
            refresh()
            if (!ready()) return viewportSize + 1.0
            return (lineStart(lastLine()) + footerHeightPx + after()).toDouble()
        }

    override suspend fun scrollTo(scrollOffset: Double) {
        refresh()
        if (!ready()) {
            state.scrollToItem(0)
            return
        }
        val target = scrollOffset.coerceIn(0.0, (contentSize - viewportSize).coerceAtLeast(0.0))
        val current = this.scrollOffset
        if (abs(target - current) <= viewportSize) {
            state.scroll { scrollBy((target - current).toFloat()) }
        } else {
            var line = 0
            while (line < lastLine() && lineStart(line + 1) <= target) line++
            state.scrollToItem(firstIndexOfLine(line), (target - lineStart(line)).toInt())
        }
    }
}

@Composable
fun AppHorizontalScrollbar(state: ScrollState, modifier: Modifier = Modifier) {
    HorizontalScrollbar(
        adapter = rememberScrollbarAdapter(state),
        modifier = modifier
            .height(AppScrollbarTrackHeight)
            .padding(vertical = 2.dp),
        style = appScrollbarStyle(),
    )
}

@Composable
fun AppHorizontalScrollbar(state: LazyListState, modifier: Modifier = Modifier) {
    HorizontalScrollbar(
        adapter = rememberScrollbarAdapter(state),
        modifier = modifier
            .height(AppScrollbarTrackHeight)
            .padding(vertical = 2.dp),
        style = appScrollbarStyle(),
    )
}

/** Contenedor uniforme para contenido con `verticalScroll` (Account, Listen Together…). */
@Composable
fun AppVerticalScrollPane(
    state: ScrollState,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    contentAlignment: Alignment = Alignment.TopStart,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(state)
                .padding(contentPadding),
            contentAlignment = contentAlignment,
            content = content,
        )
        AppVerticalScrollbar(
            state = state,
            modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight(),
        )
    }
}
