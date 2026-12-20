package example.nucleus

import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.platform.registerSkikoComposeImplementation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalDensity
import io.github.aakira.napier.Napier
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.rememberWindowState
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import coil3.compose.setSingletonImageLoaderFactory
import com.arkivanov.decompose.DecomposeSettings
import com.arkivanov.decompose.DefaultComponentContext
import com.metrolist.innertube.YouTube
import com.arkivanov.decompose.ExperimentalDecomposeApi
import com.arkivanov.essenty.lifecycle.LifecycleRegistry
import dev.nucleusframework.aot.runtime.AotRuntime
import dev.nucleusframework.aot.runtime.AotRuntimeMode
import dev.nucleusframework.application.aotTraining
import dev.nucleusframework.application.nucleusApplication
import dev.nucleusframework.autolaunch.AutoLaunch
import dev.nucleusframework.core.runtime.SingleInstanceManager
import example.nucleus.bootstrap.AppEnvironment
import example.nucleus.bootstrap.AppStartup
import example.nucleus.bootstrap.PlatformCrashHandler
import example.nucleus.data.account.AccountManager
import example.nucleus.data.repository.BackgroundStyle
import example.nucleus.data.repository.UserPreferencesRepository
import example.nucleus.di.appModule
import example.nucleus.di.dataStoreModule
import example.nucleus.di.themeModule
import example.nucleus.discord.DiscordPlaybackReporter
import example.nucleus.discord.DiscordRpc
import example.nucleus.discord.PlayerProgress
import example.nucleus.lifecycle.AppLifecycleManager
import example.nucleus.logging.AppFileLogger
import example.nucleus.navigation.RootComponent
import example.nucleus.render.RendererBootstrap
import example.nucleus.selftest.SelfTest
import example.nucleus.ui.components.CoilSetup
import example.nucleus.utils.OfflineModeController
import example.nucleus.viewmodels.AppViewModel
import example.nucleus.viewmodels.DownloadViewModel
import example.nucleus.viewmodels.PlayerViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.koin.core.context.GlobalContext.startKoin
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.channels.FileChannel
import java.nio.channels.FileLock
import java.nio.channels.OverlappingFileLockException
import java.nio.file.Files
import kotlin.system.exitProcess

private const val WINDOW_SIZE_TAG = "WindowSize"


/**
 * Arranque en DOS fases, y la separacion es deliberada.
 *
 * El bug: antes todo esto vivia dentro del lambda de `nucleusApplication { }`, que es un
 * scope @Composable. `ProvideNucleusSystemTheme` se realimenta de `darkmode-detector`, asi que al
 * cambiar el tema del SO **recompone** ese contenido y el lambda se vuelve a ejecutar entero. Con
 * `startKoin` dentro, la segunda pasada reventaba con
 *
 *   KoinApplicationAlreadyStartedException: A Koin Application has already been started
 *   at example.nucleus.ComposableSingletons$MainKt.lambda...(main.kt:54)
 *   ... <- ProvideNucleusSystemTheme.recompose
 *
 * O sea: ningun efecto de lado puede vivir en un scope recomponible. Aqui abajo solo queda
 * composicion de verdad (remember, windowState, aotTraining y el arbol de la UI); todo lo que
 * muta el mundo ocurre antes, una sola vez, en el cuerpo de `main`.
 */
/**
 * Candado temprano de instancia única. Nucleus adquiere el suyo recién dentro de
 * nucleusApplication, cuando Koin y DataStore ya se construyeron; si dos procesos
 * abren el mismo user.preferences_pb, el rename atómico falla en Windows. Aquí se
 * corta a la segunda instancia antes de tocar Koin/DataStore y se le pide a la
 * instancia viva que Nucleus restaure su ventana.
 */
private object EarlySingleInstanceGuard {
    private var channel: FileChannel? = null
    private var lock: FileLock? = null

    fun acquireOrExit() {
        val config = SingleInstanceManager.configuration
        val lockFile = config.lockFilesDir.resolve("${config.lockIdentifier}.startup.lock").toFile()
        lockFile.parentFile?.mkdirs()
        val acquired = openAndLock(lockFile) ?: run {
            lockFile.delete()
            openAndLock(lockFile)
        }
        if (acquired == null) {
            runCatching {
                Files.deleteIfExists(config.restoreRequestFilePath)
                Files.createFile(config.restoreRequestFilePath)
            }
            exitProcess(0)
        }
        channel = acquired.first
        lock = acquired.second
    }

