package example.nucleus.navigation

import androidx.compose.animation.AnimatedVisibility
import example.nucleus.ui.screens.ListenTogetherPanel
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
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
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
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
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.ExperimentalDecomposeApi
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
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
import example.nucleus.data.repository.MiniPlayerDesign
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
import example.nucleus.ui.components.player.PlaybackLyricsPanel
import example.nucleus.ui.screens.library.CsvImportProgressOverlay
import example.nucleus.ui.screens.library.StatsScreen
import example.nucleus.viewmodels.LibraryPlaylistsViewModel
import example.nucleus.viewmodels.PlayerViewModel
import example.nucleus.viewmodels.SongVideoViewModel
import example.nucleus.player.YouTubePlayerService
import example.nucleus.ui.youtube.SongVideoOverlay
import org.koin.compose.koinInject
import example.nucleus.ui.screens.*
import example.nucleus.ui.screens.album.AlbumScreenRoute
import example.nucleus.ui.screens.youtube.YouTubeHomeScreenRoute
import example.nucleus.ui.screens.home.HomeScreenRoute
import example.nucleus.ui.screens.library.LibraryScreenRoute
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
import example.nucleus.ui.themes.LocalContentEndInset
import example.nucleus.ui.themes.LocalContentStartInset
import example.nucleus.ui.themes.LocalMiniPlayerInset
import example.nucleus.ui.themes.LocalMiniPlayerTopInset
import example.nucleus.ui.themes.LocalScrollbarBottomInset
import example.nucleus.utils.LocalPlayerViewModel
import example.nucleus.utils.LocalSnackbarHostState
import example.nucleus.utils.LocalAnimationsEnabled

private enum class SidePanelKind { HIDDEN, QUEUE, LYRICS, LISTEN_TOGETHER }

data class TabInfo(
    val config: ScreenConfig,
    val icon: ImageVector
)

val musicMainTabs = listOf(
    TabInfo(ScreenConfig.Home, Icons.Filled.Home),
    TabInfo(ScreenConfig.Search, Icons.Filled.Search),
    TabInfo(ScreenConfig.Library, Icons.Filled.LibraryMusic),
)

val musicBottomTabs = listOf(
    TabInfo(ScreenConfig.Settings, Icons.Filled.Settings),
)


