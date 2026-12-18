package example.nucleus.ui.screens

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.Modifier
import example.nucleus.navigation.ScreenConfig
import example.nucleus.ui.components.player.NowPlayingLayout
import example.nucleus.ui.components.player.rememberedNowPlayingTab
import example.nucleus.utils.requestGcAfterRelease
import example.nucleus.viewmodels.PlayerViewModel
import example.nucleus.viewmodels.RepeatMode
import example.nucleus.viewmodels.SongVideoViewModel
import org.koin.compose.koinInject

@Composable
fun NowPlayingScreen(
    viewModel: PlayerViewModel,
    onNavigate: (ScreenConfig) -> Unit,
    onBack: () -> Unit,
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
) {
    val playerState by viewModel.uiState.collectAsState()
    val currentLyrics by viewModel.currentLyrics.collectAsState()
    val currentSongMediaInfo by viewModel.currentMediaInfo.collectAsState()
    val currentSong = playerState.currentSong
    val songVideoViewModel: SongVideoViewModel = koinInject()
    val nextSong = remember(playerState.queue, playerState.currentIndex, playerState.repeatMode) {
        val queue = playerState.queue
        val index = playerState.currentIndex
        when {
            index !in queue.indices -> null
            playerState.repeatMode == RepeatMode.ONE -> null
            index + 1 < queue.size -> queue[index + 1]
            playerState.repeatMode == RepeatMode.ALL && queue.size > 1 -> queue.first()
            else -> null
        }
    }

    LaunchedEffect(
        currentSong?.id,
        currentSong?.isVideoSong,
        nextSong?.id,
        nextSong?.isVideoSong,
    ) {
        if (currentSong != null) {
            songVideoViewModel.prefetchSongVideos(currentSong, nextSong)
        } else {
            songVideoViewModel.cancelPrefetch()
        }
    }

    // Al salir de Now Playing: liberar el vídeo integrado si seguía activo y
    // pedir un GC que devuelva al sistema los bitmaps/Composables ya soltados.
    // Si la salida es solo hacia el overlay fullscreen (vídeo activo) no se pide
    // GC todavía: se hará al cerrar el vídeo.
    DisposableEffect(songVideoViewModel) {
        onDispose {
            songVideoViewModel.cancelPrefetch()
            if (songVideoViewModel.embedded.value) {
                songVideoViewModel.closeEmbedded()
            } else if (!songVideoViewModel.sessionActive.value) {
                requestGcAfterRelease()
            }
        }
    }

    // Dejamos viva el ultimo TAB del nowPlayingScreen
    var selectedTab by rememberedNowPlayingTab

    if (currentSong != null) {

        // Roba el foco al entrar. Sin esto, el boton del mini player que abrio la
        // pantalla se desmonta con foco puesto y la ventana se queda SIN foco, asi
        // que Compose Desktop no despacha teclas por el arbol: el Escape que cierra
        // (Navigation) no llegaba a dispararse nunca desde esta pantalla. Mismo
        // patron que Album/Artist/PlaylistScreen.
        val focusRequester = remember { FocusRequester() }
        LaunchedEffect(Unit) { focusRequester.requestFocus() }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .focusRequester(focusRequester)
                .focusable(),
        ) {
            NowPlayingLayout(
                state = playerState,
                song = currentSong,
                onCollapse = onBack,
                onNavigate = onNavigate,
                selectedTab = selectedTab,
                onTabSelected = { selectedTab = it },
                lyrics = currentLyrics,
                mediaInfo = currentSongMediaInfo,
                sharedTransitionScope = sharedTransitionScope,
                animatedVisibilityScope = animatedVisibilityScope,
            )
        }
    }

}
