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

@Composable
fun LoadingSection() {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(48.dp),
                color = MaterialTheme.colorScheme.primary,
                strokeWidth = 3.dp
            )
            Text(
                stringResource(Res.string.verifying_account),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}



@Composable
fun ErrorSection(message: String, onRetry: () -> Unit, onReset: () -> Unit) {
    Box(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().widthIn(max = 480.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            ExpressiveEmptyState(
                icon = Icons.Default.ErrorOutline,
                title = stringResource(Res.string.could_not_load_account),
                subtitle = message,
                modifier = Modifier.heightIn(max = 280.dp),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PButtonPill(
                    onClick = onReset,
                    text = stringResource(Res.string.back_to_login),
                    leadingIcon = Icons.Default.Close,
                    iconSize = 16.dp,
                    textStyle = MaterialTheme.typography.ctaLabel,
                )
                PButtonPill(
                    onClick = onRetry,
                    text = stringResource(Res.string.retry),
                    leadingIcon = Icons.Default.Refresh,
                    selected = true,
                    contentTint = MaterialTheme.colorScheme.primary,
                    iconSize = 16.dp,
                    textStyle = MaterialTheme.typography.ctaLabel,
                    fallbackContainer = MaterialTheme.colorScheme.primary,
                    fallbackContent = MaterialTheme.colorScheme.onPrimary,
                )
            }
        }
    }
}



@Composable
fun CookieExpiredSection(
    cookieInput: String,
    cookieWarnings: List<String>,
    onCookieInputChange: (String) -> Unit,
    onRenew: () -> Unit,
    onLogout: () -> Unit
) {
    var showCookie by remember { mutableStateOf(false) }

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
            Box(
                modifier = Modifier.size(84.dp).clip(circleAwareShape()).background(MaterialTheme.colorScheme.errorContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.LockClock, contentDescription = null, modifier = Modifier.size(44.dp), tint = MaterialTheme.colorScheme.onErrorContainer)
            }
            Text(stringResource(Res.string.session_expired_title), style = MaterialTheme.typography.headlineSmallEmphasized)
            Text(
                stringResource(Res.string.session_expired_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)),
                shape = AppShapes.xLarge,
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(Res.string.renew_cookie), style = MaterialTheme.typography.labelMediumEmphasized)
                    Text(stringResource(Res.string.renew_cookie_desc), style = MaterialTheme.typography.bodySmall)
                }
            }

            OutlinedTextField(
                value = cookieInput,
                onValueChange = onCookieInputChange,
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(Res.string.new_cookie_label)) },
                placeholder = { Text(stringResource(Res.string.cookie_placeholder), style = MaterialTheme.typography.bodySmall) },
                visualTransformation = if (showCookie) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    PButtonIcon(
                        onClick = { showCookie = !showCookie },
                        modifier = Modifier.desktopClickableCursor(),
                    ) {
                        Icon(if (showCookie) Icons.Default.VisibilityOff else Icons.Default.Visibility, contentDescription = null)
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
                    }
                }
            }

            PButtonPill(
                onClick = onRenew,
                text = stringResource(Res.string.renew_session),
                leadingIcon = Icons.Default.Refresh,
                enabled = cookieInput.isNotBlank(),
                selected = true,
                contentTint = MaterialTheme.colorScheme.primary,
                iconSize = 20.dp,
                textStyle = MaterialTheme.typography.ctaLabel,
                fallbackContainer = MaterialTheme.colorScheme.primary,
                fallbackContent = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.fillMaxWidth(),
            )

            PButtonPill(
                onClick = onLogout,
                text = stringResource(Res.string.logout),
                leadingIcon = Icons.AutoMirrored.Filled.Logout,
                contentTint = MaterialTheme.colorScheme.error,
                iconSize = 18.dp,
                textStyle = MaterialTheme.typography.ctaLabel,
                fallbackContainer = MaterialTheme.colorScheme.errorContainer,
                fallbackContent = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