@OptIn(ExperimentalDecomposeApi::class)
@Composable
fun NavigationDesktop(
    rootComponent: RootComponent,
    userPreferences: UserPreferencesRepository,
    canToggleLiquidGlassLive: Boolean,
    appMode: AppMode,
    nowPlayingOverlay: Boolean = false,
    onNowPlayingOverlayChange: (Boolean) -> Unit = {},
    videoOverlayVisible: Boolean = false,
    listenTogetherPanelOpen: Boolean = false,
    onListenTogetherPanelOpenChange: (Boolean) -> Unit = {},
) {
    val childStack by rootComponent.childStack.subscribeAsState()

    LaunchedEffect(appMode) {
        val root = if (appMode == AppMode.YOUTUBE) ScreenConfig.YouTubeHome else ScreenConfig.Home
        rootComponent.switchTab(root)
    }

    // Configuramos el back que lo haga la app en vez de configurarla en cada screen
    val activeConfig = childStack.active.configuration
    // El backdrop del artista solo vive mientras su ficha esta activa:
    // se limpia al cambiar de pantalla para que no parpadee sobre la siguiente.
    val backdrop = LocalAppBackdrop.current
    LaunchedEffect(activeConfig) {
        if (activeConfig !is ScreenConfig.Artist) {
            backdrop.active = false
            backdrop.imageUrl = null
            backdrop.scrollFraction = 0f
            backdrop.scrollOffsetPx = 0f
        }
    }

    val playerViewModel = LocalPlayerViewModel.current
    val snackbarHostState = LocalSnackbarHostState.current
    val songVideoViewModel: SongVideoViewModel = koinInject()
    val youtubePlayerService: YouTubePlayerService = koinInject()
    val playlistsViewModel = koinInject<LibraryPlaylistsViewModel>()
    val csvImportState by playlistsViewModel.csvImportState.collectAsState()
//    val youtubePlayerService: YouTubePlayerService = koinInject()
//    val youtubeWatchViewModel: YouTubeWatchViewModel = koinInject()
//    val youtubeMiniVisible by youtubePlayerService.minimized.collectAsState()
//    val youtubeMiniVideo by youtubePlayerService.currentVideo.collectAsState()
//    val youtubeFullscreen by youtubePlayerService.fullscreen.collectAsState()

    val initialThemeConfig = LocalThemeConfig.current
    val navigationRailStyle by userPreferences.navigationRailStyle.collectAsState(
        initialThemeConfig.layout.navigationRailStyle
    )
    // Posiciones de shell desde la config del tema: rail y miniplayer se
    // anclan al borde elegido (en legacy valen LEFT / BOTTOM).
    val railPosition = LocalThemeConfig.current.layout.navigationRailPosition
    val miniPlayerPosition = LocalThemeConfig.current.components.miniPlayerPosition
    val railHorizontal = railPosition == NavigationRailPosition.TOP ||
        railPosition == NavigationRailPosition.BOTTOM
    val square = LocalLayoutMode.current == LayoutMode.SQUARE
    val miniPlayerStyle by userPreferences.miniPlayerStyle.collectAsState(
        initialThemeConfig.components.miniPlayerStyle
    )
    val miniPlayerDesign by userPreferences.miniPlayerDesign.collectAsState(
        initialThemeConfig.components.miniPlayerDesign
    )
    val miniPlayerBackgroundStyle by userPreferences.miniPlayerBackgroundStyle.collectAsState(
        initialThemeConfig.components.miniPlayerBackground
    )
    val liquidGlassEnabled by userPreferences.liquidGlassEnabled.collectAsState(
        initial = canToggleLiquidGlassLive
    )
    // Mismo gate que en App: el cristal solo rinde sobre fondo sólido y, si el
    // proceso arrancó en material, no se activa hasta reiniciar (el primer
    // frame compila los shaders de Haze y bloquea la UI varios segundos).
    val appBgStyle by userPreferences.appBackgroundStyle.collectAsState(
        initialThemeConfig.surface.appBackground
    )
    val railAutoHide by userPreferences.navigationRailAutoHide.collectAsState(false)
    val railTranslucent by userPreferences.navigationRailTranslucent.collectAsState(true)
    val reduceTransparency by userPreferences.reduceTransparency.collectAsState(false)
    val highContrast by userPreferences.highContrast.collectAsState(false)
    val forceSolid = reduceTransparency || highContrast
    val effectiveRailTranslucent = railTranslucent && !forceSolid
    val effectiveLiquidGlass = canToggleLiquidGlassLive &&
            liquidGlassEnabled && appBgStyle == BackgroundStyle.SOLID_COLOR && !forceSolid

    val playerState by playerViewModel.uiState.collectAsState()
    var sidePanel by remember { mutableStateOf(SidePanelKind.HIDDEN) }
    // Ultimo panel visible: conserva su contenido mientras corre la animacion de salida.
    var sidePanelShowing by remember { mutableStateOf(SidePanelKind.QUEUE) }

    val isOnNowPlaying = activeConfig is ScreenConfig.NowPlaying || nowPlayingOverlay
    // Cerrar el overlay también saca la ruta legacy de la pila si quedó ahí.
    fun closeNowPlaying() {
        if (nowPlayingOverlay) onNowPlayingOverlayChange(false)
        if (activeConfig is ScreenConfig.NowPlaying) rootComponent.onBack()
    }

    val animationsEnabled = LocalAnimationsEnabled.current
    val musicChrome = appMode == AppMode.MUSIC
    // Fuente del cristal del MiniPlayer: la provee App (contentHazeState) y aquí
    // se le ata la fuente a la caja del contenido (hermana-anterior de los
    // overlays: patrón sibling de la guía). Estado aparte del appContentHazeState
    // porque aquel vive en un hazeSource ancestro y Behind ahí selecciona vacío.
    val miniPlayerHazeState = example.nucleus.ui.components.glass.LocalContentHaze.current
    // Estado exclusivo del rail: fuente única = caja del contenido. Compartir
    // contentHazeState con la capa de fondo diluía la muestra a un color plano.
    val railContentHazeState = rememberHazeState()
    // Un solo ajuste: «Rail translúcido» activo = el rail desenfoca con Haze.
    val railHazeState = if (effectiveRailTranslucent) railContentHazeState else null

    LaunchedEffect(appMode) {
        if (!musicChrome) { sidePanel = SidePanelKind.HIDDEN; onListenTogetherPanelOpenChange(false) }
    }

    val currentSong = playerState.currentSong
    var queueWidth by remember { mutableStateOf(420.dp) }
    val compactFloatingMiniPlayer = miniPlayerStyle == MiniPlayerStyle.FLOATING_COMPACT
    val floatingMiniPlayer =
        (miniPlayerStyle == MiniPlayerStyle.FLOATING || compactFloatingMiniPlayer) && currentSong != null && musicChrome
    val dockedMiniPlayer =
        miniPlayerStyle == MiniPlayerStyle.DOCKED && currentSong != null && musicChrome
    val barMiniPlayer =
        miniPlayerStyle == MiniPlayerStyle.BAR && currentSong != null && musicChrome

    val dimens = LocalDimens.current
    val glassNavVisible = effectiveLiquidGlass && appMode == AppMode.MUSIC && !isOnNowPlaying
    // En modo cristal no hay rail: la navegación ES el FAB apilado sobre el
    // player (nada al lado, para no descuadrar el layout). Sin inset lateral:
    // la rail que lo pedía ya no existe.
    val fabMenuVisible =
        appMode == AppMode.MUSIC && !isOnNowPlaying &&
                (effectiveLiquidGlass || navigationRailStyle == NavigationRailStyle.FAB)
    // Rail vertical superpuesto sobre el contenido (cristal con blur tipo
    // Apple Music / MiniPlayer). El layout cuadrado sigue en flujo para no
    // romper sus bordes.
    val railOverlay = !railHorizontal && !square
    var railWidthPx by remember { mutableStateOf(0) }
    val railHoverInteraction = remember { MutableInteractionSource() }
    val railHovered by railHoverInteraction.collectIsHoveredAsState()
    val railAutoHidden = railAutoHide && railOverlay && !isOnNowPlaying && !railHovered
    val railRevealFraction by animateFloatAsState(
        targetValue = if (railAutoHidden) 0f else 1f,
        animationSpec = if (animationsEnabled) expressiveLayoutTween() else snap(),
        label = "railAutoHide",
    )
    val railInsetDp = with(LocalDensity.current) {
        if (railOverlay && !isOnNowPlaying) {
            val fullInset = railWidthPx.toDp()
            // Con el auto-ocultado activo, el inset sigue al rail: 0.dp cuando está
            // escondido y ancho completo al revelarse, para que el contenido ocupe
            // el hueco liberado en vez de dejar una franja vacía.
            if (railAutoHide) fullInset * railRevealFraction else fullInset
        } else {
            0.dp
        }
    }
    val contentStartInset =
        if (railOverlay && railPosition == NavigationRailPosition.LEFT) railInsetDp else 0.dp
    val contentEndInset =
        if (railOverlay && railPosition == NavigationRailPosition.RIGHT) railInsetDp else 0.dp
    // En Now Playing el mini player está oculto (pantalla completa): no hay inset que reservar.
    val miniPlayerAtBottom = miniPlayerPosition == MiniPlayerPosition.BOTTOM
    val miniPlayerAtTop = miniPlayerPosition == MiniPlayerPosition.TOP
    val playerHeight = if (miniPlayerDesign == MiniPlayerDesign.MINIMAL && !compactFloatingMiniPlayer) {
        dimens.miniPlayerMinimalHeight
    } else {
        dimens.miniPlayerHeight
    }
    val baseBottomInset = if (isOnNowPlaying || !miniPlayerAtBottom) {
        0.dp
    } else when {
        floatingMiniPlayer -> (if (compactFloatingMiniPlayer) dimens.miniPlayerCompactHeight else playerHeight) + dimens.miniPlayerFloatingMargin * 2
        dockedMiniPlayer -> playerHeight
        else -> 0.dp
    }
    // Con el player arriba el inset se reserva en el borde superior (lo
    // aplica el shell como padding del contenido); abajo vale 0.
    val baseTopInset = if (isOnNowPlaying || !miniPlayerAtTop) {
        0.dp
    } else when {
        floatingMiniPlayer -> (if (compactFloatingMiniPlayer) dimens.miniPlayerCompactHeight else playerHeight) + dimens.miniPlayerFloatingMargin * 2
        dockedMiniPlayer -> playerHeight
        else -> 0.dp
    }
    // El FAB flota encima del contenido (y sobre el player): reservamos su alto
    // en el inset global para que ningún listado quede debajo de él.
    // El menu flotante reserva su franja como un rail: sin inset extra.
    val fabBottomInset = 0.dp
    val contentBottomInset = baseBottomInset + fabBottomInset
    // El carril del scrollbar: con el flotante baja hasta el borde (queda a la
    // misma base que el player, como se pidió); con el acoplado —pegado a los
    // bordes, ancho completo— termina encima para no dibujarse detrás.
    val scrollbarBottomInset = if (isOnNowPlaying) {
        0.dp
    } else if (dockedMiniPlayer && miniPlayerAtBottom) {
        playerHeight
    } else {
        0.dp
    }

    // Nos permite entender o mostrar los errores de reproducción en un Snackbar, sin bloquear la UI principal.
    LaunchedEffect(playerViewModel) {
        playerViewModel.playbackMessages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }


    // Estado del Liquid Glass BETA para los componentes que lo consumen vía
    // CompositionLocal (transporte de Now Playing, likes, chips, menús).
    CompositionLocalProvider(
        LocalLiquidGlass provides effectiveLiquidGlass,
    ) {
        CompositionLocalProvider(LocalMiniPlayerInset provides contentBottomInset, LocalMiniPlayerTopInset provides baseTopInset) {
            CompositionLocalProvider(
                LocalScrollbarBottomInset provides scrollbarBottomInset,
                LocalContentStartInset provides contentStartInset,
                LocalContentEndInset provides contentEndInset,
            ) {
            SharedTransitionLayout(modifier = Modifier.fillMaxSize()) {
                val sharedTransitionScope = this
                val miniPlayerSlot: @Composable (Modifier, AnimatedVisibilityScope?) -> Unit =
                    { m, visibilityScope ->
                        MiniPlayer(
                            isOnNowPlaying = isOnNowPlaying,
                            onNowPlaying = {
                                if (nowPlayingOverlay || activeConfig is ScreenConfig.NowPlaying) {
                                    closeNowPlaying()
                                } else if (currentSong != null) {
                                    sidePanel = SidePanelKind.HIDDEN
                                    onListenTogetherPanelOpenChange(false)
                                    onNowPlayingOverlayChange(true)
                                }
                            },
                            onToggleQueue = {
                                // Cola y Letras comparten el hueco con Listen Together.
                                if (listenTogetherPanelOpen) onListenTogetherPanelOpenChange(false)
                                sidePanel = if (sidePanel == SidePanelKind.QUEUE) {
                                    SidePanelKind.HIDDEN
                                } else {
                                    SidePanelKind.QUEUE.also { sidePanelShowing = it }
                                }
                            },
                            onToggleLyrics = {
                                if (listenTogetherPanelOpen) onListenTogetherPanelOpenChange(false)
                                sidePanel = if (sidePanel == SidePanelKind.LYRICS) {
                                    SidePanelKind.HIDDEN
                                } else {
                                    SidePanelKind.LYRICS.also { sidePanelShowing = it }
                                }
                            },
                            isQueueVisible = sidePanel == SidePanelKind.QUEUE && !isOnNowPlaying,
                            isLyricsVisible = sidePanel == SidePanelKind.LYRICS && !isOnNowPlaying,
                            modifier = m,
                            sharedTransitionScope = sharedTransitionScope,
                            sharedVisibilityScope = visibilityScope,
                            floating = floatingMiniPlayer,
                            compactFloating = compactFloatingMiniPlayer,
                            design = miniPlayerDesign,
                            isDocked = dockedMiniPlayer,
                            backgroundStyle = miniPlayerBackgroundStyle,
                            liquidGlass = effectiveLiquidGlass,
                            hazeState = miniPlayerHazeState,
                        )
                    }
                // Rail y barra del miniplayer como slots: el shell los
                // coloca segun la posicion de la config (4 bordes).
                val railSlot: @Composable () -> Unit = {
                    AnimatedVisibility(
                        visible = !isOnNowPlaying && (!glassNavVisible || fabMenuVisible),
                        enter = if (animationsEnabled) {
                            fadeIn(expressiveFadeTween()) + if (railHorizontal) {
                                expandVertically(expressiveLayoutTween())
                            } else {
                                expandHorizontally(expressiveLayoutTween())
                            }
                        } else EnterTransition.None,
                        exit = if (animationsEnabled) {
                            fadeOut(expressiveFadeTween()) + if (railHorizontal) {
                                shrinkVertically(expressiveLayoutTween())
                            } else {
                                shrinkHorizontally(expressiveLayoutTween())
                            }
                        } else ExitTransition.None,
                    ) {
                        if (fabMenuVisible) {
                            val fabLayout = LocalThemeConfig.current.layout
                            if (railHorizontal) {
                                Box(
                                    modifier = Modifier.fillMaxWidth()
                                        .height(maxOf(fabLayout.navigationRailHeightDp, 76).dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    NavigationFabMenu(
                                        mainTabs = musicMainTabs,
                                        bottomTabs = musicBottomTabs,
                                        activeConfig = activeConfig,
                                        onTabClick = { rootComponent.switchTab(it) },
                                        hazeState = railHazeState,
                                    )
                                }
                            } else {
                                // Padre transparente: la píldora flotante aplica su
                                // propio cristal/blur sobre el contenido de detrás.
                                Box(
                                    modifier = Modifier.width(fabLayout.navigationRailWidthDp.dp).fillMaxHeight(),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    NavigationFabMenu(
                                        mainTabs = musicMainTabs,
                                        bottomTabs = musicBottomTabs,
                                        activeConfig = activeConfig,
                                        onTabClick = { rootComponent.switchTab(it) },
                                        hazeState = railHazeState,
                                    )
                                }
                            }
                        } else if (railHorizontal && navigationRailStyle != NavigationRailStyle.FAB) {

                            HorizontalNavigationRail(
                                activeConfig = activeConfig,
                                changeQueueVisible = { visible ->
                                    if (!visible && sidePanel != SidePanelKind.LISTEN_TOGETHER) {
                                        sidePanel = SidePanelKind.HIDDEN
                                    }
                                },
                                rootComponent = rootComponent,
                                mainTabs = musicMainTabs,
                                bottomTabs = musicBottomTabs,
                            )
                        } else {
                            when (navigationRailStyle) {
                                NavigationRailStyle.DEFAULT -> {
                                    NavigationRailDefault(
                                        activeConfig = activeConfig,
                                        changeQueueVisible = { visible ->
                                    if (!visible && sidePanel != SidePanelKind.LISTEN_TOGETHER) {
                                        sidePanel = SidePanelKind.HIDDEN
                                    }
                                },
                                        rootComponent = rootComponent,
                                        mainTabs = musicMainTabs,
                                        bottomTabs = musicBottomTabs,
                                        liquidGlass = effectiveLiquidGlass && effectiveRailTranslucent,
                                        hazeState = railHazeState,
                                    )
                                }
                                NavigationRailStyle.COMPACT -> {
                                    CompactNavigationRail(
                                        activeConfig = activeConfig,
                                        changeQueueVisible = { visible ->
                                    if (!visible && sidePanel != SidePanelKind.LISTEN_TOGETHER) {
                                        sidePanel = SidePanelKind.HIDDEN
                                    }
                                },
                                        rootComponent = rootComponent,
                                        hazeState = railHazeState,
                                    )
                                }
                                NavigationRailStyle.WIDE -> {
                                    WideNavigationRail(
                                        activeConfig = activeConfig,
                                        changeQueueVisible = { visible ->
                                    if (!visible && sidePanel != SidePanelKind.LISTEN_TOGETHER) {
                                        sidePanel = SidePanelKind.HIDDEN
                                    }
                                },
                                        rootComponent = rootComponent,
                                        mainTabs = musicMainTabs,
                                        bottomTabs = musicBottomTabs,
                                        liquidGlass = effectiveLiquidGlass && effectiveRailTranslucent,
                                        hazeState = railHazeState,
                                    )
                                }
                                NavigationRailStyle.FAB -> {}
                            }
                        }
                    }
                }
                val barSlot: @Composable () -> Unit = {
                    AnimatedVisibility(
                        visible = barMiniPlayer && !isOnNowPlaying,
                        enter = if (animationsEnabled) {
                            fadeIn(expressiveTween(HeroCoverMorphMs))
                        } else EnterTransition.None,
                        exit = if (animationsEnabled) {
                            fadeOut(expressiveTween(HeroCoverMorphMs))
                        } else ExitTransition.None,
                    ) {
                        miniPlayerSlot(
                            if (miniPlayerPosition == MiniPlayerPosition.LEFT || miniPlayerPosition == MiniPlayerPosition.RIGHT) {
                                Modifier.width(360.dp)
                            } else {
                                Modifier.fillMaxWidth()
                            },
                            this,
                        )
                    }
                }
                Surface(
                    modifier = Modifier
                        .fillMaxSize()
                        // Fase normal (no preview): los campos de texto/foco pueden
                        // consumir Escape antes de que esto navegue atrás.
                        .onKeyEvent { event ->
                            event.type == KeyEventType.KeyDown && (event.key == Key.Escape || event.key == Key.Back) && when {
                                videoOverlayVisible -> {
                                    songVideoViewModel.closeFullscreen()
                                    true
                                }

                                nowPlayingOverlay || activeConfig is ScreenConfig.NowPlaying -> {
                                    closeNowPlaying()
                                    true
                                }

                                rootComponent.canGoBack() -> {
                                    rootComponent.onBack()
                                    true
                                }

                                else -> false
                            }
                        }
                        .pointerInput(nowPlayingOverlay, videoOverlayVisible) {
                            awaitPointerEventScope {
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    if (event.type == PointerEventType.Press && event.buttons == PointerButtons(
                                            8
                                        )
                                    ) {
                                        if (videoOverlayVisible) {
                                            songVideoViewModel.closeFullscreen()
                                        } else if (nowPlayingOverlay || activeConfig is ScreenConfig.NowPlaying) {
                                            closeNowPlaying()
                                        } else if (rootComponent.canGoBack()) {
                                            rootComponent.onBack()
                                        }
                                    }
                                }
                            }
                        },
                    color = Color.Transparent,
                    contentColor = MaterialTheme.colorScheme.onBackground,
                ) {
                    BoxWithConstraints(Modifier.fillMaxSize()) {

                        val windowWidth = maxWidth
                        val queueDocked = maxWidth - queueWidth >= 320.dp
                        // Listen Together vive en el mismo hueco que Cola y Letras.
                        LaunchedEffect(listenTogetherPanelOpen) {
                            if (listenTogetherPanelOpen) {
                                sidePanel = SidePanelKind.LISTEN_TOGETHER
                                sidePanelShowing = SidePanelKind.LISTEN_TOGETHER
                            } else if (sidePanel == SidePanelKind.LISTEN_TOGETHER) {
                                sidePanel = SidePanelKind.HIDDEN
                            }
                        }

                        Column(modifier = Modifier.fillMaxSize()) {
                            if (railPosition == NavigationRailPosition.TOP) railSlot()
                            if (miniPlayerPosition == MiniPlayerPosition.TOP) barSlot()
                            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            Row(modifier = Modifier.fillMaxSize()) {

                                if (!railOverlay && railPosition == NavigationRailPosition.LEFT) railSlot()

                                val contentShape: Shape =
                                    if (LocalAppBackdrop.current.active) {
                                        // Con la imagen del artista a pantalla completa, el
                                        // contenido va a ras de las esquinas (sin la muesca
                                        // redondeada sobre la foto).
                                        RectangleShape
                                    } else if (dimens.surfaceCorner > 0.dp && navigationRailStyle != NavigationRailStyle.COMPACT) {
                                        // Isla de contenido: las cuatro esquinas redondean igual,
                                        // sin importar dónde esté el rail (antes el lado opuesto
                                        // al rail quedaba recto).
                                        RoundedCornerShape(dimens.surfaceCorner)
                                    } else {
                                        RectangleShape
                                    }
                                val bottomPadding =
                                    if (currentSong != null) 0.dp else dimens.windowPadding

                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .padding(
                                            start = if (railPosition == NavigationRailPosition.RIGHT) dimens.windowPadding else 0.dp,
                                            end = if (railPosition == NavigationRailPosition.RIGHT) 0.dp else dimens.windowPadding,
                                            bottom = bottomPadding,
                                        ),
                                ) {

                                    Row(
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxWidth()
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .weight(1F)
                                                .fillMaxHeight()
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    // Fuentes Haze antes del fondo: si van después de
                                                    // background()/clip(), la muestra no incluye lo
                                                    // dibujado detrás del rail/miniplayer y salen
                                                    // transparentes.
                                                    .then(
                                                        if (miniPlayerHazeState != null && (effectiveLiquidGlass || fabMenuVisible || ((floatingMiniPlayer || dockedMiniPlayer) && miniPlayerBackgroundStyle == MiniPlayerBackgroundStyle.TRANSLUCENT && !forceSolid))) {
                                                            Modifier.hazeSource(miniPlayerHazeState)
                                                        } else {
                                                            Modifier
                                                        },
                                                    )
                                                    .then(if (railHazeState != null) Modifier.hazeSource(railContentHazeState) else Modifier)
                                                    .background(
                                                        if (LocalAppBackdrop.current.active) {
                                                            Color.Transparent
                                                        } else {
                                                            LocalChromeSurface.current
                                                        },
                                                        contentShape
                                                    )
                                                    .clip(contentShape),
                                            ) {
                                                Surface(
                                                    modifier = Modifier.fillMaxSize(),
                                                    shape = contentShape,
                                                    color = if (LocalIsSolidBackground.current && !LocalAppBackdrop.current.active) {
                                                        MaterialTheme.colorScheme.background
                                                    } else {
                                                        Color.Transparent
                                                    },
                                                    contentColor = MaterialTheme.colorScheme.onBackground,
                                                ) {
                                                    ChildStack(
                                                        stack = rootComponent.childStack,
                                                        animation = if (animationsEnabled) stackAnimation(
                                                            fade(
                                                                expressiveLayoutTween(
                                                                    HeroCoverMorphMs
                                                                )
                                                            )
                                                        ) else stackAnimation { _, _, _, _ -> null },
                                                    ) { child ->

                                                        ScreenRouter(
                                                            instance = child.instance,
                                                            rootComponent = rootComponent,
                                                            sharedAnimatedTransitionScope = this@SharedTransitionLayout,
                                                            animatedVisibilityScope = this,
                                                        )

                                                    }
                                                }
                                            }

                                            Column(
                                                modifier = Modifier
                                                    .then(
                                                        if (miniPlayerPosition == MiniPlayerPosition.LEFT || miniPlayerPosition == MiniPlayerPosition.RIGHT) {
                                                            Modifier.width(376.dp)
                                                        } else {
                                                            Modifier.fillMaxWidth()
                                                        },
                                                    )
                                                    // El mini flotante/integrado vive dentro del área de
                                                    // contenido: debe respetar el mismo inset lateral
                                                    // que las pantallas cuando el rail está superpuesto.
                                                    .padding(
                                                        start = contentStartInset,
                                                        end = contentEndInset,
                                                    )
                                                    .align(
                                                        when (miniPlayerPosition) {
                                                            MiniPlayerPosition.TOP -> Alignment.TopCenter
                                                            MiniPlayerPosition.LEFT -> Alignment.CenterStart
                                                            MiniPlayerPosition.RIGHT -> Alignment.CenterEnd
                                                            MiniPlayerPosition.BOTTOM -> Alignment.BottomCenter
                                                        },
                                                    ),
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                            ) {
                                                AnimatedVisibility(
                                                    visible = (dockedMiniPlayer || floatingMiniPlayer) && !isOnNowPlaying,
                                                    enter = if (animationsEnabled) {
                                                        fadeIn(expressiveTween(HeroCoverMorphMs))
                                                    } else EnterTransition.None,
                                                    exit = if (animationsEnabled) {
                                                        fadeOut(expressiveTween(HeroCoverMorphMs))
                                                    } else ExitTransition.None,
                                                ) {
                                                    miniPlayerSlot(
                                                        if (miniPlayerPosition == MiniPlayerPosition.LEFT || miniPlayerPosition == MiniPlayerPosition.RIGHT) {
                                                            Modifier.width(360.dp)
                                                        } else {
                                                            Modifier.fillMaxWidth()
                                                        },
                                                        this,
                                                    )
                                                }
                                            }
                                        }

                                        AnimatedVisibility(
                                            visible = sidePanel != SidePanelKind.HIDDEN && !isOnNowPlaying,
                                            enter = if (animationsEnabled) fadeIn(
                                                expressiveFadeTween()
                                            ) + expandHorizontally(expressiveLayoutTween()) else EnterTransition.None,
                                            exit = if (animationsEnabled) fadeOut(
                                                expressiveFadeTween()
                                            ) + shrinkHorizontally(expressiveLayoutTween()) else ExitTransition.None,
                                        ) {
                                            if (queueDocked) {
                                                Row(modifier = Modifier.fillMaxHeight()) {
                                                    // Hueco entre el contenido y la cola: asa de
                                                    // redimensionado con su linea central.
                                                    Box(
                                                        modifier = Modifier
                                                            .width(24.dp)
                                                            .fillMaxHeight()
                                                            .pointerInput(Unit) {
                                                                var width = queueWidth
                                                                detectHorizontalDragGestures { change, dragAmount ->
                                                                    change.consume()
                                                                    width = (width - dragAmount.toDp()).coerceIn(300.dp, 560.dp)
                                                                    queueWidth = width
                                                                }
                                                            }
                                                            .pointerHoverIcon(
                                                                TaoPointerIcons.ResizeEastWest
                                                            ),
                                                        contentAlignment = Alignment.Center,
                                                    ) {
                                                        Box(
                                                            modifier = Modifier
                                                                .width(3.dp)
                                                                .height(56.dp)
                                                                .clip(RoundedCornerShape(50))
                                                                .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)),
                                                        )
                                                    }

                                                    when (sidePanelShowing) {
                                                        SidePanelKind.LISTEN_TOGETHER -> ListenTogetherPanel(
                                                            onClose = { onListenTogetherPanelOpenChange(false) },
                                                            modifier = Modifier
                                                                .fillMaxHeight()
                                                                .width(queueWidth)
                                                                .clip(contentShape),
                                                        )
                                                        SidePanelKind.LYRICS -> PlaybackLyricsPanel(
                                                            modifier = Modifier
                                                                .fillMaxHeight()
                                                                .width(queueWidth)
                                                                .clip(contentShape),
                                                        )
                                                        else -> PlaybackQueuePanel(
                                                            state = playerState,
                                                            modifier = Modifier
                                                                .fillMaxHeight()
                                                                .width(queueWidth)
                                                                .clip(contentShape),
                                                            containerColor = Color.Transparent,
                                                        )
                                                    }
                                                }
                                            } else {
                                                // Sin sitio para la cola acoplada: se superpone al
                                                // contenido como un panel, en vez de compartir la fila
                                                // y dejar ambas mitades ilegibles. El ancho nunca
                                                // excede el de la ventana.
                                                Box(modifier = Modifier.fillMaxSize()) {
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxSize()
                                                            .background(Color.Black.copy(alpha = 0.45f))
                                                            .clickable(
                                                                interactionSource = remember {
                                                                    MutableInteractionSource()
                                                                },
                                                                indication = null,
                                                                onClick = {
                                                                    sidePanel = SidePanelKind.HIDDEN
                                                                    if (listenTogetherPanelOpen) onListenTogetherPanelOpenChange(false)
                                                                },
                                                            ),
                                                    )
                                                    when (sidePanelShowing) {
                                                        SidePanelKind.LISTEN_TOGETHER -> ListenTogetherPanel(
                                                            onClose = { onListenTogetherPanelOpenChange(false) },
                                                            modifier = Modifier
                                                                .align(Alignment.CenterEnd)
                                                                .fillMaxHeight()
                                                                .width(windowWidth.coerceAtMost(queueWidth))
                                                                .clip(contentShape),
                                                        )
                                                        SidePanelKind.LYRICS -> PlaybackLyricsPanel(
                                                            modifier = Modifier
                                                                .align(Alignment.CenterEnd)
                                                                .fillMaxHeight()
                                                                .width(windowWidth.coerceAtMost(queueWidth))
                                                                .clip(contentShape),
                                                        )
                                                        else -> PlaybackQueuePanel(
                                                            state = playerState,
                                                            modifier = Modifier
                                                                .align(Alignment.CenterEnd)
                                                                .fillMaxHeight()
                                                                .width(
                                                                    windowWidth.coerceAtMost(
                                                                        queueWidth
                                                                    )
                                                                )
                                                                .clip(contentShape),
                                                            containerColor = Color.Transparent,
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                                if (!railOverlay && railPosition == NavigationRailPosition.RIGHT) railSlot()
                            }
                            if (railOverlay && railPosition == NavigationRailPosition.LEFT) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.CenterStart)
                                        .fillMaxHeight()
                                        .onSizeChanged { railWidthPx = it.width }
                                        .hoverable(railHoverInteraction)
                                        .graphicsLayer {
                                            if (railAutoHide && !isOnNowPlaying) {
                                                alpha = railRevealFraction
                                                translationX = -railWidthPx * (1f - railRevealFraction)
                                            }
                                        },
                                    propagateMinConstraints = true,
                                ) { railSlot() }
                            }
                            if (railOverlay && railPosition == NavigationRailPosition.RIGHT) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.CenterEnd)
                                        .fillMaxHeight()
                                        .onSizeChanged { railWidthPx = it.width }
                                        .hoverable(railHoverInteraction)
                                        .graphicsLayer {
                                            if (railAutoHide && !isOnNowPlaying) {
                                                alpha = railRevealFraction
                                                translationX = railWidthPx * (1f - railRevealFraction)
                                            }
                                        },
                                    propagateMinConstraints = true,
                                ) { railSlot() }
                            }
                            }

                            if (railPosition == NavigationRailPosition.BOTTOM) railSlot()
                            if (miniPlayerPosition == MiniPlayerPosition.BOTTOM) barSlot()

                        }

                        if (miniPlayerPosition == MiniPlayerPosition.LEFT || miniPlayerPosition == MiniPlayerPosition.RIGHT) {
                            Box(
                                modifier = Modifier.align(
                                    if (miniPlayerPosition == MiniPlayerPosition.LEFT) Alignment.CenterStart else Alignment.CenterEnd,
                                ),
                            ) {
                                barSlot()
                            }
                        }

                        SnackBar(
                            currentSong = currentSong,
                            floatingMiniPlayer = floatingMiniPlayer,
                            snackbarHostState = snackbarHostState,
                        )

                        CsvImportProgressOverlay(
                            state = csvImportState,
                            onCancel = { playlistsViewModel.cancelCsvImport() },
                            onDismiss = { playlistsViewModel.dismissCsvImportResult() },
                        )

//                        val miniVideo = youtubeMiniVideo
//                        if (youtubeMiniVisible && miniVideo != null) {
//                            YouTubeFloatingMiniPlayer(
//                                playerService = youtubePlayerService,
//                                video = miniVideo,
//                                onRestore = {
//                                    youtubeWatchViewModel.restoreFromMini()
//                                    rootComponent.navigateTo(
//                                        ScreenConfig.YouTubeWatch(miniVideo.id),
//                                    )
//                                },
//                                onClose = { youtubeWatchViewModel.closeMini() },
//                                modifier = Modifier
//                                    .align(Alignment.BottomEnd)
//                                    .padding(24.dp),
//                            )
//                        }

                        // Overlay de Now Playing: la pila queda compuesta debajo,
                        // solo funde el cromo (200ms) mientras la portada viaja
                        // por sharedBounds (300ms). Sin reemplazo de pantalla.
                        AnimatedVisibility(
                            visible = nowPlayingOverlay && !videoOverlayVisible,
                            enter = if (animationsEnabled) {
                                fadeIn(tween(200))
                            } else EnterTransition.None,
                            exit = if (animationsEnabled) {
                                fadeOut(tween(200))
                            } else ExitTransition.None,
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            NowPlayingScreen(
                                viewModel = playerViewModel,
                                onNavigate = { rootComponent.navigateTo(it) },
                                onBack = { closeNowPlaying() },
                                sharedTransitionScope = sharedTransitionScope,
                                animatedVisibilityScope = this,
                            )
                        }

                        // Overlay de vídeo fullscreen de la canción: la portada
                        // viaja por sharedBounds con la escena de vídeo (misma
                        // animación que MiniPlayer ↔ Now Playing).
                        AnimatedVisibility(
                            visible = videoOverlayVisible,
                            enter = if (animationsEnabled) {
                                fadeIn(tween(200))
                            } else EnterTransition.None,
                            exit = if (animationsEnabled) {
                                fadeOut(tween(HeroCoverMorphMs))
                            } else ExitTransition.None,
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            SongVideoOverlay(
                                viewModel = songVideoViewModel,
                                playerService = youtubePlayerService,
                                sharedTransitionScope = sharedTransitionScope,
                                animatedVisibilityScope = this,
                            )
                        }
                    }
                }
                }
            }
        }
    }
}
