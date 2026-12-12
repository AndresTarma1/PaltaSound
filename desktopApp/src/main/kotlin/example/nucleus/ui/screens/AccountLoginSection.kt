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
import com.metrolist.innertube.YouTube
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
import example.nucleus.ui.themes.ctaLabel
import example.nucleus.ui.themes.expressiveFadeTween
import example.nucleus.ui.themes.expressiveTween
import example.nucleus.ui.themes.mediaItemTitle
import example.nucleus.ui.themes.screenTitle
import example.nucleus.utils.LocalPlayerViewModel
import example.nucleus.utils.LocalAnimationsEnabled
import example.nucleus.viewmodels.AccountState
import example.nucleus.viewmodels.AccountManagerViewModel
import com.metrolist.innertube.models.PlaylistItem
import example.nucleus.data.account.BrowserCookieExtractor
import example.nucleus.data.account.BrowserLoginHelper
import example.nucleus.data.account.BrowserProfile
import example.nucleus.data.account.CookieExtractResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import example.nucleus.ui.components.layout.AppVerticalScrollPane
import example.nucleus.ui.components.layout.appScrollContentPadding

@Composable
fun LoginSection(
    cookieInput: String,
    cookieWarnings: List<String> = emptyList(),
    onCookieInputChange: (String) -> Unit,
    onLogin: () -> Unit,
    onLoginWithCookie: (String) -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    var showCookie by remember { mutableStateOf(false) }
    var browsers by remember { mutableStateOf<List<BrowserProfile>>(emptyList()) }
    var showAdvanced by remember { mutableStateOf(false) }
    var browserLoginStep by remember { mutableStateOf<String?>(null) }

    val hasBrowser = remember { BrowserLoginHelper.findBrowserExecutable() != null }

    LaunchedEffect(Unit) {
        browsers = withContext(Dispatchers.IO) {
            BrowserCookieExtractor.detectBrowsers()
        }
    }

    // suspend, not @Composable: called from scope.launch{} below, and stringResource() can't be
    // called outside composition — getString() is the coroutine-safe equivalent.
    suspend fun handleCookieResult(result: CookieExtractResult) {
        browserLoginStep = null
        when (result) {
            is CookieExtractResult.Success -> {
                onLoginWithCookie(result.cookie)
            }
            is CookieExtractResult.Error -> {
                browserLoginStep = getString(Res.string.browser_login_error, result.message)
            }
        }
    }

    AppVerticalScrollPane(
        state = rememberScrollState(),
        contentPadding = appScrollContentPadding(
            start = 20.dp,
            end = 20.dp,
            top = 20.dp,
            bottom = 20.dp,
        ),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier.widthIn(max = 680.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Spacer(Modifier.height(8.dp))
            Surface(
                modifier = Modifier.size(88.dp),
                shape = circleAwareShape(),
                color = MaterialTheme.colorScheme.primaryContainer,
                tonalElevation = 1.dp,
            ) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Default.Person,
                        contentDescription = null,
                        modifier = Modifier.size(44.dp),
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
            Text(stringResource(Res.string.login_title), style = MaterialTheme.typography.headlineSmallEmphasized)
            Text(
                stringResource(Res.string.login_description),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            if (hasBrowser) {
                val browserSignInInteraction = remember { MutableInteractionSource() }
                Card(
                    onClick = {
                        scope.launch {
                            browserLoginStep = getString(Res.string.opening_browser)
                            val result = BrowserLoginHelper.loginWithBrowser { status ->
                                browserLoginStep = status
                            }
                            handleCookieResult(result)
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .desktopInteractiveSurface(
                            shape = AppShapes.xLarge,
                            interactionSource = browserSignInInteraction,
                        ),
                    shape = AppShapes.xLarge,
                    interactionSource = browserSignInInteraction,
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer
                    )
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(20.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = AppShapes.medium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Default.OpenInBrowser,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }
                        Spacer(Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                stringResource(Res.string.sign_in_with_browser),
                                style = MaterialTheme.typography.titleMediumEmphasized,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                stringResource(Res.string.sign_in_with_browser_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                            )
                        }
                        Icon(
                            Icons.AutoMirrored.Filled.Login,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }

            if (browserLoginStep != null) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = AppShapes.large,
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f)
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(12.dp))
                        Text(browserLoginStep ?: "", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            if (browsers.isNotEmpty()) {
                PButtonPill(
                    onClick = { showAdvanced = !showAdvanced },
                    text = stringResource(Res.string.import_from_browser),
                    leadingIcon = if (showAdvanced) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    iconSize = 18.dp,
                    textStyle = MaterialTheme.typography.labelLargeEmphasized,
                    fallbackContainer = MaterialTheme.colorScheme.secondaryContainer,
                    fallbackContent = MaterialTheme.colorScheme.onSecondaryContainer,
                )

                AnimatedVisibility(
                    visible = showAdvanced,
                    enter = if (LocalAnimationsEnabled.current) fadeIn() else EnterTransition.None,
                    exit = if (LocalAnimationsEnabled.current) fadeOut() else ExitTransition.None,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            stringResource(Res.string.pick_browser_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        browsers.forEach { browser ->
                            val browserInteraction = remember(browser.name) { MutableInteractionSource() }
                            Card(
                                onClick = {
                                    scope.launch {
                                        browserLoginStep = getString(Res.string.reading_cookies, browser.name)
                                        val result = withContext(Dispatchers.IO) {
                                            BrowserCookieExtractor.extractYouTubeCookies(browser)
                                        }
                                        handleCookieResult(result)
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .desktopInteractiveSurface(
                                        shape = AppShapes.large,
                                        interactionSource = browserInteraction,
                                    ),
                                shape = AppShapes.large,
                                interactionSource = browserInteraction,
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                ),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        shape = AppShapes.medium,
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        modifier = Modifier.size(40.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                Icons.Default.Language,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                        }
                                    }
                                    Spacer(Modifier.width(16.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(browser.name, style = MaterialTheme.typography.titleMediumEmphasized)
                                        Text(
                                            browser.userDataDir.absolutePath,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1
                                        )
                                    }
                                    Icon(
                                        Icons.AutoMirrored.Filled.Login,
                                        contentDescription = stringResource(Res.string.cd_import),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                HorizontalDivider(modifier = Modifier.weight(1f))
                Text(
                    stringResource(Res.string.or_paste_cookie),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                HorizontalDivider(modifier = Modifier.weight(1f))
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                shape = AppShapes.xLarge,
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Info, null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            stringResource(Res.string.need_metrolist),
                            style = MaterialTheme.typography.titleSmallEmphasized,
                        )
                    }

                    HelpStep("1", stringResource(Res.string.step1))
                    HelpStep("2", stringResource(Res.string.step2))
                    HelpStep("3", stringResource(Res.string.step3))
                    HelpStep("4", stringResource(Res.string.step4))

                    Spacer(Modifier.height(4.dp))
                    Text(stringResource(Res.string.token_example), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Surface(
                        shape = AppShapes.medium,
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f)
                    ) {
                        Text(
                            stringResource(Res.string.token_example_value),
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }

            OutlinedTextField(
                value = cookieInput,
                onValueChange = onCookieInputChange,
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(Res.string.cookie_label)) },
                placeholder = { Text(stringResource(Res.string.cookie_placeholder), style = MaterialTheme.typography.bodySmall) },
                visualTransformation = if (showCookie) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (cookieInput.isNotBlank()) onLogin() }),
                trailingIcon = {
                    PButtonIcon(
                        onClick = { showCookie = !showCookie },
                        modifier = Modifier.desktopClickableCursor(),
                    ) {
                        Icon(if (showCookie) Icons.Default.VisibilityOff else Icons.Default.Visibility, contentDescription = if (showCookie) stringResource(Res.string.hide_label) else stringResource(Res.string.show_label))
                    }
                },
                shape = AppShapes.large,
                minLines = 2,
                maxLines = 3,
                supportingText = {
                    Text(stringResource(Res.string.characters, cookieInput.length), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            )

            AnimatedVisibility(
                visible = cookieWarnings.isNotEmpty(),
                enter = if (LocalAnimationsEnabled.current) fadeIn() else EnterTransition.None,
                exit = if (LocalAnimationsEnabled.current) fadeOut() else ExitTransition.None,
            ) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f)),
                    shape = AppShapes.large,
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(stringResource(Res.string.warnings_title), style = MaterialTheme.typography.labelMediumEmphasized, color = MaterialTheme.colorScheme.onErrorContainer)
                        cookieWarnings.take(3).forEach { warning ->
                            Text("• $warning", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onErrorContainer)
                        }
                        if (cookieWarnings.size > 3) {
                            Text("...", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onErrorContainer)
                        }
                    }
                }
            }

            PButtonPill(
                onClick = onLogin,
                text = stringResource(Res.string.login_title),
                leadingIcon = Icons.AutoMirrored.Filled.Login,
                enabled = cookieInput.isNotBlank(),
                selected = true,
                contentTint = MaterialTheme.colorScheme.primary,
                iconSize = 20.dp,
                textStyle = MaterialTheme.typography.ctaLabel,
                fallbackContainer = MaterialTheme.colorScheme.primary,
                fallbackContent = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
            )

            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                shape = AppShapes.large,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        stringResource(Res.string.privacy_notice),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}


@Composable
private fun HelpStep(number: String, text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(circleAwareShape())
                .background(MaterialTheme.colorScheme.primary),
            contentAlignment = Alignment.Center
        ) {
            Text(
                number,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimary,
                fontWeight = FontWeight.Bold
            )
        }
        Text(
            text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
    }
}
