@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalComposeUiApi::class)

package example.nucleus.ui.components.player

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import example.nucleus.innertube.models.MediaInfo
import example.nucleus.models.MediaMetadata
import example.nucleus.navigation.ScreenConfig
import example.nucleus.platform.Platform
import example.nucleus.ui.components.artwork.rememberArtworkColors
import example.nucleus.ui.themes.LocalTitleBarOverlayInset
import example.nucleus.ui.themes.expressiveLayoutTween
import example.nucleus.utils.LocalAnimationsEnabled
import example.nucleus.utils.LocalUserPreferences
import example.nucleus.viewmodels.PlayerUiState
import example.nucleus.viewmodels.SongVideoViewModel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import org.jetbrains.jewel.foundation.modifier.onHover
import org.koin.compose.koinInject
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Variante "Canvas fullScreen":
 * - Portada: Canvas 1:1 centrado a toda altura con un halo estático que funde
 *   ambos bordes (por dentro y por fuera) hacia el fondo, y un dock inferior
 *   centrado con detalles, progreso y transporte. Con vídeo integrado, el vídeo
 *   ocupa toda la ventana.
 * - Letras/Cola/Info: el Canvas (o vídeo) se desliza al lateral izquierdo y su
 *   borde derecho se funde hacia fuera; el contenido normal va a la derecha.
 * El cambio de pestaña anima la posición y el tamaño del Canvas, y el fondo es
 * estático, sin repetir el Canvas ni usar el ambiente animado.
 */
