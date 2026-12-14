package example.nucleus.ui.components.layout

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp


@Composable
fun HorizontalScrollableRow(
    modifier: Modifier = Modifier,
    state: LazyListState,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    horizontalArrangement: Arrangement.Horizontal = Arrangement.Start,
    verticalAlignment: Alignment.Vertical = Alignment.Top,
    content: LazyListScope.() -> Unit
) {
    Box(modifier = modifier) {
        Column(modifier = Modifier.fillMaxWidth()) {
            LazyRow(
                state = state,
                contentPadding = contentPadding,
                horizontalArrangement = horizontalArrangement,
                verticalAlignment = verticalAlignment,
                modifier = Modifier.fillMaxWidth(),
                content = content
            )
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
