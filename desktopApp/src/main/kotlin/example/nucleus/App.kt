package example.nucleus


import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import example.nucleus.ui.components.glass.GlassAlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowState
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.metrolist.innertube.YouTube
import com.metrolist.innertube.models.AccountInfo
import com.metrolist.innertube.models.YouTubeLocale
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import dev.nucleusframework.application.DecoratedWindow
import dev.nucleusframework.application.NucleusApplicationScope
import dev.nucleusframework.application.NucleusDecoratedWindowScope
import dev.nucleusframework.aot.runtime.AotRuntime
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
import example.nucleus.data.repository.ThemeMode
import example.nucleus.data.repository.UserPreferencesRepository
import example.nucleus.data.repository.YouTubeRegion
import example.nucleus.navigation.NavigationDesktop
import example.nucleus.navigation.RootComponent
import example.nucleus.navigation.ScreenConfig
import example.nucleus.overlay.GlobalHotkeyManager
import example.nucleus.overlay.HotkeyCombo
import example.nucleus.player.PlaybackState
import example.nucleus.player.YouTubePlayerService
import example.nucleus.platform.Platform
import example.nucleus.generated.resources.Res
import example.nucleus.generated.resources.*
import example.nucleus.ui.components.CoilSetup
import example.nucleus.ui.components.artwork.ArtworkColors
import example.nucleus.ui.components.artwork.LocalArtworkColors
import example.nucleus.ui.components.artwork.rememberArtworkColors
import example.nucleus.ui.components.background.BackgroundStyle
import example.nucleus.ui.youtube.YouTubeFullscreenWindow
import example.nucleus.ui.themes.AppTheme
import example.nucleus.utils.LocalDownloadViewModel
import example.nucleus.utils.LocalPlayerViewModel
import example.nucleus.utils.LocalPlaylistsViewModel
import example.nucleus.utils.LocalSnackbarHostState
import example.nucleus.utils.LocalSnackbarScope
import example.nucleus.utils.LocalUserPreferences
import example.nucleus.utils.LocalAnimationsEnabled
import example.nucleus.viewmodels.AppViewModel
import example.nucleus.viewmodels.DownloadViewModel
import example.nucleus.viewmodels.LibraryPlaylistsViewModel
import example.nucleus.viewmodels.PlayerViewModel
import example.nucleus.viewmodels.YouTubeWatchViewModel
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
import java.util.Locale
import kotlin.time.Duration.Companion.milliseconds
import example.nucleus.ui.themes.LocalChromeSurface
import example.nucleus.ui.themes.LocalLayoutMode
import example.nucleus.ui.themes.LocalTitleBarOverlayInset
import example.nucleus.utils.cipher.PlayerPipelineWarmup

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

