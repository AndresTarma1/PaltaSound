package example.nucleus.ui.components.common

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import example.nucleus.ui.components.glass.LocalRailHaze
import example.nucleus.ui.components.glass.LocalContentHaze

/** Label/icon/loading convenience API backed by the shared tonal button. */
@Composable
fun PButtonPill(
    onClick: () -> Unit,
    text: String,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    selected: Boolean = false,
    enabled: Boolean = true,
    loading: Boolean = false,
    hazeState: HazeState? = LocalRailHaze.current ?: LocalContentHaze.current,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
    contentTint: Color = MaterialTheme.colorScheme.onSurface,
    fallbackContainer: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    fallbackContent: Color = MaterialTheme.colorScheme.onSurface,
    iconSize: Dp = 20.dp,
    textStyle: TextStyle = MaterialTheme.typography.labelLarge,
    glass: PButtonGlass = PButtonGlass.Auto,
) {
    val tint = if (glass.isActive(hazeState)) contentTint else fallbackContent
    PButtonTonal(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled && !loading,
        colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = fallbackContainer,
            contentColor = tint,
        ),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 11.dp),
        hazeState = hazeState,
        selected = selected,
        glassContainerColor = containerColor,
        glassContentColor = tint,
        glass = glass,
    ) {
        if (loading) {
            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
        } else {
            if (leadingIcon != null) {
                Icon(leadingIcon, contentDescription = null, modifier = Modifier.size(iconSize))
                Spacer(Modifier.width(8.dp))
            }
            Text(text = text, style = textStyle, maxLines = 1)
        }
    }
}
