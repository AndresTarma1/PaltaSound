@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
package example.nucleus.ui.components.common

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.material3.*
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.RoundedCornerShape
import example.nucleus.ui.themes.AppShapes
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.glass.hazeGlass
import example.nucleus.ui.components.glass.*
import dev.chrisbanes.haze.glass.GlassMemberTransition

/** Auto follows the app preference; On still falls back to Material without a Haze source. */
enum class PButtonGlass { Auto, On, Off }

@Composable
internal fun PButtonGlass.isActive(hazeState: HazeState?): Boolean =
    hazeState != null && when (this) {
        PButtonGlass.Auto -> LocalLiquidGlass.current
        PButtonGlass.On -> true
        PButtonGlass.Off -> false
    }

@Composable
private fun iconButtonContainer(
    onClick: () -> Unit,
    modifier: Modifier,
    enabled: Boolean,
    useGlass: Boolean,
    hazeState: HazeState?,
    shape: RoundedCornerShape,
    selected: Boolean,
    interaction: MutableInteractionSource,
    glassContainerColor: Color,
    materialContainer: Color,
    materialContent: Color,
    border: BorderStroke?,
    blurDp: Float?,
    baseAlpha: Float?,
    specular: Float?,
    refraction: Float?,
    tooltip: String? = null,
    showFocusRing: Boolean = true,
    content: @Composable () -> Unit,
) {
    // Default 40dp first so caller .size() wins; M3 minimum disabled so 30dp stays 30dp.
    val hovered by interaction.collectIsHoveredAsState()
    val focused by interaction.collectIsFocusedAsState()
    val pressed by interaction.collectIsPressedAsState()
    val isSelected = selected
    val core = Modifier.size(40.dp).clip(shape)
    val glassCore = if (useGlass && hazeState != null) {
        val style = rememberLiquidGlassControlStyle(
            shape = shape,
            selected = selected,
            containerColor = glassContainerColor,
            blurDp = blurDp,
            baseAlpha = baseAlpha,
            specular = specular,
            refraction = refraction,
        )
        core.hazeGlass(
            input = HazeInput.Sources(hazeState),
            style = style,
            interactionSource = interaction,
            expandLayerBounds = false,
            // Transport appears/disappears with playback; don't morph glass on attach.
            memberTransition = GlassMemberTransition.None,
        )
    } else core
    // Sin fondo en foco: tras un clic el botón conserva el foco y ese fondo se leía
    // como "seleccionado" permanente (p. ej. tras cerrar el menú de 3 puntos).
    // El foco se sigue viendo con el borde inferior.
    val buttonModifier = glassCore
        .then(if (!useGlass) Modifier.background(materialContainer, shape) else Modifier)
        // Hover de Material: el IconButton de M3 lo perdía al usar el contenedor propio.
        .then(
            if (!useGlass && enabled && (hovered || pressed)) {
                Modifier.background(materialContent.copy(alpha = if (pressed) 0.14f else 0.10f), shape)
            } else Modifier
        )
        .then(if (!useGlass && border != null) Modifier.border(border, shape) else Modifier)
        .hoverable(interactionSource = interaction, enabled = enabled)
        .clickable(
            interactionSource = interaction,
            indication = null,
            enabled = enabled,
            role = Role.Button,
            onClick = onClick,
        )
        .semantics {
            if (isSelected) this.selected = true
            if (tooltip != null) contentDescription = tooltip
        }
        .focusable(enabled = enabled, interactionSource = interaction)
        .pointerHoverIcon(if (enabled) PointerIcon.Hand else PointerIcon.Default)
    Box(modifier = modifier.then(buttonModifier), contentAlignment = Alignment.Center) {
        if (tooltip != null) {
            // El TooltipBox va DENTRO del botón: envolverlo por fuera rompía el
            // align del caller (el parent data quedaba en el wrapper y el botón
            // caía arriba a la izquierda).
            TooltipBox(
                // El provider antiguo no limita el tooltip al borde de la ventana;
                // los botones del titlebar quedaban con el popup cortado.
                positionProvider = TooltipDefaults.rememberTooltipPositionProvider(
                    positioning = TooltipAnchorPosition.Above,
                ),
                tooltip = { PlainTooltip { Text(tooltip) } },
                state = rememberTooltipState(),
            ) {
                CompositionLocalProvider(LocalContentColor provides materialContent) { content() }
            }
        } else {
            CompositionLocalProvider(LocalContentColor provides materialContent) { content() }
        }
    }
}

