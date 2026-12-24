package example.nucleus.ui.screens.shared

import example.nucleus.ui.components.common.PButtonIconTonal
import example.nucleus.ui.components.common.PButtonIcon
import example.nucleus.ui.components.common.PButtonPill

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlexBox
import androidx.compose.foundation.layout.FlexAlignItems
import androidx.compose.foundation.layout.FlexDirection
import androidx.compose.foundation.layout.FlexJustifyContent
import androidx.compose.foundation.layout.FlexWrap
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.glass.hazeGlass
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import example.nucleus.generated.resources.Res
import example.nucleus.generated.resources.play_item
import example.nucleus.ui.components.artwork.rememberArtworkColors
import example.nucleus.ui.components.glass.LocalContentHaze
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.ToggleButtonShapes
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.LocalContentColor
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.role
import example.nucleus.ui.components.glass.LocalLiquidGlass
import example.nucleus.ui.components.glass.LocalRailHaze
import example.nucleus.ui.components.glass.rememberLiquidGlassControlStyle
import example.nucleus.ui.components.glass.rememberLiquidGlassStyle
import example.nucleus.ui.themes.AppShapes
import example.nucleus.ui.themes.ctaLabel
import example.nucleus.ui.themes.expressiveFadeTween
import example.nucleus.ui.themes.mediaItemTitle
import example.nucleus.ui.utils.circleAwareShape
import example.nucleus.utils.LocalAnimationsEnabled
import org.jetbrains.compose.resources.stringResource

/**
 * Side for collection hero icon buttons (like / download / shuffle).
 * Sized to fit the narrow playlist/album side column (~280–320 dp) without clipping.
 */
val CollectionHeroActionSize: Dp = 48.dp

/** Ancho compartido de la columna hero en layout wide (playlist / álbum). */
val CollectionWideHeroWidth: Dp = 300.dp

/** Cover compartido en layout wide. */
val CollectionWideCoverSize: Dp = 240.dp

/** Cover compartido en layout compacto. */
val CollectionCompactCoverSize: Dp = 190.dp

/** Ancho a partir del cual las colecciones usan el layout wide. Se mide sobre el contenido ya recortado por el rail; con ventana mínima de 900dp el valor anterior (980dp) dejaba el layout wide inalcanzable. 720dp = hero 300 + padding 48 + gap 40 + lista mínima ~320. */
val CollectionCompactBreakpoint: Dp = 720.dp

val CollectionWidePaddingStart: Dp = 48.dp
val CollectionWidePaddingTop: Dp = 32.dp
val CollectionWidePaddingBottom: Dp = 16.dp
val CollectionWideGap: Dp = 40.dp

private val CollectionHeroIconSize: Dp = 22.dp
private val CollectionHeroPlayHeight: Dp = 52.dp
private val CollectionHeroPlayMinWidth: Dp = 100.dp
private val CollectionHeroActionGap: Dp = 8.dp

/**
 * Difuminado ambiental que se expande desde la cabecera hacia el resto de la
 * pantalla: resplandor del color vibrante de la portada que se disipa. Sin
 * blur duplicado — es solo degradado. En wide se expande en horizontal (el
 * panel va a la izquierda); en compacto, en vertical desde arriba.
 */
@Composable
fun CollectionAmbientWash(
    thumbnailUrl: String?,
    horizontal: Boolean,
    modifier: Modifier = Modifier,
) {
    val palette = rememberArtworkColors(thumbnailUrl)
    val glow = palette.vibrant
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val peak = if (isDark) 0.32f else 0.22f
    val brush = if (horizontal) {
        Brush.horizontalGradient(
            0.0f to glow.copy(alpha = peak),
            0.55f to glow.copy(alpha = peak * 0.35f),
            1.0f to Color.Transparent,
        )
    } else {
        Brush.verticalGradient(
            0.0f to glow.copy(alpha = peak),
            0.50f to glow.copy(alpha = peak * 0.35f),
            1.0f to Color.Transparent,
        )
    }
    Box(modifier = modifier.background(brush))
}

/**
 * Shared album/playlist hero actions — Play CTA first, then the secondary
 * actions: play · shuffle · like · download (all fit the 300 dp hero column).
 */
private fun enabledDownload(isDownloading: Boolean, isFullyDownloaded: Boolean): Boolean =
    !isDownloading || isFullyDownloaded