@Composable
internal fun NowPlayingCanvasFullscreenBody(
    state: PlayerUiState,
    song: MediaMetadata,
    lyrics: String?,
    mediaInfo: MediaInfo?,
    selectedTab: NowPlayingTab,
    onNavigate: ((ScreenConfig) -> Unit)?,
    onCollapse: () -> Unit,
    sharedTransitionScope: SharedTransitionScope?,
    animatedVisibilityScope: AnimatedVisibilityScope?,
    autoHide: NowPlayingAutoHide,
    canvasUrl: String?,
    canvasPlaying: Boolean,
) {
    val topInset = LocalTitleBarOverlayInset.current
    val controlsMaxWidth = 430.dp
    val coverDockMaxWidth = 520.dp
    val background = MaterialTheme.colorScheme.background
    val hasPanel = selectedTab.hasPanel
    // El halo/borde del Canvas sale de la paleta de la carátula, no solo del
    // tema dinámico: con colores dinámicos apagados `LocalArtworkColors` viene
    // sin resolver y en modo claro el fade se iba a blanco puro.
    val coverColors = rememberArtworkColors(song.thumbnailUrl)
    val lightBackground = background.luminance() >= 0.5f
    val glowColor = when {
        !coverColors.resolved -> if (lightBackground) lerp(background, Color.Black, 0.55f) else background
        // En claro, el dominante mezclado con blanco se lava; se usa el tono
        // oscuro de la carátula para que el borde se lea como sombra/viñeta.
        lightBackground -> {
            val darkTone = coverColors.darkMuted
                .takeIf { it.luminance() <= 0.42f }
                ?: lerp(coverColors.dominant, Color.Black, 0.55f)
            lerp(background, darkTone, 0.72f)
        }
        else -> lerp(background, coverColors.dominant, 0.55f)
    }
    val videoViewModel: SongVideoViewModel = koinInject()
    val embedded by remember(videoViewModel) { videoViewModel.embedded }.collectAsState(initial = false)
    val embeddedSongId by remember(videoViewModel) {
        videoViewModel.state.map { it.songId }.distinctUntilChanged()
    }.collectAsState(initial = null)
    val preferences = LocalUserPreferences.current
    val songVideoEnabled by remember(preferences) { preferences.songVideoEnabled }
        .collectAsState(initial = true)
    val videoActive = Platform.isWindows && song.isVideoSong && !song.isLive &&
        songVideoEnabled && embedded && embeddedSongId == song.id

    val animationsEnabled = LocalAnimationsEnabled.current
    val motionSpec: FiniteAnimationSpec<Float> = if (animationsEnabled) {
        expressiveLayoutTween()
    } else {
        snap()
    }
    val splitFrac = animateFloatAsState(
        targetValue = if (hasPanel) 1f else 0f,
        animationSpec = motionSpec,
        label = "canvasFullscreenSplit",
    )
    val videoFrac = animateFloatAsState(
        targetValue = if (videoActive) 1f else 0f,
        animationSpec = motionSpec,
        label = "canvasFullscreenVideo",
    )
    val fullscreenVideo = videoActive && !hasPanel
    // Con el Canvas a la izquierda solo hace falta fundir el borde derecho; el
    // izquierdo cae en el borde de la ventana. En el centro se funden ambos.
    val centeredCanvas = !hasPanel && !videoActive
    val leftEdgeFade = if (centeredCanvas) glowColor else null
    val rightEdgeFade = if (fullscreenVideo) null else glowColor

    // Mantiene el último panel montado mientras se desvanece al volver a Portada.
    var lastPanelTab by remember { mutableStateOf(NowPlayingTab.LYRICS) }
    SideEffect { if (hasPanel) lastPanelTab = selectedTab }
    val panelTab = if (hasPanel) selectedTab else lastPanelTab
    val showPanel by remember(hasPanel) {
        derivedStateOf { hasPanel || splitFrac.value > 0.001f }
    }
    val showCoverChrome by remember(hasPanel) {
        derivedStateOf { !hasPanel || splitFrac.value < 0.999f }
    }

    val controlsBlock: @Composable () -> Unit = {
        Column(
            modifier = Modifier
                .widthIn(max = controlsMaxWidth)
                .fillMaxWidth()
                .autoHideChrome(autoHide, sink = 18.dp)
                .onHover { autoHide.chromeHover = it },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            PlayerProgressRow()
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                PlayerTransportRow()
                Spacer(Modifier.width(4.dp))
                PlayerVolumeVertical(
                    trackHeight = 88.dp,
                    onBusyChange = { autoHide.volumePopup = it },
                )
            }
        }
    }

    val detailsContent: @Composable (Modifier, Boolean) -> Unit = { modifier, compact ->
        NowPlayingSongDetails(
            song = song,
            textAlign = TextAlign.Center,
            onNavigate = onNavigate,
            onCollapse = onCollapse,
            compact = compact,
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
        )
    }

    val details: @Composable (Modifier, Boolean) -> Unit = { modifier, compact ->
        detailsContent(
            modifier
                .autoHideChrome(autoHide, sink = 12.dp)
                .onHover { autoHide.chromeHover = it },
            compact,
        )
    }

    val density = LocalDensity.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(background),
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val stageWidthPx = with(density) { maxWidth.toPx() }
            val stageHeightPx = with(density) { maxHeight.toPx() }
            val side = minOf(maxHeight, maxWidth).coerceAtLeast(1.dp)
            val panelWidth = minOf(maxHeight, maxWidth * 0.56f).coerceAtLeast(1.dp)
            val sidePx = min(stageWidthPx, stageHeightPx)
            val panelWidthPx = min(stageHeightPx, stageWidthPx * 0.56f)

            // Fondo estático: el halo sigue al Canvas durante el desplazamiento.
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .drawBehind {
                        val rect = canvasStageRect(
                            split = splitFrac.value,
                            video = videoFrac.value,
                            width = size.width,
                            height = size.height,
                        )
                        drawRect(background)
                        val band = size.width * 0.16f
                        if (rect.left > 0.5f) {
                            val start = (rect.left - band).coerceAtLeast(0f)
                            if (rect.left - start > 0.5f) {
                                drawRect(
                                    brush = Brush.horizontalGradient(
                                        colors = listOf(background, glowColor),
                                        startX = start,
                                        endX = rect.left,
                                    ),
                                    topLeft = Offset(start, 0f),
                                    size = Size(rect.left - start, size.height),
                                )
                            }
                        }
                        if (rect.right < size.width - 0.5f) {
                            val end = (rect.right + band).coerceAtMost(size.width)
                            if (end - rect.right > 0.5f) {
                                drawRect(
                                    brush = Brush.horizontalGradient(
                                        colors = listOf(glowColor, background),
                                        startX = rect.right,
                                        endX = end,
                                    ),
                                    topLeft = Offset(rect.right, 0f),
                                    size = Size(end - rect.right, size.height),
                                )
                            }
                        }
                        if (rect.width > 0f && rect.height > 0f) {
                            drawRect(
                                color = glowColor,
                                topLeft = Offset(rect.left, rect.top),
                                size = Size(rect.width, rect.height),
                            )
                        }
                    },
            )

            // El Canvas se coloca y redimensiona animando la fracción del layout.
            val canvasMotion = Modifier.layout { measurable, constraints ->
                val rect = canvasStageRect(
                    split = splitFrac.value,
                    video = videoFrac.value,
                    width = constraints.maxWidth.toFloat(),
                    height = constraints.maxHeight.toFloat(),
                )
                val width = rect.width.roundToInt().coerceAtLeast(1)
                val height = rect.height.roundToInt().coerceAtLeast(1)
                val placeable = measurable.measure(Constraints.fixed(width, height))
                layout(constraints.maxWidth, constraints.maxHeight) {
                    placeable.placeRelative(rect.left.roundToInt(), rect.top.roundToInt())
                }
            }

            Box(
                modifier = Modifier
                    .zIndex(1f)
                    .then(canvasMotion),
            ) {
                NowPlayingCover(
                    url = song.thumbnailUrl,
                    title = song.title,
                    coverSize = side,
                    modifier = Modifier
                        .fillMaxSize()
                        .heroCoverElement(
                            song.id,
                            sharedTransitionScope,
                            animatedVisibilityScope,
                            debugTag = "np-canvas-fullscreen",
                        ),
                    showShadow = false,
                    showReflection = false,
                    autoHide = autoHide,
                    canvasUrl = canvasUrl,
                    canvasPlaying = canvasPlaying,
                    coverModifier = Modifier,
                    videoSong = song,
                    coverShape = RectangleShape,
                    leftFadeColor = leftEdgeFade,
                    rightFadeColor = rightEdgeFade,
                )
            }

            // Dock inferior de Portada: acompaña al Canvas y se funde al abrir panel.
            if (showCoverChrome) {
                Box(
                    modifier = Modifier
                        .zIndex(2f)
                        .then(canvasMotion)
                        .graphicsLayer { alpha = (1f - splitFrac.value).coerceIn(0f, 1f) },
                ) {
                    // Scrim inferior suave para asegurar contraste sobre Canvas o vídeo.
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(
                                Brush.verticalGradient(
                                    0f to Color.Transparent,
                                    0.68f to Color.Transparent,
                                    1f to Color.Black.copy(alpha = 0.56f),
                                ),
                            )
                            .autoHideChrome(autoHide, sink = 0.dp),
                    )
                    // Dock inferior centrado: detalles compactos, progreso y transporte.
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .widthIn(max = coverDockMaxWidth)
                            .fillMaxWidth()
                            .padding(start = 24.dp, end = 24.dp, bottom = 64.dp)
                            .autoHideChrome(autoHide, sink = 16.dp)
                            .onHover { autoHide.chromeHover = it },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        detailsContent(Modifier, true)
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            PlayerProgressRow()
                            Box(modifier = Modifier.fillMaxWidth()) {
                                PlayerTransportRow(modifier = Modifier.align(Alignment.Center))
                                Box(modifier = Modifier.align(Alignment.CenterEnd)) {
                                    PlayerVolumeVertical(
                                        trackHeight = 88.dp,
                                        onBusyChange = { autoHide.volumePopup = it },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Panel derecho: entra deslizándose desde el borde animado del Canvas.
            if (showPanel) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = panelWidth)
                        .graphicsLayer {
                            val progress = splitFrac.value.coerceIn(0f, 1f)
                            val coverRight = mixf(
                                start = (stageWidthPx + sidePx) * 0.5f,
                                stop = stageWidthPx,
                                fraction = videoFrac.value.coerceIn(0f, 1f),
                            )
                            translationX = (1f - progress) * (coverRight - panelWidthPx)
                            alpha = progress
                        },
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = topInset),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(start = 24.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
                        ) {
                            NowPlayingTabContent(
                                tab = panelTab,
                                song = song,
                                state = state,
                                lyrics = lyrics,
                                mediaInfo = mediaInfo,
                                lyricsTextStyle = MaterialTheme.typography.headlineMedium,
                                onNavigate = onNavigate,
                            )
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .autoHideCollapse(autoHide)
                                .padding(bottom = 64.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            details(Modifier.widthIn(max = controlsMaxWidth), true)
                            controlsBlock()
                        }
                    }
                }
            }
        }
    }
}

private data class CanvasStageRect(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
) {
    val right: Float get() = left + width
}

private fun mixf(start: Float, stop: Float, fraction: Float): Float =
    start + (stop - start) * fraction

/**
 * Geometría del Canvas en píxeles:
 * - split = 0: Portada (cuadrado 1:1 centrado, o ventana completa con vídeo).
 * - split = 1: panel abierto (lateral izquierdo a toda altura).
 */
private fun canvasStageRect(
    split: Float,
    video: Float,
    width: Float,
    height: Float,
): CanvasStageRect {
    val s = split.coerceIn(0f, 1f)
    val v = video.coerceIn(0f, 1f)
    val side = min(width, height)
    val coverWidth = mixf(side, width, v)
    val coverHeight = mixf(side, height, v)
    val coverLeft = mixf((width - side) * 0.5f, 0f, v)
    val coverTop = mixf((height - side) * 0.5f, 0f, v)
    val panelWidth = min(height, width * 0.56f)
    return CanvasStageRect(
        left = mixf(coverLeft, 0f, s),
        top = mixf(coverTop, 0f, s),
        width = mixf(coverWidth, panelWidth, s),
        height = mixf(coverHeight, height, s),
    )
}
