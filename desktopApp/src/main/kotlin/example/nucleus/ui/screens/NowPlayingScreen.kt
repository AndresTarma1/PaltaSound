package example.nucleus.ui.screens

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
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
import example.nucleus.viewmodels.PlayerViewModel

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
