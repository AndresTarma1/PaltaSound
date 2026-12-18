package example.nucleus.ui.components.player

import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import example.nucleus.generated.resources.Res
import example.nucleus.generated.resources.lyrics_fetch_error
import example.nucleus.generated.resources.lyrics_fetch_error_subtitle
import example.nucleus.generated.resources.lyrics_loading
import example.nucleus.generated.resources.lyrics_not_found
import example.nucleus.generated.resources.lyrics_not_found_retry
import example.nucleus.generated.resources.lyrics_provider_credit
import example.nucleus.generated.resources.lyrics_retry
import example.nucleus.player.PlaybackState
import example.nucleus.ui.components.ExpressiveEmptyState
import example.nucleus.ui.components.layout.AppVerticalScrollbar
import example.nucleus.ui.themes.AppShapes
import example.nucleus.utils.LocalAnimationsEnabled
import example.nucleus.utils.LocalPlayerViewModel
import example.nucleus.utils.LocalUserPreferences
import example.nucleus.viewmodels.SongVideoViewModel
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun LyricsContent(
    lyrics: String?,
    textAlign: TextAlign = TextAlign.Start,
    style: TextStyle,
) {
    val playerViewModel = LocalPlayerViewModel.current
    val videoViewModel: SongVideoViewModel = koinInject()
    val userPreferences = LocalUserPreferences.current
    val synced by playerViewModel.syncedLyrics.collectAsState()
    val progress by playerViewModel.progressState.collectAsState()
    val loading by playerViewModel.lyricsLoading.collectAsState()
    val fetchFailed by playerViewModel.lyricsFetchFailed.collectAsState()
    // Proveedor que encontro las letras: se acredita al final del texto. "None"/"Unknown"
    // son marcadores internos (sin letras / fallback), no fuentes que mencionar.
    val lyricsProvider by playerViewModel.lyricsProvider.collectAsState()
    val providerCredit = lyricsProvider?.takeIf { it.isNotBlank() && it != "None" && it != "Unknown" }
    val lyricsOffsetMs by userPreferences.lyricsOffsetMs.collectAsState(0)
    val syncedLines = synced

    val uiState by playerViewModel.uiState.collectAsState()
    val currentSongId = uiState.currentSong?.id
    val videoEmbedded by remember(videoViewModel) { videoViewModel.embedded }
        .collectAsState(initial = false)
    val videoState by videoViewModel.state.collectAsState()
    val videoActiveForSong = videoEmbedded && videoState.songId == currentSongId
    val effectivePositionMs = if (videoActiveForSong) videoState.positionMs else progress.positionMs
    val effectiveIsPlaying = if (videoActiveForSong) videoState.isPlaying
    else uiState.playbackState == PlaybackState.PLAYING
    // Lazy fetch: descarga al abrir la pestaña y al cambiar de cancion mientras estas en ella
    LaunchedEffect(currentSongId) {
        if (currentSongId != null) {
            // fetchLyrics ya hace early-return si es la misma cancion y ya hay cache/loading
            playerViewModel.fetchLyrics()
        }
    }

    val baseSize = if (style.fontSize == TextUnit.Unspecified) 20.sp else style.fontSize
    val baseLineHeight = if (style.lineHeight == TextUnit.Unspecified) 32.sp else style.lineHeight
    val immersiveLyricsStyle = style.copy(
        fontSize = baseSize * 1.6f,
        lineHeight = baseLineHeight * 1.8f,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.2).sp,
    )

    // Positivo = letras más tarde → restamos offset a la posición del audio.
    val adjustedPositionMs = (effectivePositionMs - lyricsOffsetMs).coerceAtLeast(0L)

    when {
        !syncedLines.isNullOrEmpty() -> {
            SyncedLyricsView(
                lines = syncedLines,
                positionMs = adjustedPositionMs,
                onSeek = { lineTimeMs ->
                    val target = (lineTimeMs + lyricsOffsetMs).coerceAtLeast(0L)
                    if (videoActiveForSong) videoViewModel.seekTo(target)
                    else playerViewModel.seekTo(target)
                },
                modifier = Modifier.fillMaxSize(),
                textAlign = textAlign == TextAlign.Start,
                provider = providerCredit,
                isPlaying = effectiveIsPlaying,
            )
        }
        loading -> {
            LyricsLoadingState()
        }
        fetchFailed -> {
            ExpressiveEmptyState(
                icon = Icons.Rounded.CloudOff,
                title = stringResource(Res.string.lyrics_fetch_error),
                subtitle = stringResource(Res.string.lyrics_fetch_error_subtitle),
                actionLabel = stringResource(Res.string.lyrics_retry),
                onAction = { playerViewModel.retryFetchLyrics() },
            )
        }
        lyrics.isNullOrBlank() -> {
            ExpressiveEmptyState(
                icon = Icons.Rounded.Lyrics,
                title = stringResource(Res.string.lyrics_not_found),
                actionLabel = stringResource(Res.string.lyrics_not_found_retry),
                onAction = { playerViewModel.retryFetchLyrics() },
            )
        }
        else -> {
            val scrollState = rememberScrollState()

            Box(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .lyricsFadingEdges(topFade = 48.dp, bottomFade = 80.dp)
                        .verticalScroll(scrollState)
                        .padding(
                            start = 24.dp,
                            end = 24.dp,
                            top = 32.dp,
                            bottom = 120.dp,
                        )
                ) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 920.dp)
                            .align(if (textAlign == TextAlign.Start) Alignment.Start else Alignment.CenterHorizontally),
                        shape = AppShapes.xLarge,
                        color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.5f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)),
                    ) {
                        Text(
                            text = lyrics,
                            modifier = Modifier.padding(24.dp),
                            style = immersiveLyricsStyle,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.94f),
                            textAlign = textAlign,
                        )
                    }

                    // Credito del proveedor de las letras, en tipografia de apoyo.
                    providerCredit?.let { source ->
                        Text(
                            text = stringResource(Res.string.lyrics_provider_credit, source),
                            modifier = Modifier
                                .align(if (textAlign == TextAlign.Start) Alignment.Start else Alignment.CenterHorizontally)
                                .padding(horizontal = 6.dp, vertical = 16.dp),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                            textAlign = textAlign,
                        )
                    }
                }
                AppVerticalScrollbar(
                    state = scrollState,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .fillMaxHeight(),
                )
            }
        }
    }
}

@Composable
private fun LyricsLoadingState() {
    val animationsEnabled = LocalAnimationsEnabled.current
    val infiniteTransition = rememberInfiniteTransition(label = "lyrics_loading_wave")
    val alpha by infiniteTransition.animateFloat(
        initialValue = 0.4f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "loading_alpha",
    )
    val scale by infiniteTransition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.05f,
        animationSpec = infiniteRepeatable(
            animation = tween(800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "loading_scale",
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
            modifier = Modifier.size(68.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.GraphicEq,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .size(34.dp)
                        .graphicsLayer {
                            if (animationsEnabled) {
                                this.alpha = alpha
                                this.scaleX = scale
                                this.scaleY = scale
                            }
                        },
                )
            }
        }
        Spacer(Modifier.height(18.dp))
        Text(
            text = stringResource(Res.string.lyrics_loading),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
            textAlign = TextAlign.Center,
        )
    }
}