@OptIn(androidx.compose.ui.InternalComposeUiApi::class)
@Composable
fun NucleusApplicationScope.App(
    rootComponent: RootComponent,
    appViewModel: AppViewModel,
    playerViewModel: PlayerViewModel,
    downloadViewModel: DownloadViewModel,
    userPreferences: UserPreferencesRepository,
    /** El proceso arrancó con cristal ya activo: sus shaders están compilados. */
    startedWithLiquidGlass: Boolean,
    onExit: () -> Unit,
    windowState: WindowState,
    /** Arrancar con la ventana oculta (lanzamiento al iniciar sesión → directo a la bandeja). */
    startHidden: Boolean = false,
) {
    val appScope = this
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { androidx.compose.material3.SnackbarHostState() }

    var isVisible by remember { mutableStateOf(!startHidden) }
    val minimizeToTray by remember { userPreferences.minimizeToTray }.collectAsState(false)
    val trimMemoryOnTray by remember(userPreferences) { userPreferences.trimMemoryOnTray }.collectAsState(true)

    LaunchedEffect(isVisible, trimMemoryOnTray) {
        if (!isVisible && trimMemoryOnTray) {
            delay(2000.milliseconds)
            runCatching { CoilSetup.evictMemoryCache() }
            example.nucleus.utils.WorkingSetTrimmer.trim()
        }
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

    val hotkeyManager: GlobalHotkeyManager = koinInject()
    val overlayEnabled by remember(userPreferences) { userPreferences.overlayHotkeyEnabled }.collectAsState(true)
    val overlayCode by remember(userPreferences) { userPreferences.overlayHotkeyCode }.collectAsState(0)
    val overlayMods by remember(userPreferences) { userPreferences.overlayHotkeyMods }.collectAsState(0)

    LaunchedEffect(overlayEnabled, overlayCode, overlayMods) {
        // jnativehook (hook nativo global) solo se registra cuando el overlay está activado:
        // si está desactivado, no cargamos su DLL ni el hook del sistema. En training tampoco:
        // un hook global de teclado en CI no aporta nada al perfilado y mete clases nativas.
        val hotkeysLive = overlayEnabled && !AotRuntime.isTraining()
        if (hotkeysLive) hotkeyManager.start() else hotkeyManager.stop()
        hotkeyManager.setEnabled(hotkeysLive)
        hotkeyManager.updateCombo(HotkeyCombo.fromPrefs(overlayCode, overlayMods))
    }

    val syncUtils: example.nucleus.utils.SyncUtils = koinInject()
    val ytmSyncEnabled by remember(userPreferences) { userPreferences.ytmSyncEnabled }.collectAsState(false)
    val offlineMode by remember(userPreferences) { userPreferences.offlineModeEnabled }.collectAsState(false)
    val syncState by syncUtils.syncState.collectAsState()
    var showYtmSyncWarningFromMenu by remember { mutableStateOf(false) }

    val isLoggedIn by remember { AccountManager.loginState }.collectAsState(false)
    val accountInfo by produceState<AccountInfo?>(initialValue = null, isLoggedIn) {
        // En training no se toca red: la cuenta (y sus serializadores/modelos de API) es la
        // mayor fuente de no determinismo entre sesiones de training.
        value = if (isLoggedIn && !AotRuntime.isTraining()) YouTube.accountInfo().getOrNull() else null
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
    // BUFFERING/LOADING con intención de play: no flipar a "pausado" (thumbbar spam + UI mentirosa).
    val isPlaying = when (playerUiState.playbackState) {
        PlaybackState.PLAYING,
        PlaybackState.BUFFERING,
        -> true
        PlaybackState.LOADING -> playerUiState.currentSong != null
        else -> false
    }
    val currentSong = playerUiState.currentSong

    val appLocale by remember(userPreferences) { userPreferences.locale }.collectAsState(AppLocale.SYSTEM)
    LaunchedEffect(appLocale) {
        val newLocale = appLocale.tag?.let { Locale.forLanguageTag(it) }
        if (newLocale != null) Locale.setDefault(newLocale)
    }

    val dynamicColorEnabled by remember(userPreferences) { userPreferences.dynamicColorFromArtwork }.collectAsState(false)
    val artworkColors = if (dynamicColorEnabled) {
        rememberArtworkColors(currentSong?.thumbnailUrl)
    } else {
        ArtworkColors.Default
    }
    val themeMode by remember(userPreferences) { userPreferences.themeMode }.collectAsState(ThemeMode.SYSTEM)
    val appMode by remember(userPreferences) { userPreferences.appMode }.collectAsState(AppMode.MUSIC)
    val youtubeRegion by remember(userPreferences) { userPreferences.youtubeRegion }.collectAsState(YouTubeRegion.SYSTEM)
    val animationsEnabled by remember(userPreferences) { userPreferences.animationsEnabled }.collectAsState(true)
    val youtubePlayerService: YouTubePlayerService = koinInject()
    val youtubeWatchViewModel: YouTubeWatchViewModel = koinInject()
    val youtubeFullscreen by youtubePlayerService.fullscreen.collectAsState()

    if (!isVisible || minimizeToTray) {
        TrayCustom(
            playerViewModel = playerViewModel,
            onToggleVisibility = { isVisible = !isVisible },
            onShow = { isVisible = true },
            handleExit = ::handleExit
        )
    }

    LaunchedEffect(youtubeRegion) {
        if (youtubeRegion == YouTubeRegion.SYSTEM) {
            val sysLocale = Locale.getDefault()
            val rawCountry = sysLocale.country
            val rawLang = sysLocale.toLanguageTag()
            val safeGl = if (rawCountry.matches(Regex("^[a-zA-Z]{2}$"))) rawCountry.uppercase() else "US"
            val safeHl = if (rawLang.matches(Regex("^[a-zA-Z]{2}(-[a-zA-Z]{2})?$"))) rawLang else "en-US"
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

    val uiScaleFactor by userPreferences.uiScale.collectAsState(1f)
    val backgroundAppStyle by userPreferences.appBackgroundStyle.collectAsState(BackgroundStyle.SOLID_COLOR)
    // Si el proceso arrancó en cristal, el primer frame ya debe ser cristal: de
    // lo contrario se compondría material y el cristal entraría en caliente,
    // pagando igualmente la compilación de shaders pero con la ventana visible.
    val liquidGlassEnabled by userPreferences.liquidGlassEnabled.collectAsState(
        initial = startedWithLiquidGlass
    )
    // El cristal solo rinde sobre fondo SÓLIDO: con superficies transparentes
    // (degradado/desenfocado) la fuente queda con huecos y el blur no cubre.
    // Se fija al activar el interruptor y el selector de fondo se bloquea.
    //
    // Haze Glass compila su shader en el primer frame que dibuja cristal; en
    // algunos equipos eso bloquea la UI 7-11 s. Por eso el modo efectivo NO
    // sigue al interruptor si el proceso arrancó en material: se aplica al
    // reiniciar. Si arrancó en cristal, los shaders ya están compilados y el
    // interruptor puede alternar en caliente sin coste.
    val glassCanToggleLive = startedWithLiquidGlass
    val effectiveLiquidGlass = startedWithLiquidGlass &&
        liquidGlassEnabled && backgroundAppStyle == BackgroundStyle.SOLID_COLOR
    // Ajustes del material (sliders de Ajustes → preview en vivo).
    val glassBlur by userPreferences.liquidGlassBlur.collectAsState(16f)
    val glassBaseAlpha by userPreferences.liquidGlassBaseAlpha.collectAsState(0.9f)
    val glassSpecular by userPreferences.liquidGlassSpecular.collectAsState(0.55f)
    val glassRefraction by userPreferences.liquidGlassRefraction.collectAsState(0.8f)
    val glassTuning = remember(glassBlur, glassBaseAlpha, glassSpecular, glassRefraction) {
        example.nucleus.ui.components.glass.LiquidGlassTuning(
            blurDp = glassBlur,
            baseAlpha = glassBaseAlpha,
            specular = glassSpecular,
            refraction = glassRefraction,
        )
    }
    // Fuente propia para el Glass de la navegación (BETA): muestrea solo el fondo
    // de la ventana (cover desenfocado / degradado / color), no el contenido.
    val railHazeState = rememberHazeState()
    val appContentHazeState = rememberHazeState()
    // Fuente del MiniPlayer y menús sobre el contenido: Navigation le ata la
    // fuente a la caja del contenido (patrón sibling). Estado aparte porque
    // appContentHazeState vive en un ancestro y Behind ahí selecciona vacío.
    val contentHazeState = rememberHazeState()

    AppTheme(artworkColors = artworkColors, userPreferences = userPreferences) {

        JewelFreeWindowTheme {
            val playlistsViewModel: LibraryPlaylistsViewModel = koinInject()
            CompositionLocalProvider(
                LocalArtworkColors provides artworkColors,
                LocalSnackbarHostState provides snackbarHostState,
                LocalSnackbarScope provides scope,
                LocalPlayerViewModel provides playerViewModel,
                LocalDownloadViewModel provides downloadViewModel,
                LocalPlaylistsViewModel provides playlistsViewModel,
                LocalUserPreferences provides userPreferences,
                LocalAnimationsEnabled provides animationsEnabled,
                example.nucleus.ui.components.glass.LocalLiquidGlass provides effectiveLiquidGlass,
                example.nucleus.ui.components.glass.LocalLiquidGlassCanToggleLive provides glassCanToggleLive,
                example.nucleus.ui.components.glass.LocalLiquidGlassTuning provides glassTuning,
                example.nucleus.ui.components.glass.LocalGlassHaze provides appContentHazeState,
                example.nucleus.ui.components.glass.LocalContentHaze provides contentHazeState,
                example.nucleus.ui.components.glass.LocalRailHaze provides railHazeState,
                // Haze elige su respuesta claro/oscuro del host (en desktop,
                // LocalSystemTheme = SO), no del tema de la app: con app clara
                // en SO oscuro pintaba cristal oscuro. Se le entrega el tema
                // real de la app para que el cristal la acompañe.
                androidx.compose.ui.LocalSystemTheme provides
                    if (isDark) androidx.compose.ui.SystemTheme.Dark
                    else androidx.compose.ui.SystemTheme.Light,
            ) {
                // Widget de medios dentro de la barra de tareas de Windows (antes de la bandeja).
                // Se compone en su propia ventana, pero hereda estos CompositionLocals y el tema.
                // Opcional: se activa desde Ajustes → Aplicación.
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
                // Overlay de Now Playing: la pantalla vive sobre el contenido sin
                // reemplazar la pila (el fondo queda compuesto, solo viaja la
                // portada). El flag efectivo cubre la ruta legacy en la pila.
                var nowPlayingOverlay by remember { mutableStateOf(false) }
                val isOnNowPlaying =
                    navStack.active.configuration is ScreenConfig.NowPlaying || nowPlayingOverlay

                val titleBarHeight = 36.dp

                val titleBarStyle = TitleBarStyle(
                    colors = TitleBarColors(
                        // En Now Playing la barra se superpone al contenido con fondo transparente:
                        // asi se ve el fondo ambiental de la pantalla detras de los botones, en vez de
                        // una franja opaca de 36dp cortando el degradado. Los botones de caption se
                        // siguen pintando, que es lo unico que no se puede quitar.
                        background = if (isOnNowPlaying) Color.Transparent else LocalChromeSurface.current,
                        inactiveBackground = if (isOnNowPlaying) Color.Transparent else LocalChromeSurface.current,
                        border = Color.Transparent,
                        content = MaterialTheme.colorScheme.onSurface,
                    ),
                    metrics = TitleBarMetrics(height = titleBarHeight),
                )

                NucleusDecoratedWindowTheme(isDark = isDark, titleBarStyle = titleBarStyle) {

                    DecoratedWindow(
                        onCloseRequest = { if (minimizeToTray) isVisible = false else handleExit() },
                        state = windowState,
                        visible = isVisible,
                        title = stringResource(Res.string.app_name),
                        icon = painterResource(Res.drawable.PaltaSound),
                        minimumSize = DpSize(900.dp, 600.dp),
                    ) {

                        // Fuerza a las superficies nativas (botones de caption, menus) a seguir el
                        // tema de la app y no el del SO: si el usuario elige DARK con Windows en
                        // claro, sin esto el chrome nativo se queda claro. NucleusDecoratedWindowTheme
                        // NO hace esto (solo pinta el TitleBarStyle), asi que hay que declararlo.
                        WindowAppearance(
                            if (isDark) WindowAppearanceMode.Dark else WindowAppearanceMode.Light
                        )

                        // Color de borrado de la ventana: lo que se ve al arrancar, durante el
                        // redimensionado en vivo y donde Compose no pinta nada. Sin esto la ventana
                        // arranca en blanco/black antes de que el arbol de Compose dibuje.
                        WindowBackground(MaterialTheme.colorScheme.background)

                        val updateStatus by appViewModel.updateStatus.collectAsState()
                        val showInstallPrompt by appViewModel.showInstallPrompt.collectAsState()
                        LaunchedEffect(Unit) {
                            if (!AotRuntime.isTraining()) appViewModel.checkForUpdates()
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
                                title = { Text(stringResource(Res.string.mpv_error_title), color = scheme.onSurface) },
                                text = { Text(mpvError ?: "", color = scheme.onSurfaceVariant) },
                                confirmButton = {
                                    TextButton(onClick = { playerViewModel.clearMpvError() }) {
                                        Text(stringResource(Res.string.mpv_error_ok), color = scheme.primary)
                                    }
                                },
                            )
                        }

                        BackgroundStyle(
                            imageUrl = playerUiState.currentSong?.thumbnailUrl,
                            backgroundStyle = backgroundAppStyle,
                            modifier = Modifier.hazeSource(appContentHazeState),
                            // El fondo ambiental es SEGUNDA fuente del cristal del
                            // player/menús: con fondo desenfocado/degradado el Surface
                            // del contenido es transparente y la fuente del contenido
                            // queda con huecos (el blur "no rinde"); el fondo cubre
                            // ventana completa y siempre aporta datos.
                            backgroundModifier = Modifier
                                .hazeSource(railHazeState)
                                .hazeSource(contentHazeState),
                        ) {

                            // Definida UNA vez y reutilizada por las dos ramas de abajo. No es que haya dos
                                // barras: es el mismo composable llamado desde dos ramas
                                // excluyentes, porque lo unico que cambia es si se apila encima del
                                // contenido o se superpone (ver mas abajo). Duplicar el contenido
                                // en las dos ramas hacia falta acordarse de tocar los dos sitios cada
                                // vez que DesktopTitleBar gane un parametro.
                                val titleBar: @Composable () -> Unit = {
                                    TitleBar(
                                        modifier = if (isSquareLayout) Modifier else Modifier.macOSLargeCornerRadius(),
                                        style = titleBarStyle
                                    ) {
                                        DesktopTitleBar(
                                            currentSong = currentSong?.title
                                                ?.takeIf { appMode == AppMode.MUSIC },
                                            isPlaying = isPlaying && appMode == AppMode.MUSIC,
                                            isLoggedIn = isLoggedIn,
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
                                                scope.launch { userPreferences.setOfflineModeEnabled(enabled) }
                                            },
                                            onToggleSync = { enabled ->
                                                scope.launch { userPreferences.setYtmSyncEnabled(enabled) }
                                            },
                                            onSyncNow = { syncUtils.performFullSync() },
                                        )
                                    }
                                }

                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(LocalChromeSurface.current)
                                ) {
                                    Column {

                                        // Fuera de Now Playing la barra va APILADA arriba, dentro de la
                                        // columna: reserva su alto y el contenido empieza debajo.
                                        // En fullscreen de vídeo tampoco se compone: el contenido
                                        // llena la ventana y se sale con Esc o con el botón del vídeo.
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
                                        // Esta densidad convierte CADA dp de todo el arbol a px. Con
                                        // un factor <= 0 o NaN (un valor corrupto en DataStore),
                                        // cualquier radio de esquina sale negativo y Compose
                                        // revienta con IllegalArgumentException en createOutline.
                                        // `coerceAtLeast` NO protege de NaN (NaN < x es false), asi
                                        // que el filtro va con takeIf + isFinite. Los presets
                                        // validos van de 0.75 a 1.50: el suelo no altera nada real.
                                        LocalDensity provides Density(
                                            density = (LocalDensity.current.density * uiScaleFactor)
                                                .takeIf { it.isFinite() && it > 0.01f } ?: 1f,
                                            fontScale = LocalDensity.current.fontScale,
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
                                                canToggleLiquidGlassLive = glassCanToggleLive,
                                                appMode = appMode,
                                                nowPlayingOverlay = nowPlayingOverlay,
                                                onNowPlayingOverlayChange = { nowPlayingOverlay = it },
                                            )
                                        }
                                    }
                                }

                                // Barra SUPERPUESTA: solo en Now Playing, por eso no reserva alto y
                                // el contenido deja el hueco con LocalTitleBarOverlayInset. Se queda
                                // siempre visible aunque el auto-hide del resto del cromo actue,
                                // porque es lo unico que da acceso a minimizar/maximizar/cerrar sin
                                // salir de la pantalla.
                                if (isOnNowPlaying) {
                                    titleBar()
                                }
                            }
                        }

                        // Ventana aparte para el vídeo fullscreen: la principal
                        // no cambia de tamaño ni de layout, así no hay transición
                        // de swapchain que pueda dejar frames viejos.
                        YouTubeFullscreenWindow(
                            scope = appScope,
                            playerService = youtubePlayerService,
                            viewModel = youtubeWatchViewModel,
                            visible = youtubeFullscreen,
                        )
                    }
                }
            }
        }
    }
}

