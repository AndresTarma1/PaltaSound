@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalComposeUiApi::class)

package example.nucleus.ui.components.player

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.zIndex
import example.nucleus.innertube.models.MediaInfo
import example.nucleus.generated.resources.*
import example.nucleus.models.MediaMetadata
import example.nucleus.navigation.ScreenConfig
import example.nucleus.ui.themes.expressiveLayoutTween
import example.nucleus.utils.LocalAnimationsEnabled
import example.nucleus.utils.LocalUserPreferences
import example.nucleus.viewmodels.PlayerUiState
import org.jetbrains.jewel.foundation.modifier.onHover

@Composable
internal fun NowPlayingWideBody(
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
    coverGeometry: ImmersiveCoverGeometry,
    canvasFullscreen: Boolean = false,
) {
    val hasPanel = selectedTab.hasPanel
    if (canvasFullscreen) {
        NowPlayingCanvasFullscreenBody(
            state = state,
            song = song,
            lyrics = lyrics,
            mediaInfo = mediaInfo,
            selectedTab = selectedTab,
            onNavigate = onNavigate,
            onCollapse = onCollapse,
            sharedTransitionScope = sharedTransitionScope,
            animatedVisibilityScope = animatedVisibilityScope,
            autoHide = autoHide,
            canvasUrl = canvasUrl,
            canvasPlaying = canvasPlaying,
        )
        return
    }
    // Transición de layout con una sola fracción: la columna izquierda se desliza
    val animationsEnabled = LocalAnimationsEnabled.current
    val prefs = LocalUserPreferences.current
    // Los controles se alinean al ancho de la portada, sin ocupar toda la columna.
    val controlsMaxWidth = 430.dp
    // Progreso + transporte: con panel va dentro del bloque de portada, bajo los
    // metadatos; sin panel queda anclado abajo del todo.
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
            PlayerTransportRow()
        }
    }
    val splitSpec: FiniteAnimationSpec<Float> = if (animationsEnabled) {
        expressiveLayoutTween()
    } else {
        snap()
    }
    val splitFrac by animateFloatAsState(
        targetValue = if (hasPanel) 1f else 0f,
        animationSpec = splitSpec,
        label = "nowPlayingSplit",
    )
    // La letra necesita más aire que la carátula. Sin panel, la portada recupera
    // toda la anchura; con panel, el texto marca el ritmo visual de la pantalla.
    val leftWeight = lerp(1f, 0.40f, splitFrac)
    val panelWeight = lerp(0f, 0.60f, splitFrac).coerceAtLeast(0.001f)

    // Diseño de escritorio tipo Apple Music / Spotify:
    // izquierda = carátula + metadatos + progreso + transporte; derecha = panel de
    // letra/cola. Sin panel (vista de portada) la izquierda ocupa toda el ancho.
    Box(modifier = Modifier.fillMaxSize()) {
    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(vertical = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(40.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
    Row(
        modifier = Modifier
            .weight(leftWeight)
            .fillMaxHeight()
            .zIndex(1f)
            .onGloballyPositioned { coverGeometry.sideBounds = it.boundsInRoot() },
        verticalAlignment = Alignment.Bottom,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .zIndex(1f),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .zIndex(1f)
                    .dragDownToCollapse(onCollapse = onCollapse, enabled = !hasPanel),
                contentAlignment = Alignment.Center,
            ) {
                // La carátula cede espacio a los metadatos para no desbordar la columna
                val coverScale = if (hasPanel) 1f else 1.15f
                // Con panel, los controles van dentro de este bloque: reservarles
                // sitio para que la portada no desborde la columna.
                val belowCoverReserve = if (hasPanel) 260.dp else 170.dp
                val baseCover = minOf(
                    maxWidth * 0.8f,
                    maxHeight - belowCoverReserve,
                    360.dp,
                ).coerceAtLeast(96.dp)
                val maxCover = minOf(
                    maxWidth * 0.86f,
                    (maxHeight - belowCoverReserve).coerceAtLeast(96.dp),
                    if (hasPanel) 340.dp else 430.dp,
                ).coerceAtLeast(96.dp)
                val coverDimension = (baseCover * coverScale).coerceAtMost(maxCover).coerceAtLeast(96.dp)

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    NowPlayingCover(
                        url = song.thumbnailUrl,
                        title = song.title,
                        coverSize = coverDimension,
                        modifier = Modifier
                            // Shared ANTES del tamaño (guía oficial), para que los
                            // bounds del morph sean los reales del elemento.
                            .heroCoverElement(song.id, sharedTransitionScope, animatedVisibilityScope, debugTag = "np-wide")
                            .size(coverDimension),
                        showShadow = false,
                        showReflection = false,
                        autoHide = autoHide,
                        canvasUrl = canvasUrl,
                        canvasPlaying = canvasPlaying,
                        coverModifier = Modifier.immersiveCover(autoHide, coverGeometry, constrainToSide = hasPanel),
                        videoSong = song,
                    )

                    NowPlayingSongDetails(
                        song = song,
                        textAlign = TextAlign.Center,
                        onNavigate = onNavigate,
                        onCollapse = onCollapse,
                        compact = false,
                        modifier = Modifier
                            .widthIn(max = controlsMaxWidth)
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp)
                            .autoHideChrome(autoHide, sink = 12.dp),
                    )

                    if (hasPanel) controlsBlock()
                }
            }

            if (!hasPanel) {
                Spacer(Modifier.height(8.dp))
                controlsBlock()
            }
        }


        // Componente del volumen. El padding va fuera del TooltipBox para que el
        // popup se centre sobre el icono y no sobre la caja ensanchada por el margen.
        Box(
            modifier = Modifier.padding(end = 12.dp, bottom = if (hasPanel) 12.dp else 40.dp),
        ) {
            PlayerVolumeVertical(
                modifier = Modifier
                    .autoHideChrome(autoHide, sink = 18.dp)
                    .onHover { autoHide.chromeHover = it },
                trackHeight = 88.dp,
                onBusyChange = { autoHide.volumePopup = it },
            )
        }
    }

    // Columna derecha: solo con panel abierto. Sin panel la columna izquierda ya
    // ocupa el ancho completo, asi que la portada queda centrada en la ventana.
    // Aparece con fade mientras la izquierda se desliza; el peso animado evita
    // saltos al montar/desmontar.
    if (hasPanel || splitFrac > 0.001f) {
        Box(
            modifier = Modifier
                .weight(panelWeight)
                .fillMaxHeight()
                .graphicsLayer { alpha = splitFrac },
        ) {
            TransparentPanel(
                modifier = Modifier.fillMaxSize(),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 8.dp, top = 8.dp, bottom = 12.dp),
                ) {
                    NowPlayingTabContent(
                        tab = selectedTab,
                        song = song,
                        state = state,
                        lyrics = lyrics,
                        lyricsTextStyle = MaterialTheme.typography.headlineMedium,
                        onNavigate = onNavigate,
                        mediaInfo = mediaInfo,
                    )
                }
            }
        }
    }
    }
    }
}
