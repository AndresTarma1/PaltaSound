package example.nucleus.ui.components.common

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Compact action for rows and artwork, sharing the same icon button implementation. */
@Composable
fun PButtonItemAction(
    onClick: () -> Unit,
    imageVector: ImageVector,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
    iconSize: Dp = 18.dp,
    contentTint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    selected: Boolean = false,
    fallbackContainer: Color? = null,
    fallbackContent: Color = contentTint,
    enabled: Boolean = true,
    interactionSource: MutableInteractionSource? = null,
    glass: PButtonGlass = PButtonGlass.Auto,
) = PButtonIcon(
    onClick = onClick,
    imageVector = imageVector,
    contentDescription = contentDescription,
    modifier = modifier,
    size = size,
    iconSize = iconSize,
    selected = selected,
    contentTint = contentTint,
    fallbackContainer = fallbackContainer ?: Color.Transparent,
    fallbackContent = fallbackContent,
    enabled = enabled,
    interactionSource = interactionSource,
    showFocusRing = false,
    glass = glass,
)