@Composable
private fun buttonModifier(
    modifier: Modifier,
    enabled: Boolean,
    glass: Boolean,
    hazeState: HazeState?,
    shape: RoundedCornerShape,
    selected: Boolean,
    interaction: MutableInteractionSource,
    containerColor: Color,
    blurDp: Float? = null,
    baseAlpha: Float? = null,
    specular: Float? = null,
    refraction: Float? = null,
): Modifier {
    val result = if (glass && hazeState != null) {
        val style = rememberLiquidGlassControlStyle(
            shape = shape,
            selected = selected,
            containerColor = containerColor,
            blurDp = blurDp,
            baseAlpha = baseAlpha,
            specular = specular,
            refraction = refraction,
        )
        modifier.hazeGlass(
            input = HazeInput.Sources(hazeState),
            style = style,
            interactionSource = interaction,
            expandLayerBounds = false,
        )
    } else modifier
    return result.pointerHoverIcon(if (enabled) PointerIcon.Hand else PointerIcon.Default)
}

/** Shared Button with centralized Glass selection and Material accessibility. */
@Composable
fun PButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: ButtonColors = ButtonDefaults.buttonColors(),
    elevation: ButtonElevation? = ButtonDefaults.buttonElevation(),
    border: BorderStroke? = null,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    interactionSource: MutableInteractionSource? = null,
    glass: PButtonGlass = PButtonGlass.Auto,
    hazeState: HazeState? = LocalRailHaze.current ?: LocalContentHaze.current,
    selected: Boolean = false,
    glassContainerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
    glassContentColor: Color = MaterialTheme.colorScheme.onSurface,
    content: @Composable RowScope.() -> Unit,
) {
    val shape = AppShapes.control
    val interaction = interactionSource ?: remember { MutableInteractionSource() }
    val useGlass = glass.isActive(hazeState)
    androidx.compose.material3.Button(
        onClick = onClick,
        modifier = buttonModifier(modifier, enabled, useGlass, hazeState, shape, selected, interaction, glassContainerColor),
        enabled = enabled,
        shape = shape,
        colors = if (useGlass) colors.copy(
            containerColor = Color.Transparent,
            disabledContainerColor = Color.Transparent,
            contentColor = glassContentColor,
        ) else colors,
        elevation = if (useGlass) null else elevation,
        border = border,
        contentPadding = contentPadding,
        interactionSource = interaction,
        content = content,
    )
}

/** Shared OutlinedButton with centralized Glass selection and Material accessibility. */
@Composable
fun PButtonOutline(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: ButtonColors = ButtonDefaults.outlinedButtonColors(),
    elevation: ButtonElevation? = null,
    border: BorderStroke? = ButtonDefaults.outlinedButtonBorder(enabled),
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    interactionSource: MutableInteractionSource? = null,
    glass: PButtonGlass = PButtonGlass.Auto,
    hazeState: HazeState? = LocalRailHaze.current ?: LocalContentHaze.current,
    selected: Boolean = false,
    glassContainerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
    glassContentColor: Color = colors.contentColor,
    content: @Composable RowScope.() -> Unit,
) {
    val shape = AppShapes.control
    val interaction = interactionSource ?: remember { MutableInteractionSource() }
    val useGlass = glass.isActive(hazeState)
    androidx.compose.material3.OutlinedButton(
        onClick = onClick,
        modifier = buttonModifier(modifier, enabled, useGlass, hazeState, shape, selected, interaction, glassContainerColor),
        enabled = enabled,
        shape = shape,
        colors = if (useGlass) colors.copy(
            containerColor = Color.Transparent,
            disabledContainerColor = Color.Transparent,
            contentColor = glassContentColor,
        ) else colors,
        elevation = if (useGlass) null else elevation,
        border = border,
        contentPadding = contentPadding,
        interactionSource = interaction,
        content = content,
    )
}

