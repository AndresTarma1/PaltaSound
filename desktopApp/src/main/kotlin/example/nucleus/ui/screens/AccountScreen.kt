@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package example.nucleus.ui.screens

import example.nucleus.ui.components.common.PButtonIcon
import example.nucleus.ui.components.common.PButtonIconTonal
import example.nucleus.ui.components.common.PButtonPill

import example.nucleus.generated.resources.Res
import example.nucleus.generated.resources.*
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import example.nucleus.navigation.ScreenConfig
import example.nucleus.innertube.YouTube
import example.nucleus.ui.components.ExpressiveEmptyState
import example.nucleus.ui.components.glass.LocalContentHaze
import example.nucleus.ui.components.glass.LocalLiquidGlass
import example.nucleus.ui.components.glass.LocalRailHaze
import example.nucleus.ui.components.images.MusicPlayerImage
import example.nucleus.ui.components.images.PlaceholderType
import example.nucleus.ui.helpers.desktopClickableCursor
import example.nucleus.ui.helpers.desktopInteractiveSurface
import example.nucleus.ui.utils.circleAwareShape
import example.nucleus.ui.screens.shared.CollectionHeroIconButton
import example.nucleus.ui.themes.AppShapes
import example.nucleus.ui.themes.LocalContentEndInset
import example.nucleus.ui.themes.LocalContentStartInset
import example.nucleus.ui.themes.ctaLabel
import example.nucleus.ui.themes.expressiveFadeTween
import example.nucleus.ui.themes.expressiveTween
import example.nucleus.ui.themes.mediaItemTitle
import example.nucleus.ui.themes.screenTitle
import example.nucleus.utils.LocalPlayerViewModel
import example.nucleus.utils.LocalAnimationsEnabled
import example.nucleus.viewmodels.AccountState
import example.nucleus.viewmodels.AccountManagerViewModel
import example.nucleus.innertube.models.PlaylistItem
import example.nucleus.data.account.BrowserCookieExtractor
import example.nucleus.data.account.BrowserLoginHelper
import example.nucleus.data.account.BrowserProfile
import example.nucleus.data.account.CookieExtractResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import example.nucleus.ui.components.layout.AppVerticalScrollPane
import example.nucleus.ui.components.layout.appScrollContentPadding

data class AccountScreenState(
    val uiState: AccountState = AccountState.NotLoggedIn,
    val cookieInput: String = "",
    val cookieWarnings: List<String> = emptyList(),
)

data class AccountActions(
    val onCookieInputChange: (String) -> Unit,
    val onLogin: () -> Unit,
    val onLogout: () -> Unit,
    val onReset: () -> Unit,
    val onRetry: () -> Unit,
    val onRefreshPlaylists: () -> Unit,
    val onNavigate: (ScreenConfig) -> Unit,
    val onLoginWithCookie: (String) -> Unit = {},
)


@Composable
fun AccountScreenRoute(
    viewModel: AccountManagerViewModel,
    onNavigate: (ScreenConfig) -> Unit,
) {

    val playerViewModel = LocalPlayerViewModel.current

    val uiState by viewModel.uiState.collectAsState()
    val cookieInput by viewModel.cookieInput.collectAsState()
    val cookieWarnings by viewModel.cookieWarnings.collectAsState()

    val state = AccountScreenState(
        uiState = uiState,
        cookieInput = cookieInput,
        cookieWarnings = cookieWarnings,
    )

    val actions = remember(viewModel, onNavigate) {
        AccountActions(
            onCookieInputChange = { viewModel.onCookieInputChange(it) },
            onLoginWithCookie = { viewModel.loginWithCookie(it) },
            onLogin = {
                val raw = viewModel.cookieInput.value
                // Detectar y parsear formato Metrolist: ***INNERTUBE COOKIE*** =xxx
                val metrolistRegex = """\*\*\*INNERTUBE COOKIE\*\*\*\s*=([\s\S]*?)(?:\n\*\*\*|\z)""".toRegex()
                val match = metrolistRegex.find(raw)
                if (match != null) {
                    val parsed = match.groupValues[1].trim()
                    // Extraer visitorData
                    """\*\*\*VISITOR DATA\*\*\*\s*=([^\n]+)""".toRegex().find(raw)?.let {
                        val vd = it.groupValues[1].trim()
                        if (vd.isNotEmpty()) YouTube.visitorData = vd
                    }
                    // Extraer dataSyncId
                    """\*\*\*DATASYNC ID\*\*\*\s*=([^\n]+)""".toRegex().find(raw)?.let {
                        val ds = it.groupValues[1].trim()
                        if (ds.isNotEmpty()) YouTube.dataSyncId = ds
                    }
                    if (parsed.isNotEmpty()) viewModel.onCookieInputChange(parsed)
                }
                viewModel.login()
            },
            onLogout = { viewModel.logout() },
            onReset = { viewModel.reset() },
            onRetry = { viewModel.retry() },
            onRefreshPlaylists = { viewModel.refreshPlaylists() },
            onNavigate = onNavigate,
        )
    }

    AccountScreen(
        state = state,
        actions = actions,
    )
}


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountScreen(
    state: AccountScreenState,
    actions: AccountActions,
) {
    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                modifier = Modifier.padding(
                    start = LocalContentStartInset.current,
                    end = LocalContentEndInset.current,
                ),
                title = {
                    Text(
                        stringResource(Res.string.account_title),
                        style = MaterialTheme.typography.screenTitle,
                    )
                },
                actions = {
                    if (state.uiState is AccountState.LoggedIn) {
                        val logoutGlass = LocalLiquidGlass.current
                        val logoutHaze = LocalRailHaze.current ?: LocalContentHaze.current
                        PButtonIconTonal(
                            hazeState = logoutHaze,
                            onClick = actions.onLogout,
                            modifier = Modifier.desktopClickableCursor(),
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                contentColor = MaterialTheme.colorScheme.error,
                            ),
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.Logout,
                                contentDescription = stringResource(Res.string.logout),
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
            )
        }
    ) { innerPadding ->
        val animationsEnabled = LocalAnimationsEnabled.current
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            AnimatedContent(
                targetState = state.uiState,
                transitionSpec = {
                    if (animationsEnabled) fadeIn(expressiveTween(280)) togetherWith fadeOut(expressiveFadeTween())
                    else EnterTransition.None togetherWith ExitTransition.None
                },
                label = "accountContent"
            ) { contentState ->
                when (contentState) {
                    is AccountState.NotLoggedIn -> LoginSection(
                        cookieInput = state.cookieInput,
                        cookieWarnings = state.cookieWarnings,
                        onCookieInputChange = actions.onCookieInputChange,
                        onLogin = actions.onLogin,
                        onLoginWithCookie = actions.onLoginWithCookie
                    )
                    is AccountState.Loading -> LoadingSection()
                    is AccountState.LoggedIn -> LoggedInSection(
                        state = contentState,
                        onRefresh = actions.onRefreshPlaylists,
                        onNavigate = actions.onNavigate,
                    )
                    is AccountState.Error -> ErrorSection(
                        message = contentState.message,
                        onRetry = actions.onRetry,
                        onReset = actions.onReset
                    )
                    is AccountState.CookieExpired -> CookieExpiredSection(
                        cookieInput = state.cookieInput,
                        cookieWarnings = state.cookieWarnings,
                        onCookieInputChange = actions.onCookieInputChange,
                        onRenew = actions.onLogin,
                        onLogout = actions.onLogout
                    )
                }
            }
        }
    }
}