// ── Diálogos del ciclo de vida de la ventana ────────────────────────────────

@Composable
private fun UpdateReadyDialog(
    updateStatus: UpdateStatus,
    showInstallPrompt: Boolean,
    onInstall: () -> Unit,
    onPostpone: () -> Unit,
) {
    val readyStatus = updateStatus as? UpdateStatus.Ready
    if (showInstallPrompt && readyStatus != null) {
        val info = readyStatus.info
        // Resolver los colores en esta composición (tema real de la app, incl. modo oscuro),
        // no dentro del content del diálogo, que se compone en su propia ventana y puede
        // caer al tema por defecto (claro) dejando texto negro sobre fondo oscuro.
        val scheme = MaterialTheme.colorScheme
        GlassAlertDialog(
            onDismissRequest = onPostpone,
            containerColor = scheme.surfaceContainerHigh,
            titleContentColor = scheme.onSurface,
            textContentColor = scheme.onSurfaceVariant,
            tonalElevation = 0.dp,
            icon = { Icon(Icons.Rounded.SystemUpdate, null) },
            title = { Text(stringResource(Res.string.update_ready_title), color = scheme.onSurface) },
            text = { Text(stringResource(Res.string.update_ready_message, info.latestVersion), color = scheme.onSurfaceVariant) },
            confirmButton = {
                TextButton(onClick = onInstall) { Text(stringResource(Res.string.update_install_now), color = scheme.primary) }
            },
            dismissButton = {
                TextButton(onClick = onPostpone) { Text(stringResource(Res.string.update_install_later), color = scheme.primary) }
            },
        )
    }
}

