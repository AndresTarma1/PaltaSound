@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package example.nucleus.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import example.nucleus.data.account.BrowserCookieExtractor
import example.nucleus.data.account.BrowserLoginHelper
import example.nucleus.data.account.BrowserProfile
import example.nucleus.data.account.CookieExtractResult
import example.nucleus.generated.resources.Res
import example.nucleus.generated.resources.*
import example.nucleus.ui.components.common.PButtonIcon
import example.nucleus.ui.components.common.PButtonPill
import example.nucleus.ui.components.layout.AppVerticalScrollPane
import example.nucleus.ui.components.layout.appScrollContentPadding
import example.nucleus.ui.themes.AppShapes
import example.nucleus.ui.themes.ctaLabel
import example.nucleus.ui.utils.circleAwareShape
import example.nucleus.utils.LocalAnimationsEnabled
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

@Composable
fun LoginSection(
    cookieInput: String,
    cookieWarnings: List<String> = emptyList(),
    onCookieInputChange: (String) -> Unit,
    onLogin: () -> Unit,
    onLoginWithCookie: (String) -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    var browsers by remember { mutableStateOf<List<BrowserProfile>>(emptyList()) }
    var showBrowserImport by remember { mutableStateOf(false) }
    var browserStatus by remember { mutableStateOf<String?>(null) }
    var browserError by remember { mutableStateOf<String?>(null) }
    val hasBrowser = remember { BrowserLoginHelper.findBrowserExecutable() != null }

    LaunchedEffect(Unit) {
        browsers = withContext(Dispatchers.IO) {
            BrowserCookieExtractor.detectBrowsers()
        }
    }

    suspend fun handleCookieResult(result: CookieExtractResult) {
        browserStatus = null
        when (result) {
            is CookieExtractResult.Success -> {
                browserError = null
                onLoginWithCookie(result.cookie)
            }
            is CookieExtractResult.Error -> {
                browserError = getString(Res.string.browser_login_error, result.message)
            }
        }
    }

    AppVerticalScrollPane(
        state = rememberScrollState(),
        contentPadding = appScrollContentPadding(
            start = 20.dp,
            end = 20.dp,
            top = 12.dp,
            bottom = 28.dp,
        ),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier.widthIn(max = 1120.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            LoginHero()

            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                if (maxWidth < 860.dp) {
                    Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
                        BrowserLoginCard(
                            hasBrowser = hasBrowser,
                            browsers = browsers,
                            browserStatus = browserStatus,
                            browserError = browserError,
                            showBrowserImport = showBrowserImport,
                            onToggleImport = { showBrowserImport = !showBrowserImport },
                            onOpenBrowser = {
                                scope.launch {
                                    browserError = null
                                    browserStatus = getString(Res.string.opening_browser)
                                    val result = BrowserLoginHelper.loginWithBrowser { status ->
                                        browserStatus = status
                                    }
                                    handleCookieResult(result)
                                }
                            },
                            onBrowserSelected = { browser ->
                                scope.launch {
                                    browserError = null
                                    browserStatus = getString(Res.string.reading_cookies, browser.name)
                                    val result = withContext(Dispatchers.IO) {
                                        BrowserCookieExtractor.extractYouTubeCookies(browser)
                                    }
                                    handleCookieResult(result)
                                }
                            },
                        )
                        PasteCookieCard(
                            cookieInput = cookieInput,
                            cookieWarnings = cookieWarnings,
                            onCookieInputChange = onCookieInputChange,
                            onLogin = onLogin,
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(20.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        BrowserLoginCard(
                            modifier = Modifier.weight(1f),
                            hasBrowser = hasBrowser,
                            browsers = browsers,
                            browserStatus = browserStatus,
                            browserError = browserError,
                            showBrowserImport = showBrowserImport,
                            onToggleImport = { showBrowserImport = !showBrowserImport },
                            onOpenBrowser = {
                                scope.launch {
                                    browserError = null
                                    browserStatus = getString(Res.string.opening_browser)
                                    val result = BrowserLoginHelper.loginWithBrowser { status ->
                                        browserStatus = status
                                    }
                                    handleCookieResult(result)
                                }
                            },
                            onBrowserSelected = { browser ->
                                scope.launch {
                                    browserError = null
                                    browserStatus = getString(Res.string.reading_cookies, browser.name)
                                    val result = withContext(Dispatchers.IO) {
                                        BrowserCookieExtractor.extractYouTubeCookies(browser)
                                    }
                                    handleCookieResult(result)
                                }
                            },
                        )
                        PasteCookieCard(
                            modifier = Modifier.weight(1f),
                            cookieInput = cookieInput,
                            cookieWarnings = cookieWarnings,
                            onCookieInputChange = onCookieInputChange,
                            onLogin = onLogin,
                        )
                    }
                }
            }

            PrivacyNotice()
        }
    }
}