/** Shared FilledTonalButton with centralized Glass selection and Material accessibility. */
@Composable
fun PButtonTonal(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: ButtonColors = ButtonDefaults.filledTonalButtonColors(),
    elevation: ButtonElevation? = ButtonDefaults.filledTonalButtonElevation(),
    border: BorderStroke? = null,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    interactionSource: MutableInteractionSource? = null,
    glass: PButtonGlass = PButtonGlass.Auto,
    hazeState: HazeState? = LocalRailHaze.current ?: LocalContentHaze.current,
    selected: Boolean = false,
    glassContainerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
    glassContentColor: Color = MaterialTheme.colorScheme.onSurface,
    content: @Composable RowScope.() -> Unit,
) {
    val shape = AppShapes.control
    val interaction = interactionSource ?: remember { MutableInteractionSource() }
    val useGlass = glass.isActive(hazeState)
    androidx.compose.material3.FilledTonalButton(
        onClick = onClick,
        modifier = buttonModifier(modifier, enabled, useGlass, hazeState, shape, selected, interaction, glassContainerColor),
        enabled = enabled,
        shape = shape,
        colors = if (useGlass) colors.copy(
            containerColor = Color.Transparent,
            disabledContainerColor = Color.Transparent,
            contentColor = glassContentColor,
        ) else colors,
        elevation = if (useGlass) null else elevation,
        border = border,
        contentPadding = contentPadding,
        interactionSource = interaction,
        content = content,
    )
}

/** Shared TextButton with centralized Glass selection and Material accessibility. */
@Composable
fun PButtonText(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: ButtonColors = ButtonDefaults.textButtonColors(),
    elevation: ButtonElevation? = null,
    border: BorderStroke? = null,
    contentPadding: PaddingValues = ButtonDefaults.TextButtonContentPadding,
    interactionSource: MutableInteractionSource? = null,
    glass: PButtonGlass = PButtonGlass.Auto,
    hazeState: HazeState? = LocalRailHaze.current ?: LocalContentHaze.current,
    selected: Boolean = false,
    glassContainerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
    glassContentColor: Color = colors.contentColor,
    content: @Composable RowScope.() -> Unit,
) {
    val shape = AppShapes.control
    val interaction = interactionSource ?: remember { MutableInteractionSource() }
    val useGlass = glass.isActive(hazeState)
    androidx.compose.material3.TextButton(
        onClick = onClick,
        modifier = buttonModifier(modifier, enabled, useGlass, hazeState, shape, selected, interaction, glassContainerColor),
        enabled = enabled,
        shape = shape,
        colors = if (useGlass) colors.copy(
            containerColor = Color.Transparent,
            disabledContainerColor = Color.Transparent,
            contentColor = glassContentColor,
        ) else colors,
        elevation = if (useGlass) null else elevation,
        border = border,
        contentPadding = contentPadding,
        interactionSource = interaction,
        content = content,
    )
}