@Composable
private fun YtmSyncWarningDialog(
    show: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    if (show) {
        val scheme = MaterialTheme.colorScheme
        GlassAlertDialog(
            onDismissRequest = onDismiss,
            containerColor = scheme.surfaceContainerHigh,
            titleContentColor = scheme.onSurface,
            textContentColor = scheme.onSurfaceVariant,
            tonalElevation = 0.dp,
            title = { Text(stringResource(Res.string.ytm_sync_warning_title), color = scheme.onSurface) },
            text = { Text(stringResource(Res.string.ytm_sync_warning_message), color = scheme.onSurfaceVariant) },
            confirmButton = {
                TextButton(onClick = onConfirm) { Text(stringResource(Res.string.ytm_sync_warning_confirm), color = scheme.primary) }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) { Text(stringResource(Res.string.cancel), color = scheme.primary) }
            },
        )
    }
}

@Composable
private fun UnsentCrashReportsDialog() {
    var unsentCrashReports by remember { mutableStateOf<List<Pair<java.io.File, CrashReport>>>(emptyList()) }
    var showCrashDialog by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        val reports = CrashReportRepository.getUnsentReports()
        if (reports.isNotEmpty()) {
            unsentCrashReports = reports
            showCrashDialog = true
        }
    }
    if (showCrashDialog && unsentCrashReports.isNotEmpty()) {
        CrashReportDialog(
            reports = unsentCrashReports,
            onSend = {
                unsentCrashReports.forEach { (_, report) -> CrashReportRepository.openCrashAsGitHubIssue(report) }
                CrashReportRepository.markAllAsSent()
                showCrashDialog = false
            },
            onDismiss = {
                CrashReportRepository.markAllAsSent()
                showCrashDialog = false
            },
        )
    }
}

