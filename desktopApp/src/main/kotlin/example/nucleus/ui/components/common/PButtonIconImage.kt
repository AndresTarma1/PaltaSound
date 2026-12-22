package example.nucleus.ui.components.common

import androidx.compose.foundation.layout.size
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import example.nucleus.ui.components.glass.LocalRailHaze
import example.nucleus.ui.components.glass.LocalContentHaze

/** Icon convenience API. Rendering, interaction and Glass policy live in PButtons. */
@Composable
fun PButtonIcon(
    onClick: () -> Unit,
    imageVector: ImageVector,
    contentDescription: String?,
    tooltip: String? = contentDescription,
    hazeState: HazeState? = LocalRailHaze.current ?: LocalContentHaze.current,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    selectedTint: Color = MaterialTheme.colorScheme.primary,
    contentTint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
    size: Dp = 40.dp,
    iconSize: Dp = 22.dp,
    blurDp: Float? = null,
    baseAlpha: Float? = null,
    specular: Float? = null,
    refraction: Float? = null,
    enabled: Boolean = true,
    interactionSource: MutableInteractionSource? = null,
    showFocusRing: Boolean = true,
    glass: PButtonGlass = PButtonGlass.Auto,
    fallbackContainer: Color = Color.Transparent,
    fallbackContent: Color = contentTint,
) {
    val tint = if (selected) selectedTint else if (glass.isActive(hazeState)) contentTint else fallbackContent
    PButtonIcon(
        onClick = onClick,
        modifier = modifier.size(size),
        enabled = enabled,
        interactionSource = interactionSource,
        showFocusRing = showFocusRing,
        colors = IconButtonDefaults.iconButtonColors(
            containerColor = fallbackContainer,
            contentColor = tint,
        ),
        hazeState = hazeState,
        glass = glass,
        selected = selected,
        glassContainerColor = containerColor,
        glassContentColor = tint,
        blurDp = blurDp,
        baseAlpha = baseAlpha,
        specular = specular,
        refraction = refraction,
        tooltip = tooltip,
    ) {
        Icon(imageVector, contentDescription, modifier = Modifier.size(iconSize))
    }
}
