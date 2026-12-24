package example.nucleus

import example.nucleus.ui.components.common.PButtonText
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density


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
import example.nucleus.data.repository.ThemeMode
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
import example.nucleus.navigation.RootComponent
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
import example.nucleus.ui.components.glass.LocalGlassHaze
import example.nucleus.ui.components.glass.LocalLiquidGlass
import example.nucleus.ui.components.glass.LocalLiquidGlassCanToggleLive
import example.nucleus.ui.components.glass.LocalLiquidGlassTuning
import example.nucleus.ui.components.glass.LocalRailHaze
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
 * Espera el HWND real de la ventana Tao (getNativeHandle, no getHandle — el primero traduce el
 * handle interno de Tao al HWND real vía NativeTaoBridge.nativeHwndHandle; `taoHandle` devuelve el
 * handle interno, que en dev JVM es 1, un placeholder inválido para IsWindow) y subclasea la ventana
 * para los botones de miniaturas de la taskbar.
 */
@Composable
fun NucleusDecoratedWindowScope.WindowsTaskbarIntegration(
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
