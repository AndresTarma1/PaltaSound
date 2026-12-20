@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package example.nucleus.ui.components.player

import example.nucleus.ui.components.common.PButtonIcon

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.lerp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import example.nucleus.models.MediaMetadata
import example.nucleus.ui.components.formatClock
import example.nucleus.ui.components.player.LiveBadge
import example.nucleus.ui.components.images.MusicPlayerImage
import example.nucleus.ui.components.images.PlaceholderType
import example.nucleus.ui.components.song.DownloadIndicator
import example.nucleus.ui.components.skeletons.AnimatedEqualizer
import example.nucleus.ui.components.context.SongContextMenuPopup
import example.nucleus.ui.helpers.rememberSongDownloadState
import example.nucleus.ui.themes.LocalDimens
import example.nucleus.ui.themes.contentSpring
import example.nucleus.ui.themes.expressiveColorDuration
import example.nucleus.ui.themes.expressiveFadeTween
import example.nucleus.ui.themes.expressiveSpring
import example.nucleus.ui.themes.interactionSpring
import example.nucleus.ui.themes.mediaItemTitle
import example.nucleus.ui.themes.rememberUiSpring
import example.nucleus.ui.themes.rememberUiTween
import example.nucleus.utils.LocalDownloadViewModel
import com.metrolist.innertube.models.Album
import com.metrolist.innertube.models.Artist
import com.metrolist.innertube.models.SongItem
import example.nucleus.generated.resources.Res
import example.nucleus.generated.resources.*
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.jewel.foundation.modifier.onHover