// ── Integración con Windows (taskbar / thumb bar) ────────────────────────────

/**
 * Espera el HWND real de la ventana Tao (getNativeHandle, no getHandle — el primero traduce el
 * handle interno de Tao al HWND real vía NativeTaoBridge.nativeHwndHandle; `taoHandle` devuelve el
 * handle interno, que en dev JVM es 1, un placeholder inválido para IsWindow) y subclasea la ventana
 * para los botones de miniaturas de la taskbar.
 */
@Composable
private fun NucleusDecoratedWindowScope.WindowsTaskbarIntegration(
    isVisible: Boolean,
    isPlaying: Boolean,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
) {
    if (!Platform.isWindows) return
    val thumbBar = remember { WindowsThumbBar(onPrevious, onPlayPause, onNext) }

    LaunchedEffect(isVisible) {
        if (!isVisible) return@LaunchedEffect
        var attempts = 0
        while ((nucleusWindow.unsafe.taoWindow?.nativeHandle ?: 0L) == 0L && attempts++ < 100) {
            delay(50.milliseconds)
        }
        val hwnd = nucleusWindow.unsafe.taoWindow?.nativeHandle
        if (hwnd != null && hwnd != 0L) {
            Napier.i("[thumbbar] hwnd=0x${hwnd.toString(16)}")
            thumbBar.init(hwnd)
        }
    }

    LaunchedEffect(isPlaying) {
        thumbBar.setPlaying(isPlaying)
    }
}
