package example.nucleus

import example.nucleus.ui.components.common.PButtonText
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density


import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import example.nucleus.innertube.models.YTItem
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.Key
import example.nucleus.ui.screens.shared.onYTItemClick
import example.nucleus.viewmodels.SearchViewModel
import example.nucleus.ui.components.search.TitleBarSearchDialog
import example.nucleus.data.repository.TitleBarCenterContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowState
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import example.nucleus.innertube.YouTube
import example.nucleus.innertube.models.AccountInfo
import example.nucleus.innertube.models.YouTubeLocale
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import dev.nucleusframework.aot.runtime.AotRuntime
import dev.nucleusframework.application.DecoratedWindow
import dev.nucleusframework.application.NucleusApplicationScope
import dev.nucleusframework.application.NucleusDecoratedWindowScope
import dev.nucleusframework.autolaunch.AutoLaunch
import dev.nucleusframework.autolaunch.AutoLaunchResult
import dev.nucleusframework.window.NucleusDecoratedWindowTheme
import dev.nucleusframework.window.TitleBar
import dev.nucleusframework.window.WindowAppearance
import dev.nucleusframework.window.WindowAppearanceMode
import dev.nucleusframework.window.WindowBackground
import dev.nucleusframework.window.macOSLargeCornerRadius
import dev.nucleusframework.window.styling.TitleBarColors
import dev.nucleusframework.window.styling.TitleBarMetrics
import dev.nucleusframework.window.styling.TitleBarStyle
import example.nucleus.bootstrap.CrashReportDialog
import example.nucleus.data.account.AccountManager
import example.nucleus.data.repository.AppLocale
import example.nucleus.data.repository.AppMode
import example.nucleus.data.repository.BackgroundStyle
import example.nucleus.data.repository.CrashReport
import example.nucleus.data.repository.CrashReportRepository
import example.nucleus.data.repository.LayoutMode
import example.nucleus.data.repository.SongVideoWindowMode
import example.nucleus.data.repository.ThemeMode
import example.nucleus.data.repository.MotionProfile
import example.nucleus.data.repository.ThemeConfigRepository
import example.nucleus.data.repository.UserPreferencesRepository
import example.nucleus.data.repository.YouTubeRegion
import example.nucleus.generated.resources.PaltaSound
import example.nucleus.generated.resources.Res
import example.nucleus.generated.resources.app_name
import example.nucleus.generated.resources.cancel
import example.nucleus.generated.resources.mpv_error_ok
import example.nucleus.generated.resources.mpv_error_title
import example.nucleus.generated.resources.update_install_later
import example.nucleus.generated.resources.update_install_now
import example.nucleus.generated.resources.update_ready_message
import example.nucleus.generated.resources.update_ready_title
import example.nucleus.generated.resources.ytm_sync_warning_confirm
import example.nucleus.generated.resources.ytm_sync_warning_message
import example.nucleus.generated.resources.ytm_sync_warning_title
import example.nucleus.navigation.NavigationDesktop
import example.nucleus.data.repository.NavigationRailStyle
import example.nucleus.data.repository.SidePanelKind
import example.nucleus.navigation.RootComponent
import example.nucleus.navigation.SidePanelState
import example.nucleus.navigation.ScreenConfig
import example.nucleus.platform.Platform
import example.nucleus.player.PlaybackState
import example.nucleus.ui.components.CoilSetup
import example.nucleus.ui.components.artwork.ArtworkColors
import example.nucleus.ui.components.artwork.LocalArtworkColors
import example.nucleus.ui.components.artwork.rememberArtworkColors
import example.nucleus.ui.components.background.BackgroundStyle
import example.nucleus.ui.components.background.AppHeroBackdropLayer
import example.nucleus.ui.components.glass.GlassAlertDialog
import example.nucleus.ui.components.glass.LiquidGlassTuning
import example.nucleus.ui.components.glass.LocalContentHaze
import example.nucleus.ui.components.player.LocalNowPlayingAutoHide
import example.nucleus.ui.components.player.NowPlayingAutoHide
import example.nucleus.ui.components.glass.LocalGlassHaze
import example.nucleus.ui.components.glass.LocalLiquidGlass
import example.nucleus.ui.components.glass.LocalLiquidGlassCanToggleLive
import example.nucleus.ui.components.glass.LocalLiquidGlassTuning
import example.nucleus.ui.components.glass.LocalRailHaze
import example.nucleus.ui.helpers.LocalWindowFullscreenTest
import example.nucleus.ui.helpers.WindowFullscreenCurtain
import example.nucleus.ui.helpers.WindowFullscreenTestState
import example.nucleus.ui.themes.AppTheme
import example.nucleus.ui.themes.LocalChromeSurface
import example.nucleus.ui.themes.LocalAnimatedBackground
import example.nucleus.ui.themes.LocalAppBackdrop
import example.nucleus.ui.themes.LocalLayoutMode
import example.nucleus.ui.themes.LocalTitleBarOverlayInset
import example.nucleus.utils.LocalAnimationsEnabled
import example.nucleus.utils.LocalDownloadViewModel
import example.nucleus.utils.LocalPlayerViewModel
import example.nucleus.utils.LocalPlaylistsViewModel
import example.nucleus.utils.LocalSnackbarHostState
import example.nucleus.utils.LocalSnackbarScope
import example.nucleus.utils.LocalUserPreferences
import example.nucleus.utils.SyncUtils
import example.nucleus.utils.NativeMemoryTrimmer
import example.nucleus.utils.WorkingSetTrimmer
import example.nucleus.utils.cipher.PlayerPipelineWarmup
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import example.nucleus.viewmodels.AppViewModel
import example.nucleus.viewmodels.DownloadViewModel
import example.nucleus.viewmodels.LibraryPlaylistsViewModel
import example.nucleus.viewmodels.PlayerViewModel
import example.nucleus.viewmodels.SongVideoViewModel
import example.nucleus.viewmodels.UpdateStatus
import example.nucleus.windows.TaskBarMediaWidget
import example.nucleus.windows.WindowsThumbBar
import io.github.aakira.napier.Napier
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import java.io.File
import java.util.Locale
import kotlin.time.Duration.Companion.milliseconds