@Composable
fun PButtonIcon(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: IconButtonColors = IconButtonDefaults.iconButtonColors(),
    interactionSource: MutableInteractionSource? = null,
    glass: PButtonGlass = PButtonGlass.Auto,
    hazeState: HazeState? = LocalRailHaze.current ?: LocalContentHaze.current,
    selected: Boolean = false,
    glassContainerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
    glassContentColor: Color = colors.contentColor,
    blurDp: Float? = null,
    baseAlpha: Float? = null,
    specular: Float? = null,
    refraction: Float? = null,
    tooltip: String? = null,
    showFocusRing: Boolean = true,
    content: @Composable () -> Unit,
) {
    val shape = AppShapes.control
    val interaction = interactionSource ?: remember { MutableInteractionSource() }
    val useGlass = glass.isActive(hazeState)
    val materialContainer = (if (enabled) colors.containerColor else colors.disabledContainerColor).let { if (it == Color.Unspecified) Color.Transparent else it }
    val materialContent = (if (enabled) colors.contentColor else colors.disabledContentColor).let { if (it == Color.Unspecified) glassContentColor else it }
    iconButtonContainer(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        useGlass = useGlass,
        hazeState = hazeState,
        shape = shape,
        selected = selected,
        interaction = interaction,
        glassContainerColor = glassContainerColor,
        materialContainer = materialContainer,
        materialContent = materialContent,
        border = null,
        blurDp = blurDp,
        baseAlpha = baseAlpha,
        specular = specular,
        refraction = refraction,
        tooltip = tooltip,
        showFocusRing = showFocusRing,
        content = content,
    )
}

@Composable
fun PButtonIconFilled(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: IconButtonColors = IconButtonDefaults.filledIconButtonColors(),
    interactionSource: MutableInteractionSource? = null,
    glass: PButtonGlass = PButtonGlass.Auto,
    hazeState: HazeState? = LocalRailHaze.current ?: LocalContentHaze.current,
    selected: Boolean = false,
    glassContainerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
    glassContentColor: Color = MaterialTheme.colorScheme.onSurface,
    tooltip: String? = null,
    content: @Composable () -> Unit,
) {
    val shape = AppShapes.control
    val interaction = interactionSource ?: remember { MutableInteractionSource() }
    val useGlass = glass.isActive(hazeState)
    val materialContainer = (if (enabled) colors.containerColor else colors.disabledContainerColor).let { if (it == Color.Unspecified) Color.Transparent else it }
    val materialContent = (if (enabled) colors.contentColor else colors.disabledContentColor).let { if (it == Color.Unspecified) glassContentColor else it }
    iconButtonContainer(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        useGlass = useGlass,
        hazeState = hazeState,
        shape = shape,
        selected = selected,
        interaction = interaction,
        glassContainerColor = glassContainerColor,
        materialContainer = materialContainer,
        materialContent = materialContent,
        border = null,
        blurDp = null,
        baseAlpha = null,
        specular = null,
        refraction = null,
        tooltip = tooltip,
        content = content,
    )
}

@Composable
fun PButtonIconTonal(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: IconButtonColors = IconButtonDefaults.filledTonalIconButtonColors(),
    interactionSource: MutableInteractionSource? = null,
    glass: PButtonGlass = PButtonGlass.Auto,
    hazeState: HazeState? = LocalRailHaze.current ?: LocalContentHaze.current,
    selected: Boolean = false,
    glassContainerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
    glassContentColor: Color = MaterialTheme.colorScheme.onSurface,
    tooltip: String? = null,
    content: @Composable () -> Unit,
) {
    val shape = AppShapes.control
    val interaction = interactionSource ?: remember { MutableInteractionSource() }
    val useGlass = glass.isActive(hazeState)
    val materialContainer = (if (enabled) colors.containerColor else colors.disabledContainerColor).let { if (it == Color.Unspecified) Color.Transparent else it }
    val materialContent = (if (enabled) colors.contentColor else colors.disabledContentColor).let { if (it == Color.Unspecified) glassContentColor else it }
    iconButtonContainer(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        useGlass = useGlass,
        hazeState = hazeState,
        shape = shape,
        selected = selected,
        interaction = interaction,
        glassContainerColor = glassContainerColor,
        materialContainer = materialContainer,
        materialContent = materialContent,
        border = null,
        blurDp = null,
        baseAlpha = null,
        specular = null,
        refraction = null,
        tooltip = tooltip,
        content = content,
    )
}