@Composable
private fun heroSegmentShape(index: Int, count: Int): ToggleButtonShapes = when {
    count <= 1 || index == 0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
    index == count - 1 -> ButtonGroupDefaults.connectedTrailingButtonShapes()
    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun CollectionHeroActionRow(
    isSaved: Boolean,
    isSaving: Boolean,
    onToggleSave: () -> Unit,
    isLoadingForPlay: Boolean,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    isDownloading: Boolean,
    isFullyDownloaded: Boolean,
    onDownloadClick: () -> Unit,
    modifier: Modifier = Modifier,
    showSave: Boolean = true,
    showDownload: Boolean = true,
) {
    val colorScheme = MaterialTheme.colorScheme
    val playLabel = stringResource(Res.string.play_item)
    val actionCount = 2 + (if (showSave) 1 else 0) + (if (showDownload) 1 else 0)
    val toggleColors = ToggleButtonDefaults.colors(
        containerColor = colorScheme.surfaceVariant.copy(alpha = 0.55f),
        contentColor = colorScheme.onSurfaceVariant,
        checkedContainerColor = colorScheme.primaryContainer,
        checkedContentColor = colorScheme.onPrimaryContainer,
    )

    Surface(
        shape = AppShapes.extraLarge,
        color = Color.Transparent,
        tonalElevation = 0.dp,
        modifier = modifier.widthIn(max = 320.dp),
    ) {
        FlexBox(
            modifier = Modifier.padding(horizontal = 3.dp, vertical = 3.dp),
            config = {
                direction(FlexDirection.Row)
                wrap(FlexWrap.Wrap)
                columnGap(ButtonGroupDefaults.ConnectedSpaceBetween)
                rowGap(2.dp)
            },
        ) {
            var index = 0
            ToggleButton(
                checked = true,
                onCheckedChange = { if (!isLoadingForPlay) onPlay() },
                shapes = heroSegmentShape(index, actionCount),
                colors = toggleColors,
                elevation = null,
                border = null,
                enabled = !isLoadingForPlay,
                contentPadding = PaddingValues(horizontal = 14.dp),
                modifier = Modifier
                    .height(40.dp)
                    .semantics { role = Role.Button }
                    .pointerHoverIcon(PointerIcon.Hand),
            ) {
                if (isLoadingForPlay) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = LocalContentColor.current,
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = playLabel,
                    style = MaterialTheme.typography.labelLargeEmphasized,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            index++

            ToggleButton(
                checked = false,
                onCheckedChange = { if (!isLoadingForPlay) onShuffle() },
                shapes = heroSegmentShape(index, actionCount),
                colors = toggleColors,
                elevation = null,
                border = null,
                enabled = !isLoadingForPlay,
                contentPadding = PaddingValues(0.dp),
                modifier = Modifier
                    .width(48.dp)
                    .height(40.dp)
                    .semantics { role = Role.Button }
                    .pointerHoverIcon(PointerIcon.Hand),
            ) {
                Icon(Icons.Default.Shuffle, null, modifier = Modifier.size(22.dp))
            }
            index++

            if (showSave) {
                ToggleButton(
                    checked = isSaved,
                    onCheckedChange = { if (!isSaving) onToggleSave() },
                    shapes = heroSegmentShape(index, actionCount),
                    colors = toggleColors,
                    elevation = null,
                    border = null,
                    enabled = !isSaving,
                    contentPadding = PaddingValues(0.dp),
                    modifier = Modifier
                        .width(48.dp)
                        .height(40.dp)
                        .semantics { role = Role.Button }
                        .pointerHoverIcon(PointerIcon.Hand),
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = LocalContentColor.current,
                        )
                    } else {
                        Icon(
                            if (isSaved) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                            null,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
                index++
            }

            if (showDownload) {
                ToggleButton(
                    checked = isFullyDownloaded,
                    onCheckedChange = { if (enabledDownload(isDownloading, isFullyDownloaded)) onDownloadClick() },
                    shapes = heroSegmentShape(index, actionCount),
                    colors = toggleColors,
                    elevation = null,
                    border = null,
                    enabled = enabledDownload(isDownloading, isFullyDownloaded),
                    contentPadding = PaddingValues(0.dp),
                    modifier = Modifier
                        .width(48.dp)
                        .height(40.dp)
                        .semantics { role = Role.Button }
                        .pointerHoverIcon(PointerIcon.Hand),
                ) {
                    if (isDownloading && !isFullyDownloaded) {
                        CircularWavyProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    } else {
                        Icon(
                            if (isFullyDownloaded) Icons.Default.DownloadDone else Icons.Default.Download,
                            null,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
                index++
            }
        }
    }}

@Composable
fun CollectionHeroPlayButton(
    isLoading: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    PButtonPill(
        onClick = { if (!isLoading) onClick() },
        text = stringResource(Res.string.play_item),
        leadingIcon = if (isLoading) null else Icons.Default.PlayArrow,
        selected = true,
        enabled = !isLoading,
        loading = isLoading,
        contentTint = MaterialTheme.colorScheme.primary,
        iconSize = 24.dp,
        textStyle = MaterialTheme.typography.ctaLabel,
        modifier = modifier
            .height(CollectionHeroPlayHeight)
            .defaultMinSize(minWidth = CollectionHeroPlayMinWidth, minHeight = CollectionHeroPlayHeight),
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun CollectionHeroIconButton(
    onClick: () -> Unit,
    icon: ImageVector,
    active: Boolean,
    isLoading: Boolean,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    useWavyProgress: Boolean = false,
    size: Dp = CollectionHeroActionSize,
) {
    val useGlass = LocalLiquidGlass.current
    val hazeState = LocalRailHaze.current ?: LocalContentHaze.current
    val colorScheme = MaterialTheme.colorScheme
    val clickable = enabled || isLoading


    val containerColor = if (active) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val contentColor = if (active) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurface
    }

    PButtonIconTonal(
        selected = active,
        hazeState = hazeState,
        onClick = onClick,
        enabled = enabled && !isLoading,
        modifier = modifier
            .size(size)
            .pointerHoverIcon(
                if (enabled && !isLoading) PointerIcon.Hand else PointerIcon.Default,
            ),
        colors = IconButtonDefaults.filledTonalIconButtonColors(
            containerColor = containerColor,
            contentColor = contentColor,
            disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            disabledContentColor = contentColor.copy(alpha = 0.38f),
        ),
    ) {
        CollectionHeroIconContent(
            isLoading = isLoading,
            useWavyProgress = useWavyProgress,
            icon = icon,
            contentColor = contentColor,
        )
    }
}

@Composable
private fun CollectionHeroIconContent(
    isLoading: Boolean,
    useWavyProgress: Boolean,
    icon: ImageVector,
    contentColor: androidx.compose.ui.graphics.Color,
) {
    val animationsEnabled = LocalAnimationsEnabled.current
    Crossfade(
        targetState = isLoading,
        animationSpec = if (animationsEnabled) expressiveFadeTween() else snap(),
        label = "collection_hero_icon",
    ) { loading ->
        if (loading) {
            if (useWavyProgress) {
                CircularWavyProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    color = MaterialTheme.colorScheme.primary,
                )
            } else {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp,
                    color = contentColor,
                )
            }
        } else {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(CollectionHeroIconSize),
            )
        }
    }
}


/**
 * Cabecera de la lista de canciones de una colección: contador a la izquierda
 * y acciones opcionales (p. ej. el botón de orden de Playlist) a la derecha.
 * Sustituye al botón de orden suelto para alinear la toolbar con la lista.
 */
@Composable
fun CollectionListHeader(
    songCountText: String?,
    modifier: Modifier = Modifier,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = songCountText.orEmpty(),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            content = trailing,
        )
    }
}


/**
 * Descripción de la colección bajo el título (álbum/playlist). Se recorta a
 * 4 líneas para no empujar las acciones fuera del hero.
 */
@Composable
fun CollectionDescription(
    text: String?,
    modifier: Modifier = Modifier,
) {
    if (text.isNullOrBlank()) return
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        maxLines = 4,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
    )
}

/**
 * Compact sticky chrome for playlist/album when the hero scrolls away.
 * Tonal download + primary play — same language as [CollectionHeroActionRow].
 */
@Composable
fun CollectionStickyHeaderBar(
    title: String,
    onPlayClick: () -> Unit,
    playContentDescription: String,
    modifier: Modifier = Modifier,
) {
    val useStickyGlass = LocalLiquidGlass.current
    val stickyHaze = LocalRailHaze.current ?: LocalContentHaze.current
    val stickyBarStyle = if (useStickyGlass && stickyHaze != null) {
        rememberLiquidGlassStyle(
            shape = RoundedCornerShape(0.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        )
    } else null

    if (useStickyGlass && stickyHaze != null) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .hazeGlass(
                    input = HazeInput.Sources(stickyHaze),
                    style = stickyBarStyle!!,
                ),
        ) {
            CollectionStickyHeaderRow(
                title = title,
                onPlayClick = onPlayClick,
                playContentDescription = playContentDescription,
                hazeState = stickyHaze,
            )
        }
        return
    }

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.92f),
        tonalElevation = 2.dp,
        shadowElevation = 0.dp,
        modifier = modifier.fillMaxWidth(),
    ) {
        CollectionStickyHeaderRow(
            title = title,
            onPlayClick = onPlayClick,
            playContentDescription = playContentDescription,
            hazeState = null,
        )
    }
}

@Composable
private fun CollectionStickyHeaderRow(
    title: String,
    onPlayClick: () -> Unit,
    playContentDescription: String,
    hazeState: HazeState?,
    modifier: Modifier = Modifier,
) {
    Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 56.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.mediaItemTitle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )

            if (hazeState != null) {
                PButtonIcon(
                    onClick = onPlayClick,
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = playContentDescription,
                    hazeState = hazeState,
                    selected = true,
                    size = CollectionHeroActionSize,
                    iconSize = 22.dp,
                )
            } else {
                PButtonIconTonal(
                    onClick = onPlayClick,
                    modifier = Modifier
                        .size(CollectionHeroActionSize)
                        .pointerHoverIcon(PointerIcon.Hand),
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ),
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = playContentDescription,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
    }