/**
 * Jewel se usaba aquí solo por su tema (`IntUiTheme`), pero Jewel engancha su infraestructura al
 * image heap de native-image mediante `sun.misc.Unsafe`, y en la variante GraalVM eso provocaba
 * un segfault al arrancar (EXCEPTION_ACCESS_VIOLATION leyendo en heapBase+8, con R8 apuntando al
 * hub de UnsafeAccessing).
 *
 * Jewel hacia dos cosas aqui. Una era la paleta, que hoy aporta `AppTheme` (nuestro). La otra era
 * que `BaseJewelTheme` instalaba `LocalIndication provides NoIndication` GLOBALMENTE: ningun
 * `.clickable()` de la app pintaba ripple ni resaltado de hover. Al quitarselo, los ~19
 * `.clickable()` planos de la app caen al `LocalIndication` por defecto de Compose, que en build
 * de depuracion dibuja un recuadro y en release un ripple, donde antes no habia nada. Por eso se
 * reproduce aqui a mano: es justo lo que hacia Jewel, sin arrastrar su codigo nativo.
 */
@Composable
private fun JewelFreeWindowTheme(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalIndication provides NoIndication, content = content)
}

/**
 * Réplica de `NoIndication` de Jewel (`jewel-ui/.../ui/theme/JewelTheme.kt`): un
 * `IndicationNodeFactory` cuya factory devuelve un nodo vacío, o sea, no pinta nada.
 */
private object NoIndication : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode =
        object : Modifier.Node() {}

    override fun hashCode(): Int = System.identityHashCode(this)

    override fun equals(other: Any?): Boolean = this === other
}

@Composable
private fun NucleusDecoratedWindowScope.AnimatedWindowBackground() {
    val animated = LocalAnimatedBackground.current
    WindowBackground(animated?.value ?: MaterialTheme.colorScheme.background)
}