    private fun openAndLock(file: File): Pair<FileChannel, FileLock>? {
        var ch: FileChannel? = null
        return try {
            ch = RandomAccessFile(file, "rw").channel
            val l = ch.tryLock()
            if (l == null) {
                ch.close()
                null
            } else {
                ch to l
            }
        } catch (e: OverlappingFileLockException) {
            runCatching { ch?.close() }
            null
        } catch (e: IOException) {
            runCatching { ch?.close() }
            null
        }
    }
}

@OptIn(ExperimentalDecomposeApi::class, InternalComposeUiApi::class)
fun main(args: Array<String>) {
    EarlySingleInstanceGuard.acquireOrExit()

    // La distribución JVM recibe este límite por jvmArgs (16M), pero la Native Image no
    // tiene .cfg de lanzador: sin esto, Nucleus usa su default de 256M para el caché de
    // recursos GPU de Skia. Se fija antes de crear cualquier contexto Skia.
    if (System.getProperty("skiko.gpu.resourceCacheLimit") == null) {
        System.setProperty("skiko.gpu.resourceCacheLimit", "16M")
    }

    // CMP 1.13 exige que el backend de ventana registre los gráficos Skia
    // (PlatformGraphicsRegistry); el Tao de nucleus 3.0.0-dev no lo hace y
    // `ImageBitmap` revienta al abrir la ventana. Es idempotente (mismo
    // singleton SkikoGraphics): si nucleus lo registra después, es no-op.
    runCatching { registerSkikoComposeImplementation() }
        .onFailure { PlatformCrashHandler.logStartupError("No se pudo registrar el backend gráfico Skiko", it) }

    RendererBootstrap.initialize()

    // ─────────── Fase 1: arranque, una sola vez, FUERA de composicion ───────────
    // Arrancamos la aplicacion en la bandeja del sistema y minimizada
    val startedAtLogin = runCatching {
        AutoLaunch.wasStartedAtLogin(args)
    }.getOrDefault(false)

    DecomposeSettings.update { DecomposeSettings(mainThreadCheckEnabled = false) }
    AppEnvironment.initialize()
    PlatformCrashHandler.register()

    val koinApp = PlatformCrashHandler.runSafely("Error al iniciar Koin") {
        startKoin { modules(appModule, dataStoreModule, themeModule) }
    }
    val koin = koinApp.koin

    val userPreferencesRepository = PlatformCrashHandler.runSafely("Error creando UserPreferencesRepository") {
        koin.get<UserPreferencesRepository>()
    }

    runBlocking {

        // Quitamos el layout Island por si algun usuario aun lo tiene xd

        // Los logs se va pa los archivos si el usuario lo tiene permitivo
        AppFileLogger.applyPreferences(
            logToFile = userPreferencesRepository.logToFile.first(),
            verbose = userPreferencesRepository.logVerbose.first(),
        )
    }

    PlatformCrashHandler.runSafely("Error iniciando AccountManager") {
        val dataStore = koin.get<DataStore<Preferences>>()
        AccountManager.init(dataStore)
    }

    koin.get<OfflineModeController>()

    // Modo de autodiagnostico oculto para CI (no afecta al arranque normal).
    if (SelfTest.isRequested(args)) {
        val exitCode = runBlocking { SelfTest.run(koin) }
        exitProcess(exitCode)
    }

    val playerViewModel = PlatformCrashHandler.runSafely("Error creando PlayerViewModel") {
        koin.get<PlayerViewModel>()
    }
    val downloadViewModel = PlatformCrashHandler.runSafely("Error creando DownloadViewModel") {
        koin.get<DownloadViewModel>()
    }
    val appViewModel = PlatformCrashHandler.runSafely("Error creando AppViewModel") {
        koin.get<AppViewModel>()
    }
    val lifecycleManager = koin.get<AppLifecycleManager>()

    // Quitamos los servicios diferidos MPV y Media controls y LT, para que no lo entrene el AOT
    if (AotRuntime.mode() != AotRuntimeMode.TRAINING) {
        AppStartup.startDeferred(playerViewModel)

        // Discord Rich Presence vía IPC: sin OAuth ni login. El reporter observa
        // al reproductor y el transporte vive solo si el interruptor está activo.
        val discordRpc = koin.get<DiscordRpc>()
        val discordReporter = koin.get<DiscordPlaybackReporter>()
        discordRpc.start()
        discordReporter.start(
            enabled = userPreferencesRepository.discordRpcEnabled,
            uiState = playerViewModel.uiState,
            progress = playerViewModel.progressState.map { PlayerProgress(it.positionMs, it.durationMs) },
        )
    }

    // Agarramos los estados guardados de la ventana, awebo que si
    val saved = runBlocking {
        Triple(
            userPreferencesRepository.windowWidth.first(),
            userPreferencesRepository.windowHeight.first(),
            userPreferencesRepository.windowMaximized.first(),
        )
    }


    val startedWithLiquidGlass = runBlocking {
        userPreferencesRepository.liquidGlassEnabled.first() &&
            userPreferencesRepository.appBackgroundStyle.first() == BackgroundStyle.SOLID_COLOR
    }

    // Límites de caché (Ajustes > Almacenamiento): Coil e InnerTube construyen sus cachés
    // una sola vez al arrancar, así que se leen aquí de forma bloqueante igual que la ventana.
    val imageDiskCacheMb = runBlocking { userPreferencesRepository.imageDiskCacheMb.first() }
    val imageMemoryCacheMb = runBlocking { userPreferencesRepository.imageMemoryCacheMb.first() }
    runBlocking {
        YouTube.setApiCacheMaxBytes(userPreferencesRepository.apiDiskCacheMb.first() * 1024L * 1024L)
    }

    // ─────────── Fase 2: composicion. Solo remember y UI. ───────────
    // En desarrollo Nucleus deja la instancia única apagada por defecto. Aquí
    // la forzamos: dos procesos escribiendo el mismo DataStore hacen fallar el
    // rename atómico de preferences en Windows (aviso de "multiple instances").
    nucleusApplication(args = args, enableSingleInstance = true) {

        setSingletonImageLoaderFactory { context ->
            CoilSetup.createImageLoader(
                context,
                diskCacheMb = imageDiskCacheMb.toLong(),
                memoryCacheMb = imageMemoryCacheMb.toLong(),
            )
        }

        val windowState = rememberWindowState(
            width = saved.first.coerceAtLeast(900).dp,
            height = saved.second.coerceAtLeast(600).dp,
            position = WindowPosition(Alignment.Center),
            placement = if (saved.third) WindowPlacement.Maximized else WindowPlacement.Floating,
        )
        // Diagnóstico de redimensionado/maximizado: registra cada tamaño distinto
        // por el que pasa la ventana y resume la ráfaga al cambiar el placement.
        val density = LocalDensity.current
        LaunchedEffect(windowState) {
            var lastPlacement: WindowPlacement? = null
            var burstCount = 0
            var burstStart = ""
            snapshotFlow { windowState.size to windowState.placement }
                .distinctUntilChanged()
                .collect { (size, placement) ->
                    val sizeLabel = with(density) {
                        "${size.width.value.toInt()}x${size.height.value.toInt()}dp (${size.width.roundToPx()}x${size.height.roundToPx()}px)"
                    }
                    if (placement != lastPlacement) {
                        if (lastPlacement != null) {
                            Napier.i(
                                "placement $lastPlacement -> $placement tras pasar por $burstCount tamaño(s) desde $burstStart",
                                tag = WINDOW_SIZE_TAG,
                            )
                        }
                        lastPlacement = placement
                        burstCount = 0
                        burstStart = sizeLabel
                    }
                    burstCount++
                    Napier.i("size -> $sizeLabel placement=$placement", tag = WINDOW_SIZE_TAG)
                }
        }

        val lifecycle = remember { LifecycleRegistry() }
        val rootComponent = remember {
            RootComponent(DefaultComponentContext(lifecycle))
        }

        aotTraining()

        App(
            rootComponent = rootComponent,
            appViewModel = appViewModel,
            playerViewModel = playerViewModel,
            downloadViewModel = downloadViewModel,
            userPreferences = userPreferencesRepository,
            startedWithLiquidGlass = startedWithLiquidGlass,
            windowState = windowState,
            onExit = { lifecycleManager.cleanUpAndExit() },
            startHidden = startedAtLogin,
        )
    }
}