@Composable
fun PButtonIconOutline(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: IconButtonColors = IconButtonDefaults.outlinedIconButtonColors(),
    border: BorderStroke? = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    interactionSource: MutableInteractionSource? = null,
    glass: PButtonGlass = PButtonGlass.Auto,
    hazeState: HazeState? = LocalRailHaze.current ?: LocalContentHaze.current,
    selected: Boolean = false,
    glassContainerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
    glassContentColor: Color = colors.contentColor,
    tooltip: String? = null,
    content: @Composable () -> Unit,
) {
    val shape = AppShapes.control
    val interaction = interactionSource ?: remember { MutableInteractionSource() }
    val useGlass = glass.isActive(hazeState)
    val materialContainer = (if (enabled) colors.containerColor else colors.disabledContainerColor).let { if (it == Color.Unspecified) Color.Transparent else it }
    val materialContent = (if (enabled) colors.contentColor else colors.disabledContentColor).let { if (it == Color.Unspecified) glassContentColor else it }
    iconButtonContainer(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        useGlass = useGlass,
        hazeState = hazeState,
        shape = shape,
        selected = selected,
        interaction = interaction,
        glassContainerColor = glassContainerColor,
        materialContainer = materialContainer,
        materialContent = materialContent,
        border = border,
        blurDp = null,
        baseAlpha = null,
        specular = null,
        refraction = null,
        tooltip = tooltip,
        content = content,
    )
}

@Composable
fun PButtonToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: ToggleButtonColors = ToggleButtonDefaults.colors(),
    interactionSource: MutableInteractionSource? = null,
    glass: PButtonGlass = PButtonGlass.Auto,
    hazeState: HazeState? = LocalRailHaze.current ?: LocalContentHaze.current,
    contentPadding: PaddingValues = ToggleButtonDefaults.contentPaddingFor(ToggleButtonDefaults.size, hasStartIcon = false),
    content: @Composable RowScope.() -> Unit,
) {
    val shape = AppShapes.control
    val interaction = interactionSource ?: remember { MutableInteractionSource() }
    val useGlass = glass.isActive(hazeState)
    ToggleButton(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = buttonModifier(modifier, enabled, useGlass, hazeState, shape, checked, interaction,
            MaterialTheme.colorScheme.surfaceContainer),
        enabled = enabled,
        shapes = ToggleButtonShapes(shape = shape, pressedShape = shape, checkedShape = shape),
        colors = if (useGlass) colors.copy(
            containerColor = Color.Transparent,
            checkedContainerColor = Color.Transparent,
            disabledContainerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onSurface,
            checkedContentColor = MaterialTheme.colorScheme.primary,
        ) else colors,
        elevation = if (useGlass) null else ToggleButtonDefaults.elevation(),
        contentPadding = contentPadding,
        interactionSource = interaction,
        content = content,
    )
}

@Composable
fun PButtonFab(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = FloatingActionButtonDefaults.containerColor,
    contentColor: Color = contentColorFor(containerColor),
    interactionSource: MutableInteractionSource? = null,
    glass: PButtonGlass = PButtonGlass.Auto,
    hazeState: HazeState? = LocalRailHaze.current ?: LocalContentHaze.current,
    selected: Boolean = false,
    content: @Composable () -> Unit,
) {
    val shape = AppShapes.control
    val interaction = interactionSource ?: remember { MutableInteractionSource() }
    val useGlass = glass.isActive(hazeState)
    FloatingActionButton(
        onClick = onClick,
        modifier = buttonModifier(modifier, true, useGlass, hazeState, shape, selected, interaction, containerColor),
        shape = shape,
        containerColor = if (useGlass) Color.Transparent else containerColor,
        contentColor = if (useGlass) MaterialTheme.colorScheme.onSurface else contentColor,
        elevation = if (useGlass) FloatingActionButtonDefaults.elevation(0.dp, 0.dp, 0.dp, 0.dp)
            else FloatingActionButtonDefaults.elevation(),
        interactionSource = interaction,
        content = content,
    )
}