@Composable
fun NucleusApplicationScope.App(
    rootComponent: RootComponent,
    appViewModel: AppViewModel,
    playerViewModel: PlayerViewModel,
    downloadViewModel: DownloadViewModel,
    userPreferences: UserPreferencesRepository,
    startedWithLiquidGlass: Boolean,
    onExit: () -> Unit,
    windowState: WindowState,
    startHidden: Boolean = false,
) {
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    // Prueba experimental de pantalla completa: alterna la ventana principal y
    // recuerda placement/tamaño/posición anteriores para restaurarlos al salir.
    var fullscreenRestorePlacement by remember {
        mutableStateOf(
            windowState.placement.takeIf { it != WindowPlacement.Fullscreen }
                ?: WindowPlacement.Floating,
        )
    }
    var fullscreenRestoreSize by remember { mutableStateOf(windowState.size) }
    var fullscreenRestorePosition by remember { mutableStateOf(windowState.position) }
    val fullscreenCoverAlpha = remember { Animatable(0f) }
    var fullscreenToggleInProgress by remember { mutableStateOf(false) }
    val fullscreenTestState = WindowFullscreenTestState(
        isFullscreen = windowState.placement == WindowPlacement.Fullscreen,
        isTransitioning = fullscreenToggleInProgress,
        onToggle = {
            if (!fullscreenToggleInProgress) {
                fullscreenToggleInProgress = true
                scope.launch {
                    // Fundido a fondo sólido para tapar el cambio nativo de ventana y
                    // cualquier frame viejo mientras Tao/Compose aplican el nuevo layout.
                    fullscreenCoverAlpha.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(140, easing = FastOutSlowInEasing),
                    )
                    val current = windowState.placement
                    if (current == WindowPlacement.Fullscreen) {
                        windowState.placement = fullscreenRestorePlacement
                        if (fullscreenRestorePlacement == WindowPlacement.Floating) {
                            windowState.size = fullscreenRestoreSize
                            windowState.position = fullscreenRestorePosition
                        }
                    } else {
                        fullscreenRestorePlacement = current
                        fullscreenRestoreSize = windowState.size
                        fullscreenRestorePosition = windowState.position
                        windowState.placement = WindowPlacement.Fullscreen
                    }
                    // Dejar que se aplique el nuevo tamaño y se pinte debajo de la cortina.
                    repeat(3) { androidx.compose.runtime.withFrameNanos { } }
                    kotlinx.coroutines.delay(60)
                    fullscreenCoverAlpha.animateTo(
                        targetValue = 0f,
                        animationSpec = tween(220, easing = FastOutSlowInEasing),
                    )
                    fullscreenToggleInProgress = false
                }
            }
        },
    )

    var isVisible by remember { mutableStateOf(!startHidden) }
    val minimizeToTray by remember { userPreferences.minimizeToTray }.collectAsState(false)
    val trimMemoryOnTray by remember(userPreferences) { userPreferences.trimMemoryOnTray }.collectAsState(
        true
    )

    LaunchedEffect(isVisible, trimMemoryOnTray) {
        if (!isVisible && trimMemoryOnTray) {
            delay(2000.milliseconds)
            runCatching { CoilSetup.evictMemoryCache() }
            WorkingSetTrimmer.trim()
        }
    }

    // Recorte periódico de memoria nativa + cachés de Skia cada 5 canciones
    // (malloc_trim/_heapmin/pressure_relief según el SO; no toca el heap JVM).
    LaunchedEffect(Unit) {
        NativeMemoryTrimmer.startForSongs(
            scope = this,
            songs = playerViewModel.uiState.map { it.currentSong?.id },
        )
    }

    LaunchedEffect(Unit) {
        userPreferences.launchAtStartup.distinctUntilChanged().collect { enabled ->
            val result = if (enabled) AutoLaunch.enable() else AutoLaunch.disable()
            if (result != AutoLaunchResult.OK && result != AutoLaunchResult.UNCHANGED) {
                Napier.w("AutoLaunch sync result: $result")
            }
        }
    }

    LaunchedEffect(Unit) {
        if (!AotRuntime.isTraining()) {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                PlayerPipelineWarmup.warmup()
            }
        }
    }

    val syncUtils: SyncUtils = koinInject()
    val themeConfigRepository: ThemeConfigRepository = koinInject()
    val songVideoViewModel: SongVideoViewModel = koinInject()
    val songVideoFullscreen by remember(songVideoViewModel) { songVideoViewModel.fullscreen }
        .collectAsState(initial = false)
    val songVideoEmbedded by remember(songVideoViewModel) { songVideoViewModel.embedded }
        .collectAsState(initial = false)
    val songVideoUiState by remember(songVideoViewModel) { songVideoViewModel.state }
        .collectAsState()
    val videoWindowMode by remember(songVideoViewModel) { songVideoViewModel.windowMode }
        .collectAsState(initial = SongVideoWindowMode.FULLSCREEN)
    var videoOverlayVisible by remember { mutableStateOf(false) }
    var videoPlacementActive by remember { mutableStateOf(false) }
    var videoRestorePlacement by remember { mutableStateOf(WindowPlacement.Floating) }
    var videoRestoreSize by remember { mutableStateOf(windowState.size) }
    var videoRestorePosition by remember { mutableStateOf(windowState.position) }

    // Entrada al vídeo: si el modo elegido (pantalla completa o maximizada)
    // requiere cambiar la ventana principal, se hace bajo la cortina y el
    // overlay compartido entra al desvelar la cortina.
    LaunchedEffect(songVideoFullscreen, videoWindowMode) {
        if (!songVideoFullscreen) return@LaunchedEffect
        if (!videoPlacementActive) {
            videoPlacementActive = true
            videoRestorePlacement = windowState.placement
            videoRestoreSize = windowState.size
            videoRestorePosition = windowState.position
        }
        val target = when (videoWindowMode) {
            SongVideoWindowMode.FULLSCREEN -> WindowPlacement.Fullscreen
            SongVideoWindowMode.MAXIMIZED -> WindowPlacement.Maximized
        }
        if (windowState.placement != target) {
            fullscreenCoverAlpha.animateTo(
                targetValue = 1f,
                animationSpec = tween(100, easing = FastOutSlowInEasing),
            )
            windowState.placement = target
            repeat(3) { androidx.compose.runtime.withFrameNanos { } }
            delay(40)
            fullscreenCoverAlpha.animateTo(
                targetValue = 0f,
                animationSpec = tween(140, easing = FastOutSlowInEasing),
            )
        }
        // El shared transition arranca con la ventana ya en su placement final
        // y la cortina fuera, para que el morph portada -> vídeo se vea entero.
        videoOverlayVisible = true
        if (fullscreenCoverAlpha.value > 0.001f) {
            fullscreenCoverAlpha.animateTo(
                targetValue = 0f,
                animationSpec = tween(140, easing = FastOutSlowInEasing),
            )
        }
    }

    // Salida: primero se anima el shared transition de vuelta a Now Playing y,
    // cuando el overlay ya se liberó (y purgó la memoria de vídeo), se restaura
    // el placement/tamaño/posición anterior bajo la cortina.
    LaunchedEffect(songVideoFullscreen) {
        if (songVideoFullscreen) return@LaunchedEffect
        videoOverlayVisible = false
        if (!videoPlacementActive) return@LaunchedEffect
        songVideoViewModel.awaitOverlayExited()
        val restore = videoRestorePlacement
        val restoreSize = videoRestoreSize
        val restorePosition = videoRestorePosition
        if (windowState.placement != restore) {
            fullscreenCoverAlpha.animateTo(
                targetValue = 1f,
                animationSpec = tween(100, easing = FastOutSlowInEasing),
            )
            windowState.placement = restore
            if (restore == WindowPlacement.Floating) {
                windowState.size = restoreSize
                windowState.position = restorePosition
            }
            repeat(3) { androidx.compose.runtime.withFrameNanos { } }
            delay(40)
            fullscreenCoverAlpha.animateTo(
                targetValue = 0f,
                animationSpec = tween(140, easing = FastOutSlowInEasing),
            )
        } else if (fullscreenCoverAlpha.value > 0.001f) {
            fullscreenCoverAlpha.animateTo(
                targetValue = 0f,
                animationSpec = tween(140, easing = FastOutSlowInEasing),
            )
        }
        videoPlacementActive = false
    }
    val ytmSyncEnabled by remember(userPreferences) { userPreferences.ytmSyncEnabled }.collectAsState(
        false
    )
    val offlineMode by remember(userPreferences) { userPreferences.offlineModeEnabled }.collectAsState(
        false
    )
    val syncState by syncUtils.syncState.collectAsState()
    var showYtmSyncWarningFromMenu by remember { mutableStateOf(false) }

    val isLoggedIn by remember { AccountManager.loginState }.collectAsState(false)
    val accountInfo by produceState<AccountInfo?>(initialValue = null, isLoggedIn) {
        value =
            if (isLoggedIn && !AotRuntime.isTraining()) YouTube.accountInfo().getOrNull() else null
    }

    fun handleExit() {
        scope.launch {
            userPreferences.setWindowState(
                maximized = windowState.placement == WindowPlacement.Maximized,
                width = windowState.size.width.value.toInt(),
                height = windowState.size.height.value.toInt(),
            )
            onExit()
        }
    }

    val playerUiState by playerViewModel.uiState.collectAsState()

    val currentSong = playerUiState.currentSong
    val videoPresented = (songVideoFullscreen || songVideoEmbedded) &&
        songVideoUiState.songId != null && songVideoUiState.songId == currentSong?.id
    val audioIsPlaying = when (playerUiState.playbackState) {
        PlaybackState.PLAYING,
        PlaybackState.BUFFERING,
            -> true

        PlaybackState.LOADING -> playerUiState.currentSong != null
        else -> false
    }
    val videoIsPlaying = videoPresented && (
        songVideoUiState.isPlaying || songVideoUiState.isBuffering ||
            (songVideoUiState.loading && songVideoUiState.error == null)
    )
    val isPlaying = if (videoPresented) videoIsPlaying else audioIsPlaying

    val appLocale by remember(userPreferences) { userPreferences.locale }.collectAsState(AppLocale.SYSTEM)
    LaunchedEffect(appLocale) {
        val newLocale = appLocale.tag?.let { Locale.forLanguageTag(it) }
        if (newLocale != null) Locale.setDefault(newLocale)
    }

    val dynamicColorEnabled by remember(userPreferences) { userPreferences.dynamicColorFromArtwork }.collectAsState(
        false
    )
    val artworkColors = if (dynamicColorEnabled) {
        rememberArtworkColors(currentSong?.thumbnailUrl)
    } else {
        ArtworkColors.Default
    }
    val themeMode by remember(userPreferences) { userPreferences.themeMode }.collectAsState(
        ThemeMode.SYSTEM
    )
    val appMode by remember(userPreferences) { userPreferences.appMode }.collectAsState(AppMode.MUSIC)
    val sidePanelLastPref by remember(userPreferences) { userPreferences.sidePanelLast }
        .collectAsState(SidePanelKind.QUEUE)
    val sidePanelOpenPref by remember(userPreferences) { userPreferences.sidePanelOpen }
        .collectAsState(false)
    val youtubeRegion by remember(userPreferences) { userPreferences.youtubeRegion }.collectAsState(
        YouTubeRegion.SYSTEM
    )
    val animationsEnabledPref by remember(userPreferences) { userPreferences.animationsEnabled }.collectAsState(
        true
    )
    val motionProfile by remember(userPreferences) { userPreferences.motionProfile }.collectAsState(
        MotionProfile.BALANCED
    )
    val animationsEnabled = animationsEnabledPref && motionProfile != MotionProfile.INSTANT
    val reduceTransparency by remember(userPreferences) { userPreferences.reduceTransparency }.collectAsState(false)
    val highContrast by remember(userPreferences) { userPreferences.highContrast }.collectAsState(false)