@Composable
private fun LoginHero() {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Surface(
            modifier = Modifier.size(76.dp),
            shape = circleAwareShape(),
            color = MaterialTheme.colorScheme.primaryContainer,
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Default.Person,
                    contentDescription = null,
                    modifier = Modifier.size(38.dp),
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = stringResource(Res.string.login_title),
                style = MaterialTheme.typography.headlineMediumEmphasized,
            )
            Text(
                text = stringResource(Res.string.login_description),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun BrowserLoginCard(
    modifier: Modifier = Modifier,
    hasBrowser: Boolean,
    browsers: List<BrowserProfile>,
    browserStatus: String?,
    browserError: String?,
    showBrowserImport: Boolean,
    onToggleImport: () -> Unit,
    onOpenBrowser: () -> Unit,
    onBrowserSelected: (BrowserProfile) -> Unit,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = AppShapes.extraLarge,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Surface(
                    modifier = Modifier.size(54.dp),
                    shape = AppShapes.large,
                    color = MaterialTheme.colorScheme.primary,
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.OpenInBrowser,
                            contentDescription = null,
                            modifier = Modifier.size(28.dp),
                            tint = MaterialTheme.colorScheme.onPrimary,
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = stringResource(Res.string.sign_in_with_browser),
                        style = MaterialTheme.typography.titleLargeEmphasized,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Text(
                        text = stringResource(Res.string.sign_in_with_browser_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f),
                    )
                }
            }

            if (!hasBrowser) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = AppShapes.large,
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.72f),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                        )
                        Text(
                            text = stringResource(Res.string.login_browser_unavailable),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                    }
                }
            }

            PButtonPill(
                onClick = onOpenBrowser,
                text = stringResource(Res.string.login_browser_open),
                leadingIcon = Icons.Default.OpenInBrowser,
                enabled = hasBrowser,
                selected = true,
                contentTint = MaterialTheme.colorScheme.onPrimary,
                iconSize = 20.dp,
                textStyle = MaterialTheme.typography.ctaLabel,
                fallbackContainer = MaterialTheme.colorScheme.primary,
                fallbackContent = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.fillMaxWidth().height(52.dp),
            )

            browserStatus?.let { status ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = AppShapes.large,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.18f),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Text(
                            text = status,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
            }

            browserError?.let { error ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = AppShapes.large,
                    color = MaterialTheme.colorScheme.errorContainer,
                ) {
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }

            if (browsers.isNotEmpty()) {
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.16f),
                )
                Text(
                    text = stringResource(Res.string.login_browser_import_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.76f),
                )
                PButtonPill(
                    onClick = onToggleImport,
                    text = stringResource(Res.string.import_from_browser),
                    leadingIcon = if (showBrowserImport) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    selected = false,
                    contentTint = MaterialTheme.colorScheme.onPrimaryContainer,
                    iconSize = 18.dp,
                    textStyle = MaterialTheme.typography.labelLargeEmphasized,
                    fallbackContainer = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                    fallbackContent = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.fillMaxWidth(),
                )

                AnimatedVisibility(
                    visible = showBrowserImport,
                    enter = if (LocalAnimationsEnabled.current) fadeIn() else EnterTransition.None,
                    exit = if (LocalAnimationsEnabled.current) fadeOut() else ExitTransition.None,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        browsers.forEach { browser ->
                            Surface(
                                onClick = { onBrowserSelected(browser) },
                                modifier = Modifier.fillMaxWidth(),
                                shape = AppShapes.large,
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.20f),
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Language,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp),
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = browser.name,
                                            style = MaterialTheme.typography.titleSmallEmphasized,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        )
                                        Text(
                                            text = browser.userDataDir.absolutePath,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.64f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Login,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PasteCookieCard(
    cookieInput: String,
    cookieWarnings: List<String>,
    onCookieInputChange: (String) -> Unit,
    onLogin: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showCookie by remember { mutableStateOf(false) }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = AppShapes.extraLarge,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Surface(
                    modifier = Modifier.size(54.dp),
                    shape = AppShapes.large,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.ContentPaste,
                            contentDescription = null,
                            modifier = Modifier.size(26.dp),
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = stringResource(Res.string.login_paste_title),
                        style = MaterialTheme.typography.titleLargeEmphasized,
                    )
                    Text(
                        text = stringResource(Res.string.login_paste_description),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = AppShapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.6f),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    HelpStep("1", stringResource(Res.string.step1))
                    HelpStep("2", stringResource(Res.string.step2))
                    HelpStep("3", stringResource(Res.string.step3))
                    HelpStep("4", stringResource(Res.string.step4))
                }
            }

            Text(
                text = stringResource(Res.string.token_example),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = AppShapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
            ) {
                Text(
                    text = stringResource(Res.string.token_example_value),
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(10.dp),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            OutlinedTextField(
                value = cookieInput,
                onValueChange = onCookieInputChange,
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(Res.string.cookie_label)) },
                placeholder = {
                    Text(
                        stringResource(Res.string.cookie_placeholder),
                        style = MaterialTheme.typography.bodySmall,
                    )
                },
                visualTransformation = if (showCookie) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (cookieInput.isNotBlank()) onLogin() }),
                trailingIcon = {
                    PButtonIcon(onClick = { showCookie = !showCookie }) {
                        Icon(
                            imageVector = if (showCookie) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = if (showCookie) {
                                stringResource(Res.string.hide_label)
                            } else {
                                stringResource(Res.string.show_label)
                            },
                        )
                    }
                },
                shape = AppShapes.large,
                minLines = 3,
                maxLines = 5,
                supportingText = {
                    Text(
                        stringResource(Res.string.characters, cookieInput.length),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
            )

            AnimatedVisibility(
                visible = cookieWarnings.isNotEmpty(),
                enter = if (LocalAnimationsEnabled.current) fadeIn() else EnterTransition.None,
                exit = if (LocalAnimationsEnabled.current) fadeOut() else ExitTransition.None,
            ) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = AppShapes.large,
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.72f),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = stringResource(Res.string.warnings_title),
                            style = MaterialTheme.typography.labelMediumEmphasized,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                        cookieWarnings.take(3).forEach { warning ->
                            Text(
                                text = "• $warning",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                        }
                        if (cookieWarnings.size > 3) {
                            Text(
                                text = "…",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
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
                contentTint = MaterialTheme.colorScheme.onPrimary,
                iconSize = 20.dp,
                textStyle = MaterialTheme.typography.ctaLabel,
                fallbackContainer = MaterialTheme.colorScheme.primary,
                fallbackContent = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.fillMaxWidth().height(52.dp),
            )
        }
    }
}

@Composable
private fun PrivacyNotice() {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = AppShapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Default.CheckCircle,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = stringResource(Res.string.privacy_notice),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun HelpStep(number: String, text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(
            modifier = Modifier
                .size(22.dp)
                .background(MaterialTheme.colorScheme.primary, circleAwareShape()),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = number,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimary,
                fontWeight = FontWeight.Bold,
            )
        }
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
    }
}