/**
 * Fila de la cola con el lenguaje de Material 3 Expressive:
 *
 *  - **Shape morphing**: el contenedor abre sus esquinas con el estado (reposo →
 *    hover → arrastre) en vez de cambiar de forma de golpe. Es la firma de M3E.
 *  - **Tipografía en movimiento**: la fila activa crece en tamaño y peso (eje
 *    variable de la fuente) conducida por un solo spring que también anima el
 *    color, para que el énfasis se lea como un gesto continuo.
 *  - **Actual expresiva**: fondo `primaryContainer` redondeado (24dp), sin borde;
 *    el resto de filas solo se tintan en hover/arrastre.
 *  - **Física sin rebote**: todos los specs salen de [rememberUiSpring] /
 *    [rememberUiTween] para que "reduce motion" los apague de una vez.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun QueueItem(
    song: MediaMetadata,
    isCurrent: Boolean,
    isPlaying: Boolean = false,
    queueLocked: Boolean = false,
    isDragging: Boolean = false,
    dragModifier: Modifier = Modifier,
    onClick: () -> Unit,
    onRemove: () -> Unit,
    onPlayNext: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    positionNumber: Int? = null,
) {
    val downloadViewModel = LocalDownloadViewModel.current
    val downloadState by rememberSongDownloadState(song.id, downloadViewModel)

    var isHovered by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }

    // Al soltar, el gesto de arrastre se queda con los eventos de puntero y el
    // Exit de hover nunca llega: sin esto la fila conserva fondo, esquinas y
    // botones de hover en su nueva posición.
    var wasDragging by remember { mutableStateOf(isDragging) }
    LaunchedEffect(isDragging) {
        if (wasDragging && !isDragging) isHovered = false
        wasDragging = isDragging
    }

    val colorScheme = MaterialTheme.colorScheme
    val itemCorner = LocalDimens.current.itemCorner

    // Contenedor que se morphing con el estado: reposo usa el radio base del
    // layout activo, hover lo abre un paso y el arrastre lo abre del todo.
    val corner by animateDpAsState(
        targetValue = when {
            isDragging -> (itemCorner * 2.2f).coerceAtMost(28.dp)
            isCurrent -> 24.dp
            isHovered -> itemCorner * 1.5f
            else -> itemCorner
        },
        animationSpec = rememberUiSpring { interactionSpring() },
        label = "queueItemCorner",
    )
    val itemShape = RoundedCornerShape(corner)

    // La carátula acompaña al contenedor: también abre su radio al pasar el ratón.
    val artCorner by animateDpAsState(
        targetValue = if (isHovered && !isDragging) itemCorner * 1.4f else itemCorner,
        animationSpec = rememberUiSpring { interactionSpring() },
        label = "queueItemArtCorner",
    )
    val artShape = RoundedCornerShape(artCorner)

    // "Agarrar" una fila la levanta: sombra + micro-escala con spring crítico.
    val lift by animateDpAsState(
        targetValue = if (isDragging) 8.dp else 0.dp,
        animationSpec = rememberUiSpring { expressiveSpring() },
        label = "queueItemLift",
    )
    val grabScale by animateFloatAsState(
        targetValue = if (isDragging) 1.02f else 1f,
        animationSpec = rememberUiSpring { interactionSpring() },
        label = "queueItemGrabScale",
    )

    // Tono y alpha van SEPARADOS a proposito. Animar el color completo desde
    // Color.Transparent (negro con alpha 0) hacia el color Material hace que el
    // lerp RGB cruce por un velo oscuro translucido: el hover "pasaba de oscuro
    // y luego a color". Manteniendo el tono estable y animando solo el alpha,
    // el hover aparece directamente con su color final.
    val containerHue by animateColorAsState(
        targetValue = when { isCurrent -> colorScheme.primaryContainer; else -> colorScheme.surfaceContainerHighest }.copy(alpha = 1f),
        animationSpec = rememberUiTween(durationMillis = expressiveColorDuration),
        label = "queueItemHue",
    )
    val containerAlpha by animateFloatAsState(
        targetValue = when {
            isDragging -> 0.95f
            isCurrent -> 0.55f
            isHovered -> 0.5f
            else -> 0f
        },
        animationSpec = rememberUiTween(durationMillis = expressiveColorDuration),
        label = "queueItemAlpha",
    )
    val containerBg = containerHue.copy(alpha = containerAlpha)

    // Eje variable de la fuente: la fila activa crece en tamaño y peso. Un solo
    // spring conduce tipo y color para que el énfasis sea un gesto continuo.
    val emphasis by animateFloatAsState(
        targetValue = if (isCurrent) 1f else 0f,
        animationSpec = rememberUiSpring { contentSpring() },
        label = "queueItemEmphasis",
    )
    val titleStyle = lerp(
        MaterialTheme.typography.mediaItemTitle,
        MaterialTheme.typography.titleMediumEmphasized.copy(fontWeight = FontWeight.Bold),
        emphasis,
    )
    val titleColor = lerp(colorScheme.onSurface, colorScheme.primary, emphasis)
    val numberColor = lerp(
        colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
        colorScheme.primary,
        emphasis,
    )
    val durationColor = lerp(
        colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
        colorScheme.primary.copy(alpha = 0.9f),
        emphasis,
    )
    val artistsColor = lerp(
        colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
        colorScheme.onSurfaceVariant.copy(alpha = 0.95f),
        emphasis,
    )

    val handleWidth by animateDpAsState(
        targetValue = if (!queueLocked) 24.dp else 0.dp, // 16 + 8
        animationSpec = rememberUiSpring { expressiveSpring() },
        label = "dragHandleWidth",
    )
    val handleAlpha by animateFloatAsState(
        targetValue = if (isHovered || isDragging) 1f else 0f,
        animationSpec = rememberUiTween(),
        label = "dragHandleAlpha",
    )
    val artScale by animateFloatAsState(
        targetValue = if (isHovered && !isDragging && !isCurrent) 1.05f else 1f,
        animationSpec = rememberUiSpring { interactionSpring() },
        label = "queueArtScale",
    )

    Surface(
        color = containerBg,
        shape = itemShape,
        shadowElevation = lift,
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = grabScale
                scaleY = grabScale
            }
            .clickable(onClick = onClick)
            .onPointerEvent(PointerEventType.Press) { event ->
                if (event.buttons.isSecondaryPressed) {
                    showMenu = true
                }
            }
            .onHover { isHovered = it }
            .pointerHoverIcon(if (isDragging) PointerIcon.Crosshair else PointerIcon.Hand),
    ) {
        Row(
            modifier = Modifier.padding(start = 10.dp, end = 10.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Número de posición en la cola (solo cuando el llamador lo provee).
            if (positionNumber != null) {
                Text(
                    text = "%02d".format(positionNumber),
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFeatureSettings = "tnum",
                        fontWeight = FontWeight.Bold,
                    ),
                    color = numberColor,
                    maxLines = 1,
                    modifier = Modifier.width(30.dp),
                )
            }

            // Agarradero de arrastre: espacio reservado que se revela en hover.
            Box(
                modifier = Modifier
                    .width(handleWidth)
                    .height(40.dp)
                    .then(if (!queueLocked) dragModifier else Modifier),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.DragIndicator,
                    contentDescription = null,
                    tint = if (isDragging) colorScheme.primary else colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(16.dp)
                        .alpha(handleAlpha),
                )
            }

            Box(
                modifier = Modifier
                    .size(46.dp)
                    .graphicsLayer {
                        scaleX = artScale
                        scaleY = artScale
                    }
                    .clip(artShape),
            ) {
                MusicPlayerImage(
                    url = song.thumbnailUrl,
                    contentDescription = song.title,
                    modifier = Modifier.fillMaxSize(),
                    shape = artShape,
                    isLowRes = true,
                    placeholderType = PlaceholderType.SONG,
                    iconSize = 20.dp,
                    contentScale = ContentScale.Crop,
                )

                if (isCurrent) {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(Color.Black.copy(alpha = 0.45f), shape = artShape),
                    ) {
                        AnimatedEqualizer(
                            isPlaying = isPlaying,
                            modifier = Modifier.size(18.dp).align(Alignment.Center),
                        )
                    }
                } else if (isHovered && !isDragging) {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(Color.Black.copy(alpha = 0.35f), shape = artShape),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = stringResource(Res.string.play_item),
                            tint = Color.White,
                            modifier = Modifier.size(22.dp).align(Alignment.Center),
                        )
                    }
                }
            }

            // Información: Título y Artistas
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = song.title,
                    style = titleStyle,
                    color = titleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = song.artists.joinToString(", ") { it.name }.ifEmpty { "—" },
                    style = MaterialTheme.typography.bodySmall,
                    color = artistsColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            // Estado de descarga
            DownloadIndicator(state = downloadState)

            // Duración + botón de eliminar en hover
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (song.isLive) {
                    LiveBadge(compact = true)
                } else if (song.duration > 0) {
                    Text(
                        text = formatClock(song.duration * 1000L),
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFeatureSettings = "tnum",
                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                        ),
                        color = durationColor,
                    )
                }

                if (onPlayNext != null && !isCurrent && !queueLocked) {
                    Box(
                        modifier = Modifier.size(30.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        androidx.compose.animation.AnimatedVisibility(
                            visible = isHovered && !isDragging,
                            enter = scaleIn(
                                animationSpec = rememberUiSpring { interactionSpring() },
                            ) + fadeIn(expressiveFadeTween()),
                            exit = scaleOut(
                                animationSpec = rememberUiSpring { interactionSpring() },
                            ) + fadeOut(expressiveFadeTween()),
                        ) {
                            PButtonIcon(
                                onClick = onPlayNext,
                                modifier = Modifier.size(28.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.PlaylistPlay,
                                    contentDescription = stringResource(Res.string.context_play_next),
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                }

                Box(
                    modifier = Modifier.size(30.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    // El botón entra con física (escala + fundido) en vez de
                    // aparecer de golpe: la fila no baila porque el hueco de
                    // 30dp ya está reservado. Va cualificado porque el scope
                    // Row exterior provee otra extensión con el mismo nombre.
                    androidx.compose.animation.AnimatedVisibility(
                        visible = isHovered && !isDragging,
                        enter = scaleIn(
                            animationSpec = rememberUiSpring { interactionSpring() },
                        ) + fadeIn(expressiveFadeTween()),
                        exit = scaleOut(
                            animationSpec = rememberUiSpring { interactionSpring() },
                        ) + fadeOut(expressiveFadeTween()),
                    ) {
                        PButtonIcon(
                            onClick = onRemove,
                            modifier = Modifier.size(28.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = stringResource(Res.string.remove_from_queue),
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
        }

        SongContextMenuPopup(
            expanded = showMenu,
            onDismiss = { showMenu = false },
            song = song.toSongItem(),
        )
    }
}

internal fun MediaMetadata.toSongItem(): SongItem = SongItem(
    id = id,
    title = title,
    artists = artists.map { Artist(name = it.name, id = it.id) },
    album = album?.let { Album(name = it.title, id = it.id) },
    duration = duration.takeIf { it > 0 },
    thumbnail = thumbnailUrl.orEmpty(),
    explicit = explicit
)
