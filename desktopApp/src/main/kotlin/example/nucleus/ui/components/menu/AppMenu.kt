package example.nucleus.ui.components.menu
import example.nucleus.ui.themes.AppShapes

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import example.nucleus.ui.components.glass.GlassDropdownMenu
import example.nucleus.ui.components.context.StableDropdownMenuGroup

/**
 * Tokens únicos de menús en PaltaSound: superficie, forma, elevación y
 * separación entre grupos. Los consumen el menú del TitleBar, los menús
 * anclados (GlassDropdownMenu) y —vía StableDropdownMenuGroup— los
 * contextuales, para que todos se vean como un solo sistema.
 */
object AppMenuTokens {
    val shape: RoundedCornerShape @Composable get() = AppShapes.xLarge
    val containerColor: Color @Composable get() = MaterialTheme.colorScheme.surfaceContainer
    val tonalElevation: Dp = 2.dp
    val shadowElevation: Dp = 10.dp
    val groupSpacing: Dp = 8.dp
    val minWidth: Dp = 220.dp
    val itemShape: RoundedCornerShape = RoundedCornerShape(10.dp)
}

/**
 * Menú anclado compartilhando material y tokens con los menús contextuales:
 * mismo cristal (con Liquid Glass), misma superficie y elevación. La
 * animación y el posicionamiento siguen siendo los de DropdownMenu porque
 * el ancla es un botón, no el cursor.
 */
@Composable
fun AppMenu(
    expanded: Boolean,
    grouped: Boolean = true,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    offset: DpOffset = DpOffset(0.dp, 0.dp),
    scrollState: ScrollState = androidx.compose.foundation.rememberScrollState(),
    content: @Composable ColumnScope.() -> Unit,
) {
    // Sin superficie propia: el fondo lo pintan los grupos (AppMenuGroup). Si el
    // menú exterior también pintara fondo, se verían dos superficies apiladas
    // con tonos distintos (el bug de los «dos backgrounds»).
    GlassDropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = modifier.widthIn(min = AppMenuTokens.minWidth),
        offset = offset,
        scrollState = scrollState,
        shape = AppMenuTokens.shape,
        containerColor = if (grouped) Color.Transparent else AppMenuTokens.containerColor,
        tonalElevation = if (grouped) 0.dp else AppMenuTokens.tonalElevation,
        shadowElevation = AppMenuTokens.shadowElevation,
        content = content,
    )
}

/**
 * Grupo de menú: la única superficie visible del menú. Pinta el fondo con
 * [AppMenuTokens] (material cristal vía StableDropdownMenuGroup) y recorta
 * su contenido a la forma del grupo.
 */
@Composable
fun AppMenuGroup(
    groupIndex: Int,
    groupCount: Int,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Column(modifier = modifier) {
        StableDropdownMenuGroup(groupIndex = groupIndex, groupCount = groupCount) {
            Column(modifier = Modifier.clip(AppMenuTokens.shape)) {
                content()
            }
        }
    }
}
