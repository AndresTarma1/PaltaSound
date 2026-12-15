package example.nucleus.navigation

import androidx.compose.animation.AnimatedVisibility
import example.nucleus.ui.screens.ListenTogetherPanel
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.ExperimentalDecomposeApi
import dev.chrisbanes.haze.hazeSource
import dev.nucleusframework.window.tao.TaoPointerIcons

// Ahora (ojo: paquete "experimental", no se pueden mezclar con los anteriores)
import com.arkivanov.decompose.extensions.compose.experimental.stack.ChildStack
import com.arkivanov.decompose.extensions.compose.experimental.stack.animation.fade
import com.arkivanov.decompose.extensions.compose.experimental.stack.animation.stackAnimation

import com.arkivanov.decompose.extensions.compose.subscribeAsState
import example.nucleus.data.repository.AppMode
import example.nucleus.data.repository.BackgroundStyle
import example.nucleus.data.repository.LayoutMode
import example.nucleus.data.repository.MiniPlayerBackgroundStyle
import example.nucleus.data.repository.MiniPlayerStyle
import example.nucleus.data.theme.MiniPlayerPosition
import example.nucleus.data.theme.NavigationRailPosition
import example.nucleus.data.repository.NavigationRailStyle
import example.nucleus.data.repository.UserPreferencesRepository
import example.nucleus.ui.components.MiniPlayer
import example.nucleus.ui.components.glass.LocalLiquidGlass
import example.nucleus.ui.components.dialogs.SnackBar
import example.nucleus.ui.components.player.PlaybackQueuePanel
import example.nucleus.ui.components.player.HeroCoverMorphMs
import example.nucleus.ui.screens.library.CsvImportProgressOverlay
import example.nucleus.ui.screens.library.StatsScreen
import example.nucleus.viewmodels.LibraryPlaylistsViewModel
import example.nucleus.viewmodels.PlayerViewModel
import org.koin.compose.koinInject
import example.nucleus.ui.screens.*
import example.nucleus.ui.screens.album.AlbumScreenRoute
import example.nucleus.ui.screens.youtube.YouTubeHomeScreenRoute
import example.nucleus.ui.screens.home.HomeScreenRoute
import example.nucleus.ui.screens.library.LibraryScreenRoute
import example.nucleus.ui.helpers.LocalSharedElementVisibilityScope
import example.nucleus.ui.helpers.LocalSharedTransitionScope
import example.nucleus.ui.themes.LocalDimens
import example.nucleus.ui.themes.AppShapes
import example.nucleus.ui.themes.expressiveFadeTween
import example.nucleus.ui.themes.expressiveLayoutTween
import example.nucleus.ui.themes.expressiveTween
import example.nucleus.ui.themes.LocalChromeSurface
import example.nucleus.ui.themes.LocalIsSolidBackground
import example.nucleus.ui.themes.LocalLayoutMode
import example.nucleus.ui.themes.LocalThemeConfig
import example.nucleus.ui.themes.LocalAppBackdrop
import example.nucleus.ui.themes.LocalMiniPlayerInset
import example.nucleus.ui.themes.LocalMiniPlayerTopInset
import example.nucleus.ui.themes.LocalScrollbarBottomInset
import example.nucleus.utils.LocalPlayerViewModel
import example.nucleus.utils.LocalSnackbarHostState
import example.nucleus.utils.LocalAnimationsEnabled

@Composable
fun ScreenRouter(
    instance: RootComponent.Child,
    rootComponent: RootComponent,
    sharedAnimatedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
) {
    val navigator: (ScreenConfig) -> Unit = rootComponent::navigateTo
    CompositionLocalProvider(
        LocalSharedTransitionScope provides sharedAnimatedTransitionScope,
        LocalSharedElementVisibilityScope provides animatedVisibilityScope,
    ) {
    when (instance) {
        is RootComponent.Child.Home -> {
            HomeScreenRoute(
                viewModel = instance.component.viewModel,
                onNavigate = navigator,
            )
        }

        is RootComponent.Child.Search -> {
            SearchScreenRoute(
                viewModel = instance.component.viewModel,
                onNavigate = navigator,
            )
        }

        is RootComponent.Child.Album -> {
            AlbumScreenRoute(
                viewModel = instance.component.viewModel,
                onNavigate = navigator,
                onBack = { rootComponent.onBack() },
            )
        }

        is RootComponent.Child.Playlist -> {
            PlaylistScreenRoute(
                viewModel = instance.component.viewModel,
                onNavigate = navigator,
                onBack = { rootComponent.onBack() },
            )
        }

        is RootComponent.Child.Artist -> {
            ArtistScreenRoute(
                onNavigate = navigator,
                onBack = { rootComponent.onBack() },
                viewModel = instance.component.viewModel,
            )
        }

        is RootComponent.Child.Library -> {
            LibraryScreenRoute(
                viewModel = instance.component.viewModel,
                onNavigate = navigator,
            )
        }

        is RootComponent.Child.Account -> {
            AccountScreenRoute(
                viewModel = instance.component.viewModel,
                onNavigate = navigator,
            )
        }

        is RootComponent.Child.Settings -> {
            SettingsScreen(onNavigate = navigator)
        }

        is RootComponent.Child.Stats -> {
            StatsScreen(
                onBack = { rootComponent.onBack() },
            )
        }


        is RootComponent.Child.YouTubeBrowse -> {
            YouTubeBrowseScreenRoute(
                viewModel = instance.component.viewModel,
                onNavigate = navigator,
                onBack = { rootComponent.onBack() },
            )
        }

//        is RootComponent.Child.YouTubeHome -> {
//            YouTubeHomeScreenRoute(
//                viewModel = instance.component.viewModel,
//                onOpenVideo = { videoId ->
//                    rootComponent.navigateTo(ScreenConfig.YouTubeWatch(videoId))
//                },
//            )
//        }

//        is RootComponent.Child.YouTubeShorts -> {
//            YouTubeHomeScreenRoute(
//                viewModel = instance.component.viewModel,
//                onOpenVideo = { videoId ->
//                    rootComponent.navigateTo(ScreenConfig.YouTubeWatch(videoId))
//                },
//                shortsOnly = true,
//            )
//        }

//        is RootComponent.Child.YouTubeWatch -> {
//            val playerService = koinInject<YouTubePlayerService>()
//            YouTubeWatchScreenRoute(
//                viewModel = instance.component.viewModel,
//                playerService = playerService,
//                onBack = { rootComponent.onBack() },
//                onOpenVideo = { videoId ->
//                    rootComponent.navigateTo(ScreenConfig.YouTubeWatch(videoId))
//                },
//            )
//        }

        is RootComponent.Child.NowPlaying -> {
            NowPlayingScreen(
                viewModel = instance.component.viewModel,
                onNavigate = navigator,
                onBack = { rootComponent.onBack() },
                sharedTransitionScope = sharedAnimatedTransitionScope,
                animatedVisibilityScope = animatedVisibilityScope,
            )
        }

        else -> {}
    }
    }
}
