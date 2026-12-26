@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package example.nucleus.ui.components.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RichTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.ToggleButtonShapes
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import example.nucleus.generated.resources.Res
import example.nucleus.generated.resources.autoplay
import example.nucleus.generated.resources.autoplay_short
import example.nucleus.generated.resources.autoplay_state_off
import example.nucleus.generated.resources.autoplay_state_on
import example.nucleus.generated.resources.autoplay_subtitle
import example.nucleus.ui.themes.AppShapes
import org.jetbrains.compose.resources.stringResource

/**
 * Toggle de reproducción automática para las cabeceras de cola.
 *
 * Sustituye al icono AutoMotion suelto (sin significado claro ni ayuda) por
 * una píldora con el icono estándar de Ajustes (`Autorenew`), etiqueta visible
 * y estado seleccionado; el tooltip explica qué hace y en qué estado está.
 * La etiqueta corta ("Auto") cabe siempre junto al título de la cola; el
 * nombre completo vive en el tooltip y en la descripción accesible.
 */
@Composable
internal fun AutoplayToggleButton(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val autoplayLabel = stringResource(Res.string.autoplay)
    val stateLabel = stringResource(
        if (checked) Res.string.autoplay_state_on else Res.string.autoplay_state_off,
    )

    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(
            positioning = TooltipAnchorPosition.Above,
            spacingBetweenTooltipAndAnchor = 8.dp,
        ),
        state = rememberTooltipState(),
        modifier = modifier,
        tooltip = {
            RichTooltip(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = autoplayLabel,
                            style = MaterialTheme.typography.titleSmallEmphasized,
                            color = colorScheme.onSurface,
                        )
                        Text(
                            text = stateLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (checked) colorScheme.primary else colorScheme.onSurfaceVariant,
                        )
                    }
                },
                text = {
                    Text(
                        text = stringResource(Res.string.autoplay_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                    )
                },
            )
        },
    ) {
        ToggleButton(
            checked = checked,
            onCheckedChange = onCheckedChange,
            shapes = ToggleButtonShapes(
                shape = AppShapes.control,
                pressedShape = AppShapes.control,
                checkedShape = AppShapes.control,
            ),
            colors = ToggleButtonDefaults.colors(
                containerColor = colorScheme.surfaceVariant.copy(alpha = 0.55f),
                contentColor = colorScheme.onSurfaceVariant,
                checkedContainerColor = colorScheme.primaryContainer,
                checkedContentColor = colorScheme.onPrimaryContainer,
            ),
            elevation = null,
            border = null,
            contentPadding = PaddingValues(horizontal = 12.dp),
            modifier = Modifier
                .height(40.dp)
                .semantics { contentDescription = autoplayLabel }
                .pointerHoverIcon(PointerIcon.Hand),
        ) {
            Icon(
                imageVector = Icons.Rounded.Autorenew,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = stringResource(Res.string.autoplay_short),
                style = MaterialTheme.typography.labelLargeEmphasized,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