//    val youtubePlayerService: YouTubePlayerService = koinInject()
//    val youtubeWatchViewModel: YouTubeWatchViewModel = koinInject()
//    val youtubeFullscreen by youtubePlayerService.fullscreen.collectAsState()

    if (!isVisible || minimizeToTray) {
        TrayCustom(
            playerViewModel = playerViewModel,
            onToggleVisibility = { isVisible = !isVisible },
            onShow = { isVisible = true },
            handleExit = ::handleExit
        )
    }

    // por si tiene la region en America Latina
    LaunchedEffect(youtubeRegion) {
        if (youtubeRegion == YouTubeRegion.SYSTEM) {
            val sysLocale = Locale.getDefault()
            val rawCountry = sysLocale.country
            val rawLang = sysLocale.toLanguageTag()
            val safeGl =
                if (rawCountry.matches(Regex("^[a-zA-Z]{2}$"))) rawCountry.uppercase() else "US"
            val safeHl =
                if (rawLang.matches(Regex("^[a-zA-Z]{2}(-[a-zA-Z]{2})?$"))) rawLang else "en-US"
            YouTube.locale = YouTubeLocale(safeGl, safeHl)
        } else {
            YouTube.locale = YouTubeLocale(youtubeRegion.gl, youtubeRegion.hl)
        }
    }

    val isDark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    val themeConfig by themeConfigRepository.config.collectAsState()
    val configUiScale = themeConfig.typography.uiScale.coerceIn(0.7f, 2f)
    val configTextScale = themeConfig.typography.textScale.coerceIn(0.85f, 1.3f)
    val backgroundAppStyle by userPreferences.appBackgroundStyle.collectAsState(BackgroundStyle.SOLID_COLOR)
    val forceSolidBackground = reduceTransparency || highContrast
    val effectiveBackgroundStyle = if (forceSolidBackground) BackgroundStyle.SOLID_COLOR else backgroundAppStyle
    val liquidGlassEnabled by userPreferences.liquidGlassEnabled.collectAsState(
        initial = startedWithLiquidGlass
    )

    // Solo funciona el cambiar entre glass o no cuando la app se reinicia en modo glass
    val effectiveLiquidGlass = startedWithLiquidGlass &&
            liquidGlassEnabled && effectiveBackgroundStyle == BackgroundStyle.SOLID_COLOR && !forceSolidBackground

    // Fuentes Haze: solo se adjuntan si algun consumidor las va a usar (glass o
    // blur de rail/FAB). Sin consumidor, Haze trackea el dano por frame en el
    // hilo main igualmente (LayerDamageTracker en las muestras JFR).
    val railTranslucent by userPreferences.navigationRailTranslucent.collectAsState(true)
    val navigationRailStyle by userPreferences.navigationRailStyle.collectAsState(NavigationRailStyle.DEFAULT)
    val hazeBlurActive = railTranslucent && !forceSolidBackground
    val hazeContentActive = effectiveLiquidGlass || hazeBlurActive || navigationRailStyle == NavigationRailStyle.FAB

    // Ajustes del material (sliders de Ajustes → preview en vivo).
    val glassBlur by userPreferences.liquidGlassBlur.collectAsState(16f)
    val glassBaseAlpha by userPreferences.liquidGlassBaseAlpha.collectAsState(0.9f)
    val glassSpecular by userPreferences.liquidGlassSpecular.collectAsState(0.55f)
    val glassRefraction by userPreferences.liquidGlassRefraction.collectAsState(0.8f)

    val glassTuning = remember(glassBlur, glassBaseAlpha, glassSpecular, glassRefraction) {
        LiquidGlassTuning(
            blurDp = glassBlur,
            baseAlpha = glassBaseAlpha,
            specular = glassSpecular,
            refraction = glassRefraction,
        )
    }


    val railHazeState = rememberHazeState()
    val appContentHazeState = rememberHazeState()
    val contentHazeState = rememberHazeState()
    val nowPlayingAutoHide = remember { NowPlayingAutoHide() }

    // No muestres el shell con los valores de fallback de collectAsState: la
    // configuracion guardada, las preferencias visuales y la cola se hidratan
    // de forma asincrona. Esperamos a que todas esten listas antes de crear
    // elementos con transiciones de layout/color (incluido el MiniPlayer).
    var startupVisualStateReady by remember { mutableStateOf(false) }
    LaunchedEffect(userPreferences, themeConfigRepository, playerViewModel) {
        themeConfigRepository.isLoaded.first { it }
        playerViewModel.queueRestored.first { it }
        listOf(
            userPreferences.themeMode,
            userPreferences.dynamicColorFromArtwork,
            userPreferences.themePalette,
            userPreferences.themePaletteStyle,
            userPreferences.themeCustomSeed,
            userPreferences.darkLevel,
            userPreferences.appBackgroundStyle,
            userPreferences.layoutMode,
            userPreferences.cornerStyle,
            userPreferences.selectedFont,
            userPreferences.uiScale,
            userPreferences.navigationRailStyle,
            userPreferences.miniPlayerStyle,
            userPreferences.miniPlayerBackgroundStyle,
            userPreferences.liquidGlassEnabled,
            userPreferences.animationsEnabled,
            userPreferences.motionProfile,
            userPreferences.reduceTransparency,
            userPreferences.highContrast,
            userPreferences.tintIntensity,
            userPreferences.uiDensity,
            userPreferences.navigationRailTranslucent,
            userPreferences.appMode,
            userPreferences.titleBarCenter,
            userPreferences.showAppNameInTitleBar,
            userPreferences.sidePanelLast,
            userPreferences.sidePanelOpen,
        ).forEach { it.first() }
        // Deja que collectAsState consuma las primeras emisiones antes de
        // permitir que el shell se componga.
        androidx.compose.runtime.withFrameNanos { }
        startupVisualStateReady = true
    }

    AppTheme(artworkColors = artworkColors, userPreferences = userPreferences, config = themeConfig) {
        JewelFreeWindowTheme {
            val playlistsViewModel: LibraryPlaylistsViewModel = koinInject()
            val searchViewModel: SearchViewModel = koinInject()
            val titleBarCenter by remember { userPreferences.titleBarCenter }
                .collectAsState(TitleBarCenterContent.NOW_PLAYING)
            val showAppNameInTitleBar by remember(userPreferences) { userPreferences.showAppNameInTitleBar }
                .collectAsState(true)
            val songsOnly by remember { userPreferences.hideVideoSongs }.collectAsState(false)
            var showSearchDialog by remember { mutableStateOf(false) }
            var titleBarMenuExpanded by remember { mutableStateOf(false) }
            var railVisible by remember { mutableStateOf(true) }
            val sidePanelState = remember {
                SidePanelState(
                    initialLast = sidePanelLastPref,
                    initiallyOpen = sidePanelOpenPref && appMode == AppMode.MUSIC,
                    onPersist = { last, open ->
                        scope.launch {
                            userPreferences.setSidePanelLast(last)
                            userPreferences.setSidePanelOpen(open)
                        }
                    },
                )
            }
            val openSearchOverlay = { showSearchDialog = true }
            val submitSearch: (String) -> Unit = { q ->
                showSearchDialog = false
                searchViewModel.onQueryChange(q)
                searchViewModel.search()
                rootComponent.navigateTo(example.nucleus.navigation.ScreenConfig.Search)
            }
            CompositionLocalProvider(
                LocalArtworkColors provides artworkColors,
                LocalSnackbarHostState provides snackbarHostState,
                LocalSnackbarScope provides scope,
                LocalPlayerViewModel provides playerViewModel,
                LocalDownloadViewModel provides downloadViewModel,
                LocalPlaylistsViewModel provides playlistsViewModel,
                LocalUserPreferences provides userPreferences,
                LocalAnimationsEnabled provides animationsEnabled,
                LocalLiquidGlass provides effectiveLiquidGlass,
                LocalLiquidGlassCanToggleLive provides startedWithLiquidGlass,
                LocalLiquidGlassTuning provides glassTuning,
                LocalGlassHaze provides appContentHazeState,
                LocalContentHaze provides contentHazeState,
                LocalRailHaze provides railHazeState,
                LocalNowPlayingAutoHide provides nowPlayingAutoHide,
                LocalWindowFullscreenTest provides fullscreenTestState,
            ) {
                // Se va a deshabilitar para no depender de AWT o SWING de Java, para manejar la ventana con TAO de nucleus
                val taskbarWidgetEnabled by remember(userPreferences) { userPreferences.taskbarWidgetEnabled }
                    .collectAsState(false)
                if (taskbarWidgetEnabled) {
                    TaskBarMediaWidget(
                        playerViewModel = playerViewModel,
                        userPreferences = userPreferences,
                        animationsEnabled = animationsEnabled,
                        onExit = { handleExit() },
                        onShowWindow = { isVisible = true },
                    )
                }

                // El estado de navegación se lee ANTES de construir la barra de título, porque de
                // él depende su estilo (transparente en Now Playing, opaca en el resto).
                val isSquareLayout = LocalLayoutMode.current == LayoutMode.SQUARE
                val navStack by rootComponent.childStack.subscribeAsState()
                val canGoBack = navStack.items.size > 1
                var nowPlayingOverlay by remember { mutableStateOf(false) }
                val isOnNowPlaying =
                    navStack.active.configuration is ScreenConfig.NowPlaying || nowPlayingOverlay
                LaunchedEffect(isOnNowPlaying) {
                    if (isOnNowPlaying) titleBarMenuExpanded = false
                }

                val titleBarHeight = 36.dp

                val titleBarStyle = TitleBarStyle(
                    colors = TitleBarColors(
                        background = if (isOnNowPlaying) Color.Transparent else LocalChromeSurface.current,
                        inactiveBackground = if (isOnNowPlaying) Color.Transparent else LocalChromeSurface.current,
                        border = Color.Transparent,
                        content = MaterialTheme.colorScheme.onSurface,
                    ),
                    metrics = TitleBarMetrics(height = titleBarHeight),
                )

                NucleusDecoratedWindowTheme(isDark = isDark, titleBarStyle = titleBarStyle) {

                    DecoratedWindow(
                        onCloseRequest = {
                            if (minimizeToTray) isVisible = false else handleExit()
                        },
                        state = windowState,
                        visible = isVisible,
                        title = currentSong?.title ?: stringResource(Res.string.app_name),
                        icon = painterResource(Res.drawable.PaltaSound),
                        minimumSize = DpSize(900.dp, 600.dp),
                        onPreviewKeyEvent = { event ->
                            if (event.type == KeyEventType.KeyDown) {
                                val videoHandled = if (songVideoFullscreen || videoOverlayVisible) {
                                    when (event.key) {
                                        Key.Escape, Key.Back -> {
                                            songVideoViewModel.closeFullscreen()
                                            true
                                        }
                                        Key.Spacebar -> {
                                            songVideoViewModel.togglePlayPause()
                                            true
                                        }
                                        Key.DirectionLeft -> {
                                            songVideoViewModel.seekRelative(-5_000L)
                                            true
                                        }
                                        Key.DirectionRight -> {
                                            songVideoViewModel.seekRelative(5_000L)
                                            true
                                        }
                                        Key.DirectionUp -> {
                                            songVideoViewModel.nudgeVolume(5)
                                            true
                                        }
                                        Key.DirectionDown -> {
                                            songVideoViewModel.nudgeVolume(-5)
                                            true
                                        }
                                        Key.M -> {
                                            songVideoViewModel.toggleMute()
                                            true
                                        }
                                        Key.F -> {
                                            songVideoViewModel.toggleWindowMode()
                                            true
                                        }
                                        else -> false
                                    }
                                } else false
                                if (videoHandled) {
                                    true
                                } else when {
                                    (event.isCtrlPressed || event.isMetaPressed) && event.key == Key.S -> {
                                        showSearchDialog = true
                                        true
                                    }
                                    event.key == Key.Escape && showSearchDialog -> {
                                        showSearchDialog = false
                                        true
                                    }
                                    event.key == Key.Escape && fullscreenTestState.isFullscreen -> {
                                        fullscreenTestState.onToggle()
                                        true
                                    }
                                    else -> false
                                }
                            } else false
                        },
                    ) {

                        WindowAppearance(
                            if (isDark) WindowAppearanceMode.Dark else WindowAppearanceMode.Light
                        )

                        // Este era el problema del bg que teníamos antes :D, aunque ya lo soluciona Nucleus
                        AnimatedWindowBackground()

                        if (!startupVisualStateReady) {
                            Box(
                                Modifier.fillMaxSize().background(
                                    if (isDark) Color(0xFF101010) else Color(0xFFF8F8F8)
                                )
                            )
                        } else {

                        val updateStatus by appViewModel.updateStatus.collectAsState()
                        val showInstallPrompt by appViewModel.showInstallPrompt.collectAsState()
                        LaunchedEffect(Unit) {
                            if (!AotRuntime.isTraining()) {
                                appViewModel.checkForNativeMigrationFailure()
                                appViewModel.checkForUpdates()
                            }
                        }

                        WindowsTaskbarIntegration(
                            isVisible = isVisible,
                            isPlaying = isPlaying,
                            onPrevious = { playerViewModel.previous() },
                            onPlayPause = { playerViewModel.togglePlayPause() },
                            onNext = { playerViewModel.next() },
                        )

                        UpdateReadyDialog(
                            updateStatus = updateStatus,
                            showInstallPrompt = showInstallPrompt,
                            onInstall = { appViewModel.installUpdate { handleExit() } },
                            onPostpone = { appViewModel.postponeInstall() },
                        )

                        val showMigrationPrompt by appViewModel.showMigrationPrompt.collectAsState()
                        val migrationFailure by appViewModel.migrationFailure.collectAsState()
                        UpdateNativeMigrationDialog(
                            show = showMigrationPrompt && migrationFailure == null,
                            latestVersion = (updateStatus as? UpdateStatus.ManualOnly)
                                ?.info?.latestVersion.orEmpty(),
                            onMigrate = { appViewModel.migrateToNative() },
                            onPostpone = { appViewModel.postponeMigration() },
                        )

                        NativeMigrationFailureDialog(
                            show = migrationFailure != null,
                            version = migrationFailure?.version,
                            exitCode = migrationFailure?.exitCode,
                            detail = migrationFailure?.detail,
                            onRetry = {
                                appViewModel.dismissNativeMigrationFailure()
                                appViewModel.migrateToNative()
                            },
                            onDismiss = { appViewModel.dismissNativeMigrationFailure() },
                        )

                        YtmSyncWarningDialog(
                            show = showYtmSyncWarningFromMenu,
                            onConfirm = {
                                scope.launch { userPreferences.setYtmSyncEnabled(true) }
                                showYtmSyncWarningFromMenu = false
                            },
                            onDismiss = { showYtmSyncWarningFromMenu = false },
                        )

                        UnsentCrashReportsDialog()

                        val mpvError by playerViewModel.mpvError.collectAsState()
                        if (mpvError != null) {
                            val scheme = MaterialTheme.colorScheme
                            GlassAlertDialog(
                                onDismissRequest = { playerViewModel.clearMpvError() },
                                containerColor = scheme.surfaceContainerHigh,
                                titleContentColor = scheme.onSurface,
                                textContentColor = scheme.onSurfaceVariant,
                                title = {
                                    Text(
                                        stringResource(Res.string.mpv_error_title),
                                        color = scheme.onSurface
                                    )
                                },
                                text = { Text(mpvError ?: "", color = scheme.onSurfaceVariant) },
                                confirmButton = {
                                    PButtonText(onClick = { playerViewModel.clearMpvError() }) {
                                        Text(
                                            stringResource(Res.string.mpv_error_ok),
                                            color = scheme.primary
                                        )
                                    }
                                },
                            )
                        }

                        if (showSearchDialog) {
                            TitleBarSearchDialog(
                                songsOnly = songsOnly,
                                onDismiss = { showSearchDialog = false },
                                onSearch = submitSearch,
                                onOpenItem = { item: YTItem ->
                                    showSearchDialog = false
                                    onYTItemClick(item, rootComponent::navigateTo, playerViewModel)
                                },
                            )
                        }


                        BackgroundStyle(
                            imageUrl = playerUiState.currentSong?.thumbnailUrl,
                            backgroundStyle = effectiveBackgroundStyle,
                            modifier = Modifier.then(if (effectiveLiquidGlass) Modifier.hazeSource(appContentHazeState) else Modifier),
                            backgroundModifier = Modifier
                                .then(if (hazeBlurActive || effectiveLiquidGlass) Modifier.hazeSource(railHazeState) else Modifier)
                                .then(if (hazeContentActive) Modifier.hazeSource(contentHazeState) else Modifier),
                        ) {
                            AppHeroBackdropLayer(
                                modifier = Modifier.then(if (hazeContentActive) Modifier.hazeSource(contentHazeState) else Modifier),
                            )
                            val titleBar: @Composable () -> Unit = {
                                TitleBar(
                                    modifier = if (isSquareLayout) Modifier else Modifier.macOSLargeCornerRadius(),
                                    style = titleBarStyle
                                ) {
                                    DesktopTitleBar(
                                        currentSong = currentSong?.title
                                            ?.takeIf { appMode == AppMode.MUSIC },
                                        showAppName = showAppNameInTitleBar,
                                        centerContent = if (isOnNowPlaying) {
                                            TitleBarCenterContent.NOW_PLAYING
                                        } else {
                                            titleBarCenter
                                        },
                                        onOpenSearch = openSearchOverlay,
                                        onOpenListenTogether = { sidePanelState.toggle(SidePanelKind.LISTEN_TOGETHER) },
                                        onOpenAccount = { rootComponent.switchTab(ScreenConfig.Account) },
                                        onOpenSettings = { rootComponent.switchTab(ScreenConfig.Settings) },
                                        isPlaying = isPlaying && appMode == AppMode.MUSIC,
                                        isLoggedIn = isLoggedIn,
                                        titleBarMenuExpanded = titleBarMenuExpanded,
                                        onTitleBarMenuExpandedChange = { titleBarMenuExpanded = it },
                                        accountInfo = accountInfo,
                                        appMode = appMode,
                                        onModeChange = { mode ->
                                            scope.launch { userPreferences.setAppMode(mode) }
                                        },
                                        ytmSyncEnabled = ytmSyncEnabled,
                                        isSyncing = syncState.overallStatus is example.nucleus.utils.SyncStatus.Syncing,
                                        isOfflineMode = offlineMode,
                                        canGoBack = canGoBack || nowPlayingOverlay,
                                        onBack = {
                                            if (nowPlayingOverlay) {
                                                nowPlayingOverlay = false
                                                if (navStack.active.configuration is ScreenConfig.NowPlaying) {
                                                    rootComponent.onBack()
                                                }
                                            } else if (canGoBack) rootComponent.onBack()
                                        },
                                        onRefresh = { rootComponent.refresh() },
                                        onToggleOfflineMode = { enabled ->
                                            scope.launch {
                                                userPreferences.setOfflineModeEnabled(
                                                    enabled
                                                )
                                            }
                                        },
                                        onToggleSync = { enabled ->
                                            scope.launch { userPreferences.setYtmSyncEnabled(enabled) }
                                        },
                                        onSyncNow = { syncUtils.performFullSync() },
                                        isRailVisible = railVisible,
                                        onToggleRail = { railVisible = !railVisible },
                                        isSidePanelOpen = sidePanelState.isOpen,
                                        onToggleSidePanel = { sidePanelState.toggleLast() },
                                        minimal = isOnNowPlaying,
                                    )
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        // Con backdrop activo el alpha lo aplica solo el
                                        // chrome (titleBar/rail/contenido): si esta caja
                                        // tambien lavara, habria doble alpha y las franjas
                                        // del chrome se verian mas claras que el contenido.
                                        if (LocalAppBackdrop.current.active) {
                                            Color.Transparent
                                        } else {
                                            LocalChromeSurface.current
                                        },
                                    )
                            ) {
                                Column {

                                    // esto es por si tiene el layout cuadrado y el nowplaying ta apagao
                                    if (!isOnNowPlaying) {
                                        titleBar()
                                        if (isSquareLayout) {
                                            HorizontalDivider(
                                                color = MaterialTheme.colorScheme.outlineVariant,
                                                thickness = 1.dp
                                            )
                                        }
                                    }
                                    CompositionLocalProvider(
                                        LocalDensity provides Density(
                                            density = (LocalDensity.current.density * configUiScale)
                                                .takeIf { it.isFinite() && it > 0.01f } ?: LocalDensity.current.density,
                                            fontScale = LocalDensity.current.fontScale * configTextScale,
                                        ),
                                        LocalTitleBarOverlayInset provides if (isOnNowPlaying) {
                                            titleBarHeight
                                        } else {
                                            0.dp
                                        },
                                    )
                                    {
                                        key(appLocale) {
                                            NavigationDesktop(
                                                rootComponent = rootComponent,
                                                userPreferences = userPreferences,
                                                canToggleLiquidGlassLive = startedWithLiquidGlass,
                                                appMode = appMode,
                                                nowPlayingOverlay = nowPlayingOverlay,
                                                onNowPlayingOverlayChange = {
                                                    nowPlayingOverlay = it
                                                },
                                                videoOverlayVisible = videoOverlayVisible,
                                                railVisible = railVisible,
                                                sidePanelState = sidePanelState,
                                            )
                                        }
                                    }
                                }


                                if (isOnNowPlaying && !videoOverlayVisible && !songVideoFullscreen && !videoPlacementActive) {
                                    titleBar()
                                }

                                if (titleBarMenuExpanded && !isOnNowPlaying) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(Color.Black.copy(alpha = 0.42f))
                                            .clickable { titleBarMenuExpanded = false },
                                    )
                                }
                            }
                        }
                        WindowFullscreenCurtain(
                            alpha = { fullscreenCoverAlpha.value },
                            color = if (songVideoFullscreen || videoOverlayVisible || videoPlacementActive) {
                                Color.Black
                            } else {
                                MaterialTheme.colorScheme.background
                            },
                        )
                        }
                    }
                }
            }
        }
    }
}